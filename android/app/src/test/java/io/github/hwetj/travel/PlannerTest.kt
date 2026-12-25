package io.github.hwetj.travel

import io.github.hwetj.travel.data.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PlannerTest {
    private val cities = listOf("osaka", "fukuoka").map { parseCity(org.json.JSONObject(File("../../data/cities/japan-$it.json").readText()), "japan") }
    private val osaka = cities[0]
    private fun stop(id: String, time: String = "", stay: Int? = null, reserved: Boolean = false) = PlanStop(id, time, osaka.key, id, "", "", stay, reserved)
    private val find = { s: PlanStop -> s.placeId?.let { osaka.place(it) } }
    private val go = { a: PlanStop, b: PlanStop -> osaka.moves!!.between(a.placeId!!, b.placeId!!) }
    private fun d(s: String) = LocalDate.parse(s)

    @Test fun stayText() {
        mapOf("1~2시간" to 90, "40분 + 대기" to 60, "1시간 30분" to 90, "30분~1시간" to 45, "1.5~2시간" to 105, "반나절~하루" to 240,
            "1시간 + 대기 1시간~" to 120, "15분" to 15, "" to 60, "대기 포함 30분~" to 30, "20~30분" to 25, "1박 추천" to 480)
            .forEach { (k, v) -> assertEquals(k, v, stayMinutes(k)) }
    }

    @Test fun hoursText() {
        val fri = d("2027-01-08"); val sat = d("2027-01-09")
        assertEquals(listOf(660..1260), openRanges("평일 11:00~21:00, 주말·공휴일 10:00~21:00", fri))
        assertEquals(listOf(600..1260), openRanges("평일 11:00~21:00, 주말·공휴일 10:00~21:00", sat))
        assertEquals(listOf(660..960, 1050..1380), openRanges("11:00~16:00 (마지막 주문 15:30) / 17:30~23:00 (22:30)", fri))
        assertEquals(listOf(660..1620), openRanges("11:00~다음 날 3:00", null))
        assertEquals(listOf(690..1380), openRanges("월~목·일·공휴일 11:30~22:30 / 금·토·공휴일 전날 11:30~23:00", fri))
        assertNull(openRanges("가게별 (대개 11:00~20:00)", fri))
        assertNull(openRanges("10:30~20:30 (토·공휴일 전날 ~21:30)", fri))
        assertNull(openRanges("9:00~16:30 (11~2월)", d("2027-07-01")))
        assertEquals(listOf(540..990), openRanges("9:00~16:30 (11~2월)", fri))
        assertNull(openRanges("숍 10:00~21:00, 레스토랑 11:00~23:00", fri))
    }

    @Test fun openNow() {
        val at = { t: String -> java.time.LocalDateTime.parse(t) }
        val base = osaka.place("F1")!!.copy(season = "", closed = "", hours = "11:00~다음 날 3:00")
        assertEquals(OpenState(OpenKind.OPEN, "영업 중 · 03:00까지"), base.openState(at("2027-01-08T19:00")))
        assertEquals(OpenState(OpenKind.SOON, "곧 마감 · 03:00까지"), base.openState(at("2027-01-08T02:10")))
        assertEquals(OpenState(OpenKind.CLOSED, "영업 전 · 11:00부터"), base.openState(at("2027-01-08T03:00")))
        val two = base.copy(hours = "11:30~14:30, 17:00~20:00", closed = "금요일")
        assertEquals(OpenKind.HOLIDAY, two.openState(at("2027-01-08T12:00"))!!.kind)
        assertEquals("영업 전 · 17:00부터", two.openState(at("2027-01-07T15:00"))!!.text)
        assertEquals("오늘 영업 끝", two.openState(at("2027-01-07T20:00"))!!.text)
        // 어제가 휴무였으면 새벽 영업도 없다
        assertEquals(OpenKind.CLOSED, base.copy(closed = "목요일").openState(at("2027-01-08T02:10"))!!.kind)
        assertNull(base.copy(hours = "가게별 (대개 11:00~20:00)").openState(at("2027-01-08T12:00")))
        assertNull(base.copy(hours = "").openState(at("2027-01-08T12:00")))
        assertEquals("24시간 영업", base.copy(hours = "24시간").openState(at("2027-01-08T05:00"))!!.text)
    }

    @Test fun costs() {
        val b = osaka.place("F1")!!.copy(spend = null)
        assertEquals("무료", b.copy(price = "구경 무료 (먹거리·쇼핑 별도)").costText())
        assertEquals("2,310~3,630엔", b.copy(price = "2,310~3,630엔 (날짜별) + 입탕세 150엔").costText())
        assertEquals(1500, b.copy(price = "일반+특별 전망대 대인 1,500엔 (2026-04-01 요금 변경)").costMax())
        assertEquals("", b.copy(price = "").costText()); assertNull(b.copy(price = "").costMax())
        val s = b.copy(spend = Spend(null, 1500..2000, 4000..5000, "", "media"))
        assertEquals("1,500~5,000엔", s.costText()); assertEquals(2000, s.costMax())
        assertEquals(1750, s.estimate(12 * 60)); assertEquals(4500, s.estimate(19 * 60))
        assertEquals(listOf(25, 120, 0, 999), listOf("전철 약 25~30분", "근교 약 2시간~2시간 10분", "도보 0분", "전철 (S10과 함께)").map { b.copy(go = it).goMinutes() })
        cities.forEach { c -> assertTrue(c.places.filter { it.isFood }.all { it.spend != null && it.costText().isNotEmpty() }); assertNotNull(c.cover) }
    }

    @Test fun closedText() {
        assertTrue(maybeClosed("수요일 (공휴일이면 영업), 1/1", d("2027-01-06")))
        assertFalse(maybeClosed("수요일 (공휴일이면 영업), 1/1", d("2027-01-07")))
        assertTrue(maybeClosed("12/31~1/1 (예약 달력 기준)", d("2026-12-31")))
        assertTrue(maybeClosed("월요일(공휴일이면 다음 날), 12/29~1/3", d("2027-01-02")))
        assertFalse(maybeClosed("겨울(12~2월) 수요일, 12/28~1/1", d("2027-05-05")))
        assertTrue(maybeClosed("금탕 2·4째 화요일·1/1, 은탕 1·3째 화요일", d("2027-01-12")))
        assertFalse(maybeClosed("다케가와라 셋째 수요일", d("2027-01-06")))
        assertTrue(maybeClosed("다케가와라 셋째 수요일", d("2027-01-20")))
        assertFalse(maybeClosed("2027/1/18~21 (시설 점검)", d("2028-01-19")))
        assertTrue(maybeClosed("수요일·셋째 화요일 (매체별 차이)", d("2027-01-06")))
        assertFalse(maybeClosed("수요일·셋째 화요일 (매체별 차이)", d("2027-01-05")))
        assertTrue(maybeClosed("매월 넷째 월요일, 12/29~31", d("2027-01-25")))
        assertFalse(maybeClosed("6월 마지막 주 월·화", d("2027-01-04")))
        listOf("연중무휴", "연중무휴 (연말연시도 영업)", "부정기", "월 1회", "").forEach { assertFalse(it, maybeClosed(it, d("2027-01-01"))) }
    }

    @Test fun times() {
        val day = PlanDay("", listOf(stop("S1", stay = 60), stop("S5", stay = 30), stop("S13", "18:30", 60, true)), "10:00")
        val s = schedule(day, null, go, find)
        assertEquals(600, s[0].arrive)
        assertTrue(s[1].arrive - 660 - s[1].leg!!.minutes in 0..4); assertEquals(0, s[1].arrive % 5); assertTrue(s[1].estimated)
        assertEquals(1110, s[2].arrive); assertFalse(s[2].estimated); assertTrue(s[2].gap > 300)
        val late = schedule(PlanDay("", listOf(stop("S1", stay = 120), stop("S13", "11:00")), "10:00"), null, go, find)
        assertTrue(late[1].warnings.any { "늦어요" in it })
    }

    /** 데이터에 든 실제 이동 시간을 읽고, 고른 방법과 직접 넣은 시간을 따른다 */
    @Test fun moves() {
        val m = osaka.moves!!.between("S1", "S13")!!
        assertEquals("rail", m.best()!!.mode); assertTrue(m.rail!! in 25..50); assertEquals("우메다", m.rides.last().to)
        assertEquals("walk", osaka.moves!!.between("S1", "S5")!!.best()!!.mode)
        assertNull(osaka.moves!!.between("S1", "없음"))
        fun leg(s: PlanStop) = schedule(PlanDay("", listOf(stop("S1"), s)), null, go, find)[1].leg!!
        assertEquals(m.car, leg(stop("S13").copy(move = "car")).minutes)
        assertEquals(25, leg(stop("S13").copy(move = "custom", moveMin = 25, moveFrom = "S1")).minutes)
        assertEquals("rail", leg(stop("S13").copy(move = "custom", moveMin = 25, moveFrom = "S5")).mode)
        // 모든 장소 짝에 이동 시간이 있다
        cities.forEach { c -> val p = c.places.filter { it.lat != null }; p.forEach { a -> p.forEach { b -> assertNotNull("${a.id}-${b.id}", c.moves!!.between(a.id, b.id)?.best()) } } }
    }

    /** 버스·배·신칸센, 주말 시간표, 막차, 택시 요금 */
    @Test fun transit() {
        val f = cities[1].moves!!
        assertEquals(3, f.between("K3", "K8")!!.rides.single().kind)
        assertTrue(f.between("K3", "K17")!!.rides.any { it.kind == 5 })
        assertEquals(4, f.between("K3", "H13")!!.rides.single().kind)
        assertTrue(f.between("K3", "K11")!!.rides.any { it.kind == 2 })
        val m = osaka.moves!!.between("S1", "S13")!!
        assertEquals(m, m.on(d("2027-01-08"))); assertEquals(m.sunday ?: m.rail, m.on(d("2027-01-10")).rail)
        assertEquals(m.lastSunday ?: m.last, m.on(d("2027-01-11")).last) // 월요일이지만 성인의 날
        val taxi = Taxi(600, 1200, 100, 231, 1.2)
        assertEquals(600, taxi.fare(1200, 720)); assertEquals(700, taxi.fare(1201, 720)); assertEquals(700, taxi.fare(1431, 720)); assertEquals(840, taxi.fare(1431, 1380))
        fun late(t: String, mode: String = "") = schedule(PlanDay("", listOf(stop("S1", t, 60), stop("S13").copy(move = mode))), null, go, find)[1]
        assertEquals("rail", late("20:00").leg!!.mode)
        assertEquals("car", late("23:30").leg!!.mode); assertTrue(late("23:30").warnings.any { "막차" in it })
        assertEquals("rail", late("23:30", "rail").leg!!.mode); assertTrue(late("23:30", "rail").warnings.any { "놓쳐요" in it })
    }

    @Test fun orderIsShortAndKeepsReserved() {
        val stops = listOf(stop("S1"), stop("S13"), stop("S5"), stop("S10", "18:00", reserved = true), stop("S14"), stop("S3"), stop("S20"))
        val o = shortestOrder(stops, go)
        assertEquals(stops.toSet(), o.toSet()); assertEquals("S1", o[0].id); assertEquals("S10", o[3].id)
        assertTrue(moveMinutes(o, go) < moveMinutes(stops, go))
        assertEquals(o, shortestOrder(o, go))
    }

    /** 1.3 이하에서 만든 일정도 열리고, 새 값도 저장됐다가 그대로 돌아온다 */
    @Test fun storeKeepsOldPlans() {
        val ctx = org.robolectric.RuntimeEnvironment.getApplication()
        File(ctx.filesDir, "plans.json").writeText("""[{"id":"p","title":"옛 일정","cityKey":"japan-osaka","startDate":"2027-01-06","createdAt":1,
            "days":[{"title":"첫날","stops":[{"id":"x","time":"10:00","cityKey":"japan-osaka","placeId":"S1","title":"","memo":"메모"},{"id":"y","time":"","cityKey":"japan-osaka","placeId":null,"title":"체크인","memo":""}]}]}]""")
        val store = PlanStore(ctx)
        val old = store.load().single()
        assertEquals("10:00", old.days[0].stops[0].time); assertEquals(DEFAULT_START, old.days[0].start); assertNull(old.days[0].stops[1].placeId)
        val new = old.copy(days = listOf(old.days[0].copy(start = "08:30", stops = old.days[0].stops.map { it.copy(stayMin = 45, reserved = true, cost = 1200, move = "custom", moveMin = 12, moveFrom = "x") })))
        store.save(listOf(new))
        assertEquals(new, store.load().single())
    }

    /** 장소 전부를 넣어 읽은 결과를 눈으로 확인하는 표 */
    @Test fun dump() {
        val out = StringBuilder()
        cities.forEach { c -> c.places.forEach { p ->
            fun r(x: String) = openRanges(p.hours, d(x))?.joinToString { clock(it.first) + "~" + clock(it.last) }
            val shut = (0L..13L).map { d("2026-12-28").plusDays(it) }.filter { maybeClosed(p.closed, it) }.map { it.toString().drop(5) }
            out.appendLine("${p.id}|${p.stay}=${stayMinutes(p.stay)}|${p.hours} => 금 ${r("2027-01-08")} 일 ${r("2027-01-10")}|${p.closed} => $shut")
        } }
        File("build/planner-dump.txt").writeText(out.toString())
    }
}
