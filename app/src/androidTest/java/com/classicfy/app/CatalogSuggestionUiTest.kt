package com.classicfy.app

import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import com.classicfy.app.ui.theme.ClassicFyTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** Server-mode typing suggestions come from the Backend work list, loaded once per session. */
class CatalogSuggestionUiTest {
    @get:Rule val compose = createComposeRule()

    /** Nodes showing [text]; the search field itself counts as one while it holds the text. */
    private fun count(text: String) = runCatching {
        compose.onAllNodesWithText(text).fetchSemanticsNodes().size
    }.getOrDefault(0)

    private fun type(text: String) {
        compose.onNode(hasSetTextAction()).performTextClearance()
        compose.onNode(hasSetTextAction()).performTextInput(text)
        compose.waitForIdle()
    }

    @Test fun suggestionsUseTheBackendListLoadedOnceAndOpenResults() {
        UiTestApiCalls.catalogListPages.set(0)
        compose.setContent { ClassicFyTheme { TestClassicFyApp() } }
        compose.waitUntil(30_000) { count("개발용 · 홈 바로가기") > 0 }
        compose.onNodeWithText("개발용 · 홈 바로가기").performClick()

        // A whole Backend title is offered only once the list arrived (before: composers only).
        val clair = "Suite bergamasque: III. Clair de lune"
        type("Clair")
        compose.waitUntil(10_000) { count(clair) == 1 }
        val pages = UiTestApiCalls.catalogListPages.get()
        assertTrue("the list was loaded page by page", pages > 0)

        // A bundled per-performance title variant is no longer offered.
        type("(300k)")
        assertEquals(0, count("Piano Sonata No. 12 in F Major, K. 332 (300k): II. Adagio - Remastered"))
        // Backend composer names and the Korean names stay (field + suggestion row).
        type("Mozart")
        compose.waitUntil(5_000) { count("Wolfgang Amadeus Mozart") == 1 }
        type("모차르트")
        compose.waitUntil(5_000) { count("모차르트") == 2 }
        type("달빛")
        compose.waitUntil(5_000) { count("달빛") == 2 }
        assertEquals("typing sends no list request", pages, UiTestApiCalls.catalogListPages.get())

        // Choosing a suggestion fills the field and opens the usual results.
        type("Clair")
        compose.onNodeWithText(clair).performClick()
        compose.waitUntil(10_000) {
            runCatching { compose.onNodeWithTag("search_results_back_button").assertExists(); true }
                .getOrDefault(false)
        }
        compose.onNodeWithText("Debussy: Suite bergamasque: III. Clair de lune").assertExists()

        // Leaving home and coming back reuses the list.
        compose.onNodeWithTag("bottom_destination_MY").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("bottom_destination_홈").performClick()
        compose.waitForIdle()
        type("Beethoven")
        compose.waitUntil(5_000) { count("Ludwig van Beethoven") == 1 }
        assertEquals("no second list load in the session", pages, UiTestApiCalls.catalogListPages.get())
    }
}
