package com.classicfy.app

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.classicfy.app.ui.navigation.ClassicFyApp
import com.classicfy.app.ui.screen.coldstart.AbComparisonScreen
import com.classicfy.app.ui.screen.coldstart.EraSelectionScreen
import com.classicfy.app.ui.taste.InitialEraChoice
import com.classicfy.app.ui.theme.ClassicFyTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ColdStartScreenTest {
    @get:Rule val compose = createComposeRule()

    @Test fun mockLoginOpensEraSelectionInsteadOfLegacyPreference() {
        compose.setContent {
            ClassicFyTheme { ClassicFyApp() }
        }
        compose.waitUntil(timeoutMillis = 5_000) {
            compose.onAllNodesWithText("로그인").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithContentDescription("아이디").performTextInput("classicfy")
        compose.onNodeWithContentDescription("비밀번호").performTextInput("1234")
        compose.onNodeWithText("로그인").performClick()
        compose.waitUntil(timeoutMillis = 5_000) {
            compose.onAllNodesWithText("어떤 시대를 선호하세요?").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("어떤 시대를 선호하세요?").assertIsDisplayed()
        compose.onAllNodesWithText("취향 분석하기").assertCountEquals(0)
    }

    @Test fun debugShortcutSkipsColdStartButNormalLoginStillRequiresIt() {
        compose.setContent { ClassicFyTheme { ClassicFyApp() } }
        compose.waitUntil(timeoutMillis = 5_000) {
            compose.onAllNodesWithText("개발용 · 홈 바로가기").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("개발용 · 홈 바로가기").performClick()
        compose.onNodeWithText("작품명 또는 작곡가명 검색").assertIsDisplayed()
        compose.onNodeWithText("취향").performClick()
        compose.onNodeWithText("찜한 연주가 없습니다").assertIsDisplayed()
        compose.onNodeWithText("MY").performClick()
        compose.onAllNodesWithText("연주 취향 찾기").assertCountEquals(3)
        compose.onNodeWithText("로그아웃").performClick()
        compose.onNodeWithContentDescription("아이디").performTextInput("classicfy")
        compose.onNodeWithContentDescription("비밀번호").performTextInput("1234")
        compose.onNodeWithText("로그인").performClick()
        compose.waitUntil(timeoutMillis = 5_000) {
            compose.onAllNodesWithText("어떤 시대를 선호하세요?").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("어떤 시대를 선호하세요?").assertIsDisplayed()
    }

    @Test fun eraRequiresOneChoiceAndPassesLatestChoice() {
        var completed: InitialEraChoice? = null
        compose.setContent {
            ClassicFyTheme {
                EraSelectionScreen(onComplete = { completed = it })
            }
        }
        compose.onNodeWithText("선택 완료").assertIsNotEnabled()
        val buttonBounds = compose.onNodeWithText("선택 완료").getUnclippedBoundsInRoot()
        assertTrue((buttonBounds.bottom - buttonBounds.top).value >= 48f)
        compose.onNodeWithText("시대를 하나 랜덤으로 골라드려요").assertIsDisplayed()
        compose.onNodeWithText("바로크").performClick()
        compose.onNodeWithText("낭만·인상주의").performClick()
        compose.onNodeWithText("선택 완료").assertIsEnabled().performClick()
        compose.runOnIdle { assertEquals(InitialEraChoice.ROMANTIC_IMPRESSIONIST, completed) }
    }

    @Test fun missingEraPairCannotComplete() {
        compose.setContent {
            ClassicFyTheme {
                AbComparisonScreen(
                    choice = InitialEraChoice.UNSURE,
                    comparison = null,
                    alreadyCompleted = false,
                    onBackClick = {},
                    onPlaybackStarted = {},
                    onComplete = { error("Unavailable pair must not complete") }
                )
            }
        }
        compose.onNodeWithText("비교 작품을 불러오지 못했어요.").assertIsDisplayed()
        compose.onNodeWithText("선택 완료").assertIsNotEnabled()
    }
}
