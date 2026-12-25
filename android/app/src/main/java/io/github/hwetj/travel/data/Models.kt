package io.github.hwetj.travel.data

import org.json.JSONArray
import org.json.JSONObject

/** 저장소 data/index.json 과 data/cities 의 도시 파일을 그대로 옮긴 모델 */
data class TravelData(
    val version: String,
    val updatedAt: String,
    val seasons: Map<String, String>,
    val levels: Map<String, String>,
    val categories: Map<String, String>,
    val countries: List<Country>,
) {
    val cities: List<City> get() = countries.flatMap { it.cities }
    fun city(key: String): City? = cities.firstOrNull { it.key == key }
    fun countryOf(city: City): Country? = countries.firstOrNull { it.id == city.countryId }
}

data class Row(val label: String, val value: String)

data class ChecklistGroup(val group: String, val items: List<String>)

data class Country(
    val id: String,
    val name: String,
    val currency: String,
    val info: List<Row>,
    val seasons: Map<String, List<Row>>,
    val booking: List<String>,
    val cities: List<City>,
    val trips: List<Trip>,
    val emergency: List<Row>,
    val checklist: List<ChecklistGroup>,
)

data class Trip(val id: String, val title: String, val status: String, val url: String)

data class Base(val label: String, val query: String, val note: String)

data class Route(val name: String, val time: String, val stops: List<String>)

data class Budget(val title: String, val rows: List<Row>)

data class District(val id: String, val name: String, val desc: String, val tags: List<String>)

data class MapArea(val name: String, val south: Double, val north: Double, val west: Double, val east: Double)

/** 저장소에 있는 추천 일정 (앱에서 복사해 내 일정으로 편집) */
data class ItineraryTemplate(val id: String, val title: String, val source: String, val days: List<TemplateDay>)
data class TemplateDay(val title: String, val stops: List<TemplateStop>)
data class TemplateStop(val time: String, val placeId: String?, val title: String, val memo: String)

data class City(
    val id: String,
    val countryId: String,
    val name: String,
    val nameLocal: String,
    val color: String,
    val summary: String,
    val base: Base,
    val info: List<Row>,
    val seasons: Map<String, List<Row>>,
    val routes: List<Route>,
    val budget: Budget?,
    val districts: List<District>,
    val mapViews: List<MapArea>,
    val itineraries: List<ItineraryTemplate>,
    val places: List<Place>,
    val moves: Moves? = null,
) {
    val key: String get() = "$countryId-$id"
    fun place(id: String): Place? = places.firstOrNull { it.id == id }
    fun district(id: String): District? = districts.firstOrNull { it.id == id }
}

/** 탈것 한 구간. info 는 버스·배의 요금과 주의점 */
data class Ride(val from: String, val fromJa: String, val to: String, val toJa: String, val company: String, val kind: Int, val info: String) {
    val train: Boolean get() = kind <= 2
    /** 0 전철, 1 특급권, 2 신칸센, 3 버스, 4 예약 고속버스, 5 배 */
    val vehicle: String get() = when (kind) { 1 -> "특급"; 2 -> "신칸센"; 3 -> "버스"; 4 -> "고속버스"; 5 -> "배"; else -> "전철" }
    val fromName: String get() = if (train) "${from}역" else from
    val toName: String get() = if (train) "${to}역" else to
}

/** 택시 요금표 (공식 인가 요금) */
data class Taxi(val base: Int, val baseM: Int, val step: Int, val stepM: Int, val night: Double) {
    /** 거리 요금. 밤 10시~새벽 5시는 할증 */
    fun fare(m: Int, at: Int): Int {
        val day = base + maxOf(0, (m - baseM + stepM - 1) / stepM) * step
        return if (at % 1440 >= 1320 || at % 1440 < 300) (day * night / 10).toInt() * 10 else day
    }
}

/** 두 장소 사이 실제 이동 시간(분). 저장소의 site/build_moves.py 가 보행로·도로·철도 시간표로 계산해 둔 값 */
data class Move(
    val walk: Int?, val meters: Int?, val car: Int?, val rail: Int?, val rides: List<Ride>, val busTo: Boolean, val busFrom: Boolean,
    val carMeters: Int? = null, val taxi: Taxi? = null,
    val fast: Int? = null, val fastRides: List<Ride> = emptyList(), // 신칸센·특급·예약 버스로 훨씬 빨라질 때
    val sunday: Int? = null, val last: Int? = null, val lastSunday: Int? = null, // 막차: 늦어도 나서야 하는 시각 (분)
    private val holidays: Set<String> = emptySet(),
) {
    /** 그날(주말·공휴일이면 휴일 시간표)에 맞춘 값 */
    fun on(date: java.time.LocalDate?): Move =
        if (date == null || (date.dayOfWeek.value < 6 && date.toString() !in holidays)) this else copy(rail = sunday ?: rail, last = lastSunday ?: last)
}

class Moves(
    private val index: Map<String, Int>, private val far: Set<String>, private val paths: List<String>, private val rows: List<String>,
    private val taxi: Taxi? = null, private val holidays: Set<String> = emptySet(), private val lines: Map<String, String> = emptyMap(),
) {
    private val cache = HashMap<Int, List<String>>()

    fun between(from: String, to: String): Move? {
        val i = index[from] ?: return null
        val j = index[to] ?: return null
        val cell = cache.getOrPut(i) { rows.getOrNull(i)?.split(";").orEmpty() }.getOrNull(j)?.split(",") ?: return null
        if (cell.size < 5) return null
        fun n(k: Int) = cell.getOrNull(k)?.toIntOrNull()
        fun rides(k: Int) = n(k)?.let { paths.getOrNull(it) }?.split(">").orEmpty().mapNotNull { r ->
            val x = r.split("|")
            if (x.size < 6) null else Ride(x[0], x[1], x[2], x[3], x[4], x[5].toIntOrNull() ?: 0, lines[x[4]].orEmpty())
        }
        return Move(n(0), n(1), n(2), n(3), rides(4), from in far, to in far, n(5)?.times(100), taxi, n(6), rides(7), n(8), n(9), n(10), holidays)
    }
}

data class Source(val label: String, val url: String)

data class Item(val name: String, val price: String)

/** 1인 금액(엔). 하루 종일 같으면 any, 아니면 점심·저녁 */
data class Spend(val any: IntRange?, val lunch: IntRange?, val dinner: IntRange?, val of: String, val basis: String) {
    private val all get() = listOfNotNull(any, lunch, dinner)
    val low: Int get() = all.minOf { it.first }
    val high: Int get() = all.maxOf { it.last }
    /** 가장 싸게 먹을 때의 윗값 (금액 거르기용) */
    val cheapest: Int get() = all.minOf { it.last }
    fun at(min: Int): Int = (any ?: (if (min % 1440 < 16 * 60) lunch else dinner) ?: all.first()).let { (it.first + it.last) / 2 }
}

/** 장소 사진 (위키미디어 공용). reference 면 그 가게가 아니라 같은 종류 음식의 참고 사진 */
data class PlaceImage(val file: String, val author: String, val license: String, val url: String, val reference: Boolean, val caption: String)

data class Place(
    val id: String,
    val cat: String,
    val name: String,
    val query: String,
    val area: String,
    val go: String,
    val stay: String,
    val whenText: String,
    val note: String,
    val pro: String,
    val con: String,
    val hours: String,
    val closed: String,
    val price: String,
    val spend: Spend?,
    val level: String,
    val checked: String,
    val sources: List<Source>,
    val season: String,
    val period: String,
    val district: String,
    val station: String,
    val tags: List<String>,
    val items: List<Item>,
    val tip: String,
    val phone: String,
    val address: String,
    val image: PlaceImage?,
    val lat: Double?,
    val lng: Double?,
) {
    val walk: Boolean get() = go.startsWith("도보")
    val isFood: Boolean get() = cat == "f"
}

// ---- JSON 파싱 ----

private fun JSONObject.str(k: String) = optString(k, "").let { if (it == "null") "" else it }

private fun JSONObject.dbl(k: String): Double? = if (has(k) && !isNull(k)) optDouble(k).takeIf { !it.isNaN() } else null

private fun JSONObject.strMap(k: String): Map<String, String> {
    val o = optJSONObject(k) ?: return emptyMap()
    return o.keys().asSequence().associateWith { o.optString(it) }
}

private fun parseSpend(o: JSONObject): Spend? {
    fun r(k: String) = o.optJSONArray(k)?.takeIf { it.length() == 2 }?.let { it.optInt(0)..it.optInt(1) }
    val s = Spend(r("any"), r("lunch"), r("dinner"), o.str("of"), o.str("basis"))
    return s.takeIf { it.any != null || it.lunch != null || it.dinner != null }
}

private fun JSONArray?.rows(): List<Row> {
    if (this == null) return emptyList()
    return (0 until length()).mapNotNull { i ->
        val a = optJSONArray(i) ?: return@mapNotNull null
        Row(a.optString(0), a.optString(1))
    }
}

private fun JSONObject.seasonRows(k: String): Map<String, List<Row>> {
    val o = optJSONObject(k) ?: return emptyMap()
    return o.keys().asSequence().associateWith { o.optJSONArray(it).rows() }
}

private fun JSONArray?.strings(): List<String> =
    if (this == null) emptyList() else (0 until length()).map { optString(it) }

private inline fun <T> JSONArray?.objs(f: (JSONObject) -> T): List<T> =
    if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it)?.let(f) }

fun parseCity(o: JSONObject, countryId: String): City {
    val b = o.optJSONObject("base") ?: JSONObject()
    val bud = o.optJSONObject("budget")
    val views = o.optJSONObject("map")?.optJSONArray("views")
    return City(
        id = o.str("id"),
        countryId = countryId,
        name = o.str("name"),
        nameLocal = o.str("nameLocal"),
        color = o.str("color"),
        summary = o.str("summary"),
        base = Base(b.str("label"), b.str("query"), b.str("note")),
        info = o.optJSONArray("info").rows(),
        seasons = o.seasonRows("seasons"),
        routes = o.optJSONArray("routes").objs { r -> Route(r.str("name"), r.str("time"), r.optJSONArray("stops").strings()) },
        budget = bud?.let { Budget(it.str("title"), it.optJSONArray("rows").rows()) },
        districts = o.optJSONArray("districts").objs { d -> District(d.str("id"), d.str("name"), d.str("desc"), d.optJSONArray("tags").strings()) },
        mapViews = if (views == null) emptyList() else (0 until views.length()).mapNotNull { i ->
            val v = views.optJSONArray(i) ?: return@mapNotNull null
            val bb = v.optJSONArray(1) ?: return@mapNotNull null
            MapArea(v.optString(0), bb.optDouble(0), bb.optDouble(1), bb.optDouble(2), bb.optDouble(3))
        },
        itineraries = o.optJSONArray("itineraries").objs { it ->
            ItineraryTemplate(it.str("id"), it.str("title"), it.str("source"), it.optJSONArray("days").objs { d ->
                val stops = d.optJSONArray("stops")
                TemplateDay(d.str("title"), if (stops == null) emptyList() else (0 until stops.length()).mapNotNull { j ->
                    val s = stops.optJSONArray(j) ?: return@mapNotNull null
                    TemplateStop(s.optString(0), if (s.isNull(1)) null else s.optString(1), s.optString(2), s.optString(3))
                })
            })
        },
        places = o.optJSONArray("places").objs { p ->
            val src = p.optJSONArray("src")
            val items = p.optJSONArray("items")
            Place(
                id = p.str("id"), cat = p.str("cat"), name = p.str("name"), query = p.str("q"),
                area = p.str("area"), go = p.str("go"), stay = p.str("stay"), whenText = p.str("when"),
                note = p.str("note"), pro = p.str("pro"), con = p.str("con"),
                hours = p.str("hours"), closed = p.str("closed"), price = p.str("price"), spend = p.optJSONObject("spend")?.let(::parseSpend),
                level = p.str("level").ifEmpty { "none" }, checked = p.str("checked"),
                sources = if (src == null) emptyList() else (0 until src.length()).mapNotNull { j ->
                    val a = src.optJSONArray(j) ?: return@mapNotNull null
                    Source(a.optString(0), a.optString(1))
                },
                season = p.str("season"), period = p.str("period"),
                district = p.str("district"), station = p.str("station"),
                tags = p.optJSONArray("tags").strings(),
                items = if (items == null) emptyList() else (0 until items.length()).mapNotNull { j ->
                    val a = items.optJSONArray(j) ?: return@mapNotNull null
                    Item(a.optString(0), a.optString(1))
                },
                tip = p.str("tip"),
                phone = p.str("phone"), address = p.str("address"),
                image = p.optJSONObject("img")?.let { g ->
                    PlaceImage(g.str("f"), g.str("by"), g.str("lic"), g.str("url"), g.optBoolean("ref"), g.str("cap")).takeIf { it.file.isNotEmpty() }
                },
                lat = p.dbl("lat"), lng = p.dbl("lng"),
            )
        },
        moves = o.optJSONObject("moves")?.let { m ->
            Moves(m.optJSONArray("ids").strings().withIndex().associate { it.value to it.index }, m.optJSONArray("far").strings().toSet(),
                m.optJSONArray("paths").strings(), m.optJSONArray("rows").strings(),
                m.optJSONObject("taxi")?.let { t -> Taxi(t.optInt("base"), t.optInt("baseM"), t.optInt("step"), t.optInt("stepM"), t.optDouble("night", 1.2)) },
                m.optJSONArray("holidays").strings().toSet(),
                m.optJSONObject("lines")?.let { l -> l.keys().asSequence().associateWith { k -> l.getJSONObject(k).let { listOf(it.optString("fare"), it.optString("note")).filter { x -> x.isNotEmpty() }.joinToString(" · ") } } }.orEmpty())
        },
    )
}

/** index.json 과 도시 파일들(file 경로 → 내용)로 전체 데이터를 만든다 */
fun parseTravelData(indexJson: String, cityFiles: Map<String, String>): TravelData {
    val idx = JSONObject(indexJson)
    return TravelData(
        version = idx.str("version"),
        updatedAt = idx.str("updatedAt"),
        seasons = idx.strMap("seasons"),
        levels = idx.strMap("levels"),
        categories = idx.strMap("categories"),
        countries = idx.optJSONArray("countries").objs { c ->
            val cid = c.str("id")
            Country(
                id = cid, name = c.str("name"), currency = c.str("currency"),
                info = c.optJSONArray("info").rows(),
                seasons = c.seasonRows("seasons"),
                booking = c.optJSONArray("booking").strings(),
                cities = c.optJSONArray("cities").objs { ref ->
                    cityFiles[ref.str("file")]?.let { parseCity(JSONObject(it), cid) }
                }.filterNotNull(),
                trips = c.optJSONArray("trips").objs { t -> Trip(t.str("id"), t.str("title"), t.str("status"), t.str("url")) },
                emergency = c.optJSONArray("emergency").rows(),
                checklist = c.optJSONArray("checklist").objs { g -> ChecklistGroup(g.str("group"), g.optJSONArray("items").strings()) },
            )
        },
    )
}

/** index.json 에 적힌 도시 파일 경로 목록 */
fun cityFilesOf(indexJson: String): List<String> =
    JSONObject(indexJson).optJSONArray("countries").objs { c ->
        c.optJSONArray("cities").objs { it.optString("file") }
    }.flatten()

fun versionOf(indexJson: String): String = JSONObject(indexJson).optString("version", "")
