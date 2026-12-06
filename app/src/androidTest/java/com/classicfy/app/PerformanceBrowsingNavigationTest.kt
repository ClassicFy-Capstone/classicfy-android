package com.classicfy.app

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.test.espresso.Espresso
import androidx.test.platform.app.InstrumentationRegistry
import com.classicfy.app.data.atepp.AteppCatalogAssets
import com.classicfy.app.ui.screen.performance.AteppServiceCatalog
import com.classicfy.app.ui.screen.performance.performanceHeaderTitle
import com.classicfy.app.ui.theme.ClassicFyTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class PerformanceBrowsingNavigationTest {
    @get:Rule val compose = createComposeRule()

    private fun openDebussyFromSearch() {
        compose.setContent { ClassicFyTheme { TestClassicFyApp() } }
        compose.waitUntil(10_000) {
            compose.onAllNodesWithText("개발용 · 홈 바로가기").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("개발용 · 홈 바로가기").performClick()
        compose.onNode(hasSetTextAction()).performTextInput("Clair de lune")
        compose.onNode(hasSetTextAction()).performImeAction()
        compose.onNodeWithText("Debussy: Suite bergamasque: III. Clair de lune").performClick()
        compose.onNodeWithText("내 스타일 1").assertExists()
        compose.onNodeWithText("선택한 연주").assertDoesNotExist()
    }

    @Test fun recentCardRestoresWorkStateAndTheFiveWorkTrailAfterTabNavigation() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val service = AteppServiceCatalog(AteppCatalogAssets.load(context))
        val works = mutableListOf(requireNotNull(service.catalogWorks.find {
            it.id == "composition_655"
        }))
        repeat(5) { works += requireNotNull(service.nextWork(works.last().id)) }
        val c = works[2]
        val cPerformance = service.performancesFor(c.id).last()

        openDebussyFromSearch()
        repeat(4) { compose.onNodeWithTag("next_work_button").performClick() }
        compose.onNodeWithTag("performance_work_header")
            .assertTextEquals(works[4].performanceHeaderTitle())
        repeat(2) { compose.onNodeWithTag("previous_work_button").performClick() }
        compose.onNodeWithTag("performance_work_header")
            .assertTextEquals(c.performanceHeaderTitle())
        compose.onNodeWithTag("selection_tab_touch_전체 보기")
            .performScrollTo().performClick()
        compose.onNodeWithTag("atepp_performance_list")
            .performScrollToNode(hasTestTag("expand_${cPerformance.id}"))
        compose.onNodeWithTag("expand_${cPerformance.id}").performClick()
        val scrollBefore = compose.onNodeWithTag("atepp_performance_list")
            .fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].value()
        compose.onNodeWithText("취향").performClick()
        compose.onNodeWithText("홈").performClick()

        compose.onNodeWithText("이어서 탐색하기").assertExists()
        compose.onNodeWithText("추천 연주").assertExists()
        val recentRow = compose.onNodeWithTag("recent_work_row")
        recentRow.performScrollToNode(hasTestTag("recent_work_${works[0].id}"))
        compose.onNodeWithTag("recent_work_${works[0].id}").assertExists()
        recentRow.performScrollToNode(hasTestTag("recent_work_${c.id}"))
        compose.onNodeWithTag("recent_work_${c.id}").performClick()

        compose.onNodeWithTag("performance_work_header")
            .assertTextEquals(c.performanceHeaderTitle())
        compose.onNodeWithTag("atepp_performance_list").assertExists()
        compose.onNodeWithContentDescription("연주 정보 접기").assertExists()
        val playbackState = compose.onNodeWithTag("highlight_playback_state")
            .fetchSemanticsNode().config[SemanticsProperties.StateDescription]
        assertTrue("A recent card must not autoplay its saved performance",
            playbackState != "재생 중")
        val scrollAfter = compose.onNodeWithTag("atepp_performance_list")
            .fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].value()
        assertEquals(scrollBefore, scrollAfter, 2f)
        compose.onNodeWithTag("selection_tab_touch_내 스타일 1")
            .performScrollTo().performClick()
        compose.onNodeWithText(service.performancesFor(c.id).first().performer).assertExists()
        compose.onNodeWithTag("previous_work_button").performClick()
        compose.onNodeWithTag("performance_work_header")
            .assertTextEquals(works[1].performanceHeaderTitle())
        for (index in 2..5) {
            compose.onNodeWithTag("next_work_button").performClick()
            compose.onNodeWithTag("performance_work_header")
                .assertTextEquals(works[index].performanceHeaderTitle())
        }
        compose.onNodeWithText("홈").performClick()
        compose.onNodeWithTag("recent_work_${works[5].id}").assertExists()
    }

    @Test fun recommendedCardStartsANewPathEvenWhenHistoryExists() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val service = AteppServiceCatalog(AteppCatalogAssets.load(context))
        val secondId = requireNotNull(service.nextWork("composition_655")).id
        openDebussyFromSearch()
        compose.onNodeWithTag("next_work_button").performClick()
        compose.onNodeWithText("홈").performClick()
        compose.onNodeWithText("이어서 탐색하기").assertExists()
        compose.onNodeWithTag("recommended_performance_performance_5412").performClick()
        compose.onNodeWithText("선택한 연주").assertExists()
        compose.onNodeWithText("내 스타일 1").assertExists()
        compose.onNodeWithText("다른 스타일 1").assertExists()
        compose.onNodeWithText("다른 스타일 2").assertExists()
        compose.onNodeWithText("Daniel Barenboim").assertExists()
        compose.onNodeWithTag("previous_work_button").assertIsNotEnabled()
        compose.onNodeWithText("홈").performClick()
        compose.onNodeWithTag("recent_work_composition_1132").assertExists()
        compose.onNode(hasTestTag("recent_work_composition_1132") and
            hasAnyDescendant(hasTestTag("home_cover_album_02.jpg")),
            useUnmergedTree = true).assertExists()
        compose.onNodeWithTag("recent_work_$secondId").assertDoesNotExist()
        compose.onNodeWithTag("recent_work_composition_1132").performClick()
        compose.onNodeWithText("내 스타일 1").assertExists()
        compose.onNodeWithText("선택한 연주").assertDoesNotExist()
    }

    @Test fun homePerformanceSelectionRestoresAfterNextAndPrevious() {
        compose.setContent { ClassicFyTheme { TestClassicFyApp() } }
        compose.waitUntil(10_000) {
            compose.onAllNodesWithText("개발용 · 홈 바로가기").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("개발용 · 홈 바로가기").performClick()
        compose.onNodeWithTag("recommended_performance_performance_5412").performClick()
        compose.onNodeWithText("Daniel Barenboim").assertExists()
        compose.onNodeWithTag("selection_tab_touch_전체 보기")
            .performScrollTo().performClick()
        compose.onNodeWithTag("atepp_performance_list").assertExists()
        compose.onNodeWithTag("selection_tab_touch_선택한 연주")
            .performScrollTo().performClick()
        compose.onNodeWithText("Daniel Barenboim").assertExists()
        compose.onNodeWithTag("next_work_button").performClick()
        compose.onNodeWithText("내 스타일 1").assertExists()
        compose.onNodeWithText("선택한 연주").assertDoesNotExist()
        compose.onNodeWithTag("previous_work_button").performClick()
        compose.onNodeWithText("내 스타일 1").assertExists()
        compose.onNodeWithText("Daniel Barenboim").assertExists()
    }

    @Test fun baroqueCuratedCardOpensItsOwnCatalogPerformance() {
        compose.setContent { ClassicFyTheme { TestClassicFyApp() } }
        compose.waitUntil(10_000) {
            compose.onAllNodesWithText("개발용 · 홈 바로가기").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("개발용 · 홈 바로가기").performClick()
        compose.onNodeWithText("차분한 바로크").assertExists()
        compose.onNodeWithTag("baroque_performance_performance_2700").performClick()
        compose.onNodeWithText("선택한 연주").assertExists()
        compose.onNodeWithText("Daniel Barenboim").assertExists()
        compose.onNodeWithText("시연용 추천 목록").assertDoesNotExist()
        compose.onNodeWithText("홈").performClick()
        compose.onNode(hasTestTag("recent_work_composition_559") and
            hasAnyDescendant(hasTestTag("home_cover_album_11.jpg")),
            useUnmergedTree = true).assertExists()
    }

    @Test fun searchedWorkAndRomanticPerformanceUseTheirOwnEntryPolicies() {
        compose.setContent { ClassicFyTheme { TestClassicFyApp() } }
        compose.waitUntil(10_000) {
            compose.onAllNodesWithText("개발용 · 홈 바로가기").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("개발용 · 홈 바로가기").performClick()
        compose.onNodeWithText("탐색중인 곡").assertDoesNotExist()
        compose.onNodeWithTag("work_search_field").performTextInput("Gaspard de la Nuit")
        compose.onNodeWithTag("work_search_field").performImeAction()
        compose.onNodeWithText("Ravel: Gaspard de la nuit, M.55: Scarbo")
            .performClick()
        compose.onNodeWithText("내 스타일 1").assertExists()
        compose.onNodeWithText("선택한 연주").assertDoesNotExist()
        compose.onNodeWithText("홈").performClick()
        compose.onNodeWithTag("romantic_performance_performance_1120")
            .performScrollTo()
        compose.onNodeWithTag("work_search_content_list")
            .performTouchInput { swipeUp() }
        compose.onNodeWithTag("romantic_performance_performance_1120")
            .assertIsDisplayed().performClick()
        compose.onNodeWithText("선택한 연주").assertExists()
        compose.onNodeWithText("Vladimir Ashkenazy").assertExists()
        compose.onNodeWithText("홈").performClick()
        compose.onNode(hasTestTag("recent_work_composition_220") and
            hasAnyDescendant(hasTestTag("home_cover_album_15.jpg")),
            useUnmergedTree = true).assertExists()
    }

    @Test fun logoutClearsContinuationCards() {
        openDebussyFromSearch()
        compose.onNodeWithText("홈").performClick()
        compose.onNodeWithText("이어서 탐색하기").assertExists()
        compose.onNodeWithText("MY").performClick()
        compose.onNodeWithText("로그아웃").performClick()
        compose.waitUntil(10_000) {
            compose.onAllNodesWithText("개발용 · 홈 바로가기")
                .fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("개발용 · 홈 바로가기").performClick()
        compose.onNodeWithText("이어서 탐색하기").assertDoesNotExist()
    }

    @Test fun nextWorkAndBackReturnToCatalogSelectionAndSearch() {
        openDebussyFromSearch()
        compose.onNodeWithTag("previous_work_button").assertIsNotEnabled()
        compose.onNodeWithText("다음 작품으로 넘어가기").performClick()
        compose.onNodeWithText("내 스타일 1").assertExists()
        compose.onNodeWithText("선택한 연주").assertDoesNotExist()
        compose.onNodeWithTag("previous_work_button").assertIsEnabled()
        compose.onAllNodesWithContentDescription("뒤로가기").assertCountEquals(0)
        Espresso.pressBack()
        compose.onNodeWithTag("performance_work_header")
            .assertTextEquals("Debussy: Suite bergamasque: III. Clair de lune")
        Espresso.pressBack()
        compose.onNode(hasSetTextAction()).assertTextContains("Clair de lune")
    }

    @Test fun previousThenNextRevisitsTheSameWorkAndSystemBackUsesTheSameTrail() {
        openDebussyFromSearch()
        val first = "Debussy: Suite bergamasque: III. Clair de lune"
        compose.onNodeWithTag("performance_work_header_background").assertExists()
        compose.onNodeWithTag("previous_work_button").assertIsNotEnabled()
        compose.onNodeWithTag("next_work_button").performClick()
        compose.onNodeWithTag("performance_work_header_background").assertExists()
        val second = compose.onNodeWithTag("performance_work_header")
            .fetchSemanticsNode().config[SemanticsProperties.Text].single().text
        compose.onNodeWithTag("previous_work_button").assertIsEnabled().performClick()
        compose.onNodeWithTag("performance_work_header_background").assertExists()
        compose.onNodeWithTag("performance_work_header").assertTextEquals(first)
        compose.onNodeWithTag("previous_work_button").assertIsNotEnabled()
        compose.onNodeWithTag("next_work_button").performClick()
        compose.onNodeWithTag("performance_work_header").assertTextEquals(second)
        Espresso.pressBack()
        compose.onNodeWithTag("performance_work_header").assertTextEquals(first)
        Espresso.pressBack()
        compose.onNode(hasSetTextAction()).assertTextContains("Clair de lune")
    }

    @Test fun sixthWorkEvictsTheOldestFromButtonsAndSystemBack() {
        openDebussyFromSearch()
        compose.onNodeWithTag("previous_work_button").assertIsNotEnabled()
        compose.onNodeWithTag("next_work_button").performClick()
        val second = compose.onNodeWithTag("performance_work_header")
            .fetchSemanticsNode().config[SemanticsProperties.Text].single().text
        repeat(4) { compose.onNodeWithTag("next_work_button").performClick() }
        repeat(4) { compose.onNodeWithTag("previous_work_button").assertIsEnabled().performClick() }
        compose.onNodeWithTag("performance_work_header").assertTextEquals(second)
        compose.onNodeWithTag("previous_work_button").assertIsNotEnabled()
        Espresso.pressBack()
        compose.onNode(hasSetTextAction()).assertTextContains("Clair de lune")
    }

    @Test fun allViewSelectionExpansionAndScrollSurviveNextThenPrevious() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val service = AteppServiceCatalog(AteppCatalogAssets.load(context))
        val candidate = service.performancesFor("composition_655").last()
        openDebussyFromSearch()
        compose.onNodeWithTag("selection_tab_touch_전체 보기")
            .performScrollTo().performClick()
        val list = compose.onNodeWithTag("atepp_performance_list")
        list.performScrollToNode(hasTestTag("expand_${candidate.id}"))
        compose.onNodeWithTag("expand_${candidate.id}").performClick()
        list.performTouchInput { swipeUp() }
        val before = list.fetchSemanticsNode()
            .config[SemanticsProperties.VerticalScrollAxisRange].value()
        assertTrue("Expected a nonzero list scroll", before > 0f)
        compose.onNodeWithTag("next_work_button").performClick()
        compose.onNodeWithTag("previous_work_button").performClick()
        compose.onNodeWithTag("personalized_sort_control").assertIsEnabled()
        val after = list.fetchSemanticsNode()
            .config[SemanticsProperties.VerticalScrollAxisRange].value()
        assertEquals(before, after, 2f)
        list.performScrollToNode(hasTestTag("expand_${candidate.id}"))
        compose.onNodeWithTag("expand_${candidate.id}").assertIsDisplayed()
        compose.onNodeWithContentDescription("연주 정보 접기").assertExists()
        compose.onNodeWithTag("selection_tab_touch_내 스타일 1")
            .performScrollTo().performClick()
        compose.onNodeWithText(service.performancesFor("composition_655").first().performer)
            .assertExists()
    }

    @Test fun allViewReturnsToSelectedTabBeforeNavigationHistory() {
        openDebussyFromSearch()
        compose.onNodeWithTag("selection_tab_touch_전체 보기")
            .performScrollTo().performClick()
        compose.onNodeWithTag("personalized_sort_control").assertIsEnabled()
        Espresso.pressBack()
        compose.onNodeWithText("내 스타일 1").assertExists()
        compose.onNodeWithText("선택한 연주").assertDoesNotExist()
        compose.onNodeWithTag("personalized_sort_control").assertDoesNotExist()
        compose.onNodeWithText("MY").performClick()
        compose.onNodeWithText("마이 페이지").assertExists()
        compose.onNodeWithText("홈").performClick()
        compose.onNodeWithText("작품명 또는 작곡가명 검색").assertExists()
    }

    @Test fun favoriteAccordionKeepsFilteredAndSortedFavorites() {
        openDebussyFromSearch()
        compose.onNodeWithTag("favorite_performance_3104").performClick()
        compose.onNodeWithText("취향").performClick()
        compose.onNodeWithText("최근 추가순").performClick()
        compose.onNodeWithText("작곡가명").performClick()
        compose.onNodeWithText("가나다순").performClick()
        compose.onNodeWithText("작곡가명 가나다순").assertExists()
        compose.onNode(hasSetTextAction()).performTextInput("Emil")
        compose.onNodeWithTag("taste_row_performance_3104").assertExists().performClick()
        compose.onNodeWithTag("taste_expanded_performance_3104").assertExists()
        compose.onNodeWithTag("taste_full_player_performance_3104").assertExists()
        compose.onNodeWithTag("taste_remove_performance_3104").assertExists()
        compose.onNodeWithTag("performance_work_header").assertDoesNotExist()
        compose.onNodeWithText("선택한 연주").assertDoesNotExist()
        compose.onNodeWithTag("taste_row_performance_3104").performClick()
        compose.onNodeWithTag("taste_expanded_performance_3104").assertDoesNotExist()
        compose.onNodeWithTag("taste_search").assertTextContains("Emil")
        compose.onNodeWithText("작곡가명 가나다순").assertExists()
        compose.onNodeWithTag("taste_row_performance_3104").assertExists()
    }

    @Test fun allViewKeepsFarSortAfterReturningFromNextWork() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val service = AteppServiceCatalog(AteppCatalogAssets.load(context))
        // The UI fixture ranks this work in catalog order, so the far end is its last performance.
        val lastRanked = service.performancesFor("composition_655").last().id
        openDebussyFromSearch()
        compose.onNodeWithTag("selection_tab_touch_전체 보기")
            .performScrollTo().performClick()
        compose.onNodeWithTag("personalized_sort_control").assertIsEnabled().performClick()
        compose.onNodeWithText("다음 작품으로 넘어가기").performClick()
        Espresso.pressBack()
        compose.onNodeWithTag("performance_work_header")
            .assertTextEquals("Debussy: Suite bergamasque: III. Clair de lune")
        compose.onNodeWithTag("personalized_sort_control").assertIsEnabled()
        compose.onNodeWithTag("atepp_performance_list").performScrollToIndex(0)
        compose.onNodeWithTag("atepp_performance_list").onChildren()[0]
            .assert(hasAnyDescendant(hasTestTag("favorite_$lastRanked")))
    }

    @Test fun allViewFollowsRankAndFarIsItsExactReverse() {
        openDebussyFromSearch()
        compose.onNodeWithTag("personalized_sort_control").assertDoesNotExist()
        compose.onNodeWithTag("selection_tab_touch_전체 보기")
            .performScrollTo().performClick()
        val list = compose.onNodeWithTag("atepp_performance_list")
        fun top(id: String) = compose.onNodeWithTag("favorite_$id").fetchSemanticsNode().boundsInRoot.top
        list.performScrollToIndex(0)
        // Near: the fixture ranks catalog order, so 3104 (earlier) is above 3106.
        assertTrue(top("performance_3104") < top("performance_3106"))
        compose.onNodeWithTag("personalized_sort_control").assertIsEnabled().performClick()
        list.performScrollToNode(hasTestTag("favorite_performance_3104"))
        assertTrue("far is the exact reverse", top("performance_3106") < top("performance_3104"))
        compose.onNodeWithTag("personalized_sort_control").performClick()
        list.performScrollToIndex(0)
        assertTrue(top("performance_3104") < top("performance_3106"))
    }

    @Test fun selectedPerformanceFollowsAllViewChoice() {
        openDebussyFromSearch()
        compose.onNodeWithTag("selection_tab_touch_전체 보기")
            .performScrollTo().performClick()
        compose.onNodeWithTag("atepp_performance_list")
            .performScrollToNode(hasTestTag("expand_performance_3106"))
        compose.onNodeWithTag("expand_performance_3106").performClick()
        compose.onNodeWithTag("selection_tab_touch_내 스타일 2")
            .performScrollTo().performClick()
        compose.onNodeWithText("Walter Gieseking").assertExists()
    }
}
