package com.classicfy.app.ui.screen.taste

import com.classicfy.app.ui.screen.performance.PerformanceItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The liked-performance search with made-up liked lists; no account data is involved. */
class TastePerformanceSearchTest {
    private val moonlight = PerformanceItem("performance_1", "composition_1", "Ludwig van Beethoven",
        "Piano Sonata No. 14 in C-sharp minor, Op. 27 No. 2 \"Moonlight\"", "Daniel Barenboim")
    private val clairDeLune = PerformanceItem("performance_2", "composition_2", "Claude Debussy",
        "Suite bergamasque: Clair de lune", "Pascal Rogé")
    private val nocturne = PerformanceItem("performance_3", "composition_3", "Frédéric Chopin",
        "Nocturne in E-flat major, Op. 9 No. 2", "Arthur Rubinstein")
    private val liked = listOf(moonlight, clairDeLune, nocturne)

    private fun search(term: String) = liked.filter { it.matchesTasteQuery(term) }.map { it.id }

    @Test fun englishComposerWorkAndPerformerStillMatch() {
        assertEquals(listOf("performance_1"), search("Beethoven"))
        assertEquals(listOf("performance_3"), search("Nocturne"))
        assertEquals(listOf("performance_2"), search("Rogé"))
        assertEquals(listOf("performance_1"), search("Op. 27"))
    }

    @Test fun knownKoreanComposerNamesMatchTheirEnglishComposer() {
        assertEquals(listOf("performance_1"), search("베토벤"))
        assertEquals(listOf("performance_2"), search("드뷔시"))
        assertEquals(listOf("performance_3"), search("쇼팽"))
    }

    @Test fun knownKoreanWorkNamesMatchTheirEnglishTitle() {
        assertEquals(listOf("performance_2"), search("달빛"))
        assertEquals(listOf("performance_1"), search("월광"))
        assertEquals(listOf("performance_3"), search("녹턴"))
    }

    @Test fun caseAndSurroundingSpacesAreIgnored() {
        assertEquals(listOf("performance_1"), search("  bEEthoven  "))
        assertEquals(listOf("performance_2"), search(" 달빛 "))
    }

    @Test fun blankSearchKeepsEveryLikedPerformance() {
        assertEquals(liked.map { it.id }, search(""))
        assertEquals(liked.map { it.id }, search("   "))
    }

    @Test fun unmatchedOrUnknownKoreanTextFindsNothing() {
        assertTrue(search("Mahler").isEmpty())
        assertTrue(search("말러").isEmpty())
        assertTrue(search("존재하지않는작품").isEmpty())
    }

    @Test fun onlyTheGivenLikedPerformancesCanBeFound() {
        // Beethoven is a known composer, but he is absent from this liked list.
        val withoutBeethoven = listOf(clairDeLune, nocturne)
        assertFalse(withoutBeethoven.any { it.matchesTasteQuery("베토벤") })
        assertTrue(withoutBeethoven.filter { it.matchesTasteQuery("베토벤") }.isEmpty())
    }

    private val grimaud = PerformanceItem("performance_4", "composition_4", "Maurice Ravel",
        "Gaspard de la nuit", "Hélène Grimaud")

    @Test fun accentedNamesMatchWithoutAccentsAndKeepTheirOriginalText() {
        val all = liked + grimaud
        fun find(term: String) = all.filter { it.matchesTasteQuery(term) }.map { it.id }
        assertEquals(listOf("performance_4"), find("Helene"))
        assertEquals(listOf("performance_4"), find("helene"))
        assertEquals(listOf("performance_4"), find("Grimaud"))
        assertEquals(listOf("performance_4"), find("Hélène"))
        assertEquals(listOf("performance_3"), find("Frederic"))
        assertEquals(listOf("performance_2"), find("roge"))
        assertEquals("Hélène Grimaud", grimaud.performer)
    }

    @Test fun partialKoreanComposerNameAlsoFindsLikedPerformances() {
        assertEquals(listOf("performance_3"), search("쇼"))
        assertTrue(search("슈").isEmpty())
    }
}
