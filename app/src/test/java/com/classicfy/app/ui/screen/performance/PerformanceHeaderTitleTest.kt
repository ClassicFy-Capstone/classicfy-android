package com.classicfy.app.ui.screen.performance

import com.classicfy.app.ui.display.formatWorkDisplayTitle
import com.classicfy.app.ui.screen.search.Work
import com.classicfy.app.ui.screen.search.matchesSearch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PerformanceHeaderTitleTest {
    private fun work(composer: String, title: String) = Work("work_id", composer, title, null)

    @Test fun catalogComposerNamesUseExplicitSurnamesInEveryWorkTitle() {
        val names = mapOf(
            "Alexander Scriabin" to "Scriabin",
            "Claude Debussy" to "Debussy",
            "Edvard Grieg" to "Grieg",
            "Franz Joseph Haydn" to "Haydn",
            "Franz Liszt" to "Liszt",
            "Franz Schubert" to "Schubert",
            "Frédéric Chopin" to "Chopin",
            "Johann Sebastian Bach" to "Bach",
            "Johannes Brahms" to "Brahms",
            "Ludwig van Beethoven" to "Beethoven",
            "Maurice Ravel" to "Ravel",
            "Modest Mussorgsky" to "Mussorgsky",
            "Pyotr Ilyich Tchaikovsky" to "Tchaikovsky",
            "Robert Schumann" to "Schumann",
            "Sergei Rachmaninoff" to "Rachmaninoff",
            "Wolfgang Amadeus Mozart" to "Mozart"
        )
        names.forEach { (composer, surname) ->
            val original = work(composer, "Piano Sonata No. 2 in F Major, K. 280")
            val displayTitle = "$surname: ${original.title}"
            assertEquals(displayTitle, formatWorkDisplayTitle(original.composer, original.title))
            assertEquals(displayTitle, original.performanceHeaderTitle())
            assertEquals(composer, original.composer)
        }
    }

    @Test fun unknownComposerKeepsItsOriginalName() {
        assertEquals("Ana María de la Cruz: Nocturne",
            work("Ana María de la Cruz", "Nocturne").performanceHeaderTitle())
    }

    @Test fun titleStartingWithComposerIsNotRepeated() {
        assertEquals("Mozart: Piano Sonata No. 2 in F Major, K. 280",
            work("Wolfgang Amadeus Mozart",
                "Wolfgang Amadeus Mozart: Piano Sonata No. 2 in F Major, K. 280")
                .performanceHeaderTitle())
        assertEquals("Debussy: Suite bergamasque: III. Clair de lune",
            work("Claude Debussy", "Debussy: Suite bergamasque: III. Clair de lune")
                .performanceHeaderTitle())
        assertEquals("Bach: Bachianas",
            work("Johann Sebastian Bach", "Bachianas").performanceHeaderTitle())
        assertEquals("Liszt: 12 Etudes · Franz Liszt recording",
            formatWorkDisplayTitle("Franz Liszt",
                "Franz Liszt: 12 Etudes · Franz Liszt recording"))
        assertEquals("Bach · Partita No. 4",
            formatWorkDisplayTitle("Johann Sebastian Bach", "Bach: Partita No. 4", " · "))
    }

    @Test fun searchStillUsesSourceComposerAndWorkTitle() {
        val mozart = work("Wolfgang Amadeus Mozart", "Piano Sonata No. 2 in F Major, K. 280")
        val beethoven = work("Ludwig van Beethoven", "Piano Sonata No. 14")
        for ((item, queries) in listOf(
            mozart to listOf("Wolfgang Amadeus Mozart", "Mozart", "K. 280"),
            beethoven to listOf("Ludwig van Beethoven", "Beethoven", "No. 14")
        )) {
            queries.forEach { query -> assertTrue(item.matchesSearch(query)) }
        }
    }
}
