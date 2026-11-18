package com.classicfy.app

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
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

    @Test fun onlySavedFavoritesAppearAndCanBeRemoved() {
        val session = TasteSessionState()
        session.addFavorite("bach_goldberg_0")
        compose.setContent {
            ClassicFyTheme {
                TastePerformanceListScreen(
                    performances = mockTastePerformances(session.favoritePerformanceIds),
                    addedAtById = session.favoriteAddedAtById,
                    onPerformanceClick = {},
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
                    onPerformanceClick = {},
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
}
