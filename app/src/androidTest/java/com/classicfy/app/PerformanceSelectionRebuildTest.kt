package com.classicfy.app

import android.graphics.Bitmap
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.test.platform.app.InstrumentationRegistry
import com.classicfy.app.data.atepp.AteppCatalogAssets
import com.classicfy.app.ui.audio.PlaybackController
import com.classicfy.app.ui.navigation.ClassicFyApp
import com.classicfy.app.ui.screen.performance.AteppServiceCatalog
import com.classicfy.app.ui.screen.performance.PerformanceSelectionScreen
import com.classicfy.app.ui.theme.ClassicFyTheme
import java.io.File
import java.io.FileOutputStream
import org.junit.Rule
import org.junit.Test
import org.junit.Assume.assumeTrue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue

class PerformanceSelectionRebuildTest {
    @get:Rule val compose = createComposeRule()

    private fun playbackStatus(): String = compose.onNodeWithTag("highlight_playback_state")
        .fetchSemanticsNode().config[SemanticsProperties.StateDescription]

    private fun capture(name: String) {
        compose.waitForIdle()
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val screenshot = instrumentation.uiAutomation.takeScreenshot()
        val file = File(instrumentation.targetContext.getExternalFilesDir(null), name)
        FileOutputStream(file).use { screenshot.compress(Bitmap.CompressFormat.PNG, 100, it) }
        screenshot.recycle()
    }

    @Test fun tabsAllViewAccordionAndNextWork() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val playback = PlaybackController(context)
        val favorites = mutableStateOf(emptySet<String>())
        compose.setContent {
            ClassicFyTheme {
                var currentWorkId by remember { mutableStateOf("bach_goldberg") }
                PerformanceSelectionScreen(
                    workId = currentWorkId,
                    playbackController = playback,
                    onBackClick = {},
                    onWorkClick = { currentWorkId = it },
                    onDirectPlay = {},
                    favoriteIds = favorites.value,
                    onFavoriteToggle = { id ->
                        favorites.value = if (id in favorites.value) favorites.value - id else favorites.value + id
                    },
                    onSearchTabClick = {},
                    onTasteTabClick = {},
                    onMyTabClick = {},
                    modifier = Modifier.statusBarsPadding()
                )
            }
        }
        compose.onNodeWithText("내 스타일 1").assertExists()
        compose.onNodeWithText("내 스타일 2").assertExists()
        compose.onNodeWithText("다른 스타일 1").assertExists()
        compose.onNodeWithText("다른 스타일 2").assertExists()
        compose.onNodeWithText("개발용 Mock 영상", substring = true).assertDoesNotExist()
        capture("performance_default.png")
        compose.onNodeWithText("다른 스타일 1").performClick()
        compose.onNodeWithText("앙겔라 휴이트").assertExists()
        capture("performance_tab_changed.png")
        compose.onNodeWithText("전체 보기").performScrollTo().performClick()
        capture("performance_all.png")
        compose.onNodeWithText("내 스타일과 가까운 순", substring = true).assertExists()
        compose.onAllNodesWithContentDescription("연주 정보 펼치기").onFirst().performClick()
        compose.onNodeWithText("하이라이트 구간").assertExists()
        compose.onNodeWithContentDescription("연주 정보 접기").assertExists()
        runCatching {
            compose.waitUntil(20_000) {
                playbackStatus().contains("준비 완료") || playbackStatus().contains("네트워크")
            }
        }
        capture("performance_expanded.png")
        compose.onNodeWithText("내 스타일과 가까운 순", substring = true).performClick()
        compose.onNodeWithText("내 스타일과 먼 순", substring = true).assertExists()
        compose.onNodeWithText("다음 작품으로 넘어가기").performScrollTo().performClick()
        compose.onNodeWithText("무반주 첼로 모음곡").assertExists()
        capture("performance_next_work.png")
        compose.runOnIdle { playback.release() }
    }

    @Test fun oneCandidateHasNoDuplicateTabsOrVideo() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val service = AteppServiceCatalog(AteppCatalogAssets.load(context))
        val workId = "atepp_composition_580"
        val candidate = service.performancesFor(workId).single()
        assertEquals("atepp_02820", candidate.id)
        val playback = PlaybackController(context)
        compose.setContent {
            ClassicFyTheme {
                PerformanceSelectionScreen(
                    workId = workId,
                    initialPerformanceId = candidate.id,
                    works = service.works, serviceCatalog = service, serviceOnly = true,
                    playbackController = playback,
                    onBackClick = {}, onWorkClick = {}, onDirectPlay = {},
                    favoriteIds = emptySet(), onFavoriteToggle = {},
                    onSearchTabClick = {}, onTasteTabClick = {}, onMyTabClick = {},
                    modifier = Modifier.statusBarsPadding()
                )
            }
        }
        compose.onAllNodesWithText("선택한 연주").assertCountEquals(1)
        compose.onAllNodesWithText(candidate.performer).assertCountEquals(1)
        compose.onAllNodesWithTag("youtube_player").assertCountEquals(1)
        compose.onNodeWithText("현재 이 연주는 재생할 수 없습니다.").assertDoesNotExist()
        compose.onNodeWithText("전체 보기").performClick()
        compose.onAllNodesWithText("선택한 연주").assertCountEquals(1)
        compose.onAllNodesWithText(candidate.performer).assertCountEquals(1)
        compose.onAllNodesWithContentDescription("연주 정보 펼치기").assertCountEquals(1)
        compose.onNodeWithTag("youtube_player").assertDoesNotExist()
        compose.onNodeWithContentDescription("연주 정보 펼치기").performClick()
        compose.onAllNodesWithTag("youtube_player").assertCountEquals(1)
        compose.onNodeWithText("현재 이 연주는 재생할 수 없습니다.").assertDoesNotExist()
        compose.runOnIdle { playback.release() }
    }

    @Test fun normalSearchRouteOpensTheSameSelectionScreen() {
        compose.setContent { ClassicFyTheme { ClassicFyApp() } }
        compose.waitUntil(10_000) {
            compose.onAllNodesWithText("개발용 · 홈 바로가기").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("개발용 · 홈 바로가기").performClick()
        compose.onNode(hasSetTextAction()).performTextInput("Clair de lune")
        compose.onNode(hasSetTextAction()).performImeAction()
        compose.onNodeWithText("Claude Debussy: Suite bergamasque: III. Clair de lune").performClick()
        compose.onNodeWithText("선택한 연주").assertExists()
        capture("performance_real_search_route.png")
        compose.onNodeWithText("전체 보기").performClick()
        compose.onNodeWithText("기본 순서").assertExists()
        capture("performance_real_search_all.png")
        compose.onNodeWithText("선택한 연주").performClick()
        compose.onNodeWithTag("favorite_atepp_03104").performClick()
        capture("performance_favorited.png")
        compose.onNodeWithText("취향").performClick()
        compose.onNodeWithText("Emil Gilels").performClick()
        compose.onNodeWithText("Emil Gilels").assertExists()
        compose.onNodeWithText("선택한 연주").assertExists()
    }

    @Test fun youtubePlaybackReportsRealPlayingAndSeek() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val playback = PlaybackController(context)
        compose.setContent {
            ClassicFyTheme {
                PerformanceSelectionScreen(
                    workId = "bach_goldberg", playbackController = playback,
                    onBackClick = {}, onWorkClick = {}, onDirectPlay = {},
                    favoriteIds = emptySet(), onFavoriteToggle = {},
                    onSearchTabClick = {}, onTasteTabClick = {}, onMyTabClick = {},
                    modifier = Modifier.statusBarsPadding()
                )
            }
        }
        runCatching {
            compose.waitUntil(20_000) {
                playbackStatus().contains("준비 완료") || playbackStatus().contains("네트워크")
            }
        }
        capture("performance_player_ready_or_error.png")
        val ready = playbackStatus().contains("준비 완료")
        if (!ready) compose.runOnIdle { playback.release() }
        assumeTrue("YouTube IFrame did not become ready on this emulator", ready)
        compose.onNodeWithTag("highlight_remaining").assertTextEquals("-0:30")
        compose.onNodeWithTag("highlight_toggle").performClick()
        var playingObserved = runCatching {
            compose.waitUntil(15_000) {
                playbackStatus() == "재생 중"
            }
        }.isSuccess
        capture("performance_player_after_play.png")
        if (!playingObserved) {
            compose.onNodeWithTag("youtube_player").performTouchInput { click() }
            playingObserved = runCatching {
                compose.waitUntil(10_000) {
                    playbackStatus() == "재생 중"
                }
            }.isSuccess
            capture("performance_player_after_native_tap.png")
        }
        assertTrue("YouTube did not report a real PLAYING event", playingObserved)
        compose.waitUntil(15_000) {
            compose.onNodeWithTag("highlight_remaining").fetchSemanticsNode()
                .config[SemanticsProperties.Text].single().text != "-0:30"
        }
        capture("performance_player_remaining_time.png")
        val seekBounds = compose.onNodeWithTag("highlight_seek").fetchSemanticsNode().boundsInRoot
        compose.onNodeWithTag("highlight_seek").performTouchInput {
            swipe(Offset(seekBounds.width * .1f, seekBounds.height / 2f),
                Offset(seekBounds.width * .5f, seekBounds.height / 2f))
        }
        Thread.sleep(800)
        val remainingAfterSeek = compose.onNodeWithTag("highlight_remaining")
            .fetchSemanticsNode().config[SemanticsProperties.Text].single().text
        val secondsAfterSeek = remainingAfterSeek.substringAfter(':').toInt()
        assertTrue("Seek should stay near the middle of the 30-second segment: $remainingAfterSeek",
            secondsAfterSeek in 5..25)
        capture("performance_player_after_seek.png")
        compose.runOnIdle { playback.release() }
    }
}
