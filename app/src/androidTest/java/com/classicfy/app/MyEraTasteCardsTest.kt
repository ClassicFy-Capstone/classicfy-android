package com.classicfy.app

import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.classicfy.app.ui.screen.my.EraTasteSummary
import com.classicfy.app.ui.screen.my.MyEraTasteCards
import com.classicfy.app.ui.taste.TasteEraGroup
import com.classicfy.app.ui.taste.TasteSessionState
import com.classicfy.app.ui.theme.ClassicFyTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class MyEraTasteCardsTest {
    @get:Rule val compose = createComposeRule()

    @Test fun threeEqualCardsStayInOneRowAndEmptyCardPassesItsEra() {
        val state = TasteSessionState()
        var requestedEra: TasteEraGroup? = null
        compose.setContent {
            ClassicFyTheme {
                MyEraTasteCards(state::hasTaste, onCreateTaste = { requestedEra = it })
            }
        }
        val baroque = compose.onNodeWithTag("my_taste_BAROQUE_CLASSICAL")
        val romantic = compose.onNodeWithTag("my_taste_ROMANTIC")
        val impressionist = compose.onNodeWithTag("my_taste_IMPRESSIONIST")
        val first = baroque.fetchSemanticsNode().boundsInRoot
        val second = romantic.fetchSemanticsNode().boundsInRoot
        val third = impressionist.fetchSemanticsNode().boundsInRoot
        assertTrue(first.left < second.left && second.left < third.left)
        assertEquals(first.top, second.top, 0.5f)
        assertEquals(first.top, third.top, 0.5f)
        assertEquals(first.width, second.width, 0.5f)
        assertEquals(first.width, third.width, 0.5f)
        compose.onAllNodesWithText("취향 만들기", useUnmergedTree = true)
            .assertCountEquals(3)
        compose.onAllNodesWithTag("my_create_plus", useUnmergedTree = true)
            .assertCountEquals(3)
        romantic.performClick()
        compose.runOnIdle { assertEquals(TasteEraGroup.ROMANTIC, requestedEra) }
    }

    @Test fun favoritesAndAbRecordUpdateOnlyTheirEraAndDisableRepeatedEntry() {
        val state = TasteSessionState()
        var requests = 0
        compose.setContent {
            ClassicFyTheme {
                MyEraTasteCards(state::hasTaste, onCreateTaste = { requests++ })
            }
        }
        compose.runOnIdle { state.addFavorite("chopin_nocturne_0") }
        compose.onAllNodesWithText("취향 분석\n준비 중", useUnmergedTree = true)
            .assertCountEquals(1)
        compose.onNodeWithTag("my_taste_ROMANTIC").assert(hasClickAction().not())
        compose.onNodeWithTag("my_taste_BAROQUE_CLASSICAL").performClick()
        compose.runOnIdle { assertEquals(1, requests) }
        compose.runOnIdle { state.removeFavorite("chopin_nocturne_0") }
        compose.onAllNodesWithText("취향 만들기", useUnmergedTree = true)
            .assertCountEquals(3)
        compose.onAllNodesWithTag("my_create_plus", useUnmergedTree = true)
            .assertCountEquals(3)
        compose.onNodeWithTag("my_taste_ROMANTIC").assert(hasClickAction())
        compose.runOnIdle {
            state.recordCompletedAb(TasteEraGroup.IMPRESSIONIST, "atepp_03104")
        }
        compose.onNodeWithTag("my_taste_IMPRESSIONIST").assert(hasClickAction().not())
        compose.onAllNodesWithText("부드러운", useUnmergedTree = true)
            .assertCountEquals(1)
        compose.onAllNodesWithText("취향 분석\n준비 중", useUnmergedTree = true)
            .assertCountEquals(0)
    }

    @Test fun emptyPromptFitsCardsAtNarrowScreenWidth() {
        val state = TasteSessionState()
        val cardRowWidth = mutableStateOf(272.dp) // 320dp screen minus 24dp on each side
        compose.setContent {
            ClassicFyTheme {
                MyEraTasteCards(state::hasTaste, onCreateTaste = {},
                    modifier = Modifier.width(cardRowWidth.value))
            }
        }
        for (width in listOf(272.dp, 312.dp)) {
            compose.runOnIdle { cardRowWidth.value = width }
            val card = compose.onNodeWithTag("my_taste_BAROQUE_CLASSICAL")
                .fetchSemanticsNode().boundsInRoot
            val prompt = compose.onAllNodesWithText("취향 만들기",
                useUnmergedTree = true)[0].fetchSemanticsNode().boundsInRoot
            val icon = compose.onAllNodesWithTag("my_create_plus",
                useUnmergedTree = true)[0].fetchSemanticsNode().boundsInRoot
            val title = compose.onAllNodesWithText("바로크·\n고전주의",
                useUnmergedTree = true)[0].fetchSemanticsNode().boundsInRoot
            assertTrue(prompt.left >= card.left && prompt.right <= card.right)
            assertTrue(prompt.bottom <= card.bottom)
            assertTrue(icon.bottom <= prompt.top)
            assertTrue(title.left >= card.left && title.right <= card.right)
            assertTrue(title.bottom <= prompt.top)
        }
    }

    @Test fun demoKeywordRequiresImpressionistTasteAndRealSummaryTakesPriority() {
        val state = TasteSessionState()
        val summary = mutableStateOf<Map<TasteEraGroup, EraTasteSummary>>(emptyMap())
        compose.setContent {
            ClassicFyTheme {
                MyEraTasteCards(state::hasTaste, onCreateTaste = {},
                    summariesByEra = summary.value)
            }
        }
        compose.onAllNodesWithText("부드러운", useUnmergedTree = true)
            .assertCountEquals(0)
        compose.runOnIdle {
            state.recordCompletedAb(TasteEraGroup.IMPRESSIONIST, "atepp_03104")
        }
        compose.onAllNodesWithText("부드러운", useUnmergedTree = true)
            .assertCountEquals(1)
        compose.runOnIdle {
            summary.value = mapOf(TasteEraGroup.IMPRESSIONIST to EraTasteSummary(
                TasteEraGroup.IMPRESSIONIST, listOf("섬세한"),
                "연주 취향 설명", "demo"
            ))
        }
        compose.onAllNodesWithText("부드러운", useUnmergedTree = true)
            .assertCountEquals(0)
        compose.onAllNodesWithText("섬세한", useUnmergedTree = true)
            .assertCountEquals(1)
    }
}
