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

/** 전철 한 구간. paid 면 특급권 요금이 따로 듦 */
data class Ride(val from: String, val fromJa: String, val to: String, val toJa: String, val company: String, val paid: Boolean)

/** 두 장소 사이 실제 이동 시간(분). 저장소의 site/build_moves.py 가 보행로·도로·철도 시간표로 계산해 둔 값 */
data class Move(val walk: Int?, val meters: Int?, val car: Int?, val rail: Int?, val rides: List<Ride>, val busTo: Boolean, val busFrom: Boolean)

class Moves(private val index: Map<String, Int>, private val far: Set<String>, private val paths: List<String>, private val rows: List<String>) {
    private val cache = HashMap<Int, List<String>>()

    fun between(from: String, to: String): Move? {
        val i = index[from] ?: return null
        val j = index[to] ?: return null
        val cell = cache.getOrPut(i) { rows.getOrNull(i)?.split(";").orEmpty() }.getOrNull(j)?.split(",") ?: return null
        if (cell.size < 5) return null
        val rides = cell[4].toIntOrNull()?.let { paths.getOrNull(it) }?.split(">").orEmpty().mapNotNull { r ->
            val x = r.split("|")
            if (x.size < 6) null else Ride(x[0], x[1], x[2], x[3], x[4], x[5] == "1")
        }
        return Move(cell[0].toIntOrNull(), cell[1].toIntOrNull(), cell[2].toIntOrNull(), cell[3].toIntOrNull(), rides, from in far, to in far)
    }
}

data class Source(val label: String, val url: String)

data class Item(val name: String, val price: String)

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
                hours = p.str("hours"), closed = p.str("closed"), price = p.str("price"),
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
                m.optJSONArray("paths").strings(), m.optJSONArray("rows").strings())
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
