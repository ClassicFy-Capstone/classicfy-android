package com.classicfy.app

import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.classicfy.app.ui.screen.my.MyEraTasteCards
import com.classicfy.app.ui.screen.my.MyPageScreen
import com.classicfy.app.ui.taste.EraTasteUiState
import com.classicfy.app.ui.taste.InitialEraChoice
import com.classicfy.app.ui.taste.TasteEraGroup
import com.classicfy.app.ui.taste.TasteSessionState
import com.classicfy.app.ui.taste.mockTasteAnalysisFor
import com.classicfy.app.ui.theme.ClassicFyTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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
        compose.onAllNodesWithText("연주 취향 찾기", useUnmergedTree = true)
            .assertCountEquals(3)
        val prompt = compose.onAllNodesWithTag("my_create_prompt", useUnmergedTree = true)[0]
            .fetchSemanticsNode().boundsInRoot
        assertTrue(prompt.center.x > cards[0].center.x)
        assertTrue(prompt.center.y > cards[0].center.y)
        assertTrue(prompt.right <= cards[0].right && prompt.bottom <= cards[0].bottom)
        compose.onNodeWithTag("my_taste_CLASSICAL").performClick()
        compose.runOnIdle { assertEquals(TasteEraGroup.CLASSICAL, requested) }
    }

    @Test fun favoriteAndAbInputsShowMockOnlyWhenAvailable() {
        val session = TasteSessionState()
        var detail: TasteEraGroup? = null
        compose.setContent {
            ClassicFyTheme {
                MyEraTasteCards(TasteEraGroup.activeEntries.associateWith { era ->
                    val ids = session.analysisPerformanceIdsFor(era)
                    EraTasteUiState(era, ids, mockTasteAnalysisFor(era, ids))
                }, onCreateTaste = {}, onTasteDetail = { detail = it })
            }
        }
        compose.runOnIdle { session.addFavorite("beethoven_moonlight_0") }
        compose.onNodeWithTag("my_taste_CLASSICAL").assert(hasClickAction())
            .performClick()
        compose.runOnIdle { assertEquals(TasteEraGroup.CLASSICAL, detail) }
        compose.onAllNodesWithText("시연용 결과", useUnmergedTree = true)
            .assertCountEquals(0)
        compose.onAllNodesWithText("역동적인", useUnmergedTree = true)
            .assertCountEquals(1)
        compose.onAllNodesWithText("취향 예시", useUnmergedTree = true)
            .assertCountEquals(0)
        compose.runOnIdle { session.removeFavorite("beethoven_moonlight_0") }
        compose.onAllNodesWithText("연주 취향 찾기", useUnmergedTree = true)
            .assertCountEquals(3)
        compose.runOnIdle {
            session.completeColdStart(InitialEraChoice.ROMANTIC_IMPRESSIONIST,
                TasteEraGroup.ROMANTIC_IMPRESSIONIST, "atepp_03104")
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
}
