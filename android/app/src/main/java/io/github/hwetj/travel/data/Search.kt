package io.github.hwetj.travel.data

import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

data class SearchHit(val city: City, val place: Place, val score: Int, val reason: String)

/**
 * 이름뿐 아니라 메뉴, 역·지역, 키워드, 메모·팁, 현지어 이름으로 찾는다.
 * 띄어쓰기로 나눈 낱말이 모두 어딘가에 들어 있어야 한다.
 */
fun search(data: TravelData, query: String, cityKey: String? = null, cat: String? = null): List<SearchHit> {
    val words = query.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (words.isEmpty()) return emptyList()
    val hits = mutableListOf<SearchHit>()
    for (city in data.cities) {
        if (cityKey != null && city.key != cityKey) continue
        for (p in city.places) {
            if (cat != null && p.cat != cat) continue
            var total = 0
            var reason = ""
            var all = true
            for (w in words) {
                val (s, r) = scoreWord(city, p, w)
                if (s == 0) { all = false; break }
                total += s
                if (reason.isEmpty() && r.isNotEmpty()) reason = r
            }
            if (all) hits += SearchHit(city, p, total, reason)
        }
    }
    return hits.sortedWith(compareByDescending<SearchHit> { it.score }.thenBy { it.city.key }.thenBy { it.place.id })
}

private fun scoreWord(city: City, p: Place, w: String): Pair<Int, String> {
    fun has(s: String) = s.lowercase().contains(w)
    if (has(p.name)) return 10 to ""
    if (p.id.lowercase() == w) return 10 to ""
    p.items.firstOrNull { has(it.name) }?.let { return 8 to (if (p.isFood) "메뉴: " else "볼거리: ") + it.name }
    p.tags.firstOrNull { has(it) }?.let { return 7 to "키워드: #$it" }
    if (has(p.query)) return 7 to "현지 이름: ${p.query}"
    if (has(p.station)) return 6 to "위치: ${p.station}"
    if (has(p.area)) return 6 to "위치: ${p.area}"
    city.district(p.district)?.let { d -> if (has(d.name)) return 5 to "지역: ${d.name}" }
    if (has(p.note)) return 3 to p.note
    if (has(p.tip)) return 3 to "팁: ${p.tip}"
    if (has(p.pro)) return 2 to "좋은 점: ${p.pro}"
    if (has(p.hours) || has(p.closed) || has(p.price)) return 2 to listOf(p.hours, p.closed, p.price).first { has(it) }
    if (has(city.name)) return 1 to ""
    return 0 to ""
}

/** 자주 쓰는 키워드 (검색 화면 추천) */
fun popularTags(data: TravelData, limit: Int = 18): List<String> =
    data.cities.flatMap { c -> c.places.flatMap { it.tags } }
        .groupingBy { it }.eachCount().entries
        .sortedByDescending { it.value }.take(limit).map { it.key }

/** 두 좌표 사이 거리 (km) */
fun distanceKm(aLat: Double, aLng: Double, bLat: Double, bLng: Double): Double {
    val r = 6371.0
    val dLat = Math.toRadians(bLat - aLat)
    val dLng = Math.toRadians(bLng - aLng)
    val h = sin(dLat / 2).pow(2) + cos(Math.toRadians(aLat)) * cos(Math.toRadians(bLat)) * sin(dLng / 2).pow(2)
    return 2 * r * asin(sqrt(h))
}

fun nearby(city: City, p: Place, maxKm: Double = 2.5, limit: Int = 6): List<Pair<Place, Double>> {
    val lat = p.lat ?: return emptyList()
    val lng = p.lng ?: return emptyList()
    return city.places.asSequence()
        .filter { it.id != p.id && it.lat != null && it.lng != null }
        .map { it to distanceKm(lat, lng, it.lat!!, it.lng!!) }
        .filter { it.second <= maxKm }
        .sortedBy { it.second }
        .take(limit).toList()
}
