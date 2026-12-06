package com.classicfy.app

import android.graphics.Bitmap
import androidx.activity.OnBackPressedDispatcher
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import android.util.Log
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.espresso.Espresso
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.classicfy.app.data.atepp.AteppCatalogAssets
import com.classicfy.app.ui.display.formatWorkDisplayTitle
import com.classicfy.app.ui.screen.coldstart.AbComparisonScreen
import com.classicfy.app.ui.screen.coldstart.comparisonFor
import com.classicfy.app.ui.screen.performance.AteppServiceCatalog
import com.classicfy.app.ui.taste.InitialEraChoice
import com.classicfy.app.ui.taste.TasteEraGroup
import com.classicfy.app.ui.theme.ClassicFyTheme
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs
import org.junit.Assert.assertTrue
import org.junit.Assert.assertEquals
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

    private var backDispatcher: OnBackPressedDispatcher? = null

    /**
     * STEP M-2: the initial completion shows the kept message and "홈으로 가기"; it opens home
     * without opening a work, and Back from home leaves the app instead of returning to the
     * completion or the A/B screen (no destination is left under home).
     */
    private fun assertInitialCompletionGoesHome() {
        compose.onNodeWithText("취향을 반영한 연주를\n추천해드릴게요!").assertIsDisplayed()
        compose.onNodeWithText("추천 보러 가기").assertDoesNotExist()
        compose.onNodeWithText("홈으로 가기").assertIsDisplayed().performClick()
        compose.waitUntil(15_000) {
            compose.onAllNodesWithTag("search_home_logo").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("work_search_field").assertExists()
        compose.onNodeWithTag("performance_work_header").assertDoesNotExist()
        compose.onNodeWithText("연주 목록").assertDoesNotExist()
        compose.onNodeWithText("홈으로 가기").assertDoesNotExist()
        compose.onNodeWithText("선택 완료").assertDoesNotExist()
        compose.runOnIdle {
            assertTrue("Back from home must not return to Cold Start",
                backDispatcher?.hasEnabledCallbacks() == false)
        }
    }

    private fun openComparison(
        choice: String = "낭만·인상주의",
        unsureIndex: Int = 1,
        onDraw: ((Int) -> Int)? = null
    ) {
        compose.setContent {
            backDispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
            ClassicFyTheme { TestClassicFyApp(unsureEraIndex = onDraw ?: { unsureIndex }) }
        }
        compose.waitUntil(10_000) {
            compose.onAllNodesWithText("로그인").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithContentDescription("이메일").performTextInput(UI_TEST_EMAIL)
        compose.onNodeWithContentDescription("비밀번호").performTextInput(UI_TEST_PASSWORD)
        compose.onNodeWithText("로그인").performClick()
        compose.waitUntil(10_000) {
            compose.onAllNodesWithText(choice).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText(choice).performClick()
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

    private fun openMyComparison() {
        compose.setContent { ClassicFyTheme { TestClassicFyApp() } }
        compose.waitUntil(10_000) {
            compose.onAllNodesWithText("개발용 · 홈 바로가기").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("개발용 · 홈 바로가기").performClick()
        compose.onNodeWithText("MY").performClick()
        compose.onNodeWithTag("my_taste_CLASSICAL").performClick()
        compose.onNodeWithText("Piano Sonata No. 31", substring = true).assertExists()
        compose.onNodeWithText("선택 완료").assertIsNotEnabled()
    }

    private fun finishMyComparisonWithRealPlayback() {
        openMyComparison()
        compose.onNodeWithTag("ab_a_highlight_selection_row").performClick()
        assertFirstButtonPlayback("a")
        compose.onNodeWithText("선택 완료").assertIsNotEnabled()
        assertFirstButtonPlayback("b")
        compose.onNodeWithText("선택 완료").performScrollTo().assertIsEnabled().performClick()
        // Server-connected mode: the selection is stored and the app returns straight to MY
        // (no completion screen and no automatic work recommendation).
        compose.waitUntil(10_000) {
            compose.onAllNodesWithText("마이 페이지").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("추천 보러 가기").assertDoesNotExist()
        compose.onNodeWithText("선택 완료").assertDoesNotExist()
    }

    /** CLASSICAL has a taste input now: two eras remain to start and its card is no longer one. */
    private fun assertClassicalPreferenceRecorded() {
        compose.onNodeWithText("마이 페이지").assertExists()
        compose.onAllNodesWithText("연주 취향 찾기", useUnmergedTree = true)
            .assertCountEquals(2)
        compose.onNodeWithTag("my_taste_CLASSICAL").assertExists()
        compose.onNode(hasText("연주 취향 찾기") and hasAnyAncestor(hasTestTag("my_taste_CLASSICAL")),
            useUnmergedTree = true).assertDoesNotExist()
        compose.onNode(hasText("취향 분석\n준비 중") and hasAnyAncestor(hasTestTag("my_taste_CLASSICAL")),
            useUnmergedTree = true).assertExists()
    }

    @Test fun unfinishedMyComparisonReturnsWithoutRecordingPreference() {
        openMyComparison()
        compose.onNodeWithContentDescription("뒤로가기").performClick()
        compose.onNodeWithText("마이 페이지").assertExists()
        compose.onAllNodesWithText("연주 취향 찾기", useUnmergedTree = true)
            .assertCountEquals(3)
    }

    @Test fun myComparisonCompletionReturnsDirectlyToMyWithItsPreference() {
        finishMyComparisonWithRealPlayback()
        assertClassicalPreferenceRecorded()
        // The finished A/B is not under MY: Back goes home, not to the comparison.
        Espresso.pressBack()
        compose.waitUntil(10_000) {
            compose.onAllNodesWithTag("search_home_logo").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("선택 완료").assertDoesNotExist()
        compose.onNodeWithText("연주 A").assertDoesNotExist()
    }

    @Test fun myComparisonPreferenceStaysAfterBrowsingAClassicalWorkFromHome() {
        finishMyComparisonWithRealPlayback()
        assertClassicalPreferenceRecorded()
        // No work opens by itself; the user goes home and picks a classical work.
        Espresso.pressBack()
        compose.waitUntil(10_000) {
            compose.onAllNodesWithTag("work_search_field").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("work_search_field").performTextInput("Piano Sonata No. 2")
        compose.onNodeWithTag("work_search_field").performImeAction()
        val result = hasText("Piano Sonata No. 2", substring = true) and hasClickAction() and
            !hasSetTextAction()
        compose.waitUntil(15_000) { compose.onAllNodes(result).fetchSemanticsNodes().isNotEmpty() }
        compose.onAllNodes(result).onFirst().performClick()
        compose.waitUntil(15_000) {
            compose.onAllNodesWithTag("performance_work_header").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("performance_work_header").assert(hasText("Piano Sonata No. 2", substring = true))
        compose.onNodeWithText("내 스타일 1").assertExists()
        compose.onNodeWithText("선택한 연주").assertDoesNotExist()
        compose.onNodeWithTag("next_work_button").performClick()
        compose.onNodeWithTag("previous_work_button").assertIsEnabled().performClick()
        compose.onNodeWithTag("performance_work_header").assert(hasText("Piano Sonata No. 2", substring = true))
        compose.onNodeWithText("MY").performClick()
        compose.waitUntil(10_000) {
            compose.onAllNodesWithText("마이 페이지").fetchSemanticsNodes().isNotEmpty()
        }
        assertClassicalPreferenceRecorded()
    }

    private fun assertReplayAfterPeer(side: String) {
        val beforeStatus = status(side)
        val beforeRemaining = remaining(side)
        var sawPlaying = false
        compose.onNodeWithTag("ab_${side}_highlight_toggle").performScrollTo().performClick()
        compose.waitUntil(15_000) {
            val currentStatus = status(side)
            if (currentStatus == "재생 중") sawPlaying = true
            sawPlaying || (beforeStatus != "구간 재생 종료" && beforeRemaining != "-0:00" &&
                currentStatus == "구간 재생 종료" && remaining(side) == "-0:00")
        }
    }

    @Test fun firstButtonPlaybackA() = attemptFirstButtonPlayback("a")

    @Test fun firstButtonPlaybackB() = attemptFirstButtonPlayback("b")

    @Test fun baroqueChoiceOpensBachPair() {
        openComparison("바로크")
        compose.onNodeWithText("Well-Tempered Clavier", substring = true).assertExists()
        compose.onNodeWithTag("ab_a_highlight_remaining").assertTextEquals("-0:30")
        compose.onNodeWithTag("ab_b_highlight_remaining").assertTextEquals("-0:18")
        compose.onNodeWithText("선택 완료").assertIsNotEnabled()
    }

    @Test fun classicalChoiceOpensBeethovenPair() {
        openComparison("고전주의")
        compose.onNodeWithText("Piano Sonata No. 31", substring = true).assertExists()
        compose.onNodeWithTag("ab_a_highlight_remaining").assertTextEquals("-0:31")
        compose.onNodeWithTag("ab_b_highlight_remaining").assertTextEquals("-0:24")
        compose.onNodeWithText("선택 완료").assertIsNotEnabled()
    }

    @Test fun unsureChoiceKeepsItsLabelAndOpensBeethovenPair() {
        openComparison("잘 모르겠어요")
        compose.onNodeWithText("잘 모르겠어요").assertExists()
        compose.onNodeWithText("Piano Sonata No. 31", substring = true).assertExists()
        compose.onNodeWithTag("ab_a_highlight_remaining").assertTextEquals("-0:31")
        compose.onNodeWithTag("ab_b_highlight_remaining").assertTextEquals("-0:24")
        compose.onNodeWithText("선택 완료").assertIsNotEnabled()
    }

    @Test fun unsureCanOpenBaroqueWithoutChangingItsVisibleChoice() {
        openComparison("잘 모르겠어요", unsureIndex = 0)
        compose.onNodeWithText("잘 모르겠어요").assertExists()
        compose.onNodeWithText("Well-Tempered Clavier", substring = true).assertExists()
    }

    @Test fun unsureCanOpenRomanticWithoutChangingItsVisibleChoice() {
        openComparison("잘 모르겠어요", unsureIndex = 2)
        compose.onNodeWithText("잘 모르겠어요").assertExists()
        compose.onNodeWithText("Herberge", substring = true).assertExists()
    }

    @Test fun unsureKeepsItsFirstDrawAfterBackingOutAndReentering() {
        var draws = 0
        openComparison("잘 모르겠어요", onDraw = { draws++ })
        compose.onNodeWithText("Well-Tempered Clavier", substring = true).assertExists()
        compose.onNodeWithContentDescription("뒤로가기").performClick()
        compose.onNodeWithText("시대를 하나 랜덤으로 골라드려요").assertIsDisplayed()
        compose.onNodeWithText("선택 완료").performClick()
        compose.onNodeWithText("Well-Tempered Clavier", substring = true).assertExists()
        compose.runOnIdle { assertEquals(1, draws) }
    }

    @Test fun abSelectionKeepsLargeTouchRowsAroundSmallerIndicators() {
        openComparison("바로크")
        val density = compose.density.density
        listOf("a", "b").forEach { side ->
            val row = compose.onNodeWithTag("ab_${side}_highlight_selection_row")
                .fetchSemanticsNode().boundsInRoot
            val radio = compose.onNodeWithTag("ab_${side}_highlight_radio", useUnmergedTree = true)
                .fetchSemanticsNode().boundsInRoot
            assertTrue("A/B selection should retain a 48dp touch row", row.height / density >= 48f)
            assertTrue("The decorative circle should be 17dp", abs(radio.width / density - 17f) <= 1f)
            assertTrue(radio.width < row.width && radio.height < row.height)
        }
        compose.onNodeWithTag("ab_a_highlight_selection_row").performClick()
        compose.onNodeWithText("선택 완료").assertIsNotEnabled()
    }

    @Test fun compactControlsFit320DpAtOnePointFiveFontScale() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val service = AteppServiceCatalog(AteppCatalogAssets.load(context))
        val pair = requireNotNull(comparisonFor(TasteEraGroup.BAROQUE, service))
        compose.setContent {
            ClassicFyTheme {
                val base = LocalDensity.current
                CompositionLocalProvider(LocalDensity provides Density(base.density, 1.5f)) {
                    Box(Modifier.width(320.dp).padding(top = 24.dp)) {
                        AbComparisonScreen(InitialEraChoice.BAROQUE, pair, false,
                            onBackClick = {}, onPlaybackStarted = {}, onComplete = {},
                            modifier = Modifier.padding(bottom = 24.dp))
                    }
                }
            }
        }
        // The Bach title carries an abbreviated "Bach, JS:" credit that the header shows once.
        val header = formatWorkDisplayTitle(pair.composer, pair.workTitle, " · ")
        assertTrue(header, header.startsWith("Bach · ") && "Bach, JS" !in header)
        compose.onNodeWithText(header).assertExists()
        val density = compose.density.density
        listOf("a", "b").forEach { side ->
            compose.onNodeWithTag("ab_${side}_highlight_playback_state").performScrollTo()
            val bar = compose.onNodeWithTag("ab_${side}_highlight_playback_state")
                .fetchSemanticsNode().boundsInRoot
            val toggle = compose.onNodeWithTag("ab_${side}_highlight_toggle")
                .fetchSemanticsNode().boundsInRoot
            val seek = compose.onNodeWithTag("ab_${side}_highlight_seek")
                .fetchSemanticsNode().boundsInRoot
            val remaining = compose.onNodeWithTag("ab_${side}_highlight_remaining")
                .fetchSemanticsNode().boundsInRoot
            Log.i("ColdStartLayout", "side=$side bar=$bar toggle=$toggle seek=$seek remaining=$remaining")
            capture("ab_highlight_320_font150_${side}.png")
            assertTrue("Playback controls must fit inside 320dp", bar.width / density <= 320.5f)
            // Material3 Slider extends its gesture bounds into neighboring space.
            // Each control's center must remain outside its neighbors' hit bounds.
            assertTrue("Play center must be clear of seek bounds: $toggle $seek",
                toggle.center.x < seek.left)
            assertTrue("Seek center must be clear of neighboring controls: $toggle $seek $remaining",
                seek.center.x > toggle.right && seek.center.x < remaining.left)
            assertTrue("Time center must be clear of seek bounds: $seek $remaining",
                remaining.center.x > seek.right)
            assertTrue("Remaining time must remain inside the bar: $remaining $bar",
                remaining.right <= bar.right + 1f)
        }
    }

    private fun completeWithRealPlayback(
        choice: String,
        waitForBothEnds: Boolean = false
    ) {
        openComparison(choice)
        compose.onNodeWithText("연주 A").performClick()
        compose.onNodeWithText("선택 완료").assertIsNotEnabled()
        assertFirstButtonPlayback("a")
        if (waitForBothEnds) {
            compose.waitUntil(50_000) { status("a") == "구간 재생 종료" }
            compose.onNodeWithTag("ab_a_highlight_remaining").assertTextEquals("-0:00")
        }
        compose.onNodeWithText("선택 완료").assertIsNotEnabled()
        assertFirstButtonPlayback("b")
        if (waitForBothEnds) {
            compose.waitUntil(50_000) { status("b") == "구간 재생 종료" }
            compose.onNodeWithTag("ab_b_highlight_remaining").assertTextEquals("-0:00")
        }
        compose.onNodeWithText("선택 완료").performScrollTo().assertIsEnabled()
        compose.onNodeWithText("선택 완료").performClick()
        assertInitialCompletionGoesHome()
    }

    @Test fun baroqueRealPlaybackCompletesAndGoesHome() =
        completeWithRealPlayback("바로크", waitForBothEnds = true)

    @Test fun classicalRealPlaybackCompletesAndGoesHome() =
        completeWithRealPlayback("고전주의", waitForBothEnds = true)

    @Test fun unsureRealPlaybackCompletesAndGoesHome() =
        completeWithRealPlayback("잘 모르겠어요")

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
        compose.onNodeWithTag("ab_a_highlight_remaining").assertTextEquals("-0:13")
        compose.onNodeWithTag("ab_b_highlight_remaining").assertTextEquals("-0:15")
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

        assertReplayAfterPeer("a")
        compose.waitUntil(5_000) { status("b") != "재생 중" }
        assertReplayAfterPeer("b")
        compose.waitUntil(5_000) { status("a") != "재생 중" }
        compose.onNodeWithText("연주 A").performScrollTo().performClick()
        compose.onNodeWithText("선택 완료").performScrollTo().assertIsEnabled()
        capture("ab_highlight_complete_enabled.png")
        compose.onNodeWithText("선택 완료").performClick()
        compose.onNodeWithText("홈으로 가기").assertIsDisplayed()
        capture("ab_highlight_coldstart_complete.png")
        assertInitialCompletionGoesHome()
    }
}
