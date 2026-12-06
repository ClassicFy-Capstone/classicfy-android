package com.classicfy.app

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.sp
import androidx.test.platform.app.InstrumentationRegistry
import com.classicfy.app.data.remote.dto.EraGroupDto
import com.classicfy.app.data.taste.UserEraKeywords
import com.classicfy.app.ui.screen.my.MyEraTasteCards
import com.classicfy.app.ui.taste.EraTasteUiState
import com.classicfy.app.ui.taste.TasteEraGroup
import com.classicfy.app.ui.taste.TasteKeyword
import com.classicfy.app.ui.taste.serverEraKeywords
import com.classicfy.app.ui.theme.ClassicFyTheme
import java.io.FileInputStream
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** STEP 4-C-3: the MY era cards show the Backend's eraKeyword (fake Backend only). */
class MyEraKeywordUiTest {
    @get:Rule val compose = createComposeRule()

    @After fun reset() = UiTestProfile.reset()

    private fun screenshot(name: String) {
        compose.waitForIdle()
        InstrumentationRegistry.getInstrumentation().uiAutomation
            .executeShellCommand("screencap -p /sdcard/Download/$name.png")
            .use { descriptor -> FileInputStream(descriptor.fileDescriptor).use { it.readBytes() } }
    }

    private fun inCard(text: String, era: TasteEraGroup) =
        compose.onNode(hasText(text) and hasAnyAncestor(hasTestTag("my_taste_${era.name}")), useUnmergedTree = true)

    @Test fun completePartialAndAllNullCardsKeepTheirDesignAndOpenTheDetail() {
        val keywords = UserEraKeywords.from(listOf(
            listOf("역동적인", "밀당하는", "부드러운"), listOf(null, "정석적인", "또렷한"), listOf(null, null, null)))
        var opened: TasteEraGroup? = null
        compose.setContent {
            ClassicFyTheme {
                MyEraTasteCards(TasteEraGroup.activeEntries.associateWith { era ->
                    EraTasteUiState(era, emptySet(), result = null, hasInput = true, canStartAb = false,
                        serverKeywords = serverEraKeywords(keywords, era, true))
                }, onCreateTaste = {}, onTasteDetail = { opened = it })
            }
        }
        listOf("역동적인", "밀당하는", "부드러운").forEach { inCard(it, TasteEraGroup.BAROQUE).assertExists() }
        listOf("정석적인", "또렷한").forEach { inCard(it, TasteEraGroup.CLASSICAL).assertExists() }
        TasteKeyword.entries.forEach { inCard(it.label, TasteEraGroup.ROMANTIC_IMPRESSIONIST).assertDoesNotExist() }
        compose.onAllNodesWithText("#", substring = true, useUnmergedTree = true).assertCountEquals(0)
        listOf("취향 분석\n준비 중", "연주 취향 찾기", "중립적인", "균형 잡힌").forEach {
            compose.onAllNodesWithText(it, useUnmergedTree = true).assertCountEquals(0)
        }
        // Existing keyword style: 12sp, the keyword's own color; order energy -> flexibility -> texture.
        val layout = mutableListOf<TextLayoutResult>()
        inCard("역동적인", TasteEraGroup.BAROQUE).performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layout) }
        assertEquals(12.sp, layout.single().layoutInput.style.fontSize)
        assertEquals(TasteKeyword.DYNAMIC.color, layout.single().layoutInput.style.color)
        val tops = listOf("역동적인", "밀당하는", "부드러운").map {
            inCard(it, TasteEraGroup.BAROQUE).fetchSemanticsNode().boundsInRoot.top
        }
        assertEquals(tops.sorted(), tops)
        // Same card size for every state; every card (also ALL_NULL) opens its detail.
        val heights = TasteEraGroup.activeEntries.map {
            compose.onNodeWithTag("my_taste_${it.name}").fetchSemanticsNode().boundsInRoot.height
        }
        assertEquals(1, heights.distinct().size)
        assertEquals(114f, heights.first() / compose.density.density, 1f)
        TasteEraGroup.activeEntries.forEach { era ->
            compose.onNodeWithTag("my_taste_${era.name}").assert(hasClickAction()).performClick()
            assertEquals(era, opened)
        }
        screenshot("classicfy_4c3_cards")
    }

    @Test fun keywordsArriveWithTheProfileReadOnMyEntryAndOnlyForErasWithInput() {
        UiTestProfile.completedEras = setOf(EraGroupDto.CLASSICAL_TRANSITION)
        compose.setContent { ClassicFyTheme { TestClassicFyApp() } }
        compose.waitUntil(10_000) {
            compose.onAllNodesWithText("개발용 · 홈 바로가기").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("개발용 · 홈 바로가기").performClick()
        compose.onNodeWithText("MY").performClick()
        compose.waitUntil(10_000) { UiTestApiCalls.profileGets.get() == 1 }
        // Not computed yet: the existing pending card; eras without input keep the A/B prompt.
        inCard("취향 분석\n준비 중", TasteEraGroup.CLASSICAL).assertExists()
        compose.onAllNodesWithText("연주 취향 찾기", useUnmergedTree = true).assertCountEquals(2)
        screenshot("classicfy_4c3_before_keywords")
        compose.waitForIdle()
        assertEquals("no request on recomposition", 1, UiTestApiCalls.profileGets.get())

        // The Backend finished: the next MY entry shows them. Baroque has no input here.
        UiTestProfile.eraKeyword = listOf(listOf("역동적인", null, null), listOf(null, "정석적인", "또렷한"),
            listOf(null, null, null))
        compose.onNodeWithText("홈").performClick()
        compose.onNodeWithText("MY").performClick()
        compose.waitUntil(10_000) {
            compose.onAllNodes(hasText("정석적인") and hasAnyAncestor(hasTestTag("my_taste_CLASSICAL")),
                useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }
        assertEquals(2, UiTestApiCalls.profileGets.get())
        inCard("또렷한", TasteEraGroup.CLASSICAL).assertExists()
        inCard("역동적인", TasteEraGroup.BAROQUE).assertDoesNotExist()
        compose.onAllNodesWithText("연주 취향 찾기", useUnmergedTree = true).assertCountEquals(2)
        screenshot("classicfy_4c3_after_keywords")

        // The detail opens with the Backend's era keywords (STEP 4-C-4: no longer the pending text).
        compose.onNodeWithTag("my_taste_CLASSICAL").performClick()
        compose.onNodeWithText("취향 상세 설명").assertExists()
        compose.onAllNodesWithText("이 시대의 취향 분석은 준비 중이에요.").assertCountEquals(0)
        compose.onNodeWithTag("taste_summary_keywords").assertTextEquals("정석적인 또렷한")
        compose.onNodeWithContentDescription("뒤로가기").performClick()
        compose.onNodeWithText("마이 페이지").assertExists()
        assertTrue(UiTestApiCalls.profileGets.get() >= 2)
    }
}
