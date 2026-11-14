package com.classicfy.app

import android.graphics.Bitmap
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.classicfy.app.ui.navigation.ClassicFyApp
import com.classicfy.app.ui.theme.ClassicFyTheme
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test

class AbComparisonHighlightTest {
    @get:Rule val compose = createComposeRule()

    private fun capture(name: String) {
        compose.waitForIdle()
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        instrumentation.waitForIdleSync()
        Thread.sleep(700) // WebView and the activity frame render after Compose becomes idle.
        val screenshot = instrumentation.uiAutomation.takeScreenshot()
        val file = File(instrumentation.targetContext.getExternalFilesDir(null), name)
        FileOutputStream(file).use { screenshot.compress(Bitmap.CompressFormat.PNG, 100, it) }
        screenshot.recycle()
    }

    private fun openComparison() {
        compose.setContent { ClassicFyTheme { ClassicFyApp() } }
        compose.waitUntil(10_000) {
            compose.onAllNodesWithText("로그인").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithContentDescription("아이디").performTextInput("classicfy")
        compose.onNodeWithContentDescription("비밀번호").performTextInput("1234")
        compose.onNodeWithText("로그인").performClick()
        compose.onNodeWithText("낭만·인상주의").performClick()
        compose.onNodeWithText("선택 완료").performClick()
        compose.onNodeWithText("연주 A").assertExists()
        compose.onNodeWithText("연주 B").assertExists()
    }

    private fun status(side: String): String =
        compose.onNodeWithTag("ab_${side}_highlight_playback_state")
            .fetchSemanticsNode().config[SemanticsProperties.StateDescription]

    @Test fun bothVideosShowIndependentUnavailableHighlightBarsAndScrollToComplete() {
        openComparison()
        compose.onNodeWithTag("ab_a_highlight_toggle").assertIsNotEnabled()
        compose.onNodeWithTag("ab_a_highlight_seek").assertIsNotEnabled()
        compose.onNodeWithTag("ab_b_highlight_toggle").assertIsNotEnabled()
        compose.onNodeWithTag("ab_b_highlight_seek").assertIsNotEnabled()
        compose.onNodeWithTag("ab_a_highlight_remaining").assertTextEquals("--:--")
        compose.onNodeWithTag("ab_b_highlight_remaining").assertTextEquals("--:--")
        compose.onAllNodesWithText("구간 정보 준비 중").assertCountEquals(2)
        compose.onNodeWithText("선택 완료").assertIsNotEnabled()

        val player = compose.onNodeWithTag("ab_a_highlight_player").fetchSemanticsNode().boundsInRoot
        val bar = compose.onNodeWithTag("ab_a_highlight_playback_state").fetchSemanticsNode().boundsInRoot
        assertTrue("A player and bar should share the content width", abs(player.width - bar.width) < 2f)
        runCatching {
            compose.waitUntil(20_000) {
                status("a").contains("준비 완료") && status("b").contains("준비 완료")
            }
        }
        capture("ab_highlight_initial.png")

        compose.onNodeWithTag("ab_b_highlight_toggle").performScrollTo().assertIsDisplayed()
        val playerB = compose.onNodeWithTag("ab_b_highlight_player").fetchSemanticsNode().boundsInRoot
        val barB = compose.onNodeWithTag("ab_b_highlight_playback_state").fetchSemanticsNode().boundsInRoot
        assertTrue("B player and bar should share the content width", abs(playerB.width - barB.width) < 2f)
        capture("ab_highlight_b_scrolled.png")
        compose.onNodeWithText("선택 완료").performScrollTo().assertIsDisplayed()
        capture("ab_highlight_complete_disabled.png")
    }

    @Test fun onlyRealIframePlayingEventsCanEnableCompletion() {
        openComparison()
        compose.onNodeWithText("연주 A").performClick()
        compose.onNodeWithText("선택 완료").assertIsNotEnabled()
        runCatching {
            compose.waitUntil(25_000) { status("a").contains("준비 완료") }
        }
        if (!status("a").contains("준비 완료")) capture("ab_highlight_a_load_unavailable.png")
        assumeTrue("A YouTube IFrame did not become ready", status("a").contains("준비 완료"))
        Thread.sleep(700)
        compose.onNodeWithTag("ab_a_highlight_player").performTouchInput { click() }
        runCatching { compose.waitUntil(15_000) { status("a") == "재생 중" } }
        if (status("a") != "재생 중") {
            compose.onNodeWithTag("ab_a_highlight_player").performTouchInput { click() }
            runCatching { compose.waitUntil(10_000) { status("a") == "재생 중" } }
        }
        if (status("a") != "재생 중") capture("ab_highlight_a_play_unavailable.png")
        assumeTrue("A YouTube IFrame did not report PLAYING", status("a") == "재생 중")
        capture("ab_highlight_a_playing.png")
        compose.onNodeWithText("선택 완료").assertIsNotEnabled()

        compose.onNodeWithTag("ab_b_highlight_player").performScrollTo()
        runCatching { compose.waitUntil(25_000) { status("b").contains("준비 완료") } }
        if (!status("b").contains("준비 완료")) capture("ab_highlight_b_load_unavailable.png")
        assumeTrue("B YouTube IFrame did not become ready", status("b").contains("준비 완료"))
        Thread.sleep(700)
        compose.onNodeWithTag("ab_b_highlight_player").performTouchInput { click() }
        runCatching { compose.waitUntil(15_000) { status("b") == "재생 중" } }
        if (status("b") != "재생 중") {
            compose.onNodeWithTag("ab_b_highlight_player").performTouchInput { click() }
            runCatching { compose.waitUntil(10_000) { status("b") == "재생 중" } }
        }
        if (status("b") != "재생 중") capture("ab_highlight_b_play_unavailable.png")
        assumeTrue("B YouTube IFrame did not report PLAYING", status("b") == "재생 중")
        capture("ab_highlight_b_playing.png")
        compose.waitUntil(5_000) { status("a") != "재생 중" }
        compose.onNodeWithText("연주 A").performScrollTo().performClick()
        compose.onNodeWithText("선택 완료").performScrollTo().assertIsEnabled()
        capture("ab_highlight_complete_enabled.png")
        compose.onNodeWithText("선택 완료").performClick()
        compose.onNodeWithText("추천 보러 가기").assertIsDisplayed()
        capture("ab_highlight_coldstart_complete.png")
    }
}
