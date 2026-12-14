package io.github.hwetj.travel.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** 엔 → 원 환율. 유럽중앙은행(ECB) 기준 공개 환율(frankfurter)을 받아 휴대폰에 저장 */
data class Rate(val krwPerJpy: Double, val date: String, val fromNetwork: Boolean)

class RateStore(context: Context) {
    private val prefs = context.getSharedPreferences("rates", Context.MODE_PRIVATE)

    fun cached(): Rate? {
        val r = prefs.getFloat("krwPerJpy", 0f)
        return if (r > 0f) Rate(r.toDouble(), prefs.getString("date", "") ?: "", false) else null
    }

    suspend fun fetch(): Rate? = withContext(Dispatchers.IO) {
        runCatching {
            val conn = URL("https://api.frankfurter.dev/v1/latest?base=JPY&symbols=KRW").openConnection() as HttpURLConnection
            conn.connectTimeout = 8000; conn.readTimeout = 8000
            try {
                val o = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
                val rate = o.getJSONObject("rates").getDouble("KRW")
                val date = o.optString("date")
                prefs.edit().putFloat("krwPerJpy", rate.toFloat()).putString("date", date).apply()
                Rate(rate, date, true)
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }
}
