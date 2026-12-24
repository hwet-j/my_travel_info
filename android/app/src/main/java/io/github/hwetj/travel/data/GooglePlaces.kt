package io.github.hwetj.travel.data

import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.time.YearMonth

data class GooglePhoto(val name: String, val author: String, val authorUrl: String)

data class GoogleInfo(val name: String, val rating: Double?, val count: Int, val url: String, val photos: List<GooglePhoto>)

sealed interface GoogleResult {
    data class Ok(val info: GoogleInfo) : GoogleResult
    data object NotFound : GoogleResult
    data class Error(val message: String) : GoogleResult
}

/**
 * 구글 지도 별점·사진 (Places API). 사용자가 넣은 본인 API 키로만 동작한다.
 * 구글 약관상 별점은 저장할 수 없어서 파일에 남기지 않고, 앱이 켜져 있는 동안 메모리에만 둔다.
 * 무료 한도(항목별 월 1,000회)를 넘지 않도록 앱에서 월 MONTHLY_LIMIT 회까지만 요청한다.
 */
class GooglePlaces(private val context: Context) {
    private val prefs = context.getSharedPreferences("google", Context.MODE_PRIVATE)

    var key: String
        get() = prefs.getString("key", "") ?: ""
        set(v) = prefs.edit().putString("key", v.trim()).apply()

    fun used(kind: String): Int = prefs.getInt(counter(kind), 0)

    private fun counter(kind: String) = "$kind-${YearMonth.now()}"

    @Synchronized
    private fun take(kind: String): Boolean {
        val n = used(kind)
        if (n >= MONTHLY_LIMIT) return false
        prefs.edit().putInt(counter(kind), n + 1).apply()
        return true
    }

    suspend fun search(place: Place): GoogleResult = withContext(Dispatchers.IO) {
        if (key.isEmpty()) return@withContext GoogleResult.Error("API 키가 없어요")
        if (!take(SEARCH)) return@withContext GoogleResult.Error("이번 달 무료 조회 횟수를 다 썼어요")
        try {
            val body = JSONObject().put("textQuery", place.query).put("languageCode", "ko").put("regionCode", "JP").put("pageSize", 1)
            if (place.lat != null && place.lng != null) {
                val center = JSONObject().put("latitude", place.lat).put("longitude", place.lng)
                body.put("locationBias", JSONObject().put("circle", JSONObject().put("center", center).put("radius", 2000.0)))
            }
            val conn = open("https://places.googleapis.com/v1/places:searchText")
            try {
                conn.requestMethod = "POST"
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json")
                conn.setRequestProperty("X-Goog-FieldMask", "places.displayName,places.rating,places.userRatingCount,places.googleMapsUri,places.photos")
                conn.outputStream.use { it.write(body.toString().toByteArray()) }
                if (conn.responseCode != 200) return@withContext GoogleResult.Error(errorText(conn))
                parseGoogle(conn.inputStream.bufferedReader().use { it.readText() })?.let { GoogleResult.Ok(it) } ?: GoogleResult.NotFound
            } finally {
                conn.disconnect()
            }
        } catch (e: Exception) {
            GoogleResult.Error("인터넷 연결을 확인하세요")
        }
    }

    suspend fun photo(p: GooglePhoto): Bitmap? = withContext(Dispatchers.IO) {
        if (key.isEmpty() || !take(PHOTO)) return@withContext null
        runCatching {
            val conn = open("https://places.googleapis.com/v1/${p.name}/media?maxWidthPx=800")
            try {
                if (conn.responseCode != 200) null else conn.inputStream.use { BitmapFactory.decodeStream(it) }
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }

    private fun open(url: String): HttpURLConnection {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 8000; conn.readTimeout = 10000
        conn.setRequestProperty("X-Goog-Api-Key", key)
        // 구글 콘솔에서 키를 '이 앱에서만 사용'으로 제한할 수 있게 앱 정보를 같이 보냄
        conn.setRequestProperty("X-Android-Package", context.packageName)
        conn.setRequestProperty("X-Android-Cert", certSha1)
        return conn
    }

    val certSha1: String by lazy {
        runCatching {
            val info = context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES)
            @Suppress("DEPRECATION")
            val sig = info.signatures!!.first().toByteArray()
            MessageDigest.getInstance("SHA-1").digest(sig).joinToString("") { "%02X".format(it) }
        }.getOrDefault("")
    }

    private fun errorText(conn: HttpURLConnection): String = when (conn.responseCode) {
        400, 401 -> "API 키가 올바르지 않아요"
        403 -> "키 권한이 없어요. Places API (New) 사용 설정과 결제 계정을 확인하세요"
        429 -> "조회 한도를 넘었어요. 나중에 다시 해 보세요"
        else -> "구글 응답 오류 (${conn.responseCode})"
    }

    companion object {
        const val MONTHLY_LIMIT = 900
        const val SEARCH = "search"
        const val PHOTO = "photo"
    }
}

internal fun parseGoogle(json: String): GoogleInfo? {
    val p = JSONObject(json).optJSONArray("places")?.optJSONObject(0) ?: return null
    val photos = p.optJSONArray("photos") ?: JSONArray()
    return GoogleInfo(
        name = p.optJSONObject("displayName")?.optString("text").orEmpty(),
        rating = if (p.has("rating")) p.optDouble("rating") else null,
        count = p.optInt("userRatingCount"),
        url = p.optString("googleMapsUri"),
        photos = (0 until minOf(photos.length(), 3)).map { i ->
            val o = photos.getJSONObject(i)
            val a = o.optJSONArray("authorAttributions")?.optJSONObject(0)
            GooglePhoto(o.optString("name"), a?.optString("displayName").orEmpty(), a?.optString("uri").orEmpty().let { if (it.startsWith("//")) "https:$it" else it })
        },
    )
}
