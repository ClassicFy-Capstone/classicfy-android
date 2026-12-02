package com.classicfy.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.test.platform.app.InstrumentationRegistry
import com.classicfy.app.data.atepp.AteppCatalogAssets
import com.classicfy.app.ui.audio.PlaybackController
import com.classicfy.app.ui.screen.performance.AteppServiceCatalog
import com.classicfy.app.ui.screen.performance.AteppTagFeature
import com.classicfy.app.ui.screen.performance.PerformanceSelectionScreen
import com.classicfy.app.ui.theme.ClassicFyTheme
import java.io.FileInputStream
import kotlin.math.abs
import org.junit.Assert.assertTrue
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class AteppFeatureTagUiTest {
    @get:Rule val compose = createComposeRule()

    private fun service() = AteppServiceCatalog(AteppCatalogAssets.load(
        InstrumentationRegistry.getInstrumentation().targetContext))

    @Test fun tagsAppearBetweenAlbumAndVideoAndChangeWithExpandedPerformance() {
        val service = service()
        val workId = "debussy_clair_de_lune"
        val items = service.performancesFor(workId)
        val first = items.first { service.featureTagsFor(it.id).isNotEmpty() }
        val firstLabels = service.featureTagsFor(first.id).map { it.label }
        val second = items.first { it.id != first.id &&
            service.featureTagsFor(it.id).map { tag -> tag.label } != firstLabels }
        val playback = PlaybackController(InstrumentationRegistry.getInstrumentation().targetContext)
        compose.setContent {
            ClassicFyTheme {
                PerformanceSelectionScreen(
                    workId = workId, playbackController = playback,
                    onBackClick = {}, onWorkClick = {}, onDirectPlay = {},
                    favoriteIds = emptySet(), onFavoriteToggle = {},
                    onSearchTabClick = {}, onTasteTabClick = {}, onMyTabClick = {},
                    initialPerformanceId = first.id, works = service.works,
                    serviceCatalog = service
                )
            }
        }
        compose.onNodeWithTag("performance_feature_tags_${first.id}", useUnmergedTree = true).assertExists()
        compose.onNodeWithTag("feature_tag_explanation_${first.id}").assertDoesNotExist()
        val firstTag = service.featureTagsFor(first.id).first()
        val tagLayout = mutableListOf<TextLayoutResult>()
        compose.onNodeWithTag("feature_tag_${first.id}_${firstTag.feature.name}")
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(tagLayout) }
        assertEquals(11.sp, tagLayout.single().layoutInput.style.fontSize)
        val album = compose.onNodeWithTag("album_summary_${first.id}")
            .fetchSemanticsNode().boundsInRoot
        val tags = compose.onNodeWithTag("performance_feature_tags_${first.id}")
            .fetchSemanticsNode().boundsInRoot
        val player = compose.onNodeWithTag("youtube_player")
            .fetchSemanticsNode().boundsInRoot
        assertTrue(album.bottom <= tags.top && tags.bottom <= player.top)
        val selectedHighlightLabel = compose.onNodeWithText("하이라이트 구간")
            .fetchSemanticsNode().boundsInRoot
        val selectedGapDp = (selectedHighlightLabel.top - player.bottom) / compose.density.density
        assertTrue("Selected video-to-label gap is ${selectedGapDp}dp", selectedGapDp in 11f..13f)
        compose.onNodeWithTag("selection_tab_touch_전체 보기").performScrollTo().performClick()
        compose.onNodeWithTag("atepp_performance_list")
            .performScrollToNode(hasTestTag("expand_${first.id}"))
        val summaryBefore = compose.onNodeWithTag("performer_summary_${first.id}")
            .fetchSemanticsNode().boundsInRoot
        val favoriteBefore = compose.onNodeWithTag("favorite_${first.id}")
            .fetchSemanticsNode().boundsInRoot
        val expandBefore = compose.onNodeWithTag("expand_${first.id}")
            .fetchSemanticsNode().boundsInRoot
        compose.onNodeWithTag("expand_${first.id}").performClick()
        compose.onNodeWithTag("performance_feature_tags_${first.id}", useUnmergedTree = true).assertExists()
        val summaryAfter = compose.onNodeWithTag("performer_summary_${first.id}")
            .fetchSemanticsNode().boundsInRoot
        val favoriteAfter = compose.onNodeWithTag("favorite_${first.id}")
            .fetchSemanticsNode().boundsInRoot
        val expandAfter = compose.onNodeWithTag("expand_${first.id}")
            .fetchSemanticsNode().boundsInRoot
        assertEquals(favoriteBefore.center.y - summaryBefore.top,
            favoriteAfter.center.y - summaryAfter.top, 2f)
        assertEquals(expandBefore.center.y - summaryBefore.top,
            expandAfter.center.y - summaryAfter.top, 2f)
        compose.onNodeWithTag("atepp_performance_list")
            .performScrollToNode(hasTestTag("highlight_playback_state"))
        val expandedPlayer = compose.onNodeWithTag("youtube_player")
            .fetchSemanticsNode().boundsInRoot
        val highlightLabel = compose.onNodeWithText("하이라이트 구간")
            .fetchSemanticsNode().boundsInRoot
        val controls = compose.onNodeWithTag("highlight_playback_state")
            .fetchSemanticsNode().boundsInRoot
        val gapDp = (highlightLabel.top - expandedPlayer.bottom) / compose.density.density
        assertTrue("Expanded video-to-label gap is ${gapDp}dp", gapDp in 4f..7f)
        assertTrue(controls.top >= highlightLabel.bottom)
        compose.onNodeWithTag("atepp_performance_list")
            .performScrollToNode(hasTestTag("expand_${second.id}"))
        compose.onNodeWithTag("expand_${second.id}").performClick()
        compose.onNodeWithTag("performance_feature_tags_${first.id}", useUnmergedTree = true).assertDoesNotExist()
        if (service.featureTagsFor(second.id).isEmpty()) {
            compose.onNodeWithTag("performance_feature_tags_${second.id}", useUnmergedTree = true).assertDoesNotExist()
        } else {
            compose.onNodeWithTag("performance_feature_tags_${second.id}", useUnmergedTree = true).assertExists()
        }
    }

    @Test fun noTagsMeansNoAreaOrExplanation() {
        val service = service()
        val work = service.catalogWorks.first { service.performancesFor(it.id).size < 5 }
        val item = service.performancesFor(work.id).first()
        val playback = PlaybackController(InstrumentationRegistry.getInstrumentation().targetContext)
        compose.setContent {
            ClassicFyTheme {
                PerformanceSelectionScreen(
                    workId = work.id, playbackController = playback,
                    onBackClick = {}, onWorkClick = {}, onDirectPlay = {},
                    favoriteIds = emptySet(), onFavoriteToggle = {},
                    onSearchTabClick = {}, onTasteTabClick = {}, onMyTabClick = {},
                    initialPerformanceId = item.id, works = service.works,
                    serviceCatalog = service
                )
            }
        }
        compose.onNodeWithTag("performance_feature_tags_${item.id}").assertDoesNotExist()
        compose.onNodeWithTag("feature_tag_explanation_${item.id}").assertDoesNotExist()
    }

    @Test fun threeTagsWrapInside320dpAtLargeFont() {
        val service = service()
        val item = service.catalogWorks.asSequence().flatMap { service.performancesFor(it.id).asSequence() }
            .first { candidate ->
                val tags = service.featureTagsFor(candidate.id)
                tags.size == 3 && tags.any { it.feature == AteppTagFeature.ARTICULATION }
            }
        val playback = PlaybackController(InstrumentationRegistry.getInstrumentation().targetContext)
        val density = compose.density.density
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(density, 1.5f)) {
                ClassicFyTheme {
                    Box(Modifier.width(320.dp).height(700.dp)) {
                        PerformanceSelectionScreen(
                            workId = item.workId, playbackController = playback,
                            onBackClick = {}, onWorkClick = {}, onDirectPlay = {},
                            favoriteIds = emptySet(), onFavoriteToggle = {},
                            onSearchTabClick = {}, onTasteTabClick = {}, onMyTabClick = {},
                            initialPerformanceId = item.id, works = service.works,
                            serviceCatalog = service
                        )
                    }
                }
            }
        }
        val container = compose.onNodeWithTag("performance_feature_tags_${item.id}")
            .fetchSemanticsNode().boundsInRoot
        val tagBounds = service.featureTagsFor(item.id).map { tag ->
            compose.onNodeWithTag("feature_tag_${item.id}_${tag.feature.name}")
                .fetchSemanticsNode().boundsInRoot
        }
        assertTrue(tagBounds.all { it.left >= container.left - 1f && it.right <= container.right + 1f })
        assertTrue(tagBounds.map { it.top }.distinct().size > 1)
        assertTrue(tagBounds.all { abs(it.width) > 0f })
        InstrumentationRegistry.getInstrumentation().uiAutomation
            .executeShellCommand("screencap -p /sdcard/Download/classicfy_stage6b_tags_320.png")
            .use { descriptor -> FileInputStream(descriptor.fileDescriptor).use { it.readBytes() } }
    }
}
