package com.classicfy.app

import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.sp
import androidx.test.platform.app.InstrumentationRegistry
import com.classicfy.app.data.atepp.AteppCatalogAssets
import com.classicfy.app.ui.screen.performance.AteppServiceCatalog
import com.classicfy.app.ui.screen.performance.mockPerformanceById
import com.classicfy.app.ui.screen.my.MyEraTasteCards
import com.classicfy.app.ui.screen.my.MyPageScreen
import com.classicfy.app.ui.taste.EraTasteUiState
import com.classicfy.app.ui.taste.InitialEraChoice
import com.classicfy.app.ui.taste.TasteEraGroup
import com.classicfy.app.ui.taste.TasteSessionState
import com.classicfy.app.ui.taste.completedChoiceTasteAnalysisFor
import com.classicfy.app.ui.theme.ClassicFyTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import kotlin.math.abs
import org.junit.Rule
import org.junit.Test

class MyEraTasteCardsTest {
    @get:Rule val compose = createComposeRule()

    @Test fun myScreenKeepsCardsButNoLongerShowsCredits() {
        compose.setContent {
            ClassicFyTheme {
                MyPageScreen("클래식팬", "classicfy", {}, {}, {}, {}, emptyMap(), {}, {})
            }
        }
        compose.onAllNodesWithText("데이터 출처 및 라이선스", useUnmergedTree = true)
            .assertCountEquals(0)
        val titleLayout = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText("마이 페이지", useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(titleLayout) }
        assertEquals(20.sp, titleLayout.single().layoutInput.style.fontSize)
        val logoutLayout = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText("로그아웃", useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(logoutLayout) }
        assertEquals(11.sp, logoutLayout.single().layoutInput.style.fontSize)
        val title = compose.onNodeWithText("마이 페이지", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot
        val logout = compose.onNodeWithText("로그아웃", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot
        val header = compose.onNodeWithTag("my_header_row").fetchSemanticsNode().boundsInRoot
        val profile = compose.onNodeWithTag("my_profile_card").fetchSemanticsNode().boundsInRoot
        val density = compose.density.density
        assertTrue(abs(title.center.y - logout.center.y) <= 4f * density)
        assertEquals(6f, (profile.top - header.bottom) / density, 1f)
        TasteEraGroup.activeEntries.forEach { era ->
            compose.onNodeWithTag("my_taste_${era.name}").assert(hasClickAction())
        }
    }

    @Test fun threeFullWidthCardsStackVerticallyAndEmptyCardOpensItsEra() {
        val session = TasteSessionState()
        var requested: TasteEraGroup? = null
        compose.setContent {
            ClassicFyTheme {
                MyEraTasteCards(TasteEraGroup.activeEntries.associateWith { era ->
                    EraTasteUiState(era, session.analysisPerformanceIdsFor(era))
                }, onCreateTaste = { requested = it }, onTasteDetail = {})
            }
        }
        val cards = TasteEraGroup.activeEntries.map { era ->
            compose.onNodeWithTag("my_taste_${era.name}").fetchSemanticsNode().boundsInRoot
        }
        assertTrue(cards[0].top < cards[1].top && cards[1].top < cards[2].top)
        assertEquals(cards[0].left, cards[1].left, 0.5f)
        assertEquals(cards[0].width, cards[1].width, 0.5f)
        assertEquals(cards[1].width, cards[2].width, 0.5f)
        cards.forEach { card ->
            assertEquals(114f, card.height / compose.density.density, 1f)
        }
        assertEquals(12f, (cards[1].top - cards[0].bottom) / compose.density.density, 1f)
        assertEquals(12f, (cards[2].top - cards[1].bottom) / compose.density.density, 1f)
        compose.onAllNodesWithText("연주 취향 찾기", useUnmergedTree = true)
            .assertCountEquals(3)
        val promptLayout = mutableListOf<TextLayoutResult>()
        compose.onAllNodesWithText("연주 취향 찾기", useUnmergedTree = true)[0]
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(promptLayout) }
        assertEquals(11.sp, promptLayout.single().layoutInput.style.fontSize)
        val plus = compose.onAllNodesWithTag("my_create_plus", useUnmergedTree = true)[0]
            .fetchSemanticsNode().boundsInRoot
        assertEquals(14f, plus.width / compose.density.density, 1f)
        val prompt = compose.onAllNodesWithTag("my_create_prompt", useUnmergedTree = true)[0]
            .fetchSemanticsNode().boundsInRoot
        assertTrue(prompt.center.x > cards[0].center.x)
        assertTrue(prompt.center.y > cards[0].center.y)
        assertTrue(prompt.right <= cards[0].right && prompt.bottom <= cards[0].bottom)
        compose.onNodeWithTag("my_taste_CLASSICAL").performClick()
        compose.runOnIdle { assertEquals(TasteEraGroup.CLASSICAL, requested) }
    }

    @Test fun completedAbShowsDemoWhileFavoriteAloneDoesNot() {
        val session = TasteSessionState()
        var detail: TasteEraGroup? = null
        compose.setContent {
            ClassicFyTheme {
                MyEraTasteCards(TasteEraGroup.activeEntries.associateWith { era ->
                    val ids = session.analysisPerformanceIdsFor(era)
                    EraTasteUiState(era, ids, completedChoiceTasteAnalysisFor(era, session))
                }, onCreateTaste = {}, onTasteDetail = { detail = it })
            }
        }
        compose.runOnIdle { session.addFavorite("beethoven_moonlight_0") }
        compose.onNodeWithTag("my_taste_CLASSICAL").assert(!hasClickAction())
        compose.onAllNodesWithText("취향 분석\n준비 중", useUnmergedTree = true)
            .assertCountEquals(1)
        compose.onAllNodesWithText("시연용 결과", useUnmergedTree = true)
            .assertCountEquals(0)
        compose.onAllNodesWithText("역동적인", useUnmergedTree = true)
            .assertCountEquals(0)
        compose.onAllNodesWithText("취향 예시", useUnmergedTree = true)
            .assertCountEquals(0)
        compose.runOnIdle { session.removeFavorite("beethoven_moonlight_0") }
        compose.onAllNodesWithText("연주 취향 찾기", useUnmergedTree = true)
            .assertCountEquals(3)
        compose.runOnIdle {
            session.completeColdStart(InitialEraChoice.ROMANTIC_IMPRESSIONIST,
                TasteEraGroup.ROMANTIC_IMPRESSIONIST, "performance_3104")
        }
        compose.onAllNodesWithText("차분한", useUnmergedTree = true)
            .assertCountEquals(1)
        compose.onAllNodesWithText("취향 예시", useUnmergedTree = true)
            .assertCountEquals(0)
        compose.onNodeWithTag("my_taste_ROMANTIC_IMPRESSIONIST").performClick()
        compose.runOnIdle { assertEquals(TasteEraGroup.ROMANTIC_IMPRESSIONIST, detail) }
    }

    @Test fun longEraTitleDoesNotOverlapBottomActionOnNarrowCard() {
        compose.setContent {
            ClassicFyTheme {
                MyEraTasteCards(emptyMap(), onCreateTaste = {}, onTasteDetail = {},
                    modifier = Modifier.width(272.dp))
            }
        }
        val card = compose.onNodeWithTag("my_taste_ROMANTIC_IMPRESSIONIST")
            .fetchSemanticsNode().boundsInRoot
        val title = compose.onAllNodesWithText("낭만·인상주의", useUnmergedTree = true)[0]
            .fetchSemanticsNode().boundsInRoot
        val prompt = compose.onAllNodesWithTag("my_create_prompt", useUnmergedTree = true)[2]
            .fetchSemanticsNode().boundsInRoot
        assertTrue(title.right <= prompt.left)
        assertTrue(prompt.right <= card.right && prompt.bottom <= card.bottom)
    }

    @Test fun narrowCardsKeepTitlesAndActionsInsideAtEnlargedFontScale() {
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, 1.5f)) {
                ClassicFyTheme {
                    MyEraTasteCards(emptyMap(), onCreateTaste = {}, onTasteDetail = {},
                        modifier = Modifier.width(272.dp))
                }
            }
        }
        val card = compose.onNodeWithTag("my_taste_ROMANTIC_IMPRESSIONIST")
            .fetchSemanticsNode().boundsInRoot
        val title = compose.onNodeWithText("낭만·인상주의", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot
        val prompt = compose.onAllNodesWithTag("my_create_prompt", useUnmergedTree = true)[2]
            .fetchSemanticsNode().boundsInRoot
        assertEquals(114f, card.height / compose.density.density, 1f)
        assertTrue(title.left >= card.left && title.right <= card.right)
        assertTrue(title.top >= card.top && title.bottom <= card.bottom)
        assertTrue(title.right <= prompt.left)
        assertTrue(prompt.right <= card.right && prompt.bottom <= card.bottom)
    }

    @Test fun coldStartExampleCardRemainsReadyAfterAteppFavoriteChanges() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val service = AteppServiceCatalog(AteppCatalogAssets.load(context))
        val session = TasteSessionState()
        session.performanceResolver = { id ->
            service.performanceByAndroidId(id) ?: mockPerformanceById(id)
        }
        session.eraResolver = { id ->
            session.performanceResolver(id)?.workId?.let { workId ->
                service.works.find { it.id == workId }?.tasteEraGroup
            }
        }
        val era = TasteEraGroup.ROMANTIC_IMPRESSIONIST
        session.completeColdStart(InitialEraChoice.ROMANTIC_IMPRESSIONIST, era, "performance_3104")
        var opened: TasteEraGroup? = null
        compose.setContent {
            ClassicFyTheme {
                MyEraTasteCards(TasteEraGroup.activeEntries.associateWith { group ->
                    EraTasteUiState(group, session.analysisPerformanceIdsFor(group),
                        completedChoiceTasteAnalysisFor(group, session))
                }, onCreateTaste = {}, onTasteDetail = { opened = it })
            }
        }
        val card = compose.onNodeWithTag("my_taste_ROMANTIC_IMPRESSIONIST")
        card.assert(hasClickAction())
        compose.onAllNodesWithText("차분한").assertCountEquals(1)
        compose.runOnIdle { session.addFavorite("performance_3117") }
        card.assert(hasClickAction())
        compose.onAllNodesWithText("차분한").assertCountEquals(1)
        compose.onAllNodesWithText("취향 분석\n준비 중").assertCountEquals(0)
        card.performClick()
        compose.runOnIdle { assertEquals(era, opened) }
        compose.runOnIdle { session.removeFavorite("performance_3117") }
        compose.onAllNodesWithText("차분한").assertCountEquals(1)
    }

    @Test fun selectedNewServicePairsShowPendingCardsWithoutInventedMockKeywords() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val service = AteppServiceCatalog(AteppCatalogAssets.load(context))
        val session = TasteSessionState()
        session.performanceResolver = service::performanceByAndroidId
        session.eraResolver = { id ->
            service.performanceByAndroidId(id)?.workId?.let { workId ->
                service.works.find { it.id == workId }?.tasteEraGroup
            }
        }
        session.completeColdStart(InitialEraChoice.BAROQUE,
            TasteEraGroup.BAROQUE, "performance_2686")
        session.recordCompletedAb(TasteEraGroup.CLASSICAL, "performance_6523")
        session.recordCompletedAb(TasteEraGroup.ROMANTIC_IMPRESSIONIST, "performance_1391")
        compose.setContent {
            ClassicFyTheme {
                MyPageScreen("클래식팬", "classicfy", {}, {}, {}, {},
                    TasteEraGroup.activeEntries.associateWith { era ->
                        val ids = session.analysisPerformanceIdsFor(era)
                        EraTasteUiState(era, ids, completedChoiceTasteAnalysisFor(era, session))
                    }, {}, {})
            }
        }
        TasteEraGroup.activeEntries.forEach { era ->
            compose.onNodeWithTag("my_taste_${era.name}").assert(!hasClickAction())
        }
        compose.onAllNodesWithText("취향 분석\n준비 중", useUnmergedTree = true)
            .assertCountEquals(3)
        compose.onAllNodesWithTag("my_demo_notice").assertCountEquals(0)
    }
}
