package io.github.hwetj.travel.data

import java.time.LocalDateTime
import java.time.ZoneId

/** 목록과 일정에 짧게 보여 줄 정보: 1인 금액, 지금 영업하는지, 기준점에서 걸리는 시간 */

private fun won(v: Int) = "%,d".format(v)
private val FREE = Regex("^(?:구경|참배|입장|경내|공원|옥상 정원|수조)? ?무료")
private val YEN = Regex("([\\d,]+)(?:~([\\d,]+))?엔")

/** 요금 글의 첫 금액(범위면 낮은 값과 높은 값). 무료면 0, 모르면 null */
private fun Place.feeRange(): IntRange? {
    if (FREE.containsMatchIn(price)) return 0..0
    val g = YEN.find(price)?.groupValues ?: return null
    val lo = g[1].replace(",", "").toIntOrNull() ?: return null
    return lo..(g[2].replace(",", "").toIntOrNull() ?: lo)
}
private fun Place.fee(): Int? = feeRange()?.last

/** 짧은 금액: "1,500~2,500엔", "무료", 모르면 빈 글 */
fun Place.costText(): String {
    val s = spend
    if (s != null) return when {
        s.low == 0 -> "${won(s.high)}엔 이하"
        s.low == s.high -> "${won(s.low)}엔"
        else -> "${won(s.low)}~${won(s.high)}엔"
    }
    return feeRange()?.let { if (it.last == 0) "무료" else if (it.first == it.last) "${won(it.last)}엔" else "${won(it.first)}~${won(it.last)}엔" } ?: ""
}

/** 금액으로 거르고 줄 세울 때 쓰는 값 */
fun Place.costMax(): Int? = spend?.cheapest ?: fee()

/** 그 시각에 가면 1인이 쓸 만한 금액 */
fun Place.estimate(min: Int): Int? = spend?.at(min) ?: fee()

/** 기준점에서 걸리는 시간 글("전철 약 25분", "근교 약 2시간~2시간 10분")을 분으로 */
fun Place.goMinutes(): Int {
    val h = Regex("(\\d+)시간(?: (\\d+)분)?").find(go)
    if (h != null) return h.groupValues[1].toInt() * 60 + (h.groupValues[2].toIntOrNull() ?: 0)
    return Regex("(\\d+)(?:~\\d+)?분").find(go)?.groupValues?.get(1)?.toInt() ?: 999
}

enum class OpenKind { OPEN, SOON, CLOSED, HOLIDAY }
data class OpenState(val kind: OpenKind, val text: String) {
    val open: Boolean get() = kind == OpenKind.OPEN || kind == OpenKind.SOON
}

/** 일본 시각. 테스트에서는 바꿔 끼운다 */
var japanNow: () -> LocalDateTime = { LocalDateTime.now(ZoneId.of("Asia/Tokyo")) }

/** 지금 영업하는지. 영업시간 글을 확실히 읽을 수 없으면 null */
fun Place.openState(now: LocalDateTime): OpenState? {
    if (season.isNotEmpty()) return null
    val date = now.toLocalDate()
    val m = now.hour * 60 + now.minute
    fun openUntil(end: Int) = if (end - m <= 60) OpenState(OpenKind.SOON, "곧 마감 · ${clock(end)}까지") else OpenState(OpenKind.OPEN, "영업 중 · ${clock(end)}까지")
    // 어젯밤에 열어 새벽까지 하는 곳
    val y = date.minusDays(1)
    if (!maybeClosed(closed, y)) openRanges(hours, y)?.firstOrNull { m + 1440 < it.last }?.let { return openUntil(it.last - 1440) }
    if (maybeClosed(closed, date)) return OpenState(OpenKind.HOLIDAY, "오늘 휴무일 수 있음")
    if (hours == "24시간") return OpenState(OpenKind.OPEN, "24시간 영업")
    val today = openRanges(hours, date) ?: return null
    today.firstOrNull { m >= it.first && m < it.last }?.let { return openUntil(it.last) }
    val next = today.filter { it.first > m }.minByOrNull { it.first }
    return OpenState(OpenKind.CLOSED, if (next != null) "영업 전 · ${clock(next.first)}부터" else "오늘 영업 끝")
}

/** 도시를 대표하는 사진: 사진이 있는 첫 관광지 */
val City.cover: Place? get() = places.firstOrNull { it.cat == "s" && it.image != null && !it.image.reference } ?: places.firstOrNull { it.image != null }
