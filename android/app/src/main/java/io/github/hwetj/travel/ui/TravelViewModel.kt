package io.github.hwetj.travel.ui

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.hwetj.travel.data.City
import io.github.hwetj.travel.data.GooglePhoto
import io.github.hwetj.travel.data.GooglePlaces
import io.github.hwetj.travel.data.GoogleResult
import io.github.hwetj.travel.data.ItineraryTemplate
import io.github.hwetj.travel.data.Place
import io.github.hwetj.travel.data.Plan
import io.github.hwetj.travel.data.PlanDay
import io.github.hwetj.travel.data.PlanStop
import io.github.hwetj.travel.data.PlanStore
import io.github.hwetj.travel.data.Rate
import io.github.hwetj.travel.data.RateStore
import io.github.hwetj.travel.data.RefreshResult
import io.github.hwetj.travel.data.Repository
import io.github.hwetj.travel.data.TravelData
import io.github.hwetj.travel.data.duration
import io.github.hwetj.travel.data.newId
import io.github.hwetj.travel.data.parseTime
import io.github.hwetj.travel.data.shortestOrder
import io.github.hwetj.travel.data.moveBetween
import io.github.hwetj.travel.data.moveMinutes
import io.github.hwetj.travel.data.toPlan
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

class TravelViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = Repository(app)
    private val planStore = PlanStore(app)
    private val rateStore = RateStore(app)
    private val prefs = app.getSharedPreferences("travel", Context.MODE_PRIVATE)

    var data by mutableStateOf<TravelData?>(null); private set
    var refreshing by mutableStateOf(false); private set
    var message by mutableStateOf<String?>(null); private set
    var stars by mutableStateOf(repo.stars()); private set
    var lastChecked by mutableStateOf(repo.lastChecked()); private set
    var loadError by mutableStateOf<String?>(null); private set

    var plans by mutableStateOf(planStore.load().sortedByDescending { it.createdAt }); private set
    var rate by mutableStateOf(rateStore.cached()); private set
    var rateLoading by mutableStateOf(false); private set
    var checked by mutableStateOf(prefs.getStringSet("checked", emptySet()) ?: emptySet()); private set
    var customItems by mutableStateOf(loadCustomItems()); private set

    // ---------------- 구글 별점 (메모리에만 보관) ----------------
    private val places = GooglePlaces(app)
    var googleKey by mutableStateOf(places.key); private set
    val google = mutableStateMapOf<String, GoogleResult>()
    val googlePhotos = mutableMapOf<String, Bitmap>()
    private val googleLoading = mutableSetOf<String>()
    val googleUsed: Int get() = places.used(GooglePlaces.SEARCH)
    val appSha1: String get() = places.certSha1

    fun saveGoogleKey(v: String) {
        places.key = v
        googleKey = places.key
        google.clear(); googlePhotos.clear()
    }

    fun loadGoogle(key: String, place: Place) {
        if (googleKey.isEmpty() || key in googleLoading || google[key].let { it is GoogleResult.Ok || it is GoogleResult.NotFound }) return
        googleLoading += key
        viewModelScope.launch {
            google[key] = places.search(place)
            googleLoading -= key
        }
    }

    suspend fun loadGooglePhoto(p: GooglePhoto): Bitmap? =
        googlePhotos[p.name] ?: places.photo(p)?.also { googlePhotos[p.name] = it }

    init {
        viewModelScope.launch {
            runCatching { repo.loadLocal() }
                .onSuccess { data = it }
                .onFailure { loadError = it.message }
            refresh(silent = true)
        }
    }

    fun refresh(silent: Boolean = false) {
        if (refreshing) return
        refreshing = true
        viewModelScope.launch {
            val (result, newData) = repo.refresh(data)
            if (newData != null) data = newData
            lastChecked = repo.lastChecked()
            refreshing = false
            message = when (result) {
                RefreshResult.Updated -> "최신 여행 정보로 업데이트했어요"
                RefreshResult.UpToDate -> if (silent) null else "이미 최신 정보예요"
                is RefreshResult.Failed -> if (silent) null else "업데이트하지 못했어요. 저장된 정보를 보여 드려요"
            }
        }
    }

    var recent by mutableStateOf(prefs.getString("recent", "").orEmpty().split("\n").filter { it.isNotBlank() }); private set
    fun addRecent(q: String) { if (q.isNotBlank()) saveRecent((listOf(q.trim()) + (recent - q.trim())).take(8)) }
    fun clearRecent() = saveRecent(emptyList())
    private fun saveRecent(l: List<String>) { recent = l; prefs.edit().putString("recent", l.joinToString("\n")).apply() }

    fun toast(msg: String) { message = msg }
    fun consumeMessage() { message = null; undo = null }

    fun toggleStar(key: String) {
        stars = if (key in stars) stars - key else stars + key
        repo.setStars(stars)
    }

    // ---------------- 일정 ----------------

    /** 되돌리기용: 마지막으로 크게 바꾸기 전 상태 */
    var undo by mutableStateOf<List<Plan>?>(null); private set

    fun undoLast() {
        val before = undo ?: return
        savePlans(before)
        message = null
    }

    /** 바꾼 뒤 되돌리기 버튼이 있는 알림을 띄운다 */
    private fun undoable(msg: String, change: () -> Unit) {
        val before = plans
        change()
        undo = before
        message = msg
    }

    private fun savePlans(new: List<Plan>) {
        if (undo != null) { undo = null; message = null } // 그 뒤에 또 바꿨으면 되돌리기는 끝
        plans = new.sortedByDescending { it.createdAt }
        planStore.save(plans)
    }

    fun plan(id: String): Plan? = plans.firstOrNull { it.id == id }

    fun createPlan(title: String, city: City, startDate: String, dayCount: Int): Plan {
        val p = Plan(newId(), title.ifBlank { "${city.name} 여행" }, city.key, startDate,
            List(dayCount.coerceIn(1, 30)) { PlanDay("", emptyList()) }, System.currentTimeMillis())
        savePlans(plans + p)
        return p
    }

    fun createFromTemplate(t: ItineraryTemplate, city: City): Plan {
        val p = t.toPlan(city)
        savePlans(plans + p)
        return p
    }

    fun deletePlan(id: String) = undoable("일정을 삭제했어요") { savePlans(plans.filter { it.id != id }) }

    fun copyPlan(id: String): Plan? {
        val p = plan(id) ?: return null
        val c = p.copy(id = newId(), title = p.title + " (복사)", createdAt = System.currentTimeMillis(),
            days = p.days.map { d -> d.copy(stops = d.stops.map { it.copy(id = newId()) }) })
        savePlans(plans + c)
        return c
    }

    private fun update(id: String, f: (Plan) -> Plan) = savePlans(plans.map { if (it.id == id) f(it) else it })

    fun editPlanInfo(id: String, title: String, startDate: String, dayCount: Int) = update(id) { p ->
        val n = dayCount.coerceIn(1, 30)
        val days = if (n >= p.days.size) p.days + List(n - p.days.size) { PlanDay("", emptyList()) }
        else p.days.take(n)
        p.copy(title = title.ifBlank { p.title }, startDate = startDate, days = days)
    }

    fun setDayTitle(id: String, day: Int, title: String) = update(id) { p ->
        p.copy(days = p.days.mapIndexed { i, d -> if (i == day) d.copy(title = title) else d })
    }

    private fun editDay(id: String, day: Int, f: (PlanDay) -> PlanDay) = update(id) { p ->
        p.copy(days = p.days.mapIndexed { i, d -> if (i == day) f(d) else d })
    }

    /** after 다음에 넣는다. 없으면 맨 뒤 */
    fun addStop(id: String, day: Int, stop: PlanStop, after: String? = null) = editDay(id, day) { d ->
        val i = d.stops.indexOfFirst { it.id == after }
        d.copy(stops = if (i < 0) d.stops + stop else d.stops.take(i + 1) + stop + d.stops.drop(i + 1))
    }

    fun addStops(id: String, day: Int, stops: List<PlanStop>) = editDay(id, day) { it.copy(stops = it.stops + stops) }

    fun editStop(id: String, day: Int, stop: PlanStop) = editDay(id, day) { d ->
        d.copy(stops = d.stops.map { if (it.id == stop.id) stop else it })
    }

    fun deleteStop(id: String, day: Int, stopId: String) = undoable("일정에서 뺐어요") {
        editDay(id, day) { d -> d.copy(stops = d.stops.filter { it.id != stopId }) }
    }

    fun setStart(id: String, day: Int, start: String) = editDay(id, day) { it.copy(start = start) }

    fun reorder(id: String, day: Int, ids: List<String>) = editDay(id, day) { d ->
        val by = d.stops.associateBy { it.id }
        if (ids.toSet() != by.keys) d else d.copy(stops = ids.map { by.getValue(it) })
    }

    private fun PlanDay.autoTimes() = copy(stops = stops.map { if (it.reserved) it else it.copy(time = "") })

    /** 예약이 아닌 시간을 지워서 머무는 시간·이동 시간으로 다시 계산되게 한다 */
    fun autoTimes(id: String, day: Int) = undoable("예약만 두고 시간을 다시 계산했어요") { editDay(id, day) { it.autoTimes() } }

    /** 가까운 순서로 정리. 순서가 바뀌면 예전 시간은 맞지 않으므로 예약만 남긴다 */
    fun shorten(id: String, day: Int) {
        val d = plan(id)?.days?.getOrNull(day) ?: return
        val go = { a: PlanStop, b: PlanStop -> data?.moveBetween(a, b) }
        val new = shortestOrder(d.stops, go)
        if (new == d.stops) { message = "지금 순서가 이동이 가장 짧아요"; return }
        val saved = moveMinutes(d.stops, go) - moveMinutes(new, go)
        undoable("이동 시간이 ${duration(saved)} 줄어드는 순서로 바꿨어요") {
            editDay(id, day) { it.copy(stops = new).autoTimes() }
        }
    }

    fun addDay(id: String, after: Int, copy: Boolean) = update(id) { p ->
        if (p.days.size >= 30) return@update p
        val src = p.days[after]
        val new = if (copy) src.copy(stops = src.stops.map { it.copy(id = newId()) }) else PlanDay("", emptyList())
        p.copy(days = p.days.take(after + 1) + new + p.days.drop(after + 1))
    }

    fun swapDays(id: String, a: Int, b: Int) = update(id) { p ->
        if (a !in p.days.indices || b !in p.days.indices) p
        else p.copy(days = p.days.toMutableList().also { val t = it[a]; it[a] = it[b]; it[b] = t })
    }

    fun deleteDay(id: String, day: Int) = undoable("${day + 1}일차를 삭제했어요") {
        update(id) { p -> if (p.days.size <= 1) p else p.copy(days = p.days.filterIndexed { i, _ -> i != day }) }
    }

    /** 다른 날로 옮기기 */
    fun moveStopToDay(id: String, day: Int, stopId: String, toDay: Int) = update(id) { p ->
        val s = p.days.getOrNull(day)?.stops?.firstOrNull { it.id == stopId } ?: return@update p
        p.copy(days = p.days.mapIndexed { i, d ->
            when (i) {
                day -> d.copy(stops = d.stops.filter { it.id != stopId })
                toDay -> d.copy(stops = d.stops + s)
                else -> d
            }
        })
    }

    /** 정한 시간 순서로 정렬. 시간이 자동인 항목은 바로 앞 항목을 따라다닌다 */
    fun sortDayByTime(id: String, day: Int) = editDay(id, day) { d ->
        var last = parseTime(d.start) ?: 0
        d.copy(stops = d.stops.map { s -> parseTime(s.time)?.let { last = it }; last to s }.sortedBy { it.first }.map { it.second })
    }

    // ---------------- 환율 ----------------

    fun loadRate() {
        if (rateLoading) return
        rateLoading = true
        viewModelScope.launch {
            rateStore.fetch()?.let { rate = it }
            rateLoading = false
        }
    }

    // ---------------- 준비물 ----------------

    fun toggleChecked(key: String) {
        checked = if (key in checked) checked - key else checked + key
        prefs.edit().putStringSet("checked", checked).apply()
    }

    fun addCustomItem(group: String, item: String) {
        if (item.isBlank()) return
        customItems = customItems + (group to (customItems[group].orEmpty() + item.trim()))
        saveCustomItems()
    }

    fun removeCustomItem(group: String, item: String) {
        customItems = customItems + (group to customItems[group].orEmpty().filter { it != item })
        saveCustomItems()
    }

    fun resetChecklist() {
        checked = emptySet()
        prefs.edit().putStringSet("checked", checked).apply()
    }

    private fun loadCustomItems(): Map<String, List<String>> = runCatching {
        val o = JSONObject(prefs.getString("customItems", "{}") ?: "{}")
        o.keys().asSequence().associateWith { k ->
            val a = o.getJSONArray(k); (0 until a.length()).map { a.getString(it) }
        }
    }.getOrDefault(emptyMap())

    private fun saveCustomItems() {
        val o = JSONObject()
        customItems.forEach { (k, v) -> o.put(k, JSONArray(v)) }
        prefs.edit().putString("customItems", o.toString()).apply()
    }
}
