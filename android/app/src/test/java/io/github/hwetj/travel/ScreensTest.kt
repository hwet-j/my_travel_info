package io.github.hwetj.travel

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 실제 앱을 띄워 주요 화면을 스크린샷으로 남긴다: ./gradlew recordRoborazziDebug */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h852dp-xxhdpi")
class ScreensTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private fun shot(name: String) {
        rule.waitForIdle()
        rule.onRoot().captureRoboImage("build/shots/$name.png")
    }

    @Test fun walkThrough() {
        rule.waitUntil(15_000) { rule.onAllNodesWithTextCount("여행 노트") > 0 }
        shot("1-home")
        rule.onNodeWithText("오사카", substring = false).performClick()
        shot("2-city-places")
        rule.onNodeWithText("톤보리 리버크루즈").performClick()
        shot("3-place")
        rule.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        rule.onNodeWithText("동선").performClick()
        shot("4-city-routes")
        rule.onNodeWithText("정보").performClick()
        shot("5-city-info")
    }

    @Config(qualifiers = "+night")
    @Test fun darkMode() {
        rule.waitUntil(15_000) { rule.onAllNodesWithTextCount("여행 노트") > 0 }
        shot("6-home-dark")
        rule.onNodeWithText("후쿠오카", substring = false).performClick()
        rule.onNodeWithText("맛집").performClick()
        shot("7-city-dark")
    }

    private fun androidx.compose.ui.test.junit4.AndroidComposeTestRule<*, *>.onAllNodesWithTextCount(t: String): Int =
        onAllNodes(androidx.compose.ui.test.hasText(t)).fetchSemanticsNodes().size
}
