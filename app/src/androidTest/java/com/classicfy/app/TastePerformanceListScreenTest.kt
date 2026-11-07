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
import com.classicfy.app.ui.screen.taste.debugTasteExamples
import com.classicfy.app.ui.taste.TasteEraGroup
import com.classicfy.app.ui.taste.TasteSessionState
import com.classicfy.app.ui.theme.ClassicFyTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class TastePerformanceListScreenTest {
    @get:Rule val compose = createComposeRule()

    @Test fun debugExamplesStaySeparateUntilFavoritedAndCanBeRemoved() {
        val session = TasteSessionState()
        compose.setContent {
            ClassicFyTheme {
                TastePerformanceListScreen(
                    performances = mockTastePerformances(session.favoritePerformanceIds),
                    examplePerformances = debugTasteExamples(
                        session.favoritePerformanceIds, isDebuggable = true,
                        previouslyFavoritedIds = session.favoriteAddedAtById.keys
                    ),
                    addedAtById = session.favoriteAddedAtById,
                    onPerformanceClick = {},
                    onRemoveFavorite = session::removeFavorite,
                    onRestoreFavorite = session::restoreFavorite,
                    onAddFavorite = { session.addFavorite(it) },
                    onSearchTabClick = {},
                    onTasteTabClick = {},
                    onMyTabClick = {}
                )
            }
        }
        compose.onNodeWithText("찜한 연주 0개").assertIsDisplayed()
        compose.onNodeWithText("찜한 연주가 없습니다").assertIsDisplayed()
        compose.onNodeWithText("개발용 예시 · 실제 찜 아님").assertIsDisplayed()
        compose.onAllNodesWithText("내 연주 취향 분석").assertCountEquals(0)
        compose.onAllNodesWithContentDescription("취향 연주로 돌아가기").assertCountEquals(0)
        compose.runOnIdle { assertFalse(session.hasTaste(TasteEraGroup.BAROQUE_CLASSICAL)) }

        compose.onAllNodesWithContentDescription("좋아하는 연주로 표시")[0].performClick()
        compose.onNodeWithText("찜한 연주 1개").assertIsDisplayed()
        compose.runOnIdle {
            assertEquals(setOf("bach_goldberg_0"), session.favoritePerformanceIds)
            assertTrue(session.hasTaste(TasteEraGroup.BAROQUE_CLASSICAL))
        }
        compose.onAllNodesWithContentDescription("좋아하는 연주 표시 해제")[0].performClick()
        compose.runOnIdle {
            assertTrue(session.favoritePerformanceIds.isEmpty())
            assertFalse(session.hasTaste(TasteEraGroup.BAROQUE_CLASSICAL))
            assertEquals(2, debugTasteExamples(
                session.favoritePerformanceIds, true, session.favoriteAddedAtById.keys
            ).size)
        }
        compose.onAllNodesWithText("글렌 굴드").assertCountEquals(0)
    }

    @Test fun searchFiltersExamplesWithoutChangingFavorites() {
        val session = TasteSessionState()
        compose.setContent {
            ClassicFyTheme {
                TastePerformanceListScreen(
                    performances = emptyList(),
                    examplePerformances = debugTasteExamples(emptySet(), isDebuggable = true),
                    addedAtById = emptyMap(),
                    onPerformanceClick = {},
                    onRemoveFavorite = {},
                    onRestoreFavorite = {},
                    onAddFavorite = {},
                    onSearchTabClick = {},
                    onTasteTabClick = {},
                    onMyTabClick = {}
                )
            }
        }
        compose.onNodeWithTag("taste_search").performTextInput("모차르트")
        compose.onNodeWithText("카를 뵘").assertIsDisplayed()
        compose.onAllNodesWithText("글렌 굴드").assertCountEquals(0)
        compose.runOnIdle { assertTrue(session.favoritePerformanceIds.isEmpty()) }
    }
}
