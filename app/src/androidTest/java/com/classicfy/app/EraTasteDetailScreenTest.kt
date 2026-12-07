package com.classicfy.app

import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.classicfy.app.ui.screen.my.EraTasteDetailScreen
import com.classicfy.app.ui.screen.performance.mockTastePerformances
import com.classicfy.app.ui.taste.EraTasteUiState
import com.classicfy.app.ui.taste.TasteEraGroup
import com.classicfy.app.ui.taste.mockTasteAnalysisFor
import com.classicfy.app.ui.theme.ClassicFyTheme
import org.junit.Rule
import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import kotlin.math.abs
import java.io.FileInputStream

class EraTasteDetailScreenTest {
    @get:Rule val compose = createComposeRule()

    private fun assertAllFeatureGraphsAlign(widthDp: Int, fontScale: Float) {
        val era = TasteEraGroup.CLASSICAL
        val ids = setOf("beethoven_moonlight_0")
        val state = EraTasteUiState(era, ids, mockTasteAnalysisFor(era, ids))
        val density = compose.density.density
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(density, fontScale)) {
                ClassicFyTheme {
                    Box(Modifier.width(widthDp.dp).height(700.dp)) {
                        EraTasteDetailScreen(
                            nickname = "테스트", eraGroup = era, state = state,
                            performances = mockTastePerformances(ids),
                            onBackClick = {}, onSearchTabClick = {},
                            onTasteTabClick = {}, onMyTabClick = {}
                        )
                    }
                }
            }
        }
        val graphBounds = mutableListOf<androidx.compose.ui.geometry.Rect>()
        mapOf(
            "ENERGY" to listOf("TEMPO", "DYNAMICS"),
            "RUBATO" to listOf("RUBATO"),
            "CONNECTION" to listOf("ARTICULATION", "PEDALING")
        ).forEach { (axis, features) ->
            compose.onNodeWithTag("taste_axis_$axis").performClick()
            features.forEach { feature ->
                compose.onNodeWithTag("feature_$feature").performScrollTo()
                val graph = compose.onNodeWithTag("feature_$feature")
                    .fetchSemanticsNode().boundsInRoot
                val low = compose.onNodeWithTag("feature_low_slot_$feature")
                    .fetchSemanticsNode().boundsInRoot
                val high = compose.onNodeWithTag("feature_high_slot_$feature")
                    .fetchSemanticsNode().boundsInRoot
                assertTrue("$feature: left label overlaps graph", low.right + 7f * density <= graph.left)
                assertTrue("$feature: right label overlaps graph", graph.right + 7f * density <= high.left)
                assertTrue("$feature: label slots differ in width", abs(low.width - high.width) <= 1f)
                assertTrue("$feature: graph too short", graph.width >= 80f * density)
                graphBounds += graph
            }
        }
        val first = graphBounds.first()
        graphBounds.forEachIndexed { index, graph ->
            assertTrue("graph $index has a different left edge", abs(graph.left - first.left) <= 1f)
            assertTrue("graph $index has a different right edge", abs(graph.right - first.right) <= 1f)
        }
        compose.onNodeWithTag("taste_demo_notice").assertIsDisplayed()
    }

    @Test fun allFiveFeatureGraphsHaveTheSameHorizontalBounds() {
        assertAllFeatureGraphsAlign(widthDp = 390, fontScale = 1f)
        captureGraphScreenshot("classicfy_stage7_my_graphs.png")
    }

    @Test fun graphLabelsRemainSeparatedAt320dpAndLargeFont() {
        assertAllFeatureGraphsAlign(widthDp = 320, fontScale = 1.5f)
        captureGraphScreenshot("classicfy_stage7_my_graphs_320.png")
    }

    private fun captureGraphScreenshot(fileName: String) {
        InstrumentationRegistry.getInstrumentation().uiAutomation
            .executeShellCommand("screencap -p /sdcard/Download/$fileName")
            .use { descriptor ->
                FileInputStream(descriptor.fileDescriptor).use { it.readBytes() }
            }
    }

    @Test fun mockAnalysisUsesFigmaSummaryAndSeparateDemoNotice() {
        val era = TasteEraGroup.CLASSICAL
        val ids = linkedSetOf("beethoven_moonlight_0", "beethoven_moonlight_1")
        val state = EraTasteUiState(era, ids, mockTasteAnalysisFor(era, ids))
        compose.setContent {
            ClassicFyTheme {
                EraTasteDetailScreen(
                    nickname = "테스트", eraGroup = era, state = state,
                    performances = mockTastePerformances(ids).map {
                        it.copy(composer = "Ludwig van Beethoven", work = "Piano Sonata No. 14")
                    },
                    onBackClick = {}, onSearchTabClick = {},
                    onTasteTabClick = {}, onMyTabClick = {}
                )
            }
        }
        compose.onNodeWithText("취향 상세 설명").assertIsDisplayed()
        val firstPerformance = compose.onNodeWithTag("taste_performance_beethoven_moonlight_0")
        val secondPerformance = compose.onNodeWithTag("taste_performance_beethoven_moonlight_1")
        firstPerformance.performScrollTo().assert(hasText("Beethoven: Piano Sonata No. 14"))
        secondPerformance.assert(hasText("Beethoven: Piano Sonata No. 14"))
        compose.onAllNodesWithText("Beethoven: Piano Sonata No. 14").assertCountEquals(2)
        compose.onAllNodesWithText("취향 예시 · 아래 특징과 연주 개수는 설명을 위한 예시예요.")
            .assertCountEquals(0)
        compose.onNodeWithTag("taste_summary_intro").assertTextEquals("테스트님은 고전주의에서")
        val intro = compose.onNodeWithTag("taste_summary_intro")
            .fetchSemanticsNode().config[SemanticsProperties.Text].single()
        assertEquals(listOf("테스트", "님은 ", "고전주의", "에서"),
            intro.spanStyles.map { intro.text.substring(it.start, it.end) })
        intro.spanStyles.forEachIndexed { index, range ->
            assertEquals(if (index % 2 == 0) 20.sp else 16.sp, range.item.fontSize)
            assertEquals(if (index % 2 == 0) FontWeight.Bold else FontWeight.Normal,
                range.item.fontWeight)
        }
        compose.onNodeWithTag("taste_summary_keywords")
            .assertTextEquals("역동적인 밀당하는 부드러운")
        val keywordText = compose.onNodeWithTag("taste_summary_keywords")
            .fetchSemanticsNode().config[SemanticsProperties.Text].single()
        assertEquals(state.result!!.axes.map { it.keyword!!.color },
            keywordText.spanStyles.map { it.item.color })
        assertTrue(keywordText.spanStyles.all {
            it.item.fontSize == 20.sp && it.item.fontWeight == FontWeight.Bold
        })
        compose.onNodeWithTag("taste_summary_ending").assertTextEquals("연주를 좋아해요")
        compose.onNodeWithTag("taste_demo_notice").assertIsDisplayed()
        compose.onAllNodesWithText("예시", substring = true).assertCountEquals(0)
        compose.onNodeWithTag("taste_axis_counts")
            .assertTextEquals("초기 A/B에서 선택한 연주 2개")
        compose.onAllNodesWithTag("feature_TEMPO").assertCountEquals(1)
        compose.onAllNodesWithTag("feature_DYNAMICS").assertCountEquals(1)
        val density = InstrumentationRegistry.getInstrumentation().targetContext
            .resources.displayMetrics.density
        listOf("ENERGY", "RUBATO", "CONNECTION").forEach { axis ->
            val tab = compose.onNodeWithTag("taste_axis_$axis")
            assertTrue(tab.fetchSemanticsNode().boundsInRoot.height >= 48f * density)
            val labelResults = mutableListOf<TextLayoutResult>()
            compose.onNodeWithTag("taste_axis_label_$axis", useUnmergedTree = true)
                .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(labelResults) }
            assertEquals(14.sp, labelResults.single().layoutInput.style.fontSize)
            if (axis == "ENERGY") tab.assertIsSelected() else tab.assertIsNotSelected()
        }
        compose.onNodeWithTag("taste_axis_RUBATO").performClick()
        compose.onNodeWithTag("taste_axis_ENERGY").assertIsNotSelected()
        compose.onNodeWithTag("taste_axis_RUBATO").assertIsSelected()
        compose.onNodeWithTag("taste_axis_CONNECTION").assertIsNotSelected()
        compose.onNodeWithTag("taste_axis_counts")
            .assertTextEquals("초기 A/B에서 선택한 연주 2개")
        compose.onAllNodesWithTag("feature_TEMPO").assertCountEquals(0)
        compose.onAllNodesWithTag("feature_RUBATO").assertCountEquals(1)
        compose.onNodeWithTag("taste_axis_RUBATO").performClick()
        compose.onNodeWithTag("taste_axis_RUBATO").assertIsSelected()
        compose.onNodeWithTag("taste_axis_CONNECTION").performClick()
        compose.onNodeWithTag("taste_axis_CONNECTION").assertIsSelected()
        compose.onNodeWithTag("taste_axis_RUBATO").assertIsNotSelected()
        compose.onAllNodesWithTag("feature_ARTICULATION").assertCountEquals(1)
        compose.onAllNodesWithTag("feature_PEDALING").assertCountEquals(1)
        compose.onNodeWithTag("taste_axis_ENERGY").performClick()
        compose.onNodeWithTag("taste_axis_ENERGY").assertIsSelected()
        compose.onNodeWithTag("taste_axis_CONNECTION").assertIsNotSelected()
        compose.onAllNodesWithTag("feature_TEMPO").assertCountEquals(1)
        compose.onNodeWithTag("taste_axis_RUBATO").performClick()
        compose.onNodeWithTag("taste_performance_beethoven_moonlight_1").performClick()
        compose.onNodeWithTag("taste_performance_beethoven_moonlight_1").performClick()
        compose.onAllNodesWithTag("feature_RUBATO").assertCountEquals(0)
    }

    @Test fun longNicknameAndEraWrapWithoutClippingOnNarrowScreen() {
        val era = TasteEraGroup.ROMANTIC_IMPRESSIONIST
        val state = EraTasteUiState(era, setOf("performance_3104"),
            mockTasteAnalysisFor(era, setOf("performance_3104")))
        compose.setContent {
            val currentDensity = LocalDensity.current
            ClassicFyTheme {
                CompositionLocalProvider(LocalDensity provides Density(currentDensity.density, 1.5f)) {
                    Box(Modifier.width(280.dp).height(700.dp)) {
                        EraTasteDetailScreen(
                            nickname = "클래식팬이름이아주긴사용자", eraGroup = era, state = state,
                            performances = emptyList(), onBackClick = {}, onSearchTabClick = {},
                            onTasteTabClick = {}, onMyTabClick = {}
                        )
                    }
                }
            }
        }
        val intro = compose.onNodeWithTag("taste_summary_intro").fetchSemanticsNode().boundsInRoot
        val keywords = compose.onNodeWithTag("taste_summary_keywords")
            .fetchSemanticsNode().boundsInRoot
        val ending = compose.onNodeWithTag("taste_summary_ending").fetchSemanticsNode().boundsInRoot
        val density = InstrumentationRegistry.getInstrumentation().targetContext
            .resources.displayMetrics.density
        assertTrue(intro.width <= 232f * density + 1f)
        assertTrue(intro.bottom <= keywords.top && keywords.bottom <= ending.top)
        val tabs = listOf("ENERGY", "RUBATO", "CONNECTION").map { axis ->
            compose.onNodeWithTag("taste_axis_$axis").fetchSemanticsNode().boundsInRoot
        }
        assertTrue(tabs.zipWithNext().all { (left, right) -> left.right <= right.left })
        assertTrue(tabs.all { it.height >= 48f * density })
        listOf("ENERGY", "RUBATO", "CONNECTION").forEachIndexed { index, axis ->
            val label = compose.onNodeWithTag("taste_axis_label_$axis", useUnmergedTree = true)
            val bounds = label.fetchSemanticsNode().boundsInRoot
            assertTrue("$axis label=$bounds tab=${tabs[index]}",
                bounds.top >= tabs[index].top - 1f && bounds.bottom <= tabs[index].bottom + 1f)
            val layoutResults = mutableListOf<TextLayoutResult>()
            label.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layoutResults) }
            val layout = layoutResults.single()
            assertEquals(14.sp, layout.layoutInput.style.fontSize)
            assertEquals(layout.layoutInput.text.length,
                layout.getLineEnd(layout.lineCount - 1, visibleEnd = true))
        }
        compose.onNodeWithTag("taste_summary_intro")
            .assertTextEquals("클래식팬이름이아주긴사용자님은 낭만·인상주의에서")
    }
}
