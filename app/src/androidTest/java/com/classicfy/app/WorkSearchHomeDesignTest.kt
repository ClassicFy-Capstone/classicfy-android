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
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.classicfy.app.ui.screen.search.Work
import com.classicfy.app.data.atepp.AteppCatalogAssets
import com.classicfy.app.ui.screen.performance.AteppServiceCatalog
import com.classicfy.app.ui.screen.search.WorkSearchScreen
import com.classicfy.app.ui.screen.performance.PerformanceItem
import com.classicfy.app.ui.theme.ClassicFyTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import androidx.test.platform.app.InstrumentationRegistry

class WorkSearchHomeDesignTest {
    @get:Rule val compose = createComposeRule()

    private val first = Work("debussy_clair_de_lune", "Claude Debussy",
        "Claude Debussy: Suite bergamasque: III. Clair de lune", null)
    private val second = Work("atepp_composition_123", "Franz Liszt",
        "12 Etudes d'exécution transcendante, S.139: No.5 Feux follets (Allegretto)", null)
    private val baroque = Work("atepp_composition_546", "Johann Sebastian Bach",
        "The Well-Tempered Clavier, Book I: No. 1 in C Major, BWV 846: Prelude", null)
    private val recommended = Work("atepp_composition_1141", "Wolfgang Amadeus Mozart",
        "Piano Sonata No. 17 in B-Flat Major, K. 570: II. Adagio", null)
    private val exploring = Work("atepp_composition_723", "Maurice Ravel",
        "Gaspard de la Nuit: III. Scarbo. Modéré", null)
    private val calm = Work("atepp_composition_559", "Johann Sebastian Bach",
        "Bach, JS: The Well-Tempered Clavier, Book I: Fugue No. 2 in C Minor, BWV 847", null)
    private val romantic = Work("atepp_composition_220", "Robert Schumann",
        "Kreisleriana, Op. 16", null)
    private val allWorks = listOf(first, second, baroque, recommended, exploring, calm, romantic)
    private val previews = listOf(
        PerformanceItem("atepp_05524", recommended.id, recommended.composer, recommended.title,
            "Daniel Barenboim"),
        PerformanceItem("atepp_03565", exploring.id, exploring.composer, exploring.title,
            "Friedrich Gulda"),
        PerformanceItem("atepp_02700", calm.id, calm.composer, calm.title,
            "Daniel Barenboim"),
        PerformanceItem("atepp_01120", romantic.id, romantic.composer, romantic.title,
            "Vladimir Ashkenazy")
    ).associateBy { it.id }

    @Test fun fiveVisitedDemoWorksShowNewestFirstWithProvidedCovers() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val service = AteppServiceCatalog(AteppCatalogAssets.load(context))
        val ids = listOf("atepp_composition_673", "atepp_composition_667",
            "atepp_composition_1544", "atepp_composition_649", "atepp_composition_723")
        var selected: String? = null
        compose.setContent {
            ClassicFyTheme {
                WorkSearchScreen(works = service.catalogWorks,
                    catalogWorks = service.catalogWorks,
                    recentWorkIds = ids,
                    onRecentWorkClick = { selected = it },
                    onWorkClick = {}, onSearchTabClick = {}, onTasteTabClick = {},
                    onMyTabClick = {})
            }
        }
        compose.onNodeWithText("탐색중인 곡").assertDoesNotExist()
        val row = compose.onNodeWithTag("recent_work_row")
        ids.forEachIndexed { index, id ->
            row.performScrollToNode(hasTestTag("recent_work_$id"))
            compose.onNodeWithTag("recent_work_$id").assertExists()
            compose.onNodeWithTag("home_cover_album_${"%02d".format(10 - index)}.jpg",
                useUnmergedTree = true).assertExists()
        }
        row.performScrollToNode(hasTestTag("recent_work_${ids[2]}"))
        compose.onNodeWithTag("recent_work_${ids[2]}").performClick()
        compose.runOnIdle { assertEquals(ids[2], selected) }
    }

    @Test fun compactHeaderKeepsFortyEightDpInputAndResultsBackAction() {
        compose.setContent {
            ClassicFyTheme {
                WorkSearchScreen(works = listOf(first, second, baroque),
                    catalogWorks = allWorks,
                    previewPerformances = previews,
                    onWorkClick = {}, onSearchTabClick = {}, onTasteTabClick = {},
                    onMyTabClick = {})
            }
        }
        compose.onNodeWithText("작품 검색").assertDoesNotExist()
        compose.onNodeWithText("이어서 탐색하기").assertDoesNotExist()
        compose.onNodeWithTag("search_home_logo").assertExists()
        compose.onNodeWithText("추천 연주").assertExists()
        compose.onNodeWithText("탐색중인 곡").assertDoesNotExist()
        compose.onNodeWithText("차분한 바로크").assertExists()
        compose.onNodeWithText("부드러운 낭만주의").assertExists()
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
                    catalogWorks = allWorks,
                    previewPerformances = previews,
                    onPerformanceClick = { workId, id -> chosen = workId to id },
                    onWorkClick = {}, onSearchTabClick = {}, onTasteTabClick = {},
                    onMyTabClick = {})
            }
        }
        compose.onNodeWithTag("recommended_performance_atepp_05524").performClick()
        compose.runOnIdle { assertEquals(recommended.id to "atepp_05524", chosen) }
        compose.onNodeWithText(first.title).assertDoesNotExist()
        compose.onNodeWithText("Mozart: Piano Sonata No. 17 in B-Flat Major, K. 570: II. Adagio")
            .assertExists()
        compose.onNodeWithText("Bach: The Well-Tempered Clavier, Book I: Fugue No. 2 in C Minor, BWV 847")
            .assertExists()
        compose.onNodeWithText("Bach: Bach, JS: The Well-Tempered Clavier, Book I: Fugue No. 2 in C Minor, BWV 847")
            .assertDoesNotExist()
        assertTrue(compose.onAllNodesWithText("Daniel Barenboim")
            .fetchSemanticsNodes().isNotEmpty())
    }

    @Test fun recentWorkAndCuratedPerformanceCardsKeepDistinctEntryRoutes() {
        var selectedWork: String? = null
        var selectedPerformance: Pair<String, String>? = null
        compose.setContent {
            ClassicFyTheme {
                WorkSearchScreen(works = allWorks, catalogWorks = allWorks,
                    previewPerformances = previews,
                    recentWorkIds = listOf(exploring.id),
                    onWorkClick = { selectedWork = it },
                    onRecentWorkClick = { selectedWork = it },
                    onPerformanceClick = { workId, id -> selectedPerformance = workId to id },
                    onSearchTabClick = {}, onTasteTabClick = {}, onMyTabClick = {})
            }
        }
        compose.onNodeWithText("탐색중인 곡").assertDoesNotExist()
        compose.onNodeWithTag("recent_work_${exploring.id}")
            .performScrollTo().performClick()
        compose.onNodeWithTag("home_cover_album_06.jpg", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Friedrich Gulda").assertDoesNotExist()
        compose.runOnIdle {
            assertEquals(exploring.id, selectedWork)
            assertEquals(null, selectedPerformance)
        }
        compose.onNodeWithTag("romantic_performance_atepp_01120")
            .performScrollTo()
        compose.onNodeWithTag("work_search_content_list").performTouchInput { swipeUp() }
        compose.onNodeWithTag("romantic_performance_atepp_01120")
            .assertIsDisplayed().performClick()
        compose.runOnIdle {
            assertEquals(romantic.id to "atepp_01120", selectedPerformance)
        }
        compose.onNodeWithTag("home_cover_album_15.jpg", useUnmergedTree = true).assertExists()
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
                    catalogWorks = allWorks,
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
