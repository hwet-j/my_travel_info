package io.github.hwetj.travel.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.LocalDate
import java.util.UUID

/** 내가 만든 여행 일정. 휴대폰에만 저장된다. */
data class Plan(
    val id: String,
    val title: String,
    val cityKey: String,
    val startDate: String, // "2026-12-20" 또는 ""
    val days: List<PlanDay>,
    val createdAt: Long,
) {
    val start: LocalDate? get() = runCatching { LocalDate.parse(startDate) }.getOrNull()
    fun dateOf(dayIndex: Int): LocalDate? = start?.plusDays(dayIndex.toLong())
    val stopCount: Int get() = days.sumOf { it.stops.size }
}

data class PlanDay(val title: String, val stops: List<PlanStop>, val start: String = DEFAULT_START)

data class PlanStop(
    val id: String,
    val time: String,
    val cityKey: String,
    val placeId: String?, // null 이면 직접 적은 항목 (이동, 체크인 등)
    val title: String,
    val memo: String,
    val stayMin: Int? = null, // null 이면 장소 정보의 머무는 시간
    val reserved: Boolean = false, // 예약: 순서 정리·시간 자동 계산에서 건드리지 않음
    val cost: Int = 0, // 엔
    val move: String = "", // 여기까지 오는 방법: "" 자동, walk, rail, car, custom
    val moveMin: Int = 0, // custom 일 때 분
    val moveFrom: String = "", // custom 을 정할 때 앞 항목. 순서가 바뀌면 쓰지 않음
)

fun newId(): String = UUID.randomUUID().toString().take(8)

class PlanStore(context: Context) {
    private val file = File(context.filesDir, "plans.json")

    fun load(): List<Plan> = runCatching {
        val a = JSONArray(file.readText())
        (0 until a.length()).map { fromJson(a.getJSONObject(it)) }
    }.getOrDefault(emptyList())

    fun save(plans: List<Plan>) {
        val a = JSONArray()
        plans.forEach { a.put(toJson(it)) }
        val tmp = File(file.parentFile, "plans.json.tmp")
        tmp.writeText(a.toString())
        tmp.renameTo(file)
    }

    private fun toJson(p: Plan) = JSONObject().apply {
        put("id", p.id); put("title", p.title); put("cityKey", p.cityKey)
        put("startDate", p.startDate); put("createdAt", p.createdAt)
        put("days", JSONArray().apply {
            p.days.forEach { d ->
                put(JSONObject().apply {
                    put("title", d.title); put("start", d.start)
                    put("stops", JSONArray().apply {
                        d.stops.forEach { s ->
                            put(JSONObject().apply {
                                put("id", s.id); put("time", s.time); put("cityKey", s.cityKey)
                                put("placeId", s.placeId ?: JSONObject.NULL); put("title", s.title); put("memo", s.memo)
                                s.stayMin?.let { put("stayMin", it) }
                                if (s.reserved) put("reserved", true)
                                if (s.cost > 0) put("cost", s.cost)
                                if (s.move.isNotEmpty()) { put("move", s.move); put("moveMin", s.moveMin); put("moveFrom", s.moveFrom) }
                            })
                        }
                    })
                })
            }
        })
    }

    private fun fromJson(o: JSONObject): Plan {
        val days = o.optJSONArray("days") ?: JSONArray()
        return Plan(
            id = o.optString("id"), title = o.optString("title"), cityKey = o.optString("cityKey"),
            startDate = o.optString("startDate"), createdAt = o.optLong("createdAt"),
            days = (0 until days.length()).map { i ->
                val d = days.getJSONObject(i)
                val stops = d.optJSONArray("stops") ?: JSONArray()
                PlanDay(d.optString("title"), (0 until stops.length()).map { j ->
                    val s = stops.getJSONObject(j)
                    PlanStop(
                        s.optString("id"), s.optString("time"), s.optString("cityKey"),
                        if (s.isNull("placeId")) null else s.optString("placeId"),
                        s.optString("title"), s.optString("memo"),
                        if (s.has("stayMin")) s.optInt("stayMin") else null, s.optBoolean("reserved"), s.optInt("cost"),
                        s.optString("move"), s.optInt("moveMin"), s.optString("moveFrom"),
                    )
                }, d.optString("start").ifEmpty { DEFAULT_START })
            },
        )
    }
}

/** 저장소의 추천 일정을 내 일정으로 복사 */
fun ItineraryTemplate.toPlan(city: City): Plan = Plan(
    id = newId(), title = title.substringBefore(" (").ifEmpty { title }, cityKey = city.key, startDate = "",
    createdAt = System.currentTimeMillis(),
    days = days.map { d ->
        PlanDay(d.title, d.stops.map { s -> PlanStop(newId(), s.time, city.key, s.placeId, s.title, s.memo) })
    },
)
