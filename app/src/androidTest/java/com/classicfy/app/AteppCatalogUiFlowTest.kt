package com.classicfy.app

import android.media.AudioAttributes
import android.media.AudioManager
import android.os.SystemClock
import androidx.compose.runtime.mutableStateOf
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import org.junit.Assert.assertFalse
import androidx.compose.ui.test.*
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.test.platform.app.InstrumentationRegistry
import com.classicfy.app.data.atepp.AteppCatalogAssets
import com.classicfy.app.ui.audio.PlaybackController
import com.classicfy.app.ui.screen.performance.AteppServiceCatalog
import com.classicfy.app.ui.screen.performance.PerformanceSelectionScreen
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import androidx.compose.ui.test.junit4.createComposeRule
import com.classicfy.app.ui.navigation.ClassicFyApp
import com.classicfy.app.ui.theme.ClassicFyTheme
import org.junit.Rule
import org.junit.Test

class AteppCatalogUiFlowTest {
    @get:Rule val compose = createComposeRule()

    @Test fun searchSelectionFavoritesAndMyUseReleasedCatalogIds() {
        compose.setContent { ClassicFyTheme { ClassicFyApp() } }
        compose.waitUntil(10_000) {
            compose.onAllNodesWithText("개발용 · 홈 바로가기").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("개발용 · 홈 바로가기").performClick()
        compose.onNode(hasSetTextAction()).performTextInput("Clair de lune")
        compose.onNode(hasSetTextAction()).performImeAction()
        compose.onNodeWithText("Claude Debussy: Suite bergamasque: III. Clair de lune").performClick()

        compose.onNodeWithText("연주 1").assertExists()
        compose.onNodeWithText("연주 2").assertExists()
        compose.onNodeWithText("연주 3").assertDoesNotExist()
        compose.onNodeWithText("Emil Gilels").assertExists()
        compose.onNodeWithText("기본 순서").assertDoesNotExist()
        compose.onNodeWithContentDescription("좋아하는 연주로 표시").performClick()
        compose.onNodeWithText("연주 2").performClick()
        compose.onNodeWithText("Daniel Barenboim").assertExists()
        compose.onNodeWithContentDescription("좋아하는 연주로 표시").performClick()

        compose.onNodeWithText("취향").performClick()
        compose.onNodeWithText("찜한 연주 2개").assertExists()
        compose.onNodeWithText("Emil Gilels").assertExists()
        compose.onNodeWithText("Daniel Barenboim").assertExists()
        compose.onNodeWithText("MY").performClick()
        compose.onNodeWithText("개발용 예시 · 실제 AI 취향 분석이 아닙니다.").assertExists()
        compose.onNodeWithTag("my_taste_ROMANTIC_IMPRESSIONIST").performClick()
        compose.onNodeWithText("개발용 예시 · 실제 AI 취향 분석이 아닙니다.").assertExists()
        compose.onNodeWithTag("taste_performance_atepp_03104").assertExists()
        compose.onNodeWithTag("taste_performance_atepp_03108").assertExists()
        compose.onNodeWithText("취향").performClick()
        compose.onAllNodesWithContentDescription("좋아하는 연주 표시 해제").onFirst().performClick()
        compose.onNodeWithText("찜한 연주 1개").assertExists()
    }
    @Test fun releasedHighlightStartsAndStopsAtCatalogRange() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val service = AteppServiceCatalog(AteppCatalogAssets.load(context))
        val playback = PlaybackController(context)
        compose.setContent {
            ClassicFyTheme {
                PerformanceSelectionScreen(
                    workId = "debussy_clair_de_lune",
                    playbackController = playback,
                    onBackClick = {}, onWorkClick = {}, onDirectPlay = {},
                    favoriteIds = emptySet(), onFavoriteToggle = {},
                    onSearchTabClick = {}, onTasteTabClick = {}, onMyTabClick = {},
                    works = service.works, serviceCatalog = service
                )
            }
        }
        fun status(): String = compose.onNodeWithTag("highlight_playback_state")
            .fetchSemanticsNode().config[SemanticsProperties.StateDescription]
        compose.waitUntil(30_000) {
            status().contains("준비 완료") || status().contains("네트워크")
        }
        val ready = status().contains("준비 완료")
        assumeTrue("YouTube IFrame did not become ready on this emulator", ready)
        compose.onNodeWithTag("highlight_toggle").performClick()
        var playing = runCatching { compose.waitUntil(15_000) { status() == "재생 중" } }.isSuccess
        if (!playing) {
            compose.onNodeWithTag("youtube_player").performTouchInput { click() }
            playing = runCatching { compose.waitUntil(10_000) { status() == "재생 중" } }.isSuccess
        }
        assertTrue("ATEPP highlight never reported PLAYING", playing)
        compose.waitUntil(50_000) { status() == "구간 재생 종료" }
        compose.runOnIdle { playback.release() }
    }
    @Test fun navigatingAwayStopsAudioAndReturnDoesNotAutoplay() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val audio = context.getSystemService(AudioManager::class.java)
        fun mediaPlaying(): Boolean = audio.activePlaybackConfigurations.any {
            it.audioAttributes.usage == AudioAttributes.USAGE_MEDIA
        }
        assertFalse("Other media must be stopped before this audio test", mediaPlaying())

        val service = AteppServiceCatalog(AteppCatalogAssets.load(context))
        val playback = PlaybackController(context)
        val showSelection = mutableStateOf(true)
        compose.setContent {
            ClassicFyTheme {
                if (showSelection.value) {
                    PerformanceSelectionScreen(
                        workId = "debussy_clair_de_lune",
                        playbackController = playback,
                        onBackClick = { showSelection.value = false },
                        onWorkClick = {}, onDirectPlay = {},
                        favoriteIds = emptySet(), onFavoriteToggle = {},
                        onSearchTabClick = {}, onTasteTabClick = {}, onMyTabClick = {},
                        works = service.works, serviceCatalog = service
                    )
                } else {
                    Text("Returned from performance", modifier = Modifier.testTag("returned_screen"))
                }
            }
        }
        fun status(): String = compose.onNodeWithTag("highlight_playback_state")
            .fetchSemanticsNode().config[SemanticsProperties.StateDescription]
        fun remainingSeconds(): Int = compose.onNodeWithTag("highlight_remaining")
            .fetchSemanticsNode().config[SemanticsProperties.Text].single().text
            .substringAfter(':').toInt()

        compose.waitUntil(30_000) { status().contains("준비 완료") }
        compose.onNodeWithTag("highlight_toggle").performClick()
        compose.waitUntil(20_000) { status() == "재생 중" }
        compose.waitUntil(10_000) { mediaPlaying() }
        val before = remainingSeconds()
        compose.waitUntil(12_000) { remainingSeconds() <= before - 2 }

        compose.onNodeWithContentDescription("뒤로가기").performClick()
        compose.onNodeWithTag("returned_screen").assertExists()
        compose.waitUntil(10_000) { !mediaPlaying() }

        compose.runOnIdle { showSelection.value = true }
        compose.waitUntil(30_000) { status().contains("준비 완료") }
        var resumedUnexpectedly = false
        val observationStart = SystemClock.elapsedRealtime()
        compose.waitUntil(4_000) {
            resumedUnexpectedly = resumedUnexpectedly || status() == "재생 중" || mediaPlaying()
            SystemClock.elapsedRealtime() - observationStart >= 2_000
        }
        assertFalse("Returning to the screen must not restart audio", resumedUnexpectedly)
        compose.runOnIdle { playback.release() }
    }
}
