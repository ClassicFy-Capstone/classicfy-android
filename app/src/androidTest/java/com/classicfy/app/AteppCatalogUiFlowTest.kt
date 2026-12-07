package com.classicfy.app

import android.media.AudioAttributes
import android.media.AudioManager
import android.os.SystemClock
import androidx.compose.runtime.mutableStateOf
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertFalse
import org.junit.Assert.assertEquals
import androidx.compose.ui.test.*
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.test.espresso.Espresso
import androidx.test.platform.app.InstrumentationRegistry
import com.classicfy.app.data.atepp.AteppCatalogAssets
import com.classicfy.app.ui.display.formatWorkDisplayTitle
import com.classicfy.app.ui.audio.PlaybackController
import com.classicfy.app.ui.component.YouTubeHighlightControls
import com.classicfy.app.ui.component.YouTubePlayerController
import com.classicfy.app.ui.screen.performance.AteppServiceCatalog
import com.classicfy.app.ui.screen.performance.PerformanceSelectionScreen
import com.classicfy.app.ui.screen.search.WorkSearchScreen
import com.classicfy.app.ui.screen.taste.TastePerformanceListScreen
import com.classicfy.app.ui.taste.TasteSessionState
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import androidx.compose.ui.test.junit4.createComposeRule
import com.classicfy.app.ui.theme.ClassicFyTheme
import org.junit.Rule
import org.junit.Test

class AteppCatalogUiFlowTest {
    @get:Rule val compose = createComposeRule()

    @Test fun searchSelectionFavoritesAndMyUseReleasedCatalogIds() {
        compose.setContent { ClassicFyTheme { TestClassicFyApp() } }
        compose.waitUntil(30_000) {
            runCatching {
                compose.onAllNodesWithText("개발용 · 홈 바로가기")
                    .fetchSemanticsNodes().isNotEmpty()
            }.getOrDefault(false)
        }
        compose.onNodeWithText("개발용 · 홈 바로가기").performClick()
        compose.onNode(hasSetTextAction()).performTextInput("Clair de lune")
        compose.onNode(hasSetTextAction()).performImeAction()
        compose.onNodeWithText("Debussy: Suite bergamasque: III. Clair de lune").performClick()

        compose.onNodeWithText("내 스타일 1").assertExists()
        compose.onNodeWithText("선택한 연주").assertDoesNotExist()
        compose.onNodeWithTag("performance_work_header")
            .assertTextEquals("Debussy: Suite bergamasque: III. Clair de lune")
        compose.onNodeWithText("Emil Gilels").assertExists()
        val density = InstrumentationRegistry.getInstrumentation().targetContext
            .resources.displayMetrics.density
        val selectedTab = compose.onNodeWithText("내 스타일 1").getUnclippedBoundsInRoot()
        val secondTab = compose.onNodeWithText("내 스타일 2").getUnclippedBoundsInRoot()
        val allTab = compose.onNodeWithText("전체 보기").getUnclippedBoundsInRoot()
        assertTrue(allTab.left >= selectedTab.right)
        assertTrue(secondTab.left - selectedTab.right <= 16.dp)
        val player = compose.onNodeWithTag("youtube_player").fetchSemanticsNode().boundsInRoot
        val highlightTitle = compose.onNodeWithText("하이라이트 구간")
            .fetchSemanticsNode().boundsInRoot
        val highlightBar = compose.onNodeWithTag("highlight_playback_state")
            .fetchSemanticsNode().boundsInRoot
        assertTrue(highlightTitle.top - player.bottom > highlightBar.top - highlightTitle.bottom)
        compose.onNodeWithTag("favorite_performance_3104").performClick()
        compose.onNodeWithTag("selection_tab_touch_전체 보기").performScrollTo().performClick()
        // Backend-ranked work: the near/far sort is available.
        compose.onNodeWithTag("personalized_sort_control").assertIsEnabled()
        val sortButton = compose.onNodeWithTag("personalized_sort_control")
            .fetchSemanticsNode().boundsInRoot
        val screenRight = compose.onRoot().fetchSemanticsNode().boundsInRoot.right
        assertTrue(screenRight - sortButton.right <= 28f * density)
        compose.onNodeWithTag("performance_work_header")
            .assertTextEquals("Debussy: Suite bergamasque: III. Clair de lune")
        compose.onNodeWithTag("atepp_performance_list")
            .performScrollToNode(hasText("Daniel Barenboim"))
        compose.onNodeWithText("Daniel Barenboim").assertExists()
        compose.onNodeWithTag("favorite_performance_3108").performClick()

        compose.onNodeWithText("취향").performClick()
        compose.onNodeWithText("찜한 연주 2개").assertExists()
        compose.onAllNodesWithText("Debussy: Suite bergamasque: III. Clair de lune")
            .assertCountEquals(2)
        compose.onNodeWithText("Emil Gilels").assertExists()
        compose.onNodeWithText("Daniel Barenboim").assertExists()
        compose.onNodeWithText("MY").performClick()
        compose.onAllNodesWithText("취향 예시").assertCountEquals(0)
        compose.onAllNodesWithText("취향 분석\n준비 중", useUnmergedTree = true)
            .assertCountEquals(1)
        compose.onNodeWithTag("my_demo_notice").assertDoesNotExist()
        compose.onNodeWithText("취향").performClick()
        compose.onAllNodesWithContentDescription("좋아하는 연주 표시 해제").onFirst().performClick()
        compose.onNodeWithText("찜한 연주 1개").assertExists()
    }
    @Test fun fullSearchOpensSingleCandidateComposition() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val service = AteppServiceCatalog(AteppCatalogAssets.load(context))
        val work = requireNotNull(service.catalogWorks.find { it.id == "composition_580" })
        val playback = PlaybackController(context)
        val selectedWork = mutableStateOf<String?>(null)
        compose.setContent {
            ClassicFyTheme {
                if (selectedWork.value == null) {
                    WorkSearchScreen(
                        works = service.catalogWorks, catalogWorks = service.catalogWorks,
                        onWorkClick = { selectedWork.value = it },
                        onSearchTabClick = {}, onTasteTabClick = {}, onMyTabClick = {}
                    )
                } else {
                    PerformanceSelectionScreen(
                        workId = requireNotNull(selectedWork.value),
                        works = service.works, serviceCatalog = service,
                        playbackController = playback,
                        onBackClick = {}, onWorkClick = {}, onDirectPlay = {},
                        favoriteIds = emptySet(), onFavoriteToggle = {},
                        onSearchTabClick = {}, onTasteTabClick = {}, onMyTabClick = {}
                    )
                }
            }
        }
        assertEquals(471, service.catalogWorks.size)
        compose.onNodeWithText("추천 연주").assertExists()
        compose.onNodeWithText("차분한 바로크").assertExists()
        compose.onNodeWithText("ATEPP 작품 479개").assertDoesNotExist()
        compose.onNodeWithText("베토벤: 교향곡 5번 운명").assertDoesNotExist()
        compose.onNode(hasSetTextAction()).performTextInput(work.title)
        compose.onNode(hasSetTextAction()).performImeAction()
        compose.onNodeWithText(formatWorkDisplayTitle(work.composer, work.title)).performClick()
        compose.onNodeWithText("내 스타일 1").assertExists()
        compose.onNodeWithText("내 스타일 2").assertDoesNotExist()
        compose.onNodeWithText("선택한 연주").assertDoesNotExist()
        compose.onNodeWithText("연주 2").assertDoesNotExist()
        compose.onNodeWithTag("selection_tab_touch_전체 보기").performScrollTo().performClick()
        compose.onNodeWithTag("atepp_performance_list").performScrollToIndex(0)
        compose.runOnIdle { playback.release() }
    }

    @Test fun unavailableDirectRouteIsEmptyAndLargeCompositionListRenders() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val service = AteppServiceCatalog(AteppCatalogAssets.load(context))
        val playback = PlaybackController(context)
        val selectedWork = mutableStateOf("composition_1163")
        val firstVisibleId = service.performancesFor("composition_1222").first().id
        compose.setContent {
            ClassicFyTheme {
                PerformanceSelectionScreen(
                    workId = selectedWork.value,
                    initialPerformanceId = "performance_5798",
                    works = service.works, serviceCatalog = service,
                    playbackController = playback,
                    onBackClick = {}, onWorkClick = {}, onDirectPlay = {},
                    favoriteIds = emptySet(), onFavoriteToggle = {},
                    onSearchTabClick = {}, onTasteTabClick = {}, onMyTabClick = {}
                )
            }
        }
        compose.onNodeWithTag("youtube_player").assertDoesNotExist()
        compose.onNodeWithText("이 작품의 연주가 없습니다.").assertExists()
        compose.onNodeWithTag("favorite_performance_5798").assertDoesNotExist()
        compose.runOnIdle { selectedWork.value = "composition_1222" }
        compose.onNodeWithTag("favorite_$firstVisibleId").assertExists()
        compose.onNodeWithTag("selection_tab_touch_전체 보기").performScrollTo().performClick()
        compose.onNodeWithTag("atepp_performance_list").performScrollToIndex(54)
        compose.runOnIdle { playback.release() }
    }
    @Test fun compositionWithNoPlayableMatchesIsAbsentFromSearch() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val service = AteppServiceCatalog(AteppCatalogAssets.load(context))
        val work = requireNotNull(service.works.find { it.id == "composition_1163" })
        assertFalse(service.catalogWorks.any { it.id == work.id })
        compose.setContent {
            ClassicFyTheme {
                WorkSearchScreen(
                    works = service.catalogWorks, catalogWorks = service.catalogWorks,
                    onWorkClick = {}, onSearchTabClick = {}, onTasteTabClick = {},
                    onMyTabClick = {}
                )
            }
        }
        compose.onNode(hasSetTextAction()).performTextInput(work.title)
        compose.onNode(hasSetTextAction()).performImeAction()
        compose.onNodeWithText(formatWorkDisplayTitle(work.composer, work.title))
            .assertDoesNotExist()
    }

    @Test fun mozartK576ShowsOnlyFiveServiceCandidatesAndSortToggles() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val service = AteppServiceCatalog(AteppCatalogAssets.load(context))
        val ids = listOf("performance_5165", "performance_5192", "performance_5221",
            "performance_5226", "performance_5232")
        assertEquals(ids, service.performancesFor("composition_1115").map { it.id })
        val playback = PlaybackController(context)
        compose.setContent {
            ClassicFyTheme {
                PerformanceSelectionScreen(
                    workId = "composition_1115",
                    initialPerformanceId = "performance_5167",
                    works = service.works, serviceCatalog = service, serviceOnly = true,
                    playbackController = playback,
                    onBackClick = {}, onWorkClick = {}, onDirectPlay = {},
                    favoriteIds = emptySet(), onFavoriteToggle = {},
                    onSearchTabClick = {}, onTasteTabClick = {}, onMyTabClick = {}
                )
            }
        }
        compose.onNodeWithTag("favorite_performance_5165").assertExists()
        compose.onNodeWithTag("favorite_performance_5167").assertDoesNotExist()
        compose.onNodeWithTag("selection_tab_touch_전체 보기").performScrollTo().performClick()
        ids.forEach { id ->
            compose.onNodeWithTag("atepp_performance_list")
                .performScrollToNode(hasTestTag("favorite_$id"))
            compose.onNodeWithTag("favorite_$id").assertExists()
        }
        compose.onNodeWithTag("personalized_sort_control").assertIsNotEnabled()
        compose.onNodeWithText("기본 순서").assertDoesNotExist()
        compose.onNodeWithText("역순").assertDoesNotExist()
        compose.runOnIdle { playback.release() }
    }

    @Test fun savedReviewFavoriteIsPreservedButHiddenFromFavorites() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val service = AteppServiceCatalog(AteppCatalogAssets.load(context))
        val saved = TasteSessionState(favoriteIds = setOf("performance_5798", "performance_3104"))
        val visible = saved.favoritePerformanceIds.mapNotNull(service::performanceByAndroidId)
        val hiddenArtist = requireNotNull(service.catalogPerformances.find { it.perfId == "05798" }).artist
        assertEquals(setOf("performance_5798", "performance_3104"), saved.favoritePerformanceIds)
        assertEquals(listOf("performance_3104"), visible.map { it.id })
        compose.setContent {
            ClassicFyTheme {
                TastePerformanceListScreen(
                    performances = visible, addedAtById = emptyMap(),
                    onRemoveFavorite = {}, onRestoreFavorite = {},
                    onSearchTabClick = {}, onTasteTabClick = {}, onMyTabClick = {}
                )
            }
        }
        compose.onNodeWithText("찜한 연주 1개").assertExists()
        compose.onNodeWithText("Emil Gilels").assertExists()
        compose.onNodeWithText(hiddenArtist).assertDoesNotExist()
        assertTrue("Stored favorite ID must remain untouched", "performance_5798" in saved.favoritePerformanceIds)
    }

    @Test fun nonCatalogMockWorkNeverShowsExampleVideoAsARecording() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val service = AteppServiceCatalog(AteppCatalogAssets.load(context))
        val playback = PlaybackController(context)
        compose.setContent {
            ClassicFyTheme {
                PerformanceSelectionScreen(
                    workId = "beethoven_symphony_5",
                    works = service.works, serviceCatalog = service, serviceOnly = true,
                    playbackController = playback,
                    onBackClick = {}, onWorkClick = {}, onDirectPlay = {},
                    favoriteIds = emptySet(), onFavoriteToggle = {},
                    onSearchTabClick = {}, onTasteTabClick = {}, onMyTabClick = {}
                )
            }
        }
        compose.onNodeWithText("이 작품의 연주가 없습니다.").assertExists()
        compose.onNodeWithTag("youtube_player").assertDoesNotExist()
        compose.onAllNodesWithContentDescription("좋아하는 연주로 표시").assertCountEquals(0)
        compose.onNodeWithText("내 스타일 1").assertDoesNotExist()
        compose.runOnIdle { playback.release() }
    }

    @Test fun iframeErrorIsVisibleAndDisablesHighlightPlayback() {
        val controller = YouTubePlayerController()
        compose.setContent {
            ClassicFyTheme {
                YouTubeHighlightControls(
                    startSeconds = 1.25, endSeconds = 9.75,
                    controller = controller, enabled = true,
                    tagPrefix = "highlight", onPlayRequest = {}
                )
            }
        }
        compose.runOnIdle {
            controller.onPlayerEvent("ready")
            controller.onPlayerEvent("error:150")
        }
        compose.onNodeWithTag("highlight_error").assertTextContains("임베드", substring = true)
        compose.onNodeWithTag("highlight_toggle").assertIsNotEnabled()
    }
    @Test fun automaticCandidateOutsideDebussyUsesItsOwnVideoAndPreciseRange() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val service = AteppServiceCatalog(AteppCatalogAssets.load(context))
        val id = "performance_6611"
        val metadata = requireNotNull(service.playbackFor(id)?.metadata)
        assertEquals("UvhQ_WNEiyY", metadata.videoId)
        assertEquals(13.6566, metadata.startSeconds)
        assertEquals(23.9367, metadata.endSeconds)
        assertEquals(false, metadata.humanVerified)
        val playback = PlaybackController(context)
        compose.setContent {
            ClassicFyTheme {
                PerformanceSelectionScreen(
                    workId = "composition_1194",
                    initialPerformanceId = id,
                    works = service.works, serviceCatalog = service,
                    playbackController = playback,
                    onBackClick = {}, onWorkClick = {}, onDirectPlay = {},
                    favoriteIds = emptySet(), onFavoriteToggle = {},
                    onSearchTabClick = {}, onTasteTabClick = {}, onMyTabClick = {}
                )
            }
        }
        compose.onNodeWithText("YouTube 자동 매칭 · 사람 검증 전").assertDoesNotExist()
        compose.onNodeWithTag("youtube_player").assertExists()
        compose.onNodeWithTag("highlight_toggle").assertExists()
        compose.runOnIdle { playback.release() }
    }
    @Test fun releasedHighlightStartsAndStopsAtCatalogRange() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val service = AteppServiceCatalog(AteppCatalogAssets.load(context))
        val playback = PlaybackController(context)
        compose.setContent {
            ClassicFyTheme {
                PerformanceSelectionScreen(
                    workId = "composition_655",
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
    @Test fun changingCompositionStopsOldVideoAndReturnDoesNotAutoplay() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val audio = context.getSystemService(AudioManager::class.java)
        fun mediaPlaying(): Boolean = audio.activePlaybackConfigurations.any {
            it.audioAttributes.usage == AudioAttributes.USAGE_MEDIA
        }
        assertFalse("Other media must be stopped before this audio test", mediaPlaying())
        val service = AteppServiceCatalog(AteppCatalogAssets.load(context))
        val playback = PlaybackController(context)
        val selectedWork = mutableStateOf("composition_655")
        compose.setContent {
            ClassicFyTheme {
                PerformanceSelectionScreen(
                    workId = selectedWork.value,
                    works = service.works, serviceCatalog = service,
                    playbackController = playback,
                    onBackClick = {}, onWorkClick = { selectedWork.value = it },
                    onDirectPlay = {}, favoriteIds = emptySet(), onFavoriteToggle = {},
                    onSearchTabClick = {}, onTasteTabClick = {}, onMyTabClick = {}
                )
            }
        }
        fun status(): String = compose.onNodeWithTag("highlight_playback_state")
            .fetchSemanticsNode().config[SemanticsProperties.StateDescription]
        compose.waitUntil(30_000) { status().contains("준비 완료") }
        compose.onNodeWithTag("highlight_toggle").performClick()
        compose.waitUntil(20_000) { status() == "재생 중" }
        compose.waitUntil(10_000) { mediaPlaying() }
        compose.runOnIdle { selectedWork.value = "composition_1163" }
        compose.onNodeWithTag("youtube_player").assertDoesNotExist()
        compose.waitUntil(10_000) { !mediaPlaying() }
        compose.runOnIdle { selectedWork.value = "composition_655" }
        compose.waitUntil(30_000) { status().contains("준비 완료") }
        var resumedUnexpectedly = false
        val observationStart = SystemClock.elapsedRealtime()
        compose.waitUntil(4_000) {
            resumedUnexpectedly = resumedUnexpectedly || status() == "재생 중" || mediaPlaying()
            SystemClock.elapsedRealtime() - observationStart >= 2_000
        }
        assertFalse("Changing works must not resume the previous video", resumedUnexpectedly)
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
                        workId = "composition_655",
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

        Espresso.pressBack()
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
