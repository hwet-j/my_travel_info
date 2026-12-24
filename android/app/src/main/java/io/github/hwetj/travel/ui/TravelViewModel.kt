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
import io.github.hwetj.travel.data.newId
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

    fun toast(msg: String) { message = msg }
    fun consumeMessage() { message = null }

    fun toggleStar(key: String) {
        stars = if (key in stars) stars - key else stars + key
        repo.setStars(stars)
    }

    // ---------------- 일정 ----------------

    private fun savePlans(new: List<Plan>) {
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

    fun deletePlan(id: String) = savePlans(plans.filter { it.id != id })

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

    fun addStop(id: String, day: Int, stop: PlanStop) = update(id) { p ->
        p.copy(days = p.days.mapIndexed { i, d -> if (i == day) d.copy(stops = d.stops + stop) else d })
    }

    fun addStops(id: String, day: Int, stops: List<PlanStop>) = update(id) { p ->
        p.copy(days = p.days.mapIndexed { i, d -> if (i == day) d.copy(stops = d.stops + stops) else d })
    }

    fun editStop(id: String, day: Int, stopId: String, time: String, title: String, memo: String) = update(id) { p ->
        p.copy(days = p.days.mapIndexed { i, d ->
            if (i != day) d else d.copy(stops = d.stops.map { s -> if (s.id == stopId) s.copy(time = time, title = title, memo = memo) else s })
        })
    }

    fun deleteStop(id: String, day: Int, stopId: String) = update(id) { p ->
        p.copy(days = p.days.mapIndexed { i, d -> if (i == day) d.copy(stops = d.stops.filter { it.id != stopId }) else d })
    }

    fun moveStop(id: String, day: Int, stopId: String, delta: Int) = update(id) { p ->
        p.copy(days = p.days.mapIndexed { i, d ->
            if (i != day) return@mapIndexed d
            val list = d.stops.toMutableList()
            val from = list.indexOfFirst { it.id == stopId }
            val to = from + delta
            if (from < 0 || to !in list.indices) return@mapIndexed d
            list.add(to, list.removeAt(from))
            d.copy(stops = list)
        })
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

    /** 시간순 정렬 (시간이 빈 항목은 뒤로) */
    fun sortDayByTime(id: String, day: Int) = update(id) { p ->
        p.copy(days = p.days.mapIndexed { i, d ->
            if (i == day) d.copy(stops = d.stops.sortedWith(compareBy({ it.time.isBlank() }, { it.time }))) else d
        })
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
