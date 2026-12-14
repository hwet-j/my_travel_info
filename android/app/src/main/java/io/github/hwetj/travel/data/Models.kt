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

data class Country(
    val id: String,
    val name: String,
    val currency: String,
    val info: List<Row>,
    val seasons: Map<String, List<Row>>,
    val booking: List<String>,
    val cities: List<City>,
    val trips: List<Trip>,
)

data class Trip(val id: String, val title: String, val status: String, val url: String)

data class Base(val label: String, val query: String, val note: String)

data class Route(val name: String, val time: String, val stops: List<String>)

data class Budget(val title: String, val rows: List<Row>)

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
    val places: List<Place>,
) {
    val key: String get() = "$countryId-$id"
    fun place(id: String): Place? = places.firstOrNull { it.id == id }
}

data class Source(val label: String, val url: String)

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
) {
    val walk: Boolean get() = go.startsWith("도보")
    fun matches(q: String): Boolean {
        if (q.isBlank()) return true
        val t = q.trim().lowercase()
        return listOf(id, name, area, note, pro, con, hours).any { it.lowercase().contains(t) }
    }
}

// ---- JSON 파싱 ----

private fun JSONObject.str(k: String) = optString(k, "").let { if (it == "null") "" else it }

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

fun parseCity(o: JSONObject, countryId: String): City {
    val b = o.optJSONObject("base") ?: JSONObject()
    val routes = o.optJSONArray("routes")
    val bud = o.optJSONObject("budget")
    val pl = o.optJSONArray("places") ?: JSONArray()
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
        routes = if (routes == null) emptyList() else (0 until routes.length()).map { i ->
            val r = routes.getJSONObject(i)
            Route(r.str("name"), r.str("time"), r.optJSONArray("stops").strings())
        },
        budget = bud?.let { Budget(it.str("title"), it.optJSONArray("rows").rows()) },
        places = (0 until pl.length()).map { i ->
            val p = pl.getJSONObject(i)
            val src = p.optJSONArray("src")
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
            )
        },
    )
}

/** index.json 과 도시 파일들(file 경로 → 내용)로 전체 데이터를 만든다 */
fun parseTravelData(indexJson: String, cityFiles: Map<String, String>): TravelData {
    val idx = JSONObject(indexJson)
    val countries = idx.optJSONArray("countries") ?: JSONArray()
    return TravelData(
        version = idx.str("version"),
        updatedAt = idx.str("updatedAt"),
        seasons = idx.strMap("seasons"),
        levels = idx.strMap("levels"),
        categories = idx.strMap("categories"),
        countries = (0 until countries.length()).map { i ->
            val c = countries.getJSONObject(i)
            val cid = c.str("id")
            val cityRefs = c.optJSONArray("cities") ?: JSONArray()
            val trips = c.optJSONArray("trips") ?: JSONArray()
            Country(
                id = cid, name = c.str("name"), currency = c.str("currency"),
                info = c.optJSONArray("info").rows(),
                seasons = c.seasonRows("seasons"),
                booking = c.optJSONArray("booking").strings(),
                cities = (0 until cityRefs.length()).mapNotNull { j ->
                    val file = cityRefs.getJSONObject(j).str("file")
                    cityFiles[file]?.let { parseCity(JSONObject(it), cid) }
                },
                trips = (0 until trips.length()).map { j ->
                    val t = trips.getJSONObject(j)
                    Trip(t.str("id"), t.str("title"), t.str("status"), t.str("url"))
                },
            )
        },
    )
}

/** index.json 에 적힌 도시 파일 경로 목록 */
fun cityFilesOf(indexJson: String): List<String> {
    val countries = JSONObject(indexJson).optJSONArray("countries") ?: return emptyList()
    return (0 until countries.length()).flatMap { i ->
        val cities = countries.getJSONObject(i).optJSONArray("cities") ?: JSONArray()
        (0 until cities.length()).map { cities.getJSONObject(it).optString("file") }
    }
}

fun versionOf(indexJson: String): String = JSONObject(indexJson).optString("version", "")
