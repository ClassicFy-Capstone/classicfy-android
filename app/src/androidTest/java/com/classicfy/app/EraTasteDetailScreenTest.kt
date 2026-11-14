package com.classicfy.app

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.classicfy.app.ui.screen.my.EraTasteDetailScreen
import com.classicfy.app.ui.screen.performance.mockTastePerformances
import com.classicfy.app.ui.taste.EraTasteUiState
import com.classicfy.app.ui.taste.TasteEraGroup
import com.classicfy.app.ui.taste.mockTasteAnalysisFor
import com.classicfy.app.ui.theme.ClassicFyTheme
import org.junit.Rule
import org.junit.Test

class EraTasteDetailScreenTest {
    @get:Rule val compose = createComposeRule()

    @Test fun keywordsChangeFeaturesAndOnlyOnePerformanceIsExpanded() {
        val era = TasteEraGroup.CLASSICAL
        val ids = linkedSetOf("beethoven_moonlight_0", "beethoven_moonlight_1")
        val state = EraTasteUiState(era, ids, mockTasteAnalysisFor(era, ids))
        compose.setContent {
            ClassicFyTheme {
                EraTasteDetailScreen(
                    nickname = "테스트", eraGroup = era, state = state,
                    performances = mockTastePerformances(ids),
                    onBackClick = {}, onSearchTabClick = {},
                    onTasteTabClick = {}, onMyTabClick = {}
                )
            }
        }
        compose.onNodeWithText("취향 상세 설명").assertIsDisplayed()
        compose.onAllNodesWithText("테스트님은 고전주의에서", substring = true)
            .assertCountEquals(1)
        compose.onAllNodesWithText("시연용", substring = true).assertCountEquals(0)
        compose.onAllNodesWithText("역동적인 연주 2개 | 차분한 연주 1개")
            .assertCountEquals(1)
        compose.onAllNodesWithTag("taste_axis_divider_0").assertCountEquals(1)
        compose.onAllNodesWithTag("taste_axis_divider_1").assertCountEquals(1)
        compose.onAllNodesWithTag("feature_TEMPO").assertCountEquals(1)
        compose.onAllNodesWithTag("feature_DYNAMICS").assertCountEquals(1)
        compose.onNodeWithTag("taste_axis_RUBATO").performClick()
        compose.onAllNodesWithText("밀당하는 연주 2개 | 정석적인 연주 1개")
            .assertCountEquals(1)
        compose.onAllNodesWithTag("feature_TEMPO").assertCountEquals(0)
        compose.onAllNodesWithTag("feature_RUBATO").assertCountEquals(1)
        compose.onNodeWithTag("taste_performance_beethoven_moonlight_1")
            .performClick()
        compose.onAllNodesWithTag("feature_RUBATO").assertCountEquals(1)
        compose.onNodeWithTag("taste_performance_beethoven_moonlight_1")
            .performClick()
        compose.onAllNodesWithTag("feature_RUBATO").assertCountEquals(0)
    }
}
