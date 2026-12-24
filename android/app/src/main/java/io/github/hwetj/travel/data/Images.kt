package io.github.hwetj.travel.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import io.github.hwetj.travel.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** 장소 사진: 앱에 들어 있는 사본 → 휴대폰에 받아 둔 사본 → GitHub(data/img) 순서로 읽는다 */
object Images {
    private val memory = object : LruCache<String, Bitmap>(24 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount / 1024
    }

    fun cached(file: String, thumb: Boolean): Bitmap? = memory.get(key(file, thumb))

    private fun key(file: String, thumb: Boolean) = if (thumb) "$file#t" else file

    suspend fun load(context: Context, file: String, thumb: Boolean): Bitmap? = withContext(Dispatchers.IO) {
        // 파일 이름은 데이터에서 오므로 폴더를 벗어나는 이름은 거부
        if (!Regex("[A-Za-z0-9_-]+\\.jpg").matches(file)) return@withContext null
        cached(file, thumb) ?: runCatching {
            val bytes = bytes(context, file) ?: return@runCatching null
            val opts = BitmapFactory.Options().apply { inSampleSize = if (thumb) 2 else 1 }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)?.also { memory.put(key(file, thumb), it) }
        }.getOrNull()
    }

    private fun bytes(context: Context, file: String): ByteArray? {
        runCatching { return context.assets.open("data/img/$file").use { it.readBytes() } }
        val local = File(File(context.filesDir, "img").apply { mkdirs() }, file)
        if (local.exists()) return local.readBytes()
        if (System.getProperty("travel.offline") == "true") return null
        val conn = URL(BuildConfig.DATA_BASE_URL + "img/" + file).openConnection() as HttpURLConnection
        conn.connectTimeout = 8000; conn.readTimeout = 10000
        try {
            if (conn.responseCode != 200) return null
            val b = conn.inputStream.use { it.readBytes() }
            val tmp = File(local.path + ".tmp"); tmp.writeBytes(b); tmp.renameTo(local)
            return b
        } finally {
            conn.disconnect()
        }
    }
}
