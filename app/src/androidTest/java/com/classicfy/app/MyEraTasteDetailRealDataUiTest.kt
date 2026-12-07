package com.classicfy.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.platform.app.InstrumentationRegistry
import com.classicfy.app.data.remote.dto.EraGroupDto
import com.classicfy.app.data.remote.dto.PerformanceFeaturesDto
import com.classicfy.app.data.remote.dto.PerformanceKeywordsDto
import com.classicfy.app.ui.screen.my.EraTasteDetailScreen
import com.classicfy.app.ui.taste.EraTasteUiState
import com.classicfy.app.ui.taste.TasteEraGroup
import com.classicfy.app.ui.taste.TasteKeyword
import com.classicfy.app.ui.taste.realTasteAnalysisFor
import com.classicfy.app.ui.theme.ClassicFyTheme
import java.io.FileInputStream
import kotlin.math.abs
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** STEP 4-C-4: the MY detail shows each performance's own Backend features (fake Backend only). */
class MyEraTasteDetailRealDataUiTest {
    @get:Rule val compose = createComposeRule()

    @After fun reset() = UiTestProfile.reset()

    private fun screenshot(name: String) {
        compose.waitForIdle()
        InstrumentationRegistry.getInstrumentation().uiAutomation
            .executeShellCommand("screencap -p /sdcard/Download/$name.png")
            .use { descriptor -> FileInputStream(descriptor.fileDescriptor).use { it.readBytes() } }
    }

    private fun close(pixel: Int, color: Color): Boolean {
        val c = color.toArgb()
        return listOf(16, 8, 0).all { shift -> abs((pixel shr shift and 0xFF) - (c shr shift and 0xFF)) <= 12 }
    }

    /** Center of the indicator of [color] on the bar, as a fraction of the bar width. */
    private fun indicator(feature: String, color: Color): Float {
        val bitmap = compose.onNodeWithTag("feature_$feature").captureToImage().asAndroidBitmap()
        val y = bitmap.height / 2
        val xs = (0 until bitmap.width).filter { close(bitmap.getPixel(it, y), color) }
        assertTrue("indicator of $feature", xs.isNotEmpty())
        return xs.average().toFloat() / bitmap.width
    }

    /** The dashed reference line is drawn at the middle of the bar (top rows, above the indicator). */
    private fun assertDashedLineAtHalf(feature: String) {
        val bitmap = compose.onNodeWithTag("feature_$feature").captureToImage().asAndroidBitmap()
        val light = (0 until bitmap.width).filter { x ->
            val p = bitmap.getPixel(x, 1)
            (p shr 16 and 0xFF) > 120 && (p shr 8 and 0xFF) > 120 && (p and 0xFF) > 120
        }
        assertTrue(light.isNotEmpty())
        assertEquals(0.5f, light.average().toFloat() / bitmap.width, 0.01f)
    }

    /** Top in dp, relative to the root. */
    private fun top(tag: String) =
        compose.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot.top / compose.density.density

    private fun assertTabLabels(vararg labels: String) {
        listOf("ENERGY", "RUBATO", "CONNECTION").zip(labels).forEach { (axis, label) ->
            compose.onNodeWithTag("taste_axis_label_$axis", useUnmergedTree = true).assertTextEquals(label)
        }
    }

    private fun features(t: Double, d: Double, r: Double, a: Double, p: Double) = PerformanceFeaturesDto(t, d, r, a, p)

    @Test fun eachPerformanceShowsItsOwnFeaturesAndTheCountsOfItsOwnKeywords() {
        UiTestProfile.completedEras = setOf(EraGroupDto.CLASSICAL_TRANSITION, EraGroupDto.ROMANTIC_IMPRESSIONIST)
        UiTestProfile.selected = mapOf(EraGroupDto.CLASSICAL_TRANSITION to "performance_5755",
            EraGroupDto.ROMANTIC_IMPRESSIONIST to "performance_206")
        // performance_5755 is the A/B selection and also liked: shown once, no detail request.
        UiTestProfile.likedAtStart = listOf("performance_5755", "performance_5753")
        UiTestProfile.analyses = mapOf(
            "performance_5755" to (features(-1.0, 0.0, 0.4, -0.6, 1.0) to PerformanceKeywordsDto(null, null, null)),
            "performance_5753" to (features(1.0, 0.5, -0.8, 0.2, -0.2) to
                PerformanceKeywordsDto("역동적인", "정석적인", "또렷한")),
            "performance_206" to (features(-0.5, -0.5, 0.9, 0.0, 0.0) to PerformanceKeywordsDto("차분한", "밀당하는", null))
        )
        UiTestProfile.eraKeyword = listOf(listOf("역동적인", null, null), listOf(null, "정석적인", "또렷한"),
            listOf(null, null, null))
        compose.setContent { ClassicFyTheme { TestClassicFyApp() } }
        compose.waitUntil(10_000) { compose.onAllNodesWithText("개발용 · 홈 바로가기").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("개발용 · 홈 바로가기").performClick()
        compose.onNodeWithText("MY").performClick()
        compose.onNodeWithTag("my_taste_CLASSICAL").performClick()

        // PARTIAL era: real analysis instead of the pending text; the era keywords as given.
        compose.waitUntil(10_000) { compose.onAllNodesWithTag("taste_performance_performance_5753").fetchSemanticsNodes().isNotEmpty() }
        compose.onAllNodesWithText("이 시대의 취향 분석은 준비 중이에요.").assertCountEquals(0)
        compose.onNodeWithTag("taste_summary_keywords").assertTextEquals("정석적인 또렷한")
        assertTabLabels("에너지", "정석적인", "또렷한") // only the null axis uses its axis name
        val partialIntroTop = top("taste_summary_intro")
        compose.onAllNodesWithTag("taste_performance_performance_5755").assertCountEquals(1)
        val abTop = compose.onNodeWithTag("taste_performance_performance_5755").fetchSemanticsNode().boundsInRoot.top
        val likeTop = compose.onNodeWithTag("taste_performance_performance_5753").fetchSemanticsNode().boundsInRoot.top
        assertTrue("A/B selection first", abTop < likeTop)
        // Energy has no era keyword: counted from each performance's own keyword, without weights.
        compose.onNodeWithTag("taste_axis_counts").assertTextEquals("역동적인 연주 1개 | 차분한 연주 0개")
        // performance_5755 (expanded first, keywords all null): its own values -1 and 0.
        assertEquals(0f, indicator("TEMPO", TasteKeyword.CALM.color), 0.03f)
        assertDashedLineAtHalf("TEMPO")
        screenshot("classicfy_4c4_detail_ab_5755")
        // Another performance: other positions on the same bars.
        compose.onNodeWithTag("taste_performance_performance_5753").performClick()
        assertEquals(1f, indicator("TEMPO", TasteKeyword.DYNAMIC.color), 0.03f)
        assertEquals(0.75f, indicator("DYNAMICS", TasteKeyword.DYNAMIC.color), 0.03f)
        screenshot("classicfy_4c4_detail_like_5753")
        compose.onNodeWithTag("taste_axis_RUBATO").performClick()
        compose.onNodeWithTag("taste_axis_counts").assertTextEquals("정석적인 연주 1개 | 밀당하는 연주 0개")
        assertEquals(0.1f, indicator("RUBATO", TasteKeyword.STEADY.color), 0.03f)
        assertNull("a liked selection is not requested", UiTestApiCalls.performanceGets["performance_5755"])

        // ALL_NULL era: the detail opens with the performance's own data; no invented keyword.
        compose.onNodeWithContentDescription("뒤로가기").performClick()
        compose.onNodeWithTag("my_taste_ROMANTIC_IMPRESSIONIST").performClick()
        compose.waitUntil(10_000) { compose.onAllNodesWithTag("feature_TEMPO").fetchSemanticsNodes().isNotEmpty() }
        compose.onAllNodesWithText("이 시대의 취향 분석은 준비 중이에요.").assertCountEquals(0)
        // No summary sentence at all, and no space left for it: the tabs move up to where it began.
        listOf("taste_summary_intro", "taste_summary_keywords", "taste_summary_ending").forEach {
            compose.onAllNodesWithTag(it).assertCountEquals(0)
        }
        compose.onAllNodesWithText("연주를 좋아해요").assertCountEquals(0)
        assertEquals(partialIntroTop + 1f, top("taste_axis_ENERGY"), 1.5f)
        assertTabLabels("에너지", "루바토", "음의 연결감")
        compose.onNodeWithTag("taste_axis_counts").assertTextEquals("역동적인 연주 0개 | 차분한 연주 1개")
        compose.waitUntil(10_000) {
            runCatching { indicator("TEMPO", TasteKeyword.CALM.color) }.isSuccess
        }
        assertEquals(0.25f, indicator("TEMPO", TasteKeyword.CALM.color), 0.03f)
        screenshot("classicfy_4c4_detail_all_null_206")
        // An axis-name tab selects its axis like any other tab.
        compose.onNodeWithTag("taste_axis_RUBATO").performClick().assertIsSelected()
        compose.onNodeWithTag("taste_axis_counts").assertTextEquals("밀당하는 연주 1개 | 정석적인 연주 0개")
        assertEquals(0.95f, indicator("RUBATO", TasteKeyword.PUSH_PULL.color), 0.03f)
        // Leaving and opening again reuses the session cache: one request for the unliked selection.
        compose.onNodeWithContentDescription("뒤로가기").performClick()
        compose.onNodeWithTag("my_taste_ROMANTIC_IMPRESSIONIST").performClick()
        compose.waitForIdle()
        assertEquals(1, UiTestApiCalls.performanceGets["performance_206"])
    }

    /** COMPLETE keeps its keyword labels and summary; on a narrow screen every axis name fits one line. */
    @Test fun completeKeepsKeywordsAndAxisNamesFitANarrowScreen() {
        val ids = setOf("performance_5753")
        var keywords by androidx.compose.runtime.mutableStateOf(
            listOf(TasteKeyword.CALM, TasteKeyword.STEADY, TasteKeyword.CLEAR))
        compose.setContent {
            ClassicFyTheme {
                Box(Modifier.width(320.dp).height(700.dp)) {
                    EraTasteDetailScreen("테스트", TasteEraGroup.CLASSICAL,
                        EraTasteUiState(TasteEraGroup.CLASSICAL, ids,
                            realTasteAnalysisFor(TasteEraGroup.CLASSICAL, keywords, ids) { null },
                            serverKeywords = keywords),
                        performances = emptyList(), onBackClick = {}, onSearchTabClick = {},
                        onTasteTabClick = {}, onMyTabClick = {})
                }
            }
        }
        assertTabLabels("차분한", "정석적인", "또렷한")
        compose.onNodeWithTag("taste_summary_keywords").assertTextEquals("차분한 정석적인 또렷한")
        compose.onNodeWithText("연주를 좋아해요").assertExists()
        keywords = emptyList()
        compose.waitForIdle()
        assertTabLabels("에너지", "루바토", "음의 연결감")
        val layout = mutableListOf<TextLayoutResult>()
        compose.onNodeWithTag("taste_axis_label_CONNECTION", useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layout) }
        assertEquals(1, layout.single().lineCount)
        with(layout.single()) {
            // One line whose text width fits the tab's available width (no clipping or wrapping).
            assertTrue(getLineRight(0) - getLineLeft(0) <= layoutInput.constraints.maxWidth)
            assertTrue(!didOverflowHeight)
        }
        assertEquals(14f, layout.single().layoutInput.style.fontSize.value, 0f)
        screenshot("classicfy_4c4_narrow_all_null_tabs")
    }

    /** Before this step a server-mode era had no result: the existing pending detail (kept for that case). */
    @Test fun withoutAResultTheExistingPendingDetailStays() {
        compose.setContent {
            ClassicFyTheme {
                Box(Modifier.fillMaxSize()) {
                    EraTasteDetailScreen("테스트", TasteEraGroup.CLASSICAL,
                        EraTasteUiState(TasteEraGroup.CLASSICAL, setOf("performance_5755"), result = null),
                        performances = emptyList(), onBackClick = {}, onSearchTabClick = {},
                        onTasteTabClick = {}, onMyTabClick = {})
                }
            }
        }
        compose.onNodeWithText("이 시대의 취향 분석은 준비 중이에요.").assertExists()
        screenshot("classicfy_4c4_before_pending")
    }
}
