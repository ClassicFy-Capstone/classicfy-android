package com.classicfy.app.ui.taste

import com.classicfy.app.ui.screen.taste.debugTasteExamples
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DebugTasteExamplesTest {
    @Test fun examplesUseExistingIdsWithoutChangingRealTaste() {
        val session = TasteSessionState()
        val examples = debugTasteExamples(session.favoritePerformanceIds, isDebuggable = true)
        assertEquals(
            listOf("bach_goldberg_0", "beethoven_moonlight_0", "mozart_requiem_0"),
            examples.map { it.id }
        )
        assertTrue(session.favoritePerformanceIds.isEmpty())
        assertTrue(TasteEraGroup.entries.none(session::hasTaste))
        assertNull(session.coldStartRecord)

        session.addFavorite(examples.first().id)
        assertTrue(session.hasTaste(TasteEraGroup.BAROQUE_CLASSICAL))
        assertEquals(2, debugTasteExamples(session.favoritePerformanceIds, true).size)
        session.removeFavorite(examples.first().id)
        assertEquals(2, debugTasteExamples(
            session.favoritePerformanceIds, true,
            previouslyFavoritedIds = session.favoriteAddedAtById.keys
        ).size)
    }

    @Test fun releaseNeverShowsExamples() {
        assertTrue(debugTasteExamples(emptySet(), isDebuggable = false).isEmpty())
        assertTrue(
            debugTasteExamples(setOf("bach_goldberg_0"), isDebuggable = false).isEmpty()
        )
    }
}
