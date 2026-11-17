package com.classicfy.app

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.espresso.Espresso
import com.classicfy.app.ui.navigation.ClassicFyApp
import com.classicfy.app.ui.theme.ClassicFyTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class PerformanceBrowsingNavigationTest {
    @get:Rule val compose = createComposeRule()

    private fun openDebussyFromSearch() {
        compose.setContent { ClassicFyTheme { ClassicFyApp() } }
        compose.waitUntil(10_000) {
            compose.onAllNodesWithText("개발용 · 홈 바로가기").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("개발용 · 홈 바로가기").performClick()
        compose.onNode(hasSetTextAction()).performTextInput("Clair de lune")
        compose.onNode(hasSetTextAction()).performImeAction()
        compose.onNodeWithText("Claude Debussy: Suite bergamasque: III. Clair de lune").performClick()
        compose.onNodeWithText("선택한 연주").assertExists()
    }

    @Test fun nextWorkAndBackReturnToCatalogSelectionAndSearch() {
        openDebussyFromSearch()
        compose.onNodeWithText("다음 작품으로 넘어가기").performClick()
        compose.onNodeWithText("선택한 연주").assertExists()
        compose.onNodeWithContentDescription("뒤로가기").performClick()
        compose.onNodeWithText("Suite bergamasque: III. Clair de lune").assertExists()
        compose.onNodeWithContentDescription("뒤로가기").performClick()
        compose.onNode(hasSetTextAction()).assertTextContains("Clair de lune")
    }

    @Test fun allViewReturnsToSelectedTabBeforeNavigationHistory() {
        openDebussyFromSearch()
        compose.onNodeWithText("전체 보기").performClick()
        compose.onNodeWithText("기본 순서").assertExists()
        Espresso.pressBack()
        compose.onNodeWithText("선택한 연주").assertExists()
        compose.onNodeWithText("기본 순서").assertDoesNotExist()
        compose.onNodeWithText("MY").performClick()
        compose.onNodeWithText("마이 페이지").assertExists()
        compose.onNodeWithText("검색").performClick()
        compose.onNodeWithText("작품 검색").assertExists()
    }

    @Test fun favoriteEntryReturnsToFilteredFavorites() {
        openDebussyFromSearch()
        compose.onNodeWithTag("favorite_atepp_03104").performClick()
        compose.onNodeWithText("취향").performClick()
        compose.onNodeWithText("최근 추가순").performClick()
        compose.onNodeWithText("작곡가명").performClick()
        compose.onNodeWithText("가나다순").performClick()
        compose.onNodeWithText("작곡가명 가나다순").assertExists()
        compose.onNode(hasSetTextAction()).performTextInput("Emil")
        compose.onNodeWithText("Emil Gilels").performClick()
        compose.onNodeWithText("선택한 연주").assertExists()
        compose.onNodeWithContentDescription("뒤로가기").performClick()
        compose.onNode(hasSetTextAction()).assertTextContains("Emil")
        compose.onNodeWithText("Emil Gilels").assertExists()
    }

    @Test fun allViewSortIsRestoredAfterReturningFromNextWork() {
        openDebussyFromSearch()
        compose.onNodeWithText("전체 보기").performClick()
        compose.onNodeWithText("기본 순서").performClick()
        compose.onNodeWithText("역순").assertExists()
        compose.onNodeWithText("다음 작품으로 넘어가기").performClick()
        Espresso.pressBack()
        compose.onNodeWithText("Suite bergamasque: III. Clair de lune").assertExists()
        compose.onNodeWithText("역순").assertExists()
    }

    @Test fun allViewSortTogglesImmediatelyAndReversesList() {
        openDebussyFromSearch()
        compose.onNodeWithText("기본 순서").assertDoesNotExist()
        compose.onNodeWithText("전체 보기").performClick()
        val list = compose.onNodeWithTag("atepp_performance_list")
        list.performScrollToIndex(0)
        assertTrue(compose.onNodeWithTag("favorite_atepp_03104")
            .fetchSemanticsNode().boundsInRoot.top < compose.onNodeWithTag("favorite_atepp_03106")
            .fetchSemanticsNode().boundsInRoot.top)

        compose.onNodeWithText("기본 순서").performClick()
        compose.onAllNodesWithText("기본 순서").assertCountEquals(0)
        compose.onAllNodesWithText("역순").assertCountEquals(1)
        list.performScrollToIndex(0)
        assertTrue(compose.onNodeWithTag("favorite_atepp_03117")
            .fetchSemanticsNode().boundsInRoot.top < compose.onNodeWithTag("favorite_atepp_03115")
            .fetchSemanticsNode().boundsInRoot.top)

        compose.onNodeWithText("역순").performClick()
        compose.onAllNodesWithText("역순").assertCountEquals(0)
        compose.onAllNodesWithText("기본 순서").assertCountEquals(1)
        list.performScrollToIndex(0)
        assertTrue(compose.onNodeWithTag("favorite_atepp_03104")
            .fetchSemanticsNode().boundsInRoot.top < compose.onNodeWithTag("favorite_atepp_03106")
            .fetchSemanticsNode().boundsInRoot.top)
    }

    @Test fun selectedPerformanceFollowsAllViewChoice() {
        openDebussyFromSearch()
        compose.onNodeWithText("전체 보기").performClick()
        compose.onNodeWithTag("atepp_performance_list")
            .performScrollToNode(hasText("Daniel Barenboim"))
        compose.onNodeWithText("Daniel Barenboim").performClick()
        compose.onNodeWithText("선택한 연주").performClick()
        compose.onNodeWithText("Daniel Barenboim").assertExists()
    }
}
