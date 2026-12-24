package io.github.hwetj.travel

import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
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
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private fun shot(name: String) {
        rule.waitForIdle()
        rule.onRoot().captureRoboImage("build/shots/$name.png")
    }

    private fun AndroidComposeTestRule<*, *>.waitText(t: String) =
        waitUntil(15_000) { onAllNodes(hasText(t)).fetchSemanticsNodes().isNotEmpty() }

    private fun back() = rule.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }

    @Test fun browse() {
        rule.waitText("여행 노트")
        shot("01-home")
        rule.onNodeWithText("오사카", substring = false).performClick()
        shot("02-city-places")
        rule.onNodeWithText("톤보리 리버크루즈").performClick()
        shot("03-place")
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

    @Test fun plans() {
        rule.waitText("여행 노트")
        rule.onNodeWithText("일정").performClick()
        shot("09-plans")
        rule.onAllNodesWithText("복사").onFirst().performClick()
        shot("10-plan-day1")
        rule.onNodeWithText("3일차").performClick()
        shot("11-plan-day3")
        // 대화상자가 열린 동안에는 Robolectric 이 '한가함' 상태를 못 잡아서 프레임을 직접 넘김
        rule.mainClock.autoAdvance = false
        rule.onNodeWithText("우메다 스카이빌딩 공중정원").performClick()
        repeat(30) { rule.mainClock.advanceTimeByFrame() }
        com.github.takahirom.roborazzi.captureScreenRoboImage("build/shots/12-stop-edit.png")
    }

    @Test fun tools() {
        rule.waitText("여행 노트")
        rule.onNodeWithText("도구").performClick()
        shot("13-tools")
    }

    @Config(qualifiers = "+night")
    @Test fun darkMode() {
        rule.waitText("여행 노트")
        shot("14-home-dark")
        rule.onNodeWithText("후쿠오카", substring = false).performClick()
        rule.onNodeWithText("맛집").performClick()
        shot("15-city-dark")
    }
}
