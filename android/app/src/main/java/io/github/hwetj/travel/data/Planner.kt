package io.github.hwetj.travel.data

import java.time.LocalDate
import kotlin.math.roundToInt

/** 하루 일정의 도착 시각·이동 시간·주의점을 계산한다. 이동 시간은 데이터에 든 실제 경로 값(Moves)을 쓴다 */
const val DEFAULT_START = "09:00"

/** 앞 항목에서 오는 길. mode: walk, rail(전철·버스·배), fast(신칸센·특급·예약 버스), car, custom. leave: 나서는 시각 */
data class Leg(val mode: String, val minutes: Int, val move: Move?, val leave: Int = 720) {
    val rides: List<Ride> get() = if (mode == "fast") move?.fastRides.orEmpty() else if (mode == "rail") move?.rides.orEmpty() else emptyList()
    val taxiFare: Int? get() = move?.carMeters?.let { move.taxi?.fare(it, leave) }
}

fun Move.minutes(mode: String): Int? = when (mode) { "walk" -> walk; "rail" -> rail; "fast" -> fast; "car" -> car; else -> null }

/** 걸어서 20분까지는 걷고, 그보다 멀면 전철, 전철이 없으면 차 */
fun Move.best(): Leg? {
    val mode = when {
        walk != null && (walk <= 20 || (rail == null && walk <= 30)) -> "walk"
        rail != null -> "rail"
        car != null -> "car"
        walk != null -> "walk"
        else -> return null
    }
    return Leg(mode, minutes(mode)!!, this)
}

/** 막차가 끊긴 뒤에 나서는지. 새벽 3시까지를 그 전날 밤으로 본다 */
fun Move.missedLast(leave: Int): Boolean = last != null && leave > last && leave < 1620

private fun legOf(prev: PlanStop, s: PlanStop, m: Move?, leave: Int): Leg? {
    if (s.move == "custom" && s.moveFrom == prev.id) return Leg("custom", s.moveMin, m, leave)
    if (m == null) return null
    m.minutes(s.move)?.let { return Leg(s.move, it, m, leave) }
    val leg = m.best() ?: return null
    return if (leg.mode == "rail" && m.missedLast(leave) && m.car != null) Leg("car", m.car, m, leave) else leg.copy(leave = leave)
}

data class Slot(
    val stop: PlanStop,
    val place: Place?,
    val arrive: Int, // 자정부터 분. 24시를 넘으면 1440 이상
    val estimated: Boolean, // 직접 정한 시간이 아니라 계산한 시간
    val stay: Int,
    val leg: Leg?, // 바로 앞 장소에서 오는 길
    val from: Slot?, // 그 앞 장소
    val gap: Int, // 도착하고 정한 시간까지 비는 시간
    val warnings: List<String>,
) {
    val end: Int get() = arrive + stay
}

fun parseTime(s: String): Int? {
    val m = Regex("^(\\d{1,2}):(\\d{2})$").matchEntire(s.trim()) ?: return null
    val h = m.groupValues[1].toInt(); val min = m.groupValues[2].toInt()
    return if (h in 0..23 && min in 0..59) h * 60 + min else null
}

fun clock(min: Int): String = "%02d:%02d".format(min / 60 % 24, min % 60)

fun duration(min: Int): String = when {
    min < 60 -> "${min}분"
    min % 60 == 0 -> "${min / 60}시간"
    else -> "${min / 60}시간 ${min % 60}분"
}

/** "1~2시간", "40분 + 대기" 같은 글을 분으로 바꾼다. 범위는 가운데 값 */
fun stayMinutes(text: String): Int {
    if (text.isBlank()) return 60
    if ("반나절" in text) return 240
    if ("박" in text || "하루" in text) return 480
    fun one(s: String): Double? {
        val u = Regex("(\\d+(?:\\.\\d+)?)(?:~(\\d+(?:\\.\\d+)?))?\\s*(시간|분)")
        val all = u.findAll(s).toList()
        if (all.isEmpty()) return null
        fun v(m: MatchResult): Double {
            val lo = m.groupValues[1].toDouble(); val hi = m.groupValues[2].toDoubleOrNull() ?: lo
            return (lo + hi) / 2 * if (m.groupValues[3] == "시간") 60 else 1
        }
        // "30분~1시간" 은 범위, "1시간 30분" 은 합
        val range = all.size == 2 && Regex("(시간|분)~\\d").containsMatchIn(s)
        return if (range) (v(all[0]) + v(all[1])) / 2 else all.sumOf { v(it) }
    }
    val parts = text.split("+")
    var sum = one(parts[0]) ?: 60.0
    parts.drop(1).forEach { sum += one(it) ?: 20.0 }
    return (sum / 5).roundToInt().coerceAtLeast(1) * 5
}

fun stayOf(s: PlanStop, place: Place?): Int = s.stayMin ?: if (place != null) stayMinutes(place.stay) else 30

private const val DAYS = "월화수목금토일"
private fun LocalDate.isNewYear() = (monthValue == 12 && dayOfMonth >= 29) || (monthValue == 1 && dayOfMonth <= 3)

/** 영업시간 글에서 그날 여는 시간대를 뽑는다. 확실히 읽을 수 없으면 null (경고하지 않음) */
fun openRanges(hours: String, date: LocalDate?): List<IntRange>? {
    if (hours.isBlank()) return null
    if (Regex("가게|매장|대개|대략|날짜별|매체별|미확인|무렵|전후|상시").containsMatchIn(hours)) return null
    // 괄호 안에 요일별·계절별 다른 시간이 있으면 그날 시간을 장담할 수 없음
    if (Regex("\\([^)]*(?:[월화수목금토일]|주말)[^)]*~").containsMatchIn(hours) && "월" !in hours) return null
    Regex("\\((\\d{1,2})~(\\d{1,2})월").find(hours)?.let { if (date == null || !monthIn(date.monthValue, it)) return null }
    val out = mutableListOf<IntRange>()
    val seg = Regex("^(.*?)(\\d{1,2}):(\\d{2})~(다음 날 )?(\\d{1,2}):(\\d{2})(?: ?(?:LO|L\\.O\\.))?$")
    for (block in hours.replace(Regex("\\([^)]*\\)"), "").split("/")) {
        var applies = true
        for (raw in block.split(",")) {
            val m = seg.matchEntire(raw.trim()) ?: return null
            var label = m.groupValues[1].replace("점심", "").replace("저녁", "").trim()
            if (label.isNotEmpty()) {
                if (date == null) return null
                val month = Regex("^(\\d{1,2})~(\\d{1,2})월").find(label)
                if (month != null) {
                    if (!monthIn(date.monthValue, month)) { applies = false; continue }
                    label = label.removeRange(month.range).trim()
                }
                val days = dayLabel(label) ?: return null
                applies = (date.dayOfWeek.value - 1) in days
            }
            if (!applies) continue
            val a = m.groupValues[2].toInt() * 60 + m.groupValues[3].toInt()
            var b = m.groupValues[5].toInt() * 60 + m.groupValues[6].toInt()
            if (m.groupValues[4].isNotEmpty() || b <= a) b += 1440
            out += a..b
        }
    }
    return out.takeIf { it.isNotEmpty() }
}

private fun monthIn(m: Int, r: MatchResult): Boolean {
    val a = r.groupValues[1].toInt(); val b = r.groupValues[2].toInt()
    return if (a <= b) m in a..b else m >= a || m <= b
}

private fun dayLabel(label: String): Set<Int>? {
    if (label.isEmpty() || label == "매일") return (0..6).toSet()
    val out = mutableSetOf<Int>()
    for (t in label.split("·", " ").filter { it.isNotEmpty() }) {
        val r = Regex("^([$DAYS])(?:요일)?~([$DAYS])(?:요일)?$").matchEntire(t)
        when {
            t == "평일" -> out += 0..4
            t == "주말" -> out += 5..6
            t == "공휴일" || t == "전날" -> Unit
            r != null -> {
                val a = DAYS.indexOf(r.groupValues[1]); val b = DAYS.indexOf(r.groupValues[2])
                if (a > b) return null
                out += a..b
            }
            t.removeSuffix("요일").length == 1 && t[0] in DAYS -> out += DAYS.indexOf(t[0])
            else -> return null
        }
    }
    return out
}

/** 휴무 글이 그날에 걸리는지. 애매하면 걸리는 쪽으로 보고 원문을 보여 준다 */
fun maybeClosed(closed: String, date: LocalDate): Boolean {
    if (closed.isBlank()) return false
    // 날짜: 12/31~1/2, 2027/1/18~21, 1/1
    for (m in Regex("(?:(\\d{4})/)?(\\d{1,2})/(\\d{1,2})(?:~(?:(\\d{1,2})/)?(\\d{1,2}))?").findAll(closed)) {
        val g = m.groupValues
        if (g[1].isNotEmpty() && g[1].toInt() != date.year) continue
        val a = g[2].toInt() * 100 + g[3].toInt()
        val b = if (g[5].isEmpty()) a else (g[4].toIntOrNull() ?: g[2].toInt()) * 100 + g[5].toInt()
        val x = date.monthValue * 100 + date.dayOfMonth
        if (if (a <= b) x in a..b else x >= a || x <= b) return true
    }
    if ("연말" in closed && "영업" !in closed && date.isNewYear()) return true
    if ("정월" in closed && date.monthValue == 1 && date.dayOfMonth <= 3) return true
    // 요일. "겨울(12~2월) 수요일"처럼 달이 적혀 있으면 그 달만
    Regex("(\\d{1,2})~(\\d{1,2})월").find(closed)?.let { if (!monthIn(date.monthValue, it)) return false }
    val today = DAYS[date.dayOfWeek.value - 1]
    val nth = (date.dayOfMonth - 1) / 7 + 1
    for (part in closed.replace(Regex("\\([^)]*\\)"), "").split(",")) {
        val only = Regex("(\\d{1,2})월").find(part)?.groupValues?.get(1)?.toInt() // "6월 마지막 주 월·화"
        if (only != null && only != date.monthValue) continue
        for (m in Regex("(?:((?:\\d·)*\\d|첫|둘|셋|넷)째 ?)?(?<![가-힣\\d])([$DAYS])(?=요일|·|$)").findAll(part)) {
            if (m.groupValues[2][0] != today) continue
            val n = m.groupValues[1]
            val nums = listOf("첫", "둘", "셋", "넷").indexOf(n).let { if (it >= 0) listOf(it + 1) else n.split("·").mapNotNull { x -> x.toIntOrNull() } }
            if (nums.isEmpty() || nth in nums) return true
        }
    }
    return false
}

/** 그날 그 시각에 가면 걸릴 만한 점 */
fun visitWarnings(p: Place, date: LocalDate?, arrive: Int): List<String> {
    val out = mutableListOf<String>()
    if (date != null && maybeClosed(p.closed, date)) out += "쉬는 날일 수 있어요 (휴무: ${p.closed})"
    val open = openRanges(p.hours, date)
    if (open != null && open.none { arrive in it.first until it.last || arrive + 1440 in it.first until it.last }) {
        out += "도착할 때 문을 닫았을 수 있어요 (영업: ${p.hours})"
    }
    return out
}

/** 시간을 정한 항목은 그대로 두고, 비어 있는 항목은 앞 일정이 끝나는 시각 + 이동 시간으로 채운다 */
fun schedule(day: PlanDay, date: LocalDate?, go: (PlanStop, PlanStop) -> Move?, find: (PlanStop) -> Place?): List<Slot> {
    val out = mutableListOf<Slot>()
    var now = parseTime(day.start) ?: 540
    var prevArrive = -1
    var last: Slot? = null // 마지막 장소. 직접 입력 항목은 위치를 모르므로 건너뜀
    for (s in day.stops) {
        val place = find(s)
        val prev = if (place != null) last else out.lastOrNull()
        val leg = prev?.let { legOf(it.stop, s, if (place != null) go(it.stop, s)?.on(date) else null, now) }
        val ready = now + (leg?.minutes ?: 0)
        val warn = mutableListOf<String>()
        if (leg?.move?.missedLast(now) == true && s.move != "custom") {
            val t = "막차(${clock(leg.move.last!!)}쯤 출발)"
            if (leg.mode == "rail") warn += "${t}를 놓쳐요" else if (leg.mode == "car" && s.move.isEmpty()) warn += "${t}가 끊긴 뒤라 택시로 계산했어요"
        }
        var fixed = parseTime(s.time)
        if (fixed != null && fixed + 720 < prevArrive) fixed += 1440 // 23시 다음의 00:30
        val arrive = fixed ?: if (out.isEmpty()) ready else (ready + 4) / 5 * 5 // 5분 단위로 올림
        if (fixed != null && out.isNotEmpty()) {
            if (fixed < prevArrive) warn += "앞 일정보다 이른 시간이에요"
            else if (ready - fixed >= 10) warn += "앞 일정과 이동을 합치면 약 ${duration(ready - fixed)} 늦어요"
        }
        if (arrive >= 1440 && prevArrive < 1440) warn += "자정을 넘는 일정이에요"
        if (place != null) warn += visitWarnings(place, date, arrive)
        val stay = stayOf(s, place)
        out += Slot(s, place, arrive, fixed == null, stay, leg, prev, if (fixed != null && out.isNotEmpty()) (fixed - ready).coerceAtLeast(0) else 0, warn)
        now = arrive + stay
        prevArrive = arrive
        if (place != null) last = out.last()
    }
    return out
}

/** 이동 시간이 짧아지게 순서를 바꾼다. 첫 장소, 예약한 항목, 위치 없는 항목은 자리를 지킨다 */
fun shortestOrder(stops: List<PlanStop>, go: (PlanStop, PlanStop) -> Move?): List<PlanStop> {
    val known = stops.filter { go(it, it) != null }.map { it.id }.toSet()
    val first = stops.indexOfFirst { it.id in known }
    val free = stops.indices.filter { it != first && stops[it].id in known && !stops[it].reserved }
    val memo = HashMap<Pair<String, String>, Int>()
    fun cost(a: PlanStop, b: PlanStop) = memo.getOrPut(a.id to b.id) { go(a, b)?.best()?.minutes ?: 120 }
    if (free.size < 2) return stops
    fun total(l: List<PlanStop>): Int = l.filter { it.id in known }.zipWithNext { a, b -> cost(a, b) }.sum()
    // 가까운 곳부터 채운 순서와 원래 순서에서 각각 시작해, 더 줄지 않을 때까지 뒤집기·옮기기
    val greedy = stops.toMutableList()
    val left = free.map { stops[it] }.toMutableList()
    for (i in stops.indices) if (i in free) {
        val prev = greedy.take(i).lastOrNull { it.id in known }
        val next = left.minBy { s -> prev?.let { cost(it, s) } ?: 0 }
        greedy[i] = next; left -= next
    }
    fun improve(start: List<PlanStop>): List<PlanStop> {
        var best = start
        var len = total(best)
        var again = true
        while (again) {
            again = false
            for (a in free.indices) for (b in free.indices) {
                if (a == b) continue
                val seq = free.map { best[it] }
                val options = mutableListOf(seq.toMutableList().apply { add(b, removeAt(a)) }.toList())
                if (a < b) options += seq.take(a) + seq.subList(a, b + 1).reversed() + seq.drop(b + 1)
                for (o in options) {
                    val c = best.toMutableList().also { l -> free.forEachIndexed { k, idx -> l[idx] = o[k] } }
                    val t = total(c)
                    if (t < len) { best = c; len = t; again = true }
                }
            }
        }
        return best
    }
    val best = listOf(improve(stops), improve(greedy)).minBy { total(it) }
    return if (total(best) < total(stops)) best else stops
}

fun moveMinutes(stops: List<PlanStop>, go: (PlanStop, PlanStop) -> Move?): Int =
    stops.filter { go(it, it) != null }.zipWithNext { a, b -> go(a, b)?.best()?.minutes ?: 120 }.sum()

/** 일정 항목 둘 사이의 이동 정보. 도시가 다르거나 위치를 모르면 null */
fun TravelData.moveBetween(a: PlanStop, b: PlanStop): Move? =
    if (a.cityKey != b.cityKey || a.placeId == null || b.placeId == null) null else city(a.cityKey)?.moves?.between(a.placeId, b.placeId)
