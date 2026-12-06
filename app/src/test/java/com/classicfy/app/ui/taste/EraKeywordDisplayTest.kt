package com.classicfy.app.ui.taste

import com.classicfy.app.data.taste.UserEraKeywords
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** STEP 4-C-3: the MY cards show the Backend's per-era keywords (eraKeyword) as given. */
class EraKeywordDisplayTest {
    private val computed = UserEraKeywords.from(listOf(
        listOf("역동적인", "밀당하는", "부드러운"), // baroque: COMPLETE
        listOf(null, "정석적인", "또렷한"),        // classical_transition: PARTIAL
        listOf<String?>(null, null, null)        // romantic_impressionist: ALL_NULL
    ))

    private fun state(era: TasteEraGroup, keywords: UserEraKeywords, hasInput: Boolean = true) =
        EraTasteUiState(era, emptySet(), result = null, hasInput = hasInput,
            serverKeywords = serverEraKeywords(keywords, era, hasInput))

    @Test fun threeErasMapInOrderWithTheExistingKeywords() {
        assertEquals(listOf(TasteKeyword.DYNAMIC, TasteKeyword.PUSH_PULL, TasteKeyword.SOFT),
            serverEraKeywords(computed, TasteEraGroup.BAROQUE, true))
        assertEquals(listOf(TasteKeyword.STEADY, TasteKeyword.CLEAR),
            serverEraKeywords(computed, TasteEraGroup.CLASSICAL, true))
        assertEquals(emptyList<TasteKeyword>(),
            serverEraKeywords(computed, TasteEraGroup.ROMANTIC_IMPRESSIONIST, true))
    }

    @Test fun completePartialAndAllNullWithInputAreReadyAndOpenTheDetail() {
        TasteEraGroup.activeEntries.forEach { era ->
            assertEquals(TasteAnalysisStatus.REAL_READY, state(era, computed).status)
        }
        assertEquals(listOf("정석적인", "또렷한"),
            state(TasteEraGroup.CLASSICAL, computed).displayKeywords.map { it.label })
        assertTrue(state(TasteEraGroup.ROMANTIC_IMPRESSIONIST, computed).displayKeywords.isEmpty())
    }

    @Test fun notComputedAndMalformedKeepThePendingState() {
        val old = UserEraKeywords.from(null) // also an older Backend without keywords yet
        val malformed = UserEraKeywords.from(listOf(listOf("밀당하는", null, null)))
        listOf(old, malformed).forEach { keywords ->
            assertNull(serverEraKeywords(keywords, TasteEraGroup.BAROQUE, true))
            assertEquals(TasteAnalysisStatus.PENDING, state(TasteEraGroup.BAROQUE, keywords).status)
        }
    }

    @Test fun noInputKeepsTheEmptyCardEvenWithKeywords() {
        assertNull(serverEraKeywords(computed, TasteEraGroup.BAROQUE, hasInput = false))
        assertEquals(TasteAnalysisStatus.EMPTY, state(TasteEraGroup.BAROQUE, computed, hasInput = false).status)
    }

    @Test fun anExistingAnalysisResultStillDecidesTheKeywords() {
        val keywords = listOf(TasteKeyword.CALM, TasteKeyword.STEADY, TasteKeyword.CLEAR)
        val result = TasteAnalysisResult(TasteEraGroup.CLASSICAL, TasteAnalysisSource.MOCK, setOf("p"),
            keywords.map { TasteAxisResult(it, emptyList()) })
        val state = EraTasteUiState(TasteEraGroup.CLASSICAL, setOf("p"), result,
            serverKeywords = listOf(TasteKeyword.DYNAMIC))
        assertEquals(keywords, state.displayKeywords)
        assertEquals(TasteAnalysisStatus.MOCK_READY, state.status)
    }
}
