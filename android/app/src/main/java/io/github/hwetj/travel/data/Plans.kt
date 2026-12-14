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

data class PlanDay(val title: String, val stops: List<PlanStop>)

data class PlanStop(
    val id: String,
    val time: String,
    val cityKey: String,
    val placeId: String?, // null 이면 직접 적은 항목 (이동, 체크인 등)
    val title: String,
    val memo: String,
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
                    put("title", d.title)
                    put("stops", JSONArray().apply {
                        d.stops.forEach { s ->
                            put(JSONObject().apply {
                                put("id", s.id); put("time", s.time); put("cityKey", s.cityKey)
                                put("placeId", s.placeId ?: JSONObject.NULL); put("title", s.title); put("memo", s.memo)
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
                    )
                })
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
