package com.classicfy.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.material3.Text
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.classicfy.app.data.atepp.AteppCatalogAssets
import com.classicfy.app.data.remote.dto.CompositionDto
import com.classicfy.app.data.remote.dto.EraGroupDto
import com.classicfy.app.data.remote.dto.PerformanceDetailDto
import com.classicfy.app.data.remote.dto.RecommendationResponseDto
import com.classicfy.app.data.remote.dto.RecommendedPerformanceDto
import com.classicfy.app.data.remote.result.ApiResult
import com.classicfy.app.ui.audio.PlaybackController
import com.classicfy.app.ui.catalog.RemoteWorkPerformances
import com.classicfy.app.ui.catalog.WorkCatalogSource
import com.classicfy.app.ui.catalog.WorkPerformancesCache
import com.classicfy.app.ui.screen.performance.AteppServiceCatalog
import com.classicfy.app.ui.screen.performance.PerformanceRecommendation
import com.classicfy.app.ui.screen.performance.PerformanceSelectionScreen
import com.classicfy.app.ui.screen.performance.RecommendationPersonalization
import com.classicfy.app.ui.screen.performance.RecommendationTabs
import com.classicfy.app.ui.theme.ClassicFyTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** Android 6단계 STEP 3-B: the work screen with Backend recommendation answers (8절 rules). */
class RemoteRecommendationUiTest {
    @get:Rule val compose = createComposeRule()

    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val service by lazy { AteppServiceCatalog(AteppCatalogAssets.load(context)) }
    private val playback by lazy { PlaybackController(context) }
    private val workId = "composition_655"

    @After fun release() { compose.runOnIdle { playback.release() } }

    /** The work's real performances; [ranks] gives each one's rank by ID (missing = unranked). */
    private fun tabs(ranks: Map<String, Int>, reason: String?): RecommendationTabs {
        val all = service.performancesFor(workId).map { item ->
            val rank = ranks[item.id]
            PerformanceRecommendation(item, rank?.let { 1f - it / 10f }, null, null, null, null, rank = rank)
        }.sortedWith(compareBy(nullsLast()) { it.rank })
        return RecommendationTabs(all, emptyList(), emptyList(),
            RecommendationPersonalization(reason, "unknown"))
    }

    private fun show(tabs: RecommendationTabs, initialId: String? = null) = compose.setContent {
        ClassicFyTheme {
            PerformanceSelectionScreen(
                workId = workId, initialPerformanceId = initialId, homePerformanceEntry = initialId != null,
                works = service.works, serviceCatalog = service, serviceOnly = true,
                playbackController = playback, remoteTabs = tabs,
                onBackClick = {}, onWorkClick = {}, onDirectPlay = {},
                favoriteIds = emptySet(), onFavoriteToggle = {},
                onSearchTabClick = {}, onTasteTabClick = {}, onMyTabClick = {}
            )
        }
    }

    private val ids get() = service.performancesFor(workId).map { it.id }

    @Test fun unavailableShowsTheWholeListWithoutStyleOrSort() {
        assertTrue(ids.size >= 4)
        show(tabs(emptyMap(), "no_taste_input"))
        listOf("내 스타일 1", "다른 스타일 1", "전체 보기").forEach { compose.onNodeWithText(it).assertDoesNotExist() }
        compose.onNodeWithTag("personalized_sort_control").assertDoesNotExist()
        listOf("취향을 알려주시면", "취향을 분석하고").forEach {
            compose.onNodeWithText(it, substring = true).assertDoesNotExist()
        }
        ids.forEach { id ->
            compose.onNodeWithTag("atepp_performance_list").performScrollToNode(hasTestTag("favorite_$id"))
        }
    }

    @Test fun styleButtonsFollowTheBackendRankNotTheCatalogOrder() {
        // Reverse catalog order: the last performance is the closest.
        val ranks = ids.reversed().mapIndexed { index, id -> id to index + 1 }.toMap()
        show(tabs(ranks, null))
        fun performerOf(id: String) = service.performancesFor(workId).first { it.id == id }.performer
        compose.onNodeWithTag("selection_tab_touch_내 스타일 1").performScrollTo().performClick()
        compose.onAllNodesWithText(performerOf(ids.last())).onFirst().assertExists()
        compose.onNodeWithTag("selection_tab_touch_다른 스타일 1").performScrollTo().performClick()
        compose.onAllNodesWithText(performerOf(ids.first())).onFirst().assertExists()
        compose.onNodeWithText("다른 스타일 2").assertExists()
        compose.onNodeWithText("선택한 연주").assertDoesNotExist()
        compose.onNodeWithTag("selection_tab_touch_전체 보기").performScrollTo().performClick()
        compose.onNodeWithTag("personalized_sort_control").assertIsEnabled()
        compose.onNodeWithText("데모 정렬").assertDoesNotExist()
        fun top(id: String) = compose.onNodeWithTag("favorite_$id").fetchSemanticsNode().boundsInRoot.top
        // Near: rank 1 (the last catalog entry) is at the top of the list.
        compose.onNodeWithTag("favorite_${ids.last()}").assertIsDisplayed()
        assertTrue(top(ids.last()) < top(ids[ids.size - 2]))
        // Far: the exact reverse, and the list moves back to its top (no manual scroll here).
        compose.onNodeWithTag("personalized_sort_control").performClick()
        compose.onNodeWithTag("favorite_${ids.first()}").assertIsDisplayed()
        assertTrue(top(ids.first()) < top(ids[1]))
    }

    @Test fun homeEntryKeepsTheSelectionAndRanksTheRestWithoutDuplicates() {
        val ranks = ids.mapIndexed { index, id -> id to index + 1 }.toMap()
        show(tabs(ranks, null), initialId = ids[0])
        listOf("선택한 연주", "내 스타일 1", "다른 스타일 1", "다른 스타일 2").forEach {
            compose.onNodeWithText(it).assertExists()
        }
        compose.onNodeWithText("내 스타일 2").assertDoesNotExist()
        compose.onNodeWithTag("favorite_${ids[0]}").assertExists()
        // My style is rank 2 because rank 1 is the selection itself.
        compose.onNodeWithTag("selection_tab_touch_내 스타일 1").performScrollTo().performClick()
        compose.onNodeWithTag("favorite_${ids[1]}").assertExists()
        compose.onNodeWithTag("favorite_${ids[0]}").assertDoesNotExist()
    }

    @Test fun reopeningAWorkRequestsTheRankingAgainButNotTheWork() {
        val calls = mutableListOf<String>()
        var reason by mutableStateOf<String?>("not_computed")
        val source = object : WorkCatalogSource {
            override suspend fun composition(compositionId: String): ApiResult<CompositionDto> {
                calls += "composition"
                return ApiResult.Success(CompositionDto(workId, "Suite bergamasque: III. Clair de lune",
                    "composer_3", "Claude Debussy", EraGroupDto.ROMANTIC_IMPRESSIONIST, 1))
            }
            override suspend fun compositionRecommendations(compositionId: String):
                ApiResult<RecommendationResponseDto> {
                calls += "recommendations"
                val rank = if (reason == null) 1 else null
                val item = RecommendedPerformanceDto("performance_3104", "artist", "Emil Gilels", null,
                    EraGroupDto.ROMANTIC_IMPRESSIONIST, null, null, null, 300.0, rank, rank?.let { 0.5 })
                return ApiResult.Success(RecommendationResponseDto(workId, EraGroupDto.ROMANTIC_IMPRESSIONIST,
                    if (reason == null) "personalized" else "unavailable", reason, "unknown",
                    1, if (rank == null) 0 else 1, listOf(item)))
            }
            override suspend fun performance(performanceId: String): ApiResult<PerformanceDetailDto> =
                error("not requested without a selection")
        }
        val cache = WorkPerformancesCache()
        var open by mutableStateOf(true)
        compose.setContent {
            if (open) RemoteWorkPerformances(workId, null, source, cache, { null }, {}) { loaded ->
                Text(loaded.tabs.personalization?.unavailableReason ?: "personalized")
            }
        }
        compose.onNodeWithText("not_computed").assertExists()
        compose.runOnIdle { assertEquals(listOf("composition", "recommendations"), calls) }
        // The AI finishes while the screen is closed; reopening shows the new ranking.
        compose.runOnIdle { open = false; reason = null }
        compose.runOnIdle { open = true }
        compose.onNodeWithText("personalized").assertExists()
        compose.runOnIdle {
            assertEquals(listOf("composition", "recommendations", "recommendations"), calls)
        }
        // Recomposition alone does not request again.
        compose.runOnIdle { reason = "unused" }
        compose.waitForIdle()
        compose.runOnIdle { assertEquals(3, calls.size) }
    }
}
