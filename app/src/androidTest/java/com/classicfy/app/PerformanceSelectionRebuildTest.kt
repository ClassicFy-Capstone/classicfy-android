package com.classicfy.app

import android.graphics.Bitmap
import android.animation.ValueAnimator
import android.util.Log
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.Density
import androidx.test.platform.app.InstrumentationRegistry
import com.classicfy.app.data.atepp.AteppCatalogAssets
import com.classicfy.app.ui.audio.PlaybackController
import com.classicfy.app.ui.navigation.ClassicFyBottomBar
import com.classicfy.app.ui.navigation.ClassicFyBottomDestination
import com.classicfy.app.ui.screen.performance.AteppServiceCatalog
import com.classicfy.app.ui.screen.performance.AlbumMarqueeOffset
import com.classicfy.app.ui.screen.performance.AlbumMarqueeOverflow
import com.classicfy.app.ui.screen.performance.PerformanceSelectionScreen
import com.classicfy.app.ui.screen.performance.PerformanceScreenSnapshot
import com.classicfy.app.ui.screen.performance.RecommendationSort
import com.classicfy.app.ui.screen.search.mockWorks
import com.classicfy.app.ui.taste.TasteEraGroup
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
        if (screenshot == null) {
            Log.w("PerformanceSelectionRebuildTest", "Optional screenshot unavailable: $name")
            return
        }
        val file = File(instrumentation.targetContext.getExternalFilesDir(null), name)
        FileOutputStream(file).use { screenshot.compress(Bitmap.CompressFormat.PNG, 100, it) }
        screenshot.recycle()
    }

    @Test fun measurePerformanceTabAndBottomBar() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val playback = PlaybackController(context)
        compose.setContent {
            ClassicFyTheme {
                PerformanceSelectionScreen(
                    workId = "bach_goldberg", playbackController = playback,
                    onBackClick = {}, onWorkClick = {}, onDirectPlay = {},
                    favoriteIds = emptySet(), onFavoriteToggle = {},
                    onSearchTabClick = {}, onTasteTabClick = {}, onMyTabClick = {}
                )
            }
        }
        val density = compose.density.density
        compose.onNodeWithTag("performance_work_header")
            .assertTextEquals("바흐: 골드베르크 변주곡")
        val workTitleLayout = mutableListOf<TextLayoutResult>()
        compose.onNodeWithTag("performance_work_header")
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(workTitleLayout) }
        val sectionTitleLayout = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText("연주 목록")
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(sectionTitleLayout) }
        val workTitleSize = workTitleLayout.single().layoutInput.style.fontSize
        val sectionTitleSize = sectionTitleLayout.single().layoutInput.style.fontSize
        assertEquals(14.sp, workTitleSize)
        assertEquals(18.sp, sectionTitleSize)
        val workTitleTop = compose.onNodeWithTag("performance_work_header")
            .fetchSemanticsNode().boundsInRoot.top / density
        assertEquals(22f, workTitleTop, 1f)
        compose.onNodeWithTag("previous_work_button").assertIsNotEnabled()
        compose.onAllNodesWithContentDescription("뒤로가기").assertCountEquals(0)
        compose.onAllNodes(hasSetTextAction()).assertCountEquals(0)
        compose.onNodeWithTag("performance_header_divider").assertDoesNotExist()
        val headerBackground = compose.onNodeWithTag("performance_work_header_background")
            .fetchSemanticsNode().boundsInRoot
        val sectionTitle = compose.onNodeWithText("연주 목록")
            .fetchSemanticsNode().boundsInRoot
        val tabsDivider = compose.onNodeWithTag("performance_tabs_divider")
            .fetchSemanticsNode().boundsInRoot
        assertEquals(10f, (sectionTitle.top - headerBackground.bottom) / density, 1f)
        assertEquals(1f, tabsDivider.height / density, 1f)
        assertEquals(24f, (tabsDivider.left - headerBackground.left) / density, 1f)
        assertEquals(24f, (headerBackground.right - tabsDivider.right) / density, 1f)
        assertTrue(tabsDivider.top > compose.onNodeWithText("전체 보기")
            .fetchSemanticsNode().boundsInRoot.bottom)
        fun height(tag: String) = compose.onNodeWithTag(tag, useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot.height / density
        for (label in listOf("내 스타일 1", "내 스타일 2", "다른 스타일 1", "다른 스타일 2", "전체 보기")) {
            compose.onNodeWithTag("selection_tab_visual_$label", useUnmergedTree = true)
                .performScrollTo()
            assertEquals("$label visual border", 28f,
                height("selection_tab_visual_$label"), 1f)
            val touch = height("selection_tab_touch_$label")
            assertTrue("$label touch area=$touch density=$density",
                touch + 1f / density >= 48f)
        }
        assertEquals(60f, height("bottom_bar_content"), 1f)
        for (label in listOf("홈", "취향", "MY")) {
            val touch = height("bottom_destination_$label")
            assertTrue("$label bottom touch area=$touch", touch + 1f / density >= 48f)
        }
        Log.i("ClassicFyMetrics", "after mock tab_visual=${height("selection_tab_visual_전체 보기")} " +
            "tab_touch=${height("selection_tab_touch_전체 보기")} " +
            "bottom_bar=${height("bottom_bar_content")}")
        compose.runOnIdle { playback.release() }
    }

    private fun assertLongWorkTitle(widthDp: Int, fontScale: Float) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val playback = PlaybackController(context)
        val longWork = mockWorks.first().copy(title =
            "바흐: 골드베르크 변주곡 아리아와 서른 개의 변주를 포함한 매우 긴 작품명 " +
                "연주 화면에서 두 줄 말줄임표가 필요한 긴 제목과 추가 설명을 포함한 작품 " +
                "이 텍스트는 일반 화면에서도 두 줄보다 길어져야 합니다")
        val density = compose.density.density
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(density, fontScale)) {
                ClassicFyTheme {
                    Box(Modifier.width(widthDp.dp).height(700.dp)
                        .testTag("test_work_container")) {
                        PerformanceSelectionScreen(
                            workId = longWork.id, works = listOf(longWork),
                            playbackController = playback,
                            onBackClick = {}, onWorkClick = {}, onDirectPlay = {},
                            favoriteIds = emptySet(), onFavoriteToggle = {},
                            onSearchTabClick = {}, onTasteTabClick = {}, onMyTabClick = {},
                            modifier = Modifier.statusBarsPadding()
                        )
                    }
                }
            }
        }
        val title = compose.onNodeWithTag("performance_work_header")
        title.assertTextEquals(longWork.title)
        val layoutResults = mutableListOf<TextLayoutResult>()
        title.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layoutResults) }
        val layout = layoutResults.single()
        assertEquals(14.sp, layout.layoutInput.style.fontSize)
        assertEquals(2, layout.lineCount)
        assertTrue("Long title must end with an ellipsis", layout.isLineEllipsized(1))
        val titleBounds = title.fetchSemanticsNode().boundsInRoot
        val headerBackground = compose.onNodeWithTag("performance_work_header_background")
            .fetchSemanticsNode().boundsInRoot
        val container = compose.onNodeWithTag("test_work_container")
            .fetchSemanticsNode().boundsInRoot
        compose.onNodeWithTag("performance_header_divider").assertDoesNotExist()
        val sectionTitle = compose.onNodeWithText("연주 목록")
            .fetchSemanticsNode().boundsInRoot
        assertTrue("Header must have positive height", headerBackground.height > 0f)
        assertTrue("Title must start inside the header", titleBounds.top >= headerBackground.top)
        assertEquals(22f, (titleBounds.top - headerBackground.top) / density, 1f)
        assertEquals(container.left, headerBackground.left, 1f)
        assertEquals(container.right, headerBackground.right, 1f)
        assertTrue(titleBounds.left >= headerBackground.left + 24f * density - 1f)
        assertTrue(titleBounds.right <= headerBackground.right - 24f * density + 1f)
        assertTrue(titleBounds.bottom < headerBackground.bottom)
        assertEquals(10f, (sectionTitle.top - headerBackground.bottom) / density, 1f)
        compose.runOnIdle { playback.release() }
    }

    @Test fun longWorkTitleUsesTwoLinesOnPixel9() = assertLongWorkTitle(412, 1f)

    @Test fun longWorkTitleUsesTwoLinesOnPixel9LargeFont() = assertLongWorkTitle(412, 1.5f)

    @Test fun longWorkTitleUsesTwoLinesAt320dp() = assertLongWorkTitle(320, 1f)

    @Test fun longWorkTitleUsesTwoLinesAt320dpLargeFont() = assertLongWorkTitle(320, 1.5f)

    @Test fun bottomBarDestinationsKeepTheirClickCallbacks() {
        val clicks = mutableListOf<String>()
        compose.setContent {
            ClassicFyTheme {
                ClassicFyBottomBar(
                    activeDestination = ClassicFyBottomDestination.SEARCH,
                    onSearchClick = { clicks += "search" },
                    onTasteClick = { clicks += "favorites" },
                    onMyClick = { clicks += "my" }
                )
            }
        }
        compose.onNodeWithTag("bottom_destination_홈").assertIsSelected().performClick()
        compose.onNodeWithText("검색").assertDoesNotExist()
        compose.onNodeWithTag("bottom_destination_취향").performClick()
        compose.onNodeWithTag("bottom_destination_MY").performClick()
        compose.runOnIdle { assertEquals(listOf("search", "favorites", "my"), clicks) }
    }

    @Test fun bottomBarLabelsStaySeparateAt320dpAndLargeFont() {
        val deviceDensity = compose.density.density
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(deviceDensity, fontScale = 1.5f)) {
                ClassicFyTheme {
                    ClassicFyBottomBar(
                        activeDestination = ClassicFyBottomDestination.SEARCH,
                        onSearchClick = {}, onTasteClick = {}, onMyClick = {},
                        modifier = Modifier.width(320.dp)
                    )
                }
            }
        }
        val labels = listOf("홈", "취향", "MY")
        val touches = labels.map { label ->
            compose.onNodeWithText(label).assertIsDisplayed()
            compose.onNodeWithTag("bottom_destination_$label")
                .fetchSemanticsNode().boundsInRoot
        }
        val textBounds = labels.map { label ->
            compose.onNodeWithText(label, useUnmergedTree = true)
                .fetchSemanticsNode().boundsInRoot
        }
        assertEquals(60f, compose.onNodeWithTag("bottom_bar_content")
            .fetchSemanticsNode().boundsInRoot.height / deviceDensity, 1f)
        touches.forEach { assertTrue(it.width / deviceDensity >= 48f) }
        textBounds.forEachIndexed { index, bounds ->
            assertTrue(bounds.left >= touches[index].left && bounds.right <= touches[index].right)
        }
        assertTrue(textBounds[0].right < textBounds[1].left)
        assertTrue(textBounds[1].right < textBounds[2].left)
    }

    @Test fun previousAndNextKeepSeparateTouchAreasAtLargeFontAndNarrowWidth() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val playback = PlaybackController(context)
        val deviceDensity = compose.density.density
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(deviceDensity, fontScale = 1.5f)) {
                ClassicFyTheme {
                    Box(Modifier.width(320.dp).fillMaxHeight()) {
                        PerformanceSelectionScreen(
                            workId = "bach_goldberg", playbackController = playback,
                            onBackClick = {}, onWorkClick = {}, onDirectPlay = {},
                            favoriteIds = emptySet(), onFavoriteToggle = {},
                            onSearchTabClick = {}, onTasteTabClick = {}, onMyTabClick = {},
                            canGoPrevious = true, onPreviousWorkClick = {}
                        )
                    }
                }
            }
        }
        val previous = compose.onNodeWithTag("previous_work_button")
            .fetchSemanticsNode().boundsInRoot
        val next = compose.onNodeWithTag("next_work_button")
            .fetchSemanticsNode().boundsInRoot
        assertTrue(previous.right < next.left)
        assertTrue(previous.height / deviceDensity >= 48f)
        assertTrue(next.height / deviceDensity >= 48f)
        compose.onNodeWithText("이전 작품으로 넘어가기").assertIsDisplayed()
        compose.onNodeWithText("다음 작품으로 넘어가기").assertIsDisplayed()
        compose.runOnIdle { playback.release() }
    }

    @Test fun mockSortDirectionRestoresFromWorkSnapshot() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val playback = PlaybackController(context)
        compose.setContent {
            ClassicFyTheme {
                PerformanceSelectionScreen(
                    workId = "bach_goldberg", playbackController = playback,
                    onBackClick = {}, onWorkClick = {}, onDirectPlay = {},
                    favoriteIds = emptySet(), onFavoriteToggle = {},
                    onSearchTabClick = {}, onTasteTabClick = {}, onMyTabClick = {},
                    restoredState = PerformanceScreenSnapshot(
                        allMode = true, sort = RecommendationSort.FAR)
                )
            }
        }
        compose.onNodeWithText("내 스타일과 먼 순", substring = true).assertExists()
        compose.runOnIdle { playback.release() }
    }

    @Test fun serviceTabsHaveCompactBordersAndFullTouchAreas() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val service = AteppServiceCatalog(AteppCatalogAssets.load(context))
        val playback = PlaybackController(context)
        compose.setContent {
            ClassicFyTheme {
                PerformanceSelectionScreen(
                    workId = "composition_1067", works = service.works,
                    serviceCatalog = service, serviceOnly = true,
                    playbackController = playback,
                    onBackClick = {}, onWorkClick = {}, onDirectPlay = {},
                    favoriteIds = emptySet(), onFavoriteToggle = {},
                    onSearchTabClick = {}, onTasteTabClick = {}, onMyTabClick = {}
                )
            }
        }
        val density = compose.density.density
        val selectedTabLayout = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText("내 스타일 1", useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(selectedTabLayout) }
        val workHeaderLayout = mutableListOf<TextLayoutResult>()
        compose.onNodeWithTag("performance_work_header")
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(workHeaderLayout) }
        assertEquals(12.sp, selectedTabLayout.single().layoutInput.style.fontSize)
        assertEquals(14.sp, workHeaderLayout.single().layoutInput.style.fontSize)
        assertEquals(16f, compose.onNodeWithTag("performance_work_header")
            .fetchSemanticsNode().boundsInRoot.top / density, 1f)
        for (label in listOf("내 스타일 1", "내 스타일 2", "다른 스타일 1",
            "다른 스타일 2", "전체 보기")) {
            compose.onNodeWithTag("selection_tab_touch_$label").performScrollTo()
            val visual = compose.onNodeWithTag("selection_tab_visual_$label", useUnmergedTree = true)
                .fetchSemanticsNode().boundsInRoot.height / density
            val touch = compose.onNodeWithTag("selection_tab_touch_$label", useUnmergedTree = true)
                .fetchSemanticsNode().boundsInRoot.height / density
            assertEquals("$label visual border", 28f, visual, 1f)
            assertTrue("$label touch area=$touch density=$density",
                touch + 1f / density >= 48f)
            Log.i("ClassicFyMetrics", "after service $label visual=$visual touch=$touch")
        }
        compose.onNodeWithTag("selection_tab_touch_전체 보기").performScrollTo().performClick()
        compose.onNodeWithTag("personalized_sort_control").assertIsNotEnabled()
        compose.onNodeWithText("맞춤 정렬 준비 중", useUnmergedTree = true).assertDoesNotExist()
        val sortText = compose.onNodeWithText("내 스타일과 가까운 순", useUnmergedTree = true)
            .fetchSemanticsNode().config[SemanticsProperties.Text].single()
        assertTrue(sortText.spanStyles.any {
            it.start == 0 && it.end == "내 스타일과".length &&
                it.item.fontWeight == FontWeight.Bold
        })
        assertTrue(sortText.spanStyles.any {
            it.start == "내 스타일과".length && it.end == sortText.length &&
                it.item.fontWeight == FontWeight.Normal
        })
        val sortRight = compose.onNodeWithTag("personalized_sort_control")
            .fetchSemanticsNode().boundsInRoot.right
        val screenRight = compose.onRoot().fetchSemanticsNode().boundsInRoot.right
        assertTrue("Sort control should end at the right margin",
            screenRight - sortRight <= with(compose.density) { 28.dp.toPx() })
        compose.runOnIdle { playback.release() }
    }

    @Test fun serviceAlbumAndTrackLengthAppearInBothTabsAndExpandedDetails() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val service = AteppServiceCatalog(AteppCatalogAssets.load(context))
        val album = requireNotNull(service.performanceByAndroidId("performance_4932")?.albumTitle)
        val playback = PlaybackController(context)
        compose.setContent {
            ClassicFyTheme {
                PerformanceSelectionScreen(
                    workId = "composition_1067",
                    initialPerformanceId = "performance_4932",
                    works = service.works, serviceCatalog = service, serviceOnly = true,
                    playbackController = playback,
                    onBackClick = {}, onWorkClick = {}, onDirectPlay = {},
                    favoriteIds = emptySet(), onFavoriteToggle = {},
                    onSearchTabClick = {}, onTasteTabClick = {}, onMyTabClick = {}
                )
            }
        }
        compose.onNodeWithTag("album_summary_performance_4932").assertTextEquals(album)
        compose.onNodeWithTag("track_length_performance_4932").assertTextEquals("8:16")
        compose.onNodeWithTag("album_marquee_performance_4932", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("연주자").assertExists()
        compose.onNodeWithText("앨범").assertDoesNotExist()
        compose.onNodeWithTag("selection_tab_touch_전체 보기").performScrollTo().performClick()
        val index = service.performancesFor("composition_1067")
            .indexOfFirst { it.id == "performance_4932" }
        assertTrue(index >= 0)
        compose.onNodeWithTag("atepp_performance_list").performScrollToIndex(index)
        compose.onNodeWithTag("album_summary_performance_4932", useUnmergedTree = true)
            .assertTextEquals(album)
        compose.onNodeWithTag("track_length_performance_4932", useUnmergedTree = true)
            .assertTextEquals("8:16")
        val favoriteBounds = compose.onNodeWithTag("favorite_performance_4932")
            .fetchSemanticsNode().boundsInRoot
        val expandBounds = compose.onNodeWithTag("expand_performance_4932")
            .fetchSemanticsNode().boundsInRoot
        val minTouch = with(compose.density) { 48.dp.toPx() }
        assertTrue(favoriteBounds.width + 1f >= minTouch)
        assertTrue(expandBounds.width + 1f >= minTouch)
        assertTrue("Favorite should sit immediately left of expand",
            kotlin.math.abs(expandBounds.left - favoriteBounds.right) <= 1f)
        compose.onNodeWithTag("album_summary_performance_4932", useUnmergedTree = true)
            .performClick()
        compose.onNodeWithTag("album_marquee_performance_4932", useUnmergedTree = true).assertExists()
        compose.onNodeWithTag("album_summary_performance_4932", useUnmergedTree = true)
            .assertTextEquals(album)
        compose.onNodeWithText("연주자").assertExists()
        compose.onNodeWithText("앨범").assertDoesNotExist()
        compose.onNodeWithText("원본 음반 트랙 길이 8:16").assertDoesNotExist()
        compose.onAllNodesWithTag("track_length_performance_4932", useUnmergedTree = true)
            .assertCountEquals(1)
        compose.onNodeWithTag("favorite_performance_4932").assertExists()
        compose.onNodeWithTag("youtube_player").assertExists()
        compose.onNodeWithTag("next_work_button").assertIsDisplayed()
        compose.runOnIdle { playback.release() }
    }

    @Test fun longAlbumRemainsAccessibleAtLargeFontOnNarrowScreen() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val service = AteppServiceCatalog(AteppCatalogAssets.load(context))
        val album = requireNotNull(service.performanceByAndroidId("performance_4932")?.albumTitle)
        val playback = PlaybackController(context)
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f, 2f)) {
                ClassicFyTheme {
                    Box(Modifier.width(320.dp).height(700.dp)) {
                        PerformanceSelectionScreen(
                            workId = "composition_1067",
                            initialPerformanceId = "performance_4932",
                            works = service.works, serviceCatalog = service, serviceOnly = true,
                            playbackController = playback,
                            onBackClick = {}, onWorkClick = {}, onDirectPlay = {},
                            favoriteIds = emptySet(), onFavoriteToggle = {},
                            onSearchTabClick = {}, onTasteTabClick = {}, onMyTabClick = {}
                        )
                    }
                }
            }
        }
        compose.onNodeWithTag("album_summary_performance_4932").assertExists()
        compose.onNodeWithTag("track_length_performance_4932").assertTextEquals("8:16")
        compose.onNodeWithTag("album_marquee_performance_4932").assertExists()
        compose.onNodeWithTag("album_summary_performance_4932", useUnmergedTree = true)
            .assertTextEquals(album)
        compose.onNodeWithTag("album_full_performance_4932").assertDoesNotExist()
        compose.runOnIdle { playback.release() }
    }

    @Test fun overflowingAlbumMovesWhileShortAlbumStaysStill() {
        assumeTrue(ValueAnimator.areAnimatorsEnabled())
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val service = AteppServiceCatalog(AteppCatalogAssets.load(context))
        val playback = PlaybackController(context)
        var workId by mutableStateOf("composition_1067")
        var performanceId by mutableStateOf("performance_4932")
        compose.setContent {
            ClassicFyTheme {
                Box(Modifier.width(320.dp).height(700.dp)) {
                    PerformanceSelectionScreen(
                        workId = workId, initialPerformanceId = performanceId,
                        homePerformanceEntry = true,
                        works = service.works, serviceCatalog = service, serviceOnly = true,
                        playbackController = playback,
                        onBackClick = {}, onWorkClick = {}, onDirectPlay = {},
                        favoriteIds = emptySet(), onFavoriteToggle = {},
                        onSearchTabClick = {}, onTasteTabClick = {}, onMyTabClick = {}
                    )
                }
            }
        }
        val longAlbum = compose.onNodeWithTag("album_summary_performance_4932", useUnmergedTree = true)
        val longMarquee = compose.onNodeWithTag("album_marquee_performance_4932", useUnmergedTree = true)
        compose.waitUntil(8_000) {
            longMarquee.fetchSemanticsNode().config[AlbumMarqueeOverflow] > 100f
        }
        val overflow = longMarquee.fetchSemanticsNode().config[AlbumMarqueeOverflow]
        assertTrue("Long album must overflow", overflow > 100f)
        val start = longMarquee.fetchSemanticsNode().config[AlbumMarqueeOffset]
        compose.waitUntil(6_000) {
            longMarquee.fetchSemanticsNode().config[AlbumMarqueeOffset] > start + 2f
        }
        compose.waitUntil(25_000) {
            longMarquee.fetchSemanticsNode().config[AlbumMarqueeOffset] >= overflow - 1f
        }
        Thread.sleep(400)
        assertEquals("Pause at the album ending", overflow,
            longMarquee.fetchSemanticsNode().config[AlbumMarqueeOffset], 1f)
        compose.waitUntil(4_000) {
            longMarquee.fetchSemanticsNode().config[AlbumMarqueeOffset] < 1f
        }
        longAlbum.assertTextEquals(requireNotNull(service.performanceByAndroidId("performance_4932")?.albumTitle))
        compose.runOnIdle {
            workId = "composition_200"
            performanceId = "performance_802"
        }
        val shortAlbum = compose.onNodeWithTag("album_summary_performance_802", useUnmergedTree = true)
        shortAlbum.assertTextEquals("Memory")
        val shortMarquee = compose.onNodeWithTag("album_marquee_performance_802", useUnmergedTree = true)
        assertEquals(0f, shortMarquee.fetchSemanticsNode().config[AlbumMarqueeOverflow], 1f)
        val stationary = shortMarquee.fetchSemanticsNode().config[AlbumMarqueeOffset]
        Thread.sleep(2_000)
        assertEquals(stationary, shortMarquee.fetchSemanticsNode().config[AlbumMarqueeOffset], 1f)
        compose.runOnIdle { playback.release() }
    }

    @Test fun giesekingAlbumStartsAtItsFirstCharacterInBothTabs() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val service = AteppServiceCatalog(AteppCatalogAssets.load(context))
        val playback = PlaybackController(context)
        val id = "performance_3155"
        val album = "Walter Gieseking: Lightness & Clarity, Vol. 1"
        compose.setContent {
            ClassicFyTheme {
                Box(Modifier.width(320.dp).height(700.dp)) {
                    PerformanceSelectionScreen(
                        workId = "composition_664", initialPerformanceId = id,
                        works = service.works, serviceCatalog = service, serviceOnly = true,
                        playbackController = playback,
                        onBackClick = {}, onWorkClick = {}, onDirectPlay = {},
                        favoriteIds = emptySet(), onFavoriteToggle = {},
                        onSearchTabClick = {}, onTasteTabClick = {}, onMyTabClick = {}
                    )
                }
            }
        }
        fun assertStartsAtFirstCharacter() {
            val marquee = compose.onNodeWithTag("album_marquee_$id", useUnmergedTree = true)
            val title = compose.onNodeWithTag("album_summary_$id", useUnmergedTree = true)
            title.assertTextEquals(album)
            compose.waitUntil(8_000) {
                marquee.fetchSemanticsNode().config[AlbumMarqueeOverflow] > 0f
            }
            assertEquals(0f, marquee.fetchSemanticsNode().config[AlbumMarqueeOffset], 1f)
            assertEquals(marquee.fetchSemanticsNode().boundsInRoot.left,
                title.fetchSemanticsNode().boundsInRoot.left, 1f)
        }
        assertStartsAtFirstCharacter()
        compose.onNodeWithTag("selection_tab_touch_전체 보기").performScrollTo().performClick()
        compose.onNodeWithTag("atepp_performance_list")
            .performScrollToNode(hasTestTag("expand_$id"))
        compose.onNodeWithTag("expand_$id").performClick()
        assertStartsAtFirstCharacter()
        compose.onNodeWithTag("expand_$id").performClick()
        compose.onNodeWithTag("album_marquee_$id", useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithTag("expand_$id").performClick()
        assertStartsAtFirstCharacter()
        compose.runOnIdle { playback.release() }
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
        compose.onNodeWithTag("performance_work_header").performScrollTo()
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
        compose.onNodeWithText("다음 작품으로 넘어가기").performClick()
        compose.onNodeWithTag("performance_work_header")
            .assertTextEquals("바흐: 무반주 첼로 모음곡")
        capture("performance_next_work.png")
        compose.runOnIdle { playback.release() }
    }

    @Test fun oneCandidateHasNoDuplicateTabsOrVideo() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val service = AteppServiceCatalog(AteppCatalogAssets.load(context))
        val workId = "composition_580"
        val candidate = service.performancesFor(workId).single()
        assertEquals("performance_2820", candidate.id)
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
        compose.onAllNodesWithText("내 스타일 1").assertCountEquals(1)
        compose.onAllNodesWithText("선택한 연주").assertCountEquals(0)
        compose.onAllNodesWithText(candidate.performer).assertCountEquals(1)
        compose.onAllNodesWithTag("youtube_player").assertCountEquals(1)
        compose.onNodeWithText("현재 이 연주는 재생할 수 없습니다.").assertDoesNotExist()
        compose.onNodeWithTag("selection_tab_touch_전체 보기").performScrollTo().performClick()
        compose.onAllNodesWithText("내 스타일 1").assertCountEquals(1)
        compose.onAllNodesWithText(candidate.performer).assertCountEquals(1)
        compose.onAllNodesWithContentDescription("연주 정보 펼치기").assertCountEquals(1)
        compose.onNodeWithTag("youtube_player").assertDoesNotExist()
        compose.onNodeWithContentDescription("연주 정보 펼치기").performClick()
        compose.onAllNodesWithTag("youtube_player").assertCountEquals(1)
        compose.onNodeWithText("현재 이 연주는 재생할 수 없습니다.").assertDoesNotExist()
        compose.runOnIdle { playback.release() }
    }

    @Test fun generalServiceTabsShrinkWithActualCatalogCandidateCounts() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val service = AteppServiceCatalog(AteppCatalogAssets.load(context))
        val playback = PlaybackController(context)
        var workId by mutableStateOf("composition_1125")
        compose.setContent {
            ClassicFyTheme {
                PerformanceSelectionScreen(
                    workId = workId, works = service.works, serviceCatalog = service,
                    serviceOnly = true, playbackController = playback,
                    onBackClick = {}, onWorkClick = {}, onDirectPlay = {},
                    favoriteIds = emptySet(), onFavoriteToggle = {},
                    onSearchTabClick = {}, onTasteTabClick = {}, onMyTabClick = {}
                )
            }
        }
        val cases = listOf(
            "composition_1125" to 4,
            "composition_108" to 3,
            "composition_1256" to 2,
            "composition_1082" to 1,
            "composition_1163" to 0
        )
        val labels = listOf("내 스타일 1", "내 스타일 2", "다른 스타일 1", "다른 스타일 2")
        cases.forEach { (id, count) ->
            compose.runOnIdle { workId = id }
            labels.forEachIndexed { index, label ->
                if (index < count) compose.onNodeWithText(label).assertExists()
                else compose.onNodeWithText(label).assertDoesNotExist()
            }
            compose.onNodeWithText("선택한 연주").assertDoesNotExist()
            compose.onNodeWithText("시연용 추천 목록").assertDoesNotExist()
            if (count == 0) {
                compose.onNodeWithText("전체 보기").assertDoesNotExist()
                compose.onNodeWithText("이 작품의 연주가 없습니다.").assertExists()
            } else compose.onNodeWithText("전체 보기").assertExists()
        }
        compose.runOnIdle { playback.release() }
    }

    @Test fun coldStartEntryBrowsesPlayableServiceWorks() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val service = AteppServiceCatalog(AteppCatalogAssets.load(context))
        val playback = PlaybackController(context)
        val catalogIds = service.catalogWorks.map { it.id }
        val debussyIndex = catalogIds.indexOf("composition_655")
        var currentWorkId by mutableStateOf("composition_655")
        compose.setContent {
            ClassicFyTheme {
                PerformanceSelectionScreen(
                    workId = currentWorkId,
                    browsingEra = TasteEraGroup.ROMANTIC_IMPRESSIONIST,
                    works = service.works, serviceCatalog = service, serviceOnly = true,
                    playbackController = playback,
                    onBackClick = {}, onWorkClick = { currentWorkId = it }, onDirectPlay = {},
                    favoriteIds = emptySet(), onFavoriteToggle = {},
                    onSearchTabClick = {}, onTasteTabClick = {}, onMyTabClick = {},
                    modifier = Modifier.statusBarsPadding()
                )
            }
        }
        compose.onNodeWithText("내 스타일 1").assertExists()
        compose.onNodeWithText("내 스타일 2").assertExists()
        compose.onNodeWithText("다른 스타일 1").assertExists()
        compose.onNodeWithText("다른 스타일 2").assertExists()
        compose.onNodeWithText("선택한 연주").assertDoesNotExist()
        compose.onNodeWithTag("youtube_player").assertExists()
        compose.onNodeWithTag("previous_work_button").assertIsNotEnabled()
        compose.onNodeWithTag("next_work_button").assertIsEnabled().performClick()
        compose.runOnIdle { assertEquals(catalogIds[debussyIndex + 1], currentWorkId) }
        compose.onNodeWithTag("next_work_button").assertIsEnabled().performClick()
        compose.runOnIdle { assertEquals(catalogIds[debussyIndex + 2], currentWorkId) }
        compose.runOnIdle { currentWorkId = catalogIds.last() }
        compose.onNodeWithTag("next_work_button").assertIsNotEnabled()
        compose.runOnIdle { playback.release() }
    }

    @Test fun demoColdStartSequenceContinuesIntoServiceCatalogAfterFifthWork() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val service = AteppServiceCatalog(AteppCatalogAssets.load(context))
        val playback = PlaybackController(context)
        val sequence = listOf("composition_723", "composition_649",
            "composition_1544", "composition_667", "composition_673")
        var currentWorkId by mutableStateOf(sequence.first())
        compose.setContent {
            ClassicFyTheme {
                PerformanceSelectionScreen(
                    workId = currentWorkId, works = service.works,
                    serviceCatalog = service, serviceOnly = true,
                    playbackController = playback,
                    browseSequence = sequence,
                    onBackClick = {}, onWorkClick = { currentWorkId = it }, onDirectPlay = {},
                    favoriteIds = emptySet(), onFavoriteToggle = {},
                    onSearchTabClick = {}, onTasteTabClick = {}, onMyTabClick = {}
                )
            }
        }
        sequence.drop(1).forEach { expected ->
            compose.onNodeWithTag("next_work_button").assertIsEnabled().performClick()
            compose.runOnIdle { assertEquals(expected, currentWorkId) }
        }
        compose.onNodeWithText("준비된 작품을 모두 둘러봤어요.").assertDoesNotExist()
        compose.onNodeWithTag("next_work_button").assertIsEnabled().performClick()
        compose.runOnIdle { assertEquals("composition_674", currentWorkId) }
        compose.onNodeWithText("내 스타일 1").assertExists()
        compose.onNodeWithText("선택한 연주").assertDoesNotExist()
        compose.onNodeWithTag("next_work_button").assertIsEnabled().performClick()
        compose.runOnIdle { assertEquals("composition_675", currentWorkId) }
        compose.runOnIdle { playback.release() }
    }

    @Test fun normalSearchRouteOpensTheSameSelectionScreen() {
        compose.setContent { ClassicFyTheme { TestClassicFyApp() } }
        compose.waitUntil(10_000) {
            compose.onAllNodesWithText("개발용 · 홈 바로가기").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("개발용 · 홈 바로가기").performClick()
        compose.onNode(hasSetTextAction()).performTextInput("Clair de lune")
        compose.onNode(hasSetTextAction()).performImeAction()
        compose.onNodeWithText("Debussy: Suite bergamasque: III. Clair de lune").performClick()
        compose.onNodeWithText("내 스타일 1").assertExists()
        compose.onNodeWithText("선택한 연주").assertDoesNotExist()
        capture("performance_real_search_route.png")
        compose.onNodeWithTag("selection_tab_touch_전체 보기").performScrollTo().performClick()
        // Backend-ranked work: the sort works and is not labelled as a demo.
        compose.onNodeWithTag("personalized_sort_control").assertIsEnabled()
        compose.onNodeWithText("데모 정렬").assertDoesNotExist()
        compose.onNodeWithText("내 스타일과 가까운 순", substring = true).assertExists()
        compose.onNodeWithText("맞춤 정렬 준비 중").assertDoesNotExist()
        val nextButton = compose.onNodeWithTag("next_work_button")
        val beforeScroll = nextButton.fetchSemanticsNode().boundsInRoot
        val bottomBarLabel = compose.onNodeWithText("홈").fetchSemanticsNode().boundsInRoot
        val minimumHeight = with(compose.density) { 48.dp.toPx() }
        assertTrue("Next button is ${beforeScroll.height}px; 48dp is ${minimumHeight}px",
            beforeScroll.height + 1f >= minimumHeight)
        assertTrue(beforeScroll.bottom < bottomBarLabel.top)
        compose.onNodeWithTag("atepp_performance_list").performScrollToIndex(9)
        val afterScroll = nextButton.fetchSemanticsNode().boundsInRoot
        assertEquals(beforeScroll.top, afterScroll.top, 1f)
        capture("performance_real_search_all.png")
        compose.onNodeWithTag("atepp_performance_list").performScrollToIndex(0)
        compose.onAllNodesWithContentDescription("연주 정보 펼치기").onFirst().performClick()
        capture("performance_real_search_expanded.png")
        compose.onNodeWithText("Emil Gilels").assertIsDisplayed()
        compose.onNodeWithTag("favorite_performance_3104").assertIsDisplayed()
        compose.onNodeWithTag("youtube_player").assertIsDisplayed()
        compose.onNodeWithText("하이라이트 구간").assertIsDisplayed()
        compose.onNodeWithTag("highlight_toggle").assertIsDisplayed()
        assertEquals(beforeScroll.top, nextButton.fetchSemanticsNode().boundsInRoot.top, 1f)
        compose.onNodeWithTag("selection_tab_touch_내 스타일 1")
            .performScrollTo().performClick()
        compose.onNodeWithTag("favorite_performance_3104").performClick()
        capture("performance_favorited.png")
        compose.onNodeWithText("취향").performClick()
        compose.onNodeWithTag("taste_row_performance_3104").performClick()
        compose.onNodeWithTag("taste_expanded_performance_3104").assertExists()
        compose.onNodeWithTag("taste_full_player_performance_3104").assertIsDisplayed()
        compose.onNodeWithTag("taste_row_performance_3104").performScrollTo().assertIsDisplayed()
        compose.onAllNodesWithText("Emil Gilels").assertCountEquals(1)
        compose.onNode(hasText("Emil Gilels") and
            hasAnyAncestor(hasTestTag("taste_expanded_performance_3104"))).assertDoesNotExist()
        compose.onNodeWithTag("taste_full_performance_3104_seek").assertExists()
        compose.onNodeWithTag("performance_work_header").assertDoesNotExist()
        compose.onNodeWithText("내 스타일 1").assertDoesNotExist()
        compose.onNodeWithTag("taste_search").assertExists()
        capture("performance_favorite_accordion.png")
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
