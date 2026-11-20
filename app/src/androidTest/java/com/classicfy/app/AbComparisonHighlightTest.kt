package com.classicfy.app

import android.graphics.Bitmap
import android.util.Log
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
        if (screenshot == null) {
            Log.w("AbComparisonHighlightTest", "Optional screenshot unavailable: $name")
            return
        }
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
        compose.waitUntil(10_000) {
            compose.onAllNodesWithText("낭만·인상주의").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("낭만·인상주의").performClick()
        compose.waitUntil(10_000) {
            compose.onAllNodesWithText("선택 완료").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("선택 완료").performClick()
        compose.waitUntil(10_000) {
            compose.onAllNodesWithText("연주 A").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("연주 A").assertExists()
        compose.onNodeWithText("연주 B").assertExists()
    }

    private fun status(side: String): String =
        compose.onNodeWithTag("ab_${side}_highlight_playback_state")
            .fetchSemanticsNode().config[SemanticsProperties.StateDescription]

    private fun remaining(side: String): String =
        compose.onNodeWithTag("ab_${side}_highlight_remaining")
            .fetchSemanticsNode().config[SemanticsProperties.Text].single().text

    private fun remainingSeconds(text: String): Int {
        val parts = text.removePrefix("-").split(":")
        return parts[0].toInt() * 60 + parts[1].toInt()
    }

    private fun assertFirstButtonPlayback(side: String) {
        compose.waitUntil(25_000) {
            status(side).contains("준비 완료") ||
                compose.onAllNodesWithTag("ab_${side}_highlight_error").fetchSemanticsNodes().isNotEmpty()
        }
        assertTrue("IFrame must finish cueing before first playback; status=${status(side)}",
            status(side).contains("준비 완료"))
        val initialRemaining = remaining(side)
        var sawPlaying = false
        var sawEnded = false
        var maxProgressSeconds = 0
        var lastObservedRemaining = initialRemaining
        compose.onNodeWithTag("ab_${side}_highlight_toggle").performScrollTo().performClick()
        val playbackObserved = runCatching {
            compose.waitUntil(30_000) {
                val currentStatus = status(side)
                if (currentStatus == "재생 중") sawPlaying = true
                if (currentStatus == "구간 재생 종료") sawEnded = true
                val currentRemaining = remaining(side)
                if (currentRemaining != lastObservedRemaining) {
                    Log.i("ClassicFyInitialPlayTest", "side=$side remaining=$currentRemaining status=$currentStatus")
                    lastObservedRemaining = currentRemaining
                }
                if (currentRemaining != "--:--") {
                    maxProgressSeconds = maxOf(maxProgressSeconds,
                        remainingSeconds(initialRemaining) - remainingSeconds(currentRemaining))
                }
                (sawPlaying || sawEnded) && maxProgressSeconds >= 2
            }
        }.isSuccess
        val finalStatus = status(side)
        val reachedEndWithProgress = finalStatus == "구간 재생 종료" &&
            remainingSeconds(initialRemaining) - remainingSeconds(remaining(side)) >= 2
        Log.i("ClassicFyInitialPlayTest",
            "side=$side playing=$sawPlaying ended=$sawEnded progressSeconds=$maxProgressSeconds result=$finalStatus")
        if (!playbackObserved && finalStatus.contains("영상 안의 재생 버튼")) {
            compose.onNodeWithTag("ab_${side}_highlight_autoplay_guidance").assertIsDisplayed()
        }
        assertTrue("First app-button playback must reach PLAYING or segment end and advance the highlight",
            playbackObserved || reachedEndWithProgress)
    }

    private fun attemptFirstButtonPlayback(side: String) {
        openComparison()
        assertFirstButtonPlayback(side)
    }

    @Test fun firstButtonPlaybackA() = attemptFirstButtonPlayback("a")

    @Test fun firstButtonPlaybackB() = attemptFirstButtonPlayback("b")

    @Test fun firstButtonPlaybackStopsAtHighlightEnd() {
        attemptFirstButtonPlayback("b")
        compose.waitUntil(50_000) { status("b") == "구간 재생 종료" }
        compose.onNodeWithTag("ab_b_highlight_remaining").assertTextEquals("-0:00")
    }

    @Test fun bothVideosShowIndependentHighlightBarsAndScrollToComplete() {
        openComparison()
        compose.onNodeWithTag("ab_a_highlight_toggle").assertIsNotEnabled()
        compose.onNodeWithTag("ab_a_highlight_seek").assertIsNotEnabled()
        compose.onNodeWithTag("ab_b_highlight_toggle").assertIsNotEnabled()
        compose.onNodeWithTag("ab_b_highlight_seek").assertIsNotEnabled()
        compose.onNodeWithTag("ab_a_highlight_remaining").assertTextEquals("-0:29")
        compose.onNodeWithTag("ab_b_highlight_remaining").assertTextEquals("-0:27")
        compose.onAllNodesWithText("구간 정보 준비 중").assertCountEquals(0)
        compose.onNodeWithText("선택 완료").assertIsNotEnabled()

        val player = compose.onNodeWithTag("ab_a_highlight_player").fetchSemanticsNode().boundsInRoot
        val bar = compose.onNodeWithTag("ab_a_highlight_playback_state").fetchSemanticsNode().boundsInRoot
        assertTrue("A player and bar should share the content width", abs(player.width - bar.width) < 2f)
        runCatching {
            compose.waitUntil(20_000) {
                status("a").contains("준비 완료") && status("b").contains("준비 완료")
            }
        }
        if (status("a").contains("준비 완료")) {
            compose.onNodeWithTag("ab_a_highlight_toggle").assertIsEnabled()
            compose.onNodeWithTag("ab_a_highlight_seek").assertIsEnabled()
        }
        if (status("b").contains("준비 완료")) {
            compose.onNodeWithTag("ab_b_highlight_toggle").assertIsEnabled()
            compose.onNodeWithTag("ab_b_highlight_seek").assertIsEnabled()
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

        assertFirstButtonPlayback("a")
        capture("ab_highlight_a_playing.png")
        compose.onNodeWithText("선택 완료").assertIsNotEnabled()

        compose.onNodeWithTag("ab_b_highlight_player").performScrollTo()
        assertFirstButtonPlayback("b")
        capture("ab_highlight_b_playing.png")
        compose.waitUntil(5_000) { status("a") != "재생 중" }

        compose.onNodeWithTag("ab_a_highlight_toggle").performScrollTo().performClick()
        val aResumed = runCatching {
            compose.waitUntil(15_000) { status("a") == "재생 중" }
        }.isSuccess
        assertTrue("A must resume after B, using a real IFrame PLAYING event", aResumed)
        compose.waitUntil(5_000) { status("b") != "재생 중" }
        compose.onNodeWithTag("ab_b_highlight_toggle").performScrollTo().performClick()
        compose.waitUntil(15_000) { status("b") == "재생 중" }
        compose.waitUntil(5_000) { status("a") != "재생 중" }
        compose.onNodeWithText("연주 A").performScrollTo().performClick()
        compose.onNodeWithText("선택 완료").performScrollTo().assertIsEnabled()
        capture("ab_highlight_complete_enabled.png")
        compose.onNodeWithText("선택 완료").performClick()
        compose.onNodeWithText("추천 보러 가기").assertIsDisplayed()
        capture("ab_highlight_coldstart_complete.png")
    }
}
