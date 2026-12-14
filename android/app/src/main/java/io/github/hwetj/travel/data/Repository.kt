package io.github.hwetj.travel.data

import android.content.Context
import io.github.hwetj.travel.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

sealed interface RefreshResult {
    data object Updated : RefreshResult
    data object UpToDate : RefreshResult
    data class Failed(val reason: String) : RefreshResult
}

/**
 * 데이터 읽는 순서
 * 1. 휴대폰에 저장해 둔 마지막 데이터 (filesDir/data)
 * 2. 없으면 앱에 들어 있는 사본 (assets/data)
 * 그 뒤 GitHub(data/index.json)의 version 이 다르면 새로 받아 저장한다.
 */
class Repository(private val context: Context) {
    private val cacheDir = File(context.filesDir, "data")
    private val prefs = context.getSharedPreferences("travel", Context.MODE_PRIVATE)

    suspend fun loadLocal(): TravelData = withContext(Dispatchers.IO) {
        readCache() ?: readAssets()
    }

    private fun readCache(): TravelData? = runCatching {
        val index = File(cacheDir, "index.json").readText()
        val files = cityFilesOf(index).associateWith { File(cacheDir, it).readText() }
        parseTravelData(index, files)
    }.getOrNull()

    private fun readAssets(): TravelData {
        val am = context.assets
        val index = am.open("data/index.json").bufferedReader().use { it.readText() }
        val files = cityFilesOf(index).associateWith { f ->
            am.open("data/$f").bufferedReader().use { it.readText() }
        }
        return parseTravelData(index, files)
    }

    private fun fetch(path: String): String {
        // CDN 캐시를 피하려고 분 단위 값을 붙임
        val url = URL(BuildConfig.DATA_BASE_URL + path + "?t=" + System.currentTimeMillis() / 60000)
        val conn = url.openConnection() as HttpURLConnection
        conn.connectTimeout = 8000
        conn.readTimeout = 10000
        conn.setRequestProperty("Cache-Control", "no-cache")
        try {
            if (conn.responseCode != 200) error("HTTP ${conn.responseCode}")
            return conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    suspend fun refresh(current: TravelData?): Pair<RefreshResult, TravelData?> = withContext(Dispatchers.IO) {
        // 화면 테스트에서는 네트워크를 쓰지 않음 (app/build.gradle.kts 의 test 설정)
        if (System.getProperty("travel.offline") == "true") return@withContext RefreshResult.Failed("offline") to null
        try {
            val index = fetch("index.json")
            if (current != null && versionOf(index) == current.version) {
                prefs.edit().putLong("checkedAt", System.currentTimeMillis()).apply()
                return@withContext RefreshResult.UpToDate to null
            }
            val files = cityFilesOf(index).associateWith { fetch(it) }
            val data = parseTravelData(index, files) // 깨진 데이터면 여기서 실패 → 기존 유지
            val tmp = File(context.filesDir, "data.tmp").apply { deleteRecursively(); mkdirs() }
            File(tmp, "index.json").writeText(index)
            files.forEach { (name, text) -> File(tmp, name).apply { parentFile?.mkdirs() }.writeText(text) }
            cacheDir.deleteRecursively()
            tmp.renameTo(cacheDir)
            prefs.edit().putLong("checkedAt", System.currentTimeMillis()).apply()
            RefreshResult.Updated to data
        } catch (e: Exception) {
            RefreshResult.Failed(e.message ?: e.javaClass.simpleName) to null
        }
    }

    fun lastChecked(): Long = prefs.getLong("checkedAt", 0L)

    // ---- 저장(★) ----
    fun stars(): Set<String> = prefs.getStringSet("stars", emptySet()) ?: emptySet()
    fun setStars(s: Set<String>) = prefs.edit().putStringSet("stars", s).apply()
}
