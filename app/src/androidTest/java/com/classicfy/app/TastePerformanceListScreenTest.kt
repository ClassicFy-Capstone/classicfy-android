package com.classicfy.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onParent
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.material3.Text
import androidx.test.platform.app.InstrumentationRegistry
import com.classicfy.app.data.atepp.AteppCatalogAssets
import com.classicfy.app.ui.component.YouTubePlayerController
import com.classicfy.app.ui.screen.performance.AteppServiceCatalog
import com.classicfy.app.ui.screen.performance.mockTastePerformances
import com.classicfy.app.ui.screen.taste.TastePerformanceListScreen
import com.classicfy.app.ui.taste.TasteSessionState
import com.classicfy.app.ui.theme.ClassicFyTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class TastePerformanceListScreenTest {
    @get:Rule val compose = createComposeRule()

    @Test fun favoriteRowShortensComposerButKeepsFullNameSearch() {
        val performance = mockTastePerformances(setOf("bach_goldberg_0")).first()
            .copy(composer = "Johann Sebastian Bach", work = "Goldberg Variations")
        compose.setContent {
            ClassicFyTheme {
                TastePerformanceListScreen(
                    performances = listOf(performance), addedAtById = emptyMap(),
                    onRemoveFavorite = {}, onRestoreFavorite = {},
                    onSearchTabClick = {}, onTasteTabClick = {}, onMyTabClick = {}
                )
            }
        }
        compose.onNodeWithText("Bach: Goldberg Variations").assertIsDisplayed()
        compose.onNodeWithTag("taste_search").performTextInput("Johann Sebastian Bach")
        compose.onNodeWithText("Bach: Goldberg Variations").assertIsDisplayed()
    }

    @Test fun onlySavedFavoritesAppearAndCanBeRemoved() {
        val session = TasteSessionState()
        session.addFavorite("bach_goldberg_0")
        compose.setContent {
            ClassicFyTheme {
                TastePerformanceListScreen(
                    performances = mockTastePerformances(session.favoritePerformanceIds),
                    addedAtById = session.favoriteAddedAtById,
                    onRemoveFavorite = session::removeFavorite,
                    onRestoreFavorite = session::restoreFavorite,
                    onSearchTabClick = {},
                    onTasteTabClick = {},
                    onMyTabClick = {}
                )
            }
        }
        compose.onNodeWithText("찜한 연주 1개").assertIsDisplayed()
        compose.onAllNodesWithText("개발용 예시 · 실제 찜 아님").assertCountEquals(0)
        compose.onAllNodesWithText("내 연주 취향 분석").assertCountEquals(0)
        compose.onAllNodesWithContentDescription("취향 연주로 돌아가기").assertCountEquals(0)
        compose.runOnIdle { assertEquals(setOf("bach_goldberg_0"), session.favoritePerformanceIds) }
        compose.onAllNodesWithContentDescription("좋아하는 연주 표시 해제")[0].performClick()
        compose.runOnIdle {
            assertTrue(session.favoritePerformanceIds.isEmpty())
        }
        compose.onNodeWithText("찜한 연주 0개").assertIsDisplayed()
        compose.onAllNodesWithText("글렌 굴드").assertCountEquals(0)
    }

    @Test fun searchDoesNotShowMockExamplesWhenNoFavoritesExist() {
        val session = TasteSessionState()
        compose.setContent {
            ClassicFyTheme {
                TastePerformanceListScreen(
                    performances = emptyList(),
                    addedAtById = emptyMap(),
                    onRemoveFavorite = {},
                    onRestoreFavorite = {},
                    onSearchTabClick = {},
                    onTasteTabClick = {},
                    onMyTabClick = {}
                )
            }
        }
        compose.onNodeWithTag("taste_search").performTextInput("모차르트")
        compose.onAllNodesWithText("카를 뵘").assertCountEquals(0)
        compose.onAllNodesWithText("글렌 굴드").assertCountEquals(0)
        compose.runOnIdle { assertTrue(session.favoritePerformanceIds.isEmpty()) }
    }

    @Test fun rowAccordionKeepsOneExpandedAndFavoriteButtonsStayIndependent() {
        val firstId = "bach_goldberg_0"
        val secondId = "bach_goldberg_1"
        val session = TasteSessionState(favoriteIds = setOf(firstId, secondId))
        compose.setContent {
            ClassicFyTheme {
                TastePerformanceListScreen(
                    performances = mockTastePerformances(session.favoritePerformanceIds),
                    addedAtById = session.favoriteAddedAtById,
                    onRemoveFavorite = session::removeFavorite,
                    onRestoreFavorite = session::restoreFavorite,
                    onSearchTabClick = {}, onTasteTabClick = {}, onMyTabClick = {}
                )
            }
        }
        compose.onNodeWithTag("taste_expanded_$firstId").assertDoesNotExist()
        compose.onNodeWithTag("taste_expanded_$secondId").assertDoesNotExist()
        assertEquals(listOf("연주 펼치기"), compose.onNodeWithTag("taste_chevron_$firstId", useUnmergedTree = true)
            .fetchSemanticsNode().config[SemanticsProperties.ContentDescription])
        compose.onNodeWithTag("taste_row_$firstId").performClick()
        compose.onNodeWithTag("taste_expanded_$firstId").assertExists()
        assertEquals(listOf("연주 접기"), compose.onNodeWithTag("taste_chevron_$firstId", useUnmergedTree = true)
            .fetchSemanticsNode().config[SemanticsProperties.ContentDescription])
        compose.onNodeWithText("현재 이 연주는 재생할 수 없습니다.").assertExists()
        compose.onNodeWithTag("taste_row_$secondId").performClick()
        compose.onNodeWithTag("taste_expanded_$firstId").assertDoesNotExist()
        compose.onNodeWithTag("taste_expanded_$secondId").assertExists()
        compose.onNodeWithTag("taste_row_$secondId").performClick()
        compose.onNodeWithTag("taste_expanded_$secondId").assertDoesNotExist()

        compose.onNodeWithTag("taste_row_$firstId").performClick()
        compose.onNodeWithTag("taste_remove_$secondId").performClick()
        compose.onNodeWithTag("taste_expanded_$firstId").assertExists()
        compose.onNodeWithText("되돌리기").performClick()
        compose.onNodeWithTag("taste_row_$secondId").assertExists()
        compose.onNodeWithTag("taste_remove_$firstId").performClick()
        compose.onNodeWithText("확인").performClick()
        compose.onNodeWithTag("taste_expanded_$firstId").assertDoesNotExist()
        compose.onNodeWithTag("taste_row_$secondId").assertExists()
        compose.runOnIdle { assertEquals(setOf(secondId), session.favoritePerformanceIds) }
    }

    @Test fun removalNoticeClosesWhenAFailedUnlikeIsRolledBack() {
        val id = "bach_goldberg_0"
        val session = TasteSessionState(favoriteIds = setOf(id))
        compose.setContent {
            ClassicFyTheme {
                TastePerformanceListScreen(
                    performances = mockTastePerformances(session.favoritePerformanceIds),
                    addedAtById = session.favoriteAddedAtById,
                    onRemoveFavorite = { session.beginLikeChange(it, false) },
                    onRestoreFavorite = { session.beginLikeChange(it, true) },
                    onSearchTabClick = {}, onTasteTabClick = {}, onMyTabClick = {}
                )
            }
        }
        // Server failure: the optimistic removal is rolled back and the notice must not stay.
        compose.onNodeWithTag("taste_remove_$id").performClick()
        compose.onNodeWithText("취향 연주에서 제외했어요").assertIsDisplayed()
        compose.runOnIdle { session.finishLikeChange(id, null) }
        compose.onNodeWithText("취향 연주에서 제외했어요").assertDoesNotExist()
        compose.onNodeWithTag("taste_row_$id").assertExists()

        // Server success: the notice stays and undo still works.
        compose.onNodeWithTag("taste_remove_$id").performClick()
        compose.runOnIdle {
            session.finishLikeChange(id, com.classicfy.app.data.remote.dto.LikeMutationDto(id, false, true, null))
        }
        compose.onNodeWithText("취향 연주에서 제외했어요").assertIsDisplayed()
        compose.onNodeWithText("되돌리기").performClick()
        compose.onNodeWithTag("taste_row_$id").assertExists()
        compose.onNodeWithText("취향 연주에서 제외했어요").assertDoesNotExist()
    }

    @Test fun narrowLayoutWithLargeFontKeepsTheAccordionUsable() {
        val id = "bach_goldberg_0"
        val deviceDensity = compose.density.density
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(deviceDensity, 1.5f)) {
                ClassicFyTheme {
                    Box(Modifier.width(320.dp).height(640.dp)) {
                        TastePerformanceListScreen(
                            performances = mockTastePerformances(setOf(id)), addedAtById = emptyMap(),
                            onRemoveFavorite = {}, onRestoreFavorite = {},
                            onSearchTabClick = {}, onTasteTabClick = {}, onMyTabClick = {}
                        )
                    }
                }
            }
        }
        val searchTouch = compose.onNodeWithTag("taste_search")
            .getUnclippedBoundsInRoot()
        val searchVisual = compose.onNodeWithTag("taste_search_visual", useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
        assertEquals(48f, (searchTouch.bottom - searchTouch.top).value, 0.5f)
        assertEquals(38f, (searchVisual.bottom - searchVisual.top).value, 0.5f)
        val countSort = compose.onNodeWithTag("taste_count_sort_row")
            .fetchSemanticsNode().boundsInRoot
        val firstRow = compose.onNodeWithTag("taste_row_$id")
            .fetchSemanticsNode().boundsInRoot
        val searchBounds = compose.onNodeWithTag("taste_search")
            .fetchSemanticsNode().boundsInRoot
        assertEquals(4f, (countSort.top - searchBounds.bottom) / deviceDensity, 1f)
        assertEquals(4f, (firstRow.top - countSort.bottom) / deviceDensity, 1f)
        compose.onNodeWithTag("taste_row_$id").assertIsDisplayed().performClick()
        compose.onNodeWithTag("taste_expanded_$id").assertExists()
        compose.onNodeWithTag("taste_remove_$id").assertIsDisplayed()
        compose.onNodeWithTag("taste_row_$id").performClick()
        compose.onNodeWithTag("taste_expanded_$id").assertDoesNotExist()
    }

    @Test fun searchHidesExpandedRowAndSortKeepsVisibleExpandedRow() {
        val ids = setOf("bach_goldberg_0", "bach_goldberg_1")
        val performances = mockTastePerformances(ids)
        compose.setContent {
            ClassicFyTheme {
                TastePerformanceListScreen(
                    performances = performances, addedAtById = emptyMap(),
                    onRemoveFavorite = {}, onRestoreFavorite = {},
                    onSearchTabClick = {}, onTasteTabClick = {}, onMyTabClick = {}
                )
            }
        }
        compose.onNodeWithTag("taste_row_bach_goldberg_0").performClick()
        compose.onNodeWithTag("taste_expanded_bach_goldberg_0").assertExists()
        compose.onNodeWithTag("taste_search").performTextInput("안드라스")
        compose.onNodeWithTag("taste_expanded_bach_goldberg_0").assertDoesNotExist()
        compose.onNodeWithTag("taste_search").performTextClearance()
        compose.onNodeWithTag("taste_row_bach_goldberg_0").performClick()
        compose.onNodeWithText("최근 추가순").performClick()
        compose.onNodeWithText("작곡가명").performClick()
        compose.onNodeWithText("가나다순").performClick()
        compose.onNodeWithTag("taste_expanded_bach_goldberg_0").assertExists()
    }

    @Test fun sortSheetHeadingsUseCompactTypeWithoutRemovingOptions() {
        compose.setContent {
            ClassicFyTheme {
                TastePerformanceListScreen(
                    performances = mockTastePerformances(setOf("bach_goldberg_0")),
                    addedAtById = emptyMap(), onRemoveFavorite = {}, onRestoreFavorite = {},
                    onSearchTabClick = {}, onTasteTabClick = {}, onMyTabClick = {}
                )
            }
        }
        compose.onNodeWithText("최근 추가순").performClick()
        for (heading in listOf("정렬 기준", "정렬 방향")) {
            val results = mutableListOf<TextLayoutResult>()
            compose.onNodeWithText(heading)
                .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
            assertEquals(14.sp, results.single().layoutInput.style.fontSize)
        }
        for (option in listOf("추가한 날짜", "작곡가명", "작품명", "오래된 추가순")) {
            val node = compose.onNodeWithText(option).assertIsDisplayed()
            val results = mutableListOf<TextLayoutResult>()
            node.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
            assertEquals(13.sp, results.single().layoutInput.style.fontSize)
            val row = node.onParent().getUnclippedBoundsInRoot()
            assertTrue(row.bottom - row.top >= 48.dp)
        }
    }

    @Test fun serviceFavoriteUsesItsOwnVideoAndNeverShowsHighlightControls() {
        val source = AteppCatalogAssets.load(InstrumentationRegistry.getInstrumentation().targetContext)
        val service = AteppServiceCatalog(source)
        val firstId = "performance_3104"
        val secondId = "performance_3106"
        val performances = listOf(firstId, secondId).map { id ->
            requireNotNull(service.performanceByAndroidId(id))
        }
        listOf(firstId, secondId).forEach { id ->
            assertEquals(source.performanceByAndroidId(id)?.youtube?.videoId,
                service.metadataFor(id)?.videoId)
        }
        compose.setContent {
            ClassicFyTheme {
                TastePerformanceListScreen(
                    performances = performances, addedAtById = emptyMap(),
                    onRemoveFavorite = {}, onRestoreFavorite = {},
                    onSearchTabClick = {}, onTasteTabClick = {}, onMyTabClick = {},
                    videoIdForPerformance = { service.metadataFor(it)?.videoId }
                )
            }
        }
        compose.onNodeWithTag("taste_row_$firstId").performClick()
        compose.onNodeWithTag("taste_full_player_$firstId").assertExists()
        compose.onNodeWithTag("taste_full_${firstId}_seek").assertExists()
        compose.onNodeWithTag("taste_full_${firstId}_time").assertExists()
        compose.onAllNodesWithText(performances.first().performer).assertCountEquals(1)
        compose.onNodeWithTag("highlight_toggle").assertDoesNotExist()
        compose.onNodeWithTag("highlight_seek").assertDoesNotExist()
        compose.onNodeWithTag("taste_row_$secondId").performClick()
        compose.onNodeWithTag("taste_full_player_$firstId").assertDoesNotExist()
        compose.onNodeWithTag("taste_full_${firstId}_seek").assertDoesNotExist()
        compose.onNodeWithTag("taste_full_player_$secondId").assertExists()
        compose.onNodeWithTag("taste_full_${secondId}_seek").assertExists()
        compose.onNodeWithTag("taste_row_$secondId").performClick()
        compose.onNodeWithTag("taste_full_player_$secondId").assertDoesNotExist()
        compose.onNodeWithTag("taste_full_${secondId}_seek").assertDoesNotExist()
    }

    @Test fun originalYouTubeVideoStartsAtZeroAndPlaysPastTheHighlightEnd() {
        val source = AteppCatalogAssets.load(InstrumentationRegistry.getInstrumentation().targetContext)
        val service = AteppServiceCatalog(source)
        val id = "performance_3104"
        val performance = requireNotNull(service.performanceByAndroidId(id))
        val highlight = requireNotNull(service.metadataFor(id))
        val highlightStart = requireNotNull(highlight.startSeconds)
        val highlightEnd = requireNotNull(highlight.endSeconds)
        var playingController: YouTubePlayerController? = null
        compose.setContent {
            ClassicFyTheme {
                TastePerformanceListScreen(
                    performances = listOf(performance), addedAtById = emptyMap(),
                    onRemoveFavorite = {}, onRestoreFavorite = {},
                    onSearchTabClick = {}, onTasteTabClick = {}, onMyTabClick = {},
                    videoIdForPerformance = { service.metadataFor(it)?.videoId },
                    onVideoPlaybackStarted = { playingController = it }
                )
            }
        }
        compose.onNodeWithTag("taste_row_$id").performClick()
        compose.onNodeWithTag("taste_full_${id}_seek").assertExists()
        compose.onAllNodesWithText(performance.performer).assertCountEquals(1)
        fun status(): String = compose.onNodeWithTag("taste_full_player_$id")
            .fetchSemanticsNode().config[SemanticsProperties.StateDescription]
        compose.waitUntil(35_000) { status().contains("준비 완료") }
        assertFalse("Opening the accordion must not autoplay", playingController?.isPlaying == true)
        compose.onNodeWithTag("taste_full_${id}_toggle").performClick()
        compose.waitUntil(30_000) { playingController?.isPlaying == true }
        val controller = requireNotNull(playingController)
        assertTrue("Full video must start before the highlight at $highlightStart",
            controller.currentTimeSeconds.toDouble() < highlightStart - 2)
        compose.waitUntil(10_000) { controller.durationSeconds > highlightEnd }
        compose.onNodeWithTag("taste_full_${id}_seek").assertIsEnabled()
        val timeText = compose.onNodeWithTag("taste_full_${id}_time")
            .fetchSemanticsNode().config[SemanticsProperties.Text]
            .joinToString("") { it.text }
        assertTrue("Player duration must be shown: $timeText", timeText.contains(" / "))
        assertFalse("Player duration must come from IFrame: $timeText", timeText.contains("--:--"))
        compose.waitUntil(65_000) {
            controller.currentTimeSeconds.toDouble() > highlightEnd + 1
        }
        assertTrue("Full video must keep playing past the highlight end", controller.isPlaying)
        val seek = compose.onNodeWithTag("taste_full_${id}_seek")
        seek.performScrollTo()
        seek.assertIsEnabled()
        seek.performSemanticsAction(SemanticsActions.SetProgress) { it(0f) }
        compose.waitUntil(15_000) {
            controller.currentTimeSeconds.toDouble() < highlightStart - 2
        }
        seek.performSemanticsAction(SemanticsActions.SetProgress) { it(.9f) }
        compose.waitUntil(15_000) {
            controller.currentTimeSeconds > controller.durationSeconds * .7f
        }
        assertTrue("Seeking within the full video must preserve playback", controller.isPlaying)
        compose.onNodeWithTag("taste_full_${id}_toggle").performClick()
        compose.waitUntil(10_000) { !controller.isPlaying }
        val pausedAt = controller.currentTimeSeconds
        compose.onNodeWithTag("taste_full_${id}_toggle").performClick()
        compose.waitUntil(10_000) { controller.isPlaying }
        assertTrue("Resume must keep the paused position",
            controller.currentTimeSeconds >= pausedAt - 2f)
        compose.onNodeWithTag("taste_row_$id").performClick()
        compose.onNodeWithTag("taste_full_player_$id").assertDoesNotExist()
    }

    @Test fun fullVideoControlsFit320dpWithLargeFont() {
        val performance = mockTastePerformances(setOf("bach_goldberg_0")).first()
        val density = compose.density.density
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(density, 1.5f)) {
                ClassicFyTheme {
                    Box(Modifier.width(320.dp).height(700.dp)) {
                        TastePerformanceListScreen(
                            performances = listOf(performance), addedAtById = emptyMap(),
                            onRemoveFavorite = {}, onRestoreFavorite = {},
                            onSearchTabClick = {}, onTasteTabClick = {}, onMyTabClick = {},
                            videoIdForPerformance = { "-w2XgZpMMwc" }
                        )
                    }
                }
            }
        }
        compose.onNodeWithTag("taste_row_${performance.id}").performClick()
        val prefix = "taste_full_${performance.id}"
        compose.onNodeWithTag("${prefix}_seek").performScrollTo()
        val row = compose.onNodeWithTag("${prefix}_playback_state")
            .fetchSemanticsNode().boundsInRoot
        val toggleNode = compose.onNodeWithTag("${prefix}_toggle")
            .fetchSemanticsNode()
        val seekNode = compose.onNodeWithTag("${prefix}_seek")
            .fetchSemanticsNode()
        val timeNode = compose.onNodeWithTag("${prefix}_time")
            .fetchSemanticsNode()
        val toggle = toggleNode.boundsInRoot
        val seek = seekNode.boundsInRoot
        val time = timeNode.boundsInRoot
        assertTrue("toggle=$toggle seek=$seek time=$time row=$row",
            toggle.right <= seek.left + 1f)
        assertTrue("toggle=$toggle seek=$seek time=$time row=$row",
            seek.right <= time.left + 1f)
        assertTrue("toggle=$toggle seek=$seek time=$time row=$row",
            time.right <= row.right + 1f)
        assertTrue("toggle touch=${toggleNode.touchBoundsInRoot}",
            toggleNode.touchBoundsInRoot.width / density >= 47.5f)
        assertTrue("seek touch=${seekNode.touchBoundsInRoot}",
            toggleNode.touchBoundsInRoot.right <= seekNode.touchBoundsInRoot.left + 1f)
        val textResults = mutableListOf<TextLayoutResult>()
        compose.onNodeWithTag("${prefix}_time")
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(textResults) }
        val timeLayout = textResults.single()
        assertTrue("time glyph right=${timeLayout.getLineRight(0)} width=${timeLayout.size.width}",
            timeLayout.getLineRight(0) <= timeLayout.size.width + 0.5f)
        assertEquals(timeLayout.layoutInput.text.length,
            timeLayout.getLineEnd(0, visibleEnd = true))
        assertEquals(11.sp, timeLayout.layoutInput.style.fontSize)
    }

    @Test fun switchingFavoritesAndLeavingTasteStopThePlayingVideo() {
        val source = AteppCatalogAssets.load(InstrumentationRegistry.getInstrumentation().targetContext)
        val service = AteppServiceCatalog(source)
        val firstId = "performance_3104"
        val secondId = "performance_3106"
        val performances = listOf(firstId, secondId).map { id ->
            requireNotNull(service.performanceByAndroidId(id))
        }
        var showingTaste by mutableStateOf(true)
        var playingController: YouTubePlayerController? = null
        compose.setContent {
            ClassicFyTheme {
                if (showingTaste) TastePerformanceListScreen(
                    performances = performances, addedAtById = emptyMap(),
                    onRemoveFavorite = {}, onRestoreFavorite = {},
                    onSearchTabClick = {}, onTasteTabClick = {},
                    onMyTabClick = { showingTaste = false },
                    videoIdForPerformance = { service.metadataFor(it)?.videoId },
                    onVideoPlaybackStarted = { playingController = it }
                ) else Text("MY screen")
            }
        }
        fun ready(id: String): Boolean = compose.onNodeWithTag("taste_full_player_$id")
            .fetchSemanticsNode().config[SemanticsProperties.StateDescription]
            .contains("준비 완료")

        compose.onNodeWithTag("taste_row_$firstId").performClick()
        compose.waitUntil(35_000) { ready(firstId) }
        compose.onNodeWithTag("taste_full_${firstId}_toggle").performClick()
        compose.waitUntil(30_000) { playingController?.isPlaying == true }
        val oldController = requireNotNull(playingController)
        compose.onNodeWithTag("taste_row_$secondId").performClick()
        compose.onNodeWithTag("taste_full_player_$firstId").assertDoesNotExist()
        compose.onNodeWithTag("taste_full_player_$secondId").assertExists()
        compose.waitUntil(10_000) { !oldController.isPlaying }

        compose.onNodeWithTag("taste_row_$firstId").performClick()
        compose.waitUntil(35_000) { ready(firstId) }
        playingController = null
        compose.onNodeWithTag("taste_full_${firstId}_toggle").performClick()
        compose.waitUntil(30_000) { playingController?.isPlaying == true }
        val reopenedController = requireNotNull(playingController)
        compose.onNodeWithText("MY").performClick()
        compose.onNodeWithText("MY screen").assertExists()
        compose.waitUntil(10_000) { !reopenedController.isPlaying }
    }
}
