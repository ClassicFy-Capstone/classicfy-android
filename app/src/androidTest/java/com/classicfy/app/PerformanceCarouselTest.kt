package com.classicfy.app

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.classicfy.app.ui.screen.performance.PerformanceCarousel
import com.classicfy.app.ui.screen.performance.PerformanceItem
import com.classicfy.app.ui.theme.ClassicFyTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class PerformanceCarouselTest {
    @get:Rule val compose = createComposeRule()

    private fun performance(id: String) = PerformanceItem(
        id = id, workId = "work", composer = "Composer", work = "Work", performer = "Performer $id"
    )

    @Test fun browsingDoesNotSelectAndRepeatedTapDoesNotReload() {
        var selected by mutableStateOf("A")
        var selections = 0
        compose.setContent {
            ClassicFyTheme {
                Column {
                    PerformanceCarousel(listOf(performance("A"), performance("B"), performance("C")), selected) {
                        selected = it
                        selections++
                    }
                    Text("Selected: $selected")
                }
            }
        }
        compose.onNodeWithText("Performer A").performClick()
        compose.runOnIdle { assertEquals(0, selections) }
        compose.onNode(hasScrollAction()).performTouchInput { swipeLeft() }
        compose.onNodeWithText("Selected: A").assertIsDisplayed()
        compose.runOnIdle { assertEquals(0, selections) }
        compose.onNodeWithText("Performer B").performClick()
        compose.onNodeWithText("Selected: B").assertIsDisplayed()
        compose.onNodeWithText("Performer B").performClick()
        compose.runOnIdle { assertEquals(1, selections) }
    }

    @Test fun emptyAndSingleCandidateAreSafeAndDoNotInventRank() {
        var candidates by mutableStateOf(emptyList<PerformanceItem>())
        compose.setContent {
            ClassicFyTheme { PerformanceCarousel(candidates, "only") { error("Already selected") } }
        }
        compose.onAllNodes(hasClickAction()).assertCountEquals(0)
        compose.runOnIdle { candidates = listOf(performance("only")) }
        compose.onNodeWithText("Performer only").assertIsDisplayed().performClick()
        compose.onNode(hasText("Performer only") and isSelected()).assertExists()
        compose.onAllNodesWithText("순위", substring = true).assertCountEquals(0)
    }

    @Test fun reorderingKeepsSelectionById() {
        var candidates by mutableStateOf(listOf(performance("A"), performance("B")))
        compose.setContent {
            ClassicFyTheme { PerformanceCarousel(candidates, "B") {} }
        }
        compose.runOnIdle { candidates = candidates.reversed() }
        compose.onNode(hasScrollAction()).performScrollToIndex(0)
        compose.onNode(hasText("Performer B") and isSelected()).assertExists()
    }

    @Test fun recommendationLayoutHidesTechnicalMetadataAndKeepsHeaderAboveScroll() {
        val context = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext
        val playback = com.classicfy.app.ui.audio.PlaybackController(context)
        var favorites by mutableStateOf(emptySet<String>())
        compose.setContent {
            ClassicFyTheme {
                com.classicfy.app.ui.screen.performance.PerformanceSelectionScreen(
                    workId = "debussy_clair_de_lune", playbackController = playback,
                    onBackClick = {}, onPerformanceClick = {}, onDirectPlay = {},
                    favoriteIds = favorites,
                    onFavoriteToggle = { favorites = if (it in favorites) favorites - it else favorites + it },
                    onSearchTabClick = {}, onTasteTabClick = {}, onMyTabClick = {}
                )
            }
        }
        compose.onAllNodesWithText("ATEPP", substring = true).assertCountEquals(0)
        compose.onAllNodesWithText("하이라이트 구간", substring = true).assertCountEquals(0)
        compose.onAllNodesWithText("자세히 보기").assertCountEquals(0)
        compose.onAllNodesWithText("탭하여 선택").assertCountEquals(0)
        compose.onNodeWithContentDescription("좋아하는 연주로 표시").performClick()
        compose.onNodeWithContentDescription("좋아하는 연주 표시 해제").assertIsDisplayed()
        compose.runOnIdle { assertEquals(setOf("atepp_03104"), favorites) }
        val searchBounds = compose.onNode(hasSetTextAction()).fetchSemanticsNode().boundsInRoot
        val body = compose.onNode(hasScrollAction() and hasScrollToIndexAction().not())
        assertTrue(searchBounds.bottom <= body.fetchSemanticsNode().boundsInRoot.top)
        body.performTouchInput { swipeUp() }
        assertEquals(searchBounds, compose.onNode(hasSetTextAction()).fetchSemanticsNode().boundsInRoot)
        assertTrue(searchBounds.bottom <= body.fetchSemanticsNode().boundsInRoot.top)
        compose.runOnIdle { playback.release() }
    }
}
