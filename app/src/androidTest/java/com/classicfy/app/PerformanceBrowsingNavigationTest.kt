package com.classicfy.app

import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.espresso.Espresso
import com.classicfy.app.ui.navigation.ClassicFyApp
import com.classicfy.app.ui.theme.ClassicFyTheme
import org.junit.Rule
import org.junit.Test

class PerformanceBrowsingNavigationTest {
    @get:Rule val compose = createComposeRule()

    private fun openGoldbergFromSearch() {
        compose.setContent { ClassicFyTheme { ClassicFyApp() } }
        compose.waitUntil(10_000) {
            compose.onAllNodesWithText("개발용 · 홈 바로가기")
                .fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("개발용 · 홈 바로가기").performClick()
        compose.onNode(hasSetTextAction()).performTextInput("골드베르크")
        compose.onNodeWithText("골드베르크 변주곡").performClick()
        compose.onNodeWithText("바흐: 골드베르크 변주곡").performClick()
        compose.onNodeWithText("내 스타일 1").assertExists()
    }

    @Test fun previousWorksAndSearchStateSurviveBothBackInputs() {
        openGoldbergFromSearch()
        compose.onNodeWithText("다른 스타일 1").performClick()
        compose.onNodeWithText("앙겔라 휴이트").assertExists()
        compose.onNodeWithText("다음 작품으로 넘어가기").performScrollTo().performClick()
        compose.onNodeWithText("무반주 첼로 모음곡").assertExists()
        compose.onNodeWithText("다음 작품으로 넘어가기").performScrollTo().performClick()
        compose.onNodeWithText("피아노 소나타 14번 월광").assertExists()
        compose.onNodeWithContentDescription("뒤로가기").performClick()
        compose.onNodeWithText("무반주 첼로 모음곡").assertExists()
        Espresso.pressBack()
        compose.onNodeWithText("앙겔라 휴이트").assertExists()
        compose.onNodeWithContentDescription("뒤로가기").performClick()
        compose.onNode(hasSetTextAction()).assertTextContains("골드베르크 변주곡")
    }

    @Test fun allViewReturnsToSameWorkBeforeHistoryAndTabsEndBrowsing() {
        openGoldbergFromSearch()
        compose.onNodeWithText("다음 작품으로 넘어가기").performScrollTo().performClick()
        compose.onNodeWithText("무반주 첼로 모음곡").assertExists()
        compose.onNodeWithText("전체 보기").performScrollTo().performClick()
        compose.onNodeWithText("내 스타일과 가까운 순", substring = true).assertExists()
        Espresso.pressBack()
        compose.onNodeWithText("무반주 첼로 모음곡").assertExists()
        compose.onNodeWithText("내 스타일과 가까운 순", substring = true).assertDoesNotExist()
        compose.onNodeWithContentDescription("뒤로가기").performClick()
        compose.onNodeWithText("골드베르크 변주곡").assertExists()
        compose.onNodeWithText("MY").performClick()
        compose.onNodeWithText("마이 페이지").assertExists()
        compose.onNodeWithText("검색").performClick()
        compose.onNodeWithText("작품 검색").assertExists()
    }

    @Test fun favoriteEntryReturnsToFilteredFavorites() {
        openGoldbergFromSearch()
        compose.onNodeWithContentDescription("좋아하는 연주로 표시").performClick()
        compose.onNodeWithText("취향").performClick()
        compose.onNodeWithText("최근 추가순").performClick()
        compose.onNodeWithText("작곡가명").performClick()
        compose.onNodeWithText("가나다순").performClick()
        compose.onNodeWithText("작곡가명 가나다순").assertExists()
        compose.onNode(hasSetTextAction()).performTextInput("글렌")
        compose.onNodeWithText("글렌 굴드").performClick()
        compose.onNodeWithText("내 스타일 1").assertExists()
        compose.onNodeWithContentDescription("뒤로가기").performClick()
        compose.onNode(hasSetTextAction()).assertTextContains("글렌")
        compose.onNodeWithText("작곡가명 가나다순").assertExists()
        compose.onNodeWithText("글렌 굴드").assertExists()
    }

    @Test fun allViewSortIsRestoredForPreviousWork() {
        openGoldbergFromSearch()
        compose.onNodeWithText("전체 보기").performScrollTo().performClick()
        compose.onNodeWithText("내 스타일과 가까운 순", substring = true).performClick()
        compose.onNodeWithText("내 스타일과 먼 순", substring = true).assertExists()
        compose.onNodeWithText("다음 작품으로 넘어가기").performScrollTo().performClick()
        compose.onNodeWithText("무반주 첼로 모음곡").assertExists()
        Espresso.pressBack()
        compose.onNodeWithText("골드베르크 변주곡").assertExists()
        compose.onNodeWithText("내 스타일과 먼 순", substring = true).assertExists()
    }

    @Test fun scrollPositionIsRestoredForPreviousWork() {
        openGoldbergFromSearch()
        compose.onNodeWithText("다음 작품으로 넘어가기").performScrollTo().assertIsDisplayed()
            .performClick()
        compose.onNodeWithText("무반주 첼로 모음곡").assertExists()
        Espresso.pressBack()
        compose.onNodeWithText("다음 작품으로 넘어가기").assertIsDisplayed()
    }
}
