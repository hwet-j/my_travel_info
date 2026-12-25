package io.github.hwetj.travel

import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.isDialog
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 실제 앱을 띄워 주요 화면을 스크린샷으로 남긴다: ./gradlew testDebugUnitTest -Proborazzi.test.record=true */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h852dp-xxhdpi")
class ScreensTest {
    // 영업 상태가 날마다 달라지지 않도록 일본 시각을 고정 (앱이 뜨기 전에)
    init { io.github.hwetj.travel.data.japanNow = { java.time.LocalDateTime.of(2027, 1, 4, 19, 30) } }

    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private fun shot(name: String) {
        rule.waitForIdle()
        rule.onRoot().captureRoboImage("build/shots/$name.png")
    }

    private fun AndroidComposeTestRule<*, *>.waitText(t: String, substring: Boolean = false) =
        waitUntil(15_000) { onAllNodes(hasText(t, substring)).fetchSemanticsNodes().isNotEmpty() }

    private fun onText(r: Regex) = rule.onNode(androidx.compose.ui.test.SemanticsMatcher("text $r") { n ->
        n.config.getOrElse(androidx.compose.ui.semantics.SemanticsProperties.Text) { emptyList() }.any { r.containsMatchIn(it.text) }
    })

    private fun back() = rule.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }

    @Test fun browse() {
        rule.waitText("여행 노트")
        rule.waitForIdle(); Thread.sleep(800)
        shot("01-home")
        rule.onNodeWithText("오사카", substring = false).performClick()
        rule.waitForIdle(); Thread.sleep(800)
        shot("02-city-places")
        rule.onNodeWithText("톤보리 리버크루즈").performClick()
        rule.waitForIdle(); Thread.sleep(500)
        shot("03-place")
        rule.onNodeWithText("장소 번호 S2").performScrollTo()
        shot("31-place-bottom")
        back()
        rule.onNodeWithText("지도").performClick()
        rule.mainClock.advanceTimeBy(500)
        shot("04-city-map")
        rule.onNodeWithText("정보").performClick()
        shot("05-city-info")
    }

    @Test fun searchByMenu() {
        rule.waitText("여행 노트")
        rule.onNodeWithText("검색").performClick()
        shot("06-search-empty")
        rule.onNode(hasSetTextAction()).performTextInput("돈코츠")
        shot("07-search-menu")
        rule.onNode(hasSetTextAction()).performTextInput(" 하카타")
        shot("08-search-two-words")
    }

    @Test fun placeContact() {
        rule.waitText("여행 노트")
        rule.onNodeWithText("검색").performClick()
        rule.onNode(hasSetTextAction()).performTextInput("닭껍질")
        rule.onNodeWithText("가와야 게고점 (닭껍질 꼬치)").performClick()
        shot("16-place-new")
        rule.onNodeWithText("092-", substring = true).performScrollTo()
        shot("17-place-contact")
    }

    @Test fun newFood() {
        rule.waitText("여행 노트")
        rule.onNodeWithText("검색").performClick()
        rule.onNode(hasSetTextAction()).performTextInput("사과사탕")
        rule.waitForIdle(); Thread.sleep(800) // 사진 읽기
        shot("18-search-candy-apple")
        rule.onNodeWithText("링고아메 ar. 아메리카무라점 (사과사탕)").performClick()
        rule.waitForIdle(); Thread.sleep(800)
        shot("19-place-photo")
    }

    /** 별점 칸 모양 확인. 네트워크 대신 구글 응답 예시를 넣음 */
    @Test fun googleRating() {
        rule.waitText("여행 노트")
        rule.activityRule.scenario.onActivity { a ->
            val vm = androidx.lifecycle.ViewModelProvider(a)[io.github.hwetj.travel.ui.TravelViewModel::class.java]
            vm.saveGoogleKey("test")
            val json = """{"places":[{"displayName":{"text":"예시 가게"},"rating":4.3,"userRatingCount":1234,"googleMapsUri":"https://maps.google.com/?cid=1"}]}"""
            vm.google["japan-osaka:S1"] = io.github.hwetj.travel.data.GoogleResult.Ok(io.github.hwetj.travel.data.parseGoogle(json)!!)
        }
        rule.onNodeWithText("오사카", substring = false).performClick()
        rule.onNodeWithText("도톤보리", substring = false).performClick()
        rule.onNodeWithText("리뷰 1,234개").performScrollTo()
        shot("20-google-rating")
    }

    /** 분류 바로가기, 금액·영업 거르기, 최근 검색 */
    @Test fun filters() {
        rule.waitText("여행 노트")
        rule.onNodeWithText("맛집").performClick()
        rule.waitText("지금 영업")
        fun count() = onText(Regex("^\\d+곳")).let { n -> n.fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsProperties.Text].first().text.takeWhile { it.isDigit() }.toInt() }
        val all = count()
        rule.onNodeWithText("금액").performClick()
        rule.onNodeWithText("1인 1,000엔까지").performClick()
        val cheap = count()
        rule.onNodeWithText("지금 영업").performClick()
        val open = count()
        org.junit.Assert.assertTrue("$all $cheap $open", all > cheap && cheap > open && open > 0)
        rule.waitForIdle(); Thread.sleep(800)
        shot("27-search-filters")
        rule.onNode(hasSetTextAction()).performTextInput("라멘")
        rule.onNodeWithText("관련순").performClick()
        rule.onNodeWithText("저렴한 순").performClick()
        rule.onAllNodes(androidx.compose.ui.test.hasContentDescription("저장")).onFirst().performClick()
        shot("28-search-sort")
        // 장소를 열었다가 뒤로 오면 검색어와 필터가 그대로 남고, 최근 검색에 쌓인다
        rule.onAllNodes(hasText("엔", substring = true) and androidx.compose.ui.test.hasClickAction() and hasText("메뉴", substring = true)).onFirst().performClick()
        rule.waitText("장소 번호", true)
        back()
        rule.waitText("저렴한 순")
        vm { org.junit.Assert.assertEquals("라멘", it.recent.first()) }
    }

    @Test fun plans() {
        rule.waitText("여행 노트")
        rule.onNodeWithText("일정").performClick()
        shot("09-plans")
        rule.onAllNodesWithText("복사").onFirst().performClick()
        shot("10-plan-day1")
        rule.onNodeWithText("3일차").performClick()
        shot("11-plan-day3")
        rule.onNode(androidx.compose.ui.test.hasTestTag("day-list"))
            .performScrollToNode(hasText("우메다 스카이빌딩 공중정원"))
        // 대화상자가 열린 동안에는 Robolectric 이 '한가함' 상태를 못 잡아서 프레임을 직접 넘김
        rule.mainClock.autoAdvance = false
        rule.onNodeWithText("우메다 스카이빌딩 공중정원").performClick()
        repeat(30) { rule.mainClock.advanceTimeByFrame() }
        com.github.takahirom.roborazzi.captureScreenRoboImage("build/shots/12-stop-edit.png")
    }

    private fun vm(f: (io.github.hwetj.travel.ui.TravelViewModel) -> Unit) = rule.activityRule.scenario.onActivity { a ->
        f(androidx.lifecycle.ViewModelProvider(a)[io.github.hwetj.travel.ui.TravelViewModel::class.java])
    }

    /** 일정 편집: 자동 시간, 경고, 끌어서 순서 바꾸기, 가까운 순서, 되돌리기, 지도, 장소 고르기 */
    @Test fun planEditor() {
        rule.waitText("여행 노트")
        rule.onNodeWithText("일정").performClick()
        var id = ""
        fun ids(): List<String?> { var r = listOf<String?>(); vm { v -> r = v.plan(id)!!.days[0].stops.map { it.placeId } }; return r }
        vm { v ->
            val c = v.data!!.city("japan-osaka")!!
            val p = v.createPlan("오사카 먹방", c, "2027-01-05", 3); id = p.id
            fun s(k: String, pid: String, t: String = "", r: Boolean = false, cost: Int = 0) = io.github.hwetj.travel.data.PlanStop(k, t, c.key, pid, "", "", null, r, cost)
            v.addStops(id, 0, listOf(s("a", "S10"), s("b", "F19"), s("c", "S1"), s("d", "F44", cost = 2000), s("e", "S20"), s("f", "F38", "18:30", true, 800)))
        }
        rule.onNodeWithText("오사카 먹방").performClick()
        rule.waitForIdle(); Thread.sleep(500)
        shot("21-plan-auto")
        // 첫 항목의 손잡이를 아래로 끌기
        val before = ids()
        rule.onAllNodes(androidx.compose.ui.test.hasContentDescription("끌어서 옮기기"), useUnmergedTree = true).onFirst().performTouchInput {
            down(center); repeat(24) { moveBy(androidx.compose.ui.geometry.Offset(0f, 14f)); advanceEventTime(16) }; up()
        }
        rule.waitForIdle()
        val after = ids()
        org.junit.Assert.assertNotEquals(before, after)
        org.junit.Assert.assertEquals(before.toSet(), after.toSet())
        org.junit.Assert.assertEquals(listOf("F19", "S10", "S1"), after.take(3))
        // 멀리 끌면 여러 칸을 지나고, 도로 올리면 제자리로 돌아온다
        fun pull(i: Int, step: Float) {
            rule.onAllNodes(androidx.compose.ui.test.hasContentDescription("끌어서 옮기기"), useUnmergedTree = true)[i].performTouchInput {
                down(center); repeat(50) { moveBy(androidx.compose.ui.geometry.Offset(0f, step)); advanceEventTime(16) }; up()
            }
            rule.waitForIdle()
        }
        pull(0, 18f)
        org.junit.Assert.assertTrue("${ids()}", ids().indexOf("F19") >= 2)
        pull(ids().indexOf("F19"), -18f)
        org.junit.Assert.assertEquals(after, ids())
        shot("22-plan-dragged")
        back(); rule.waitForIdle(); Thread.sleep(500)
        shot("29-plans-list")
        rule.onNodeWithText("홈").performClick(); rule.waitForIdle(); Thread.sleep(500)
        shot("30-home-trip")
        rule.onNodeWithText("일정").performClick()
        rule.onNodeWithText("오사카 먹방").performClick(); rule.waitForIdle()
        rule.onNodeWithText("가까운 순서로").performClick()
        rule.waitText("되돌리기")
        val short = ids()
        org.junit.Assert.assertNotEquals(after, short)
        org.junit.Assert.assertEquals("F38", short[after.indexOf("F38")])
        shot("23-plan-short")
        rule.onNodeWithText("되돌리기").performClick()
        rule.waitForIdle()
        org.junit.Assert.assertEquals(after, ids())
        rule.onNodeWithText("지도").performClick()
        rule.waitForIdle(); Thread.sleep(300)
        shot("24-plan-map")
        rule.onNodeWithText("목록").performClick()
        rule.waitForIdle()
        rule.mainClock.autoAdvance = false
        rule.onAllNodesWithText("전철 ", substring = true).onFirst().performClick()
        repeat(30) { rule.mainClock.advanceTimeByFrame() }
        com.github.takahirom.roborazzi.captureScreenRoboImage("build/shots/26-plan-leg.png")
        rule.onNodeWithText("닫기").performClick()
        repeat(30) { rule.mainClock.advanceTimeByFrame() }
        rule.onNodeWithText("장소 추가").performClick()
        repeat(12) { rule.mainClock.advanceTimeBy(200); org.robolectric.shadows.ShadowLooper.idleMainLooper(); Thread.sleep(60) }
        com.github.takahirom.roborazzi.captureScreenRoboImage("build/shots/25-plan-picker.png")
    }

    @Test fun tools() {
        rule.waitText("여행 노트")
        rule.onNodeWithText("도구").performClick()
        shot("13-tools")
    }

    /** 좁은 폰에서 글자를 크게 했을 때 */
    @Config(qualifiers = "w360dp-h740dp-xxhdpi", fontScale = 1.3f)
    @Test fun smallBigFont() {
        rule.waitText("여행 노트")
        var id = ""
        vm { v -> val c = v.data!!.city("japan-osaka")!!; id = v.createFromTemplate(c.itineraries.first(), c).id; v.editPlanInfo(id, "큰 글자", "2027-01-04", 4) }
        rule.waitForIdle(); Thread.sleep(800)
        shot("32-big-home")
        rule.onNodeWithText("오사카", substring = false).performClick()
        rule.waitForIdle(); Thread.sleep(500)
        shot("33-big-city")
        rule.onNodeWithText("톤보리 리버크루즈").performClick()
        rule.waitForIdle(); Thread.sleep(500)
        shot("34-big-place")
        back(); rule.waitForIdle(); back(); rule.waitForIdle()
        rule.onNodeWithText("일정").performClick()
        rule.onNodeWithText("큰 글자").performClick()
        rule.waitForIdle(); Thread.sleep(500)
        shot("35-big-plan")
        vm { it.deletePlan(id) }
    }

    @Config(qualifiers = "+night")
    @Test fun darkMode() {
        rule.waitText("여행 노트")
        rule.waitForIdle(); Thread.sleep(800)
        shot("14-home-dark")
        rule.onNodeWithText("후쿠오카", substring = false).performClick()
        rule.onNodeWithText("맛집").performClick()
        rule.waitForIdle(); Thread.sleep(800)
        shot("15-city-dark")
    }
}
