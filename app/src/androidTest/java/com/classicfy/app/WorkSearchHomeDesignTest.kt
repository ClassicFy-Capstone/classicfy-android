package com.classicfy.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.classicfy.app.ui.screen.search.Work
import com.classicfy.app.ui.screen.search.WorkSearchScreen
import com.classicfy.app.ui.screen.performance.PerformanceItem
import com.classicfy.app.ui.theme.ClassicFyTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class WorkSearchHomeDesignTest {
    @get:Rule val compose = createComposeRule()

    private val first = Work("debussy_clair_de_lune", "Claude Debussy",
        "Claude Debussy: Suite bergamasque: III. Clair de lune", null)
    private val second = Work("atepp_composition_123", "Franz Liszt",
        "12 Etudes d'exécution transcendante, S.139: No.5 Feux follets (Allegretto)", null)
    private val baroque = Work("atepp_composition_546", "Johann Sebastian Bach",
        "The Well-Tempered Clavier, Book I: No. 1 in C Major, BWV 846: Prelude", null)
    private val previews = listOf(
        PerformanceItem("atepp_03104", first.id, first.composer, first.title, "Emil Gilels"),
        PerformanceItem("atepp_00442", second.id, second.composer, second.title, "Sviatoslav Richter"),
        PerformanceItem("atepp_02648", baroque.id, baroque.composer, baroque.title, "Sviatoslav Richter")
    ).associateBy { it.workId }

    @Test fun compactHeaderKeepsFortyEightDpInputAndResultsBackAction() {
        compose.setContent {
            ClassicFyTheme {
                WorkSearchScreen(works = listOf(first, second, baroque),
                    catalogWorks = listOf(first, second, baroque),
                    previewPerformances = previews,
                    onWorkClick = {}, onSearchTabClick = {}, onTasteTabClick = {},
                    onMyTabClick = {})
            }
        }
        compose.onNodeWithText("작품 검색").assertDoesNotExist()
        compose.onNodeWithText("이어서 탐색하기").assertDoesNotExist()
        compose.onNodeWithTag("search_home_logo").assertExists()
        compose.onNodeWithText("추천 연주").assertExists()
        compose.onNodeWithText("차분한 바로크").assertExists()
        compose.onNodeWithText("시연용").assertDoesNotExist()
        val field = compose.onNodeWithTag("work_search_field").getUnclippedBoundsInRoot()
        val visual = compose.onNodeWithTag("work_search_field_visual", useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
        assertEquals(48f, (field.bottom - field.top).value, 0.5f)
        assertEquals(38f, (visual.bottom - visual.top).value, 0.5f)
        assertTrue(field.left > 48.dp)

        compose.onNodeWithTag("work_search_field").performTextInput("Feux follets")
        compose.onNodeWithTag("work_search_field").performImeAction()
        compose.onNodeWithTag("search_results_back_button").assertIsDisplayed()
        compose.onNodeWithTag("search_home_logo").assertDoesNotExist()
        compose.onNodeWithContentDescription("새 검색 시작하기").performClick()
        compose.onNodeWithTag("search_home_logo").assertExists()
        compose.onNodeWithText("추천 연주").assertExists()
    }

    @Test fun previewCardsUseWorkIdsAndDoNotRepeatComposer() {
        var chosen: Pair<String, String>? = null
        compose.setContent {
            ClassicFyTheme {
                WorkSearchScreen(works = listOf(first, second, baroque),
                    catalogWorks = listOf(first, second, baroque),
                    previewPerformances = previews,
                    onPerformanceClick = { workId, id -> chosen = workId to id },
                    onWorkClick = {}, onSearchTabClick = {}, onTasteTabClick = {},
                    onMyTabClick = {})
            }
        }
        compose.onNodeWithText("Debussy: Suite bergamasque: III. Clair de lune")
            .assertExists().performClick()
        compose.runOnIdle { assertEquals(first.id to "atepp_03104", chosen) }
        compose.onNodeWithText(first.title).assertDoesNotExist()
        compose.onNodeWithText("Liszt: 12 Etudes d'exécution transcendante, S.139: No.5 Feux follets (Allegretto)").assertExists()
        compose.onNodeWithText("Bach: The Well-Tempered Clavier, Book I: No. 1 in C Major, BWV 846: Prelude").assertExists()
        compose.onNodeWithText("Emil Gilels").assertExists()
    }

    @Test fun fullNameSurnameAndWorkTitleSearchShowTheSameShortDisplayName() {
        val mozart = Work("mozart_k280", "Wolfgang Amadeus Mozart",
            "Piano Sonata No. 2 in F Major, K. 280", null)
        var selectedId: String? = null
        compose.setContent {
            ClassicFyTheme {
                WorkSearchScreen(works = listOf(mozart), catalogWorks = emptyList(),
                    onWorkClick = { selectedId = it },
                    onSearchTabClick = {}, onTasteTabClick = {}, onMyTabClick = {})
            }
        }
        for (query in listOf("Wolfgang Amadeus Mozart", "Mozart", "K. 280")) {
            compose.onNodeWithTag("work_search_field").performTextInput(query)
            compose.onNodeWithTag("work_search_field").performImeAction()
            compose.onNodeWithText("Mozart: Piano Sonata No. 2 in F Major, K. 280")
                .assertExists().performClick()
            compose.runOnIdle { assertEquals(mozart.id, selectedId) }
            compose.onNodeWithTag("search_results_back_button").performClick()
        }
    }

    @Test fun narrowHeaderAtLargeFontKeepsSearchUsable() {
        val deviceDensity = compose.density.density
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(deviceDensity, 1.5f)) {
                ClassicFyTheme {
                    Box(Modifier.width(320.dp).height(640.dp)) {
                        WorkSearchScreen(works = listOf(first), catalogWorks = listOf(first),
                            previewPerformances = previews,
                            recentWorkIds = listOf(first.id),
                            onWorkClick = {}, onSearchTabClick = {}, onTasteTabClick = {},
                            onMyTabClick = {})
                    }
                }
            }
        }
        val field = compose.onNodeWithTag("work_search_field").getUnclippedBoundsInRoot()
        val visual = compose.onNodeWithTag("work_search_field_visual", useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
        assertEquals(48f, (field.bottom - field.top).value, 0.5f)
        assertEquals(38f, (visual.bottom - visual.top).value, 0.5f)
        compose.onNodeWithTag("search_home_logo").assertExists()
        compose.onNodeWithText("이어서 탐색하기").assertExists()
        compose.onNodeWithTag("recent_work_${first.id}").assertExists()
        compose.onNodeWithTag("work_search_field").performTextInput("Clair")
        compose.onNodeWithTag("work_search_field").performImeAction()
        compose.onNodeWithTag("search_results_back_button").assertIsDisplayed()
    }

    @Test fun continuationCardsUseTheGivenOrderAndTheirOwnClickAction() {
        var recentChosen: String? = null
        var newChosen: String? = null
        compose.setContent {
            ClassicFyTheme {
                WorkSearchScreen(works = listOf(first, second, baroque),
                    catalogWorks = listOf(first, second, baroque),
                    previewPerformances = previews,
                    recentWorkIds = listOf(baroque.id, second.id, first.id),
                    onRecentWorkClick = { recentChosen = it },
                    onWorkClick = { newChosen = it },
                    onSearchTabClick = {}, onTasteTabClick = {}, onMyTabClick = {})
            }
        }
        compose.onNodeWithText("이어서 탐색하기").assertExists()
        compose.onNodeWithText("추천 연주").assertExists()
        val firstCard = compose.onNodeWithTag("recent_work_${baroque.id}")
        val secondCard = compose.onNodeWithTag("recent_work_${second.id}")
        assertTrue(firstCard.getUnclippedBoundsInRoot().left <
            secondCard.getUnclippedBoundsInRoot().left)
        compose.onNodeWithTag("recent_work_row")
            .performScrollToNode(hasTestTag("recent_work_${first.id}"))
        compose.onNodeWithTag("recent_work_${first.id}").performClick()
        compose.runOnIdle {
            assertEquals(first.id, recentChosen)
            assertEquals(null, newChosen)
        }
    }
}
