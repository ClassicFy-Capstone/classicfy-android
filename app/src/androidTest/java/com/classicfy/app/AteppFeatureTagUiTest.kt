package com.classicfy.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.test.platform.app.InstrumentationRegistry
import com.classicfy.app.data.atepp.AteppCatalogAssets
import com.classicfy.app.data.remote.dto.PerformanceFeaturesDto
import com.classicfy.app.data.remote.dto.PerformanceKeywordsDto
import com.classicfy.app.data.remote.dto.PerformanceSummaryDto
import com.classicfy.app.ui.audio.PlaybackController
import com.classicfy.app.ui.catalog.toRecommendation
import com.classicfy.app.ui.screen.performance.AteppServiceCatalog
import com.classicfy.app.ui.screen.performance.PerformanceItem
import com.classicfy.app.ui.screen.performance.PerformanceSelectionScreen
import com.classicfy.app.ui.screen.performance.RecommendationPersonalization
import com.classicfy.app.ui.screen.performance.RecommendationTabs
import com.classicfy.app.ui.theme.ClassicFyTheme
import java.io.FileInputStream
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * STEP 4-C-2: the gold tags between the album line and the video are the performance's own Backend
 * keywords (fake responses through the real DTO mapping), no longer ATEPP percentile tags.
 */
class AteppFeatureTagUiTest {
    @get:Rule val compose = createComposeRule()

    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val service by lazy { AteppServiceCatalog(AteppCatalogAssets.load(context)) }
    private val playback by lazy { PlaybackController(context) }
    private val features = PerformanceFeaturesDto(-0.4, -0.3, -0.2, 0.1, 0.2)

    @After fun release() { compose.runOnIdle { playback.release() } }

    private fun displayable(workId: String) = service.performancesFor(workId)
        .filter { it.albumTitle != null && it.trackDurationSeconds != null && service.metadataFor(it.id) != null }

    /** A Backend list answer for [items]; [keywords] null = an older Backend without the fields. */
    private fun tabs(workId: String, items: List<PerformanceItem>, keywords: (Int) -> PerformanceKeywordsDto?,
                     ranked: Boolean): RecommendationTabs {
        val work = service.works.first { it.id == workId }
        val all = items.mapIndexed { index, item ->
            val meta = service.metadataFor(item.id)
            val k = keywords(index)
            PerformanceSummaryDto(item.id, "artist_$index", item.performer, item.albumTitle, null,
                meta?.videoId, meta?.startSeconds, meta?.endSeconds, item.trackDurationSeconds,
                features.takeIf { k != null }, k).toRecommendation(work)!!
                .let { if (ranked) it.copy(rank = index + 1, similarityScore = 1f - index / 10f) else it }
        }
        return RecommendationTabs(all, emptyList(), emptyList(),
            RecommendationPersonalization(if (ranked) null else "no_taste_input", "unknown"))
    }

    private fun show(workId: String, tabs: RecommendationTabs, initialId: String?) = compose.setContent {
        ClassicFyTheme {
            PerformanceSelectionScreen(
                workId = workId, initialPerformanceId = initialId, homePerformanceEntry = initialId != null,
                works = service.works, serviceCatalog = service, serviceOnly = true,
                playbackController = playback, remoteTabs = tabs,
                onBackClick = {}, onWorkClick = {}, onDirectPlay = {},
                favoriteIds = emptySet(), onFavoriteToggle = {},
                onSearchTabClick = {}, onTasteTabClick = {}, onMyTabClick = {}
            )
        }
    }

    private fun screenshot(name: String) {
        compose.waitForIdle()
        InstrumentationRegistry.getInstrumentation().uiAutomation
            .executeShellCommand("screencap -p /sdcard/Download/$name.png")
            .use { descriptor -> FileInputStream(descriptor.fileDescriptor).use { it.readBytes() } }
    }

    private fun tagBounds(id: String, axis: String) =
        compose.onNodeWithTag("feature_tag_${id}_$axis", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot

    @Test fun realKeywordsReplaceTheOldTagsInOrderAboveTheVideo() {
        val workId = "composition_655"
        val items = displayable(workId).take(4)
        assertTrue(items.size >= 2)
        val first = items[0]
        val second = items[1]
        show(workId, tabs(workId, items, { index ->
            when (index) {
                0 -> PerformanceKeywordsDto("차분한", "정석적인", "부드러운")
                1 -> PerformanceKeywordsDto("역동적인", null, "또렷한") // flexibility missing
                else -> PerformanceKeywordsDto(null, null, null)
            }
        }, ranked = true), initialId = first.id)

        // Selected performance: three tags, energy -> flexibility -> texture, between album and video.
        listOf("#차분한", "#정석적인", "#부드러운").forEach {
            compose.onNodeWithText(it, useUnmergedTree = true).assertExists()
        }
        val energy = tagBounds(first.id, "ENERGY")
        val flexibility = tagBounds(first.id, "FLEXIBILITY")
        val texture = tagBounds(first.id, "TEXTURE")
        assertTrue(energy.left < flexibility.left && flexibility.left < texture.left)
        val layout = mutableListOf<TextLayoutResult>()
        compose.onNodeWithTag("feature_tag_${first.id}_ENERGY", useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layout) }
        assertEquals(11.sp, layout.single().layoutInput.style.fontSize)
        val album = compose.onNodeWithTag("album_summary_${first.id}").fetchSemanticsNode().boundsInRoot
        val area = compose.onNodeWithTag("performance_feature_tags_${first.id}", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot
        val player = compose.onNodeWithTag("youtube_player").fetchSemanticsNode().boundsInRoot
        assertTrue(album.bottom <= area.top && area.bottom <= player.top)
        compose.onNodeWithText("하이라이트 구간").assertExists()
        // No ATEPP percentile tag anywhere.
        assertEquals(0, compose.onAllNodesWithText("지표_", substring = true, useUnmergedTree = true)
            .fetchSemanticsNodes().size)
        screenshot("classicfy_4c2_selected_keywords")

        // Recommendation path: the next ranked one shows its own two keywords only.
        compose.onNodeWithTag("selection_tab_touch_내 스타일 1").performScrollTo().performClick()
        compose.onNodeWithTag("feature_tag_${second.id}_ENERGY", useUnmergedTree = true).assertExists()
        compose.onNodeWithTag("feature_tag_${second.id}_FLEXIBILITY", useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithTag("feature_tag_${second.id}_TEXTURE", useUnmergedTree = true).assertExists()
        screenshot("classicfy_4c2_partial_keywords")

        // Listing path: the same performance shows the same tags when expanded.
        compose.onNodeWithTag("selection_tab_touch_전체 보기").performScrollTo().performClick()
        compose.onNodeWithTag("atepp_performance_list").performScrollToNode(hasTestTag("expand_${first.id}"))
        compose.onNodeWithTag("expand_${first.id}").performClick()
        listOf("ENERGY", "FLEXIBILITY", "TEXTURE").forEach {
            compose.onNodeWithTag("feature_tag_${first.id}_$it", useUnmergedTree = true).assertExists()
        }
    }

    @Test fun allNullKeywordsShowNoTagAreaAndKeepTheVideo() {
        val workId = "composition_655"
        val item = displayable(workId).first()
        show(workId, tabs(workId, listOf(item), { PerformanceKeywordsDto(null, null, null) }, ranked = false),
            initialId = item.id)
        compose.onNodeWithTag("performance_feature_tags_${item.id}", useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithTag("youtube_player").assertExists()
        compose.onNodeWithText("하이라이트 구간").assertExists()
    }

    @Test fun anOlderBackendShowsNoTagAndKeepsTheVideo() {
        val workId = "composition_655"
        val item = displayable(workId).first()
        show(workId, tabs(workId, listOf(item), { null }, ranked = false), initialId = item.id)
        compose.onNodeWithTag("performance_feature_tags_${item.id}", useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithTag("youtube_player").assertExists()
        compose.onNodeWithText("하이라이트 구간").assertExists()
        assertEquals(0, compose.onAllNodesWithText("지표_", substring = true, useUnmergedTree = true)
            .fetchSemanticsNodes().size)
    }

    @Test fun aWorkWithFewerThanFivePerformancesStillShowsKeywords() {
        val work = service.catalogWorks.first { w ->
            service.performancesFor(w.id).size < 5 && displayable(w.id).isNotEmpty()
        }
        val item = displayable(work.id).first()
        show(work.id, tabs(work.id, listOf(item), { PerformanceKeywordsDto(null, "밀당하는", null) }, ranked = false),
            initialId = item.id)
        compose.onNodeWithText("#밀당하는", useUnmergedTree = true).assertExists()
        compose.onNodeWithTag("feature_tag_${item.id}_ENERGY", useUnmergedTree = true).assertDoesNotExist()
    }

    @Test fun threeTagsStayInside320dpAtLargeFont() {
        val workId = "composition_655"
        val item = displayable(workId).first()
        val density = compose.density.density
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(density, 1.5f)) {
                ClassicFyTheme {
                    Box(Modifier.width(320.dp).height(700.dp)) {
                        PerformanceSelectionScreen(
                            workId = workId, initialPerformanceId = item.id, homePerformanceEntry = true,
                            works = service.works, serviceCatalog = service, serviceOnly = true,
                            playbackController = playback,
                            remoteTabs = tabs(workId, listOf(item),
                                { PerformanceKeywordsDto("역동적인", "밀당하는", "또렷한") }, ranked = false),
                            onBackClick = {}, onWorkClick = {}, onDirectPlay = {},
                            favoriteIds = emptySet(), onFavoriteToggle = {},
                            onSearchTabClick = {}, onTasteTabClick = {}, onMyTabClick = {}
                        )
                    }
                }
            }
        }
        val container = compose.onNodeWithTag("performance_feature_tags_${item.id}", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot
        val bounds = listOf("ENERGY", "FLEXIBILITY", "TEXTURE").map { tagBounds(item.id, it) }
        assertTrue(bounds.all { it.left >= container.left - 1f && it.right <= container.right + 1f && it.width > 0f })
        screenshot("classicfy_4c2_tags_320")
    }
}
