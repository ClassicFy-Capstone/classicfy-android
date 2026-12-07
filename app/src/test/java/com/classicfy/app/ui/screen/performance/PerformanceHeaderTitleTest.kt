package com.classicfy.app.ui.screen.performance

import com.classicfy.app.ui.display.formatWorkDisplayTitle
import com.classicfy.app.ui.screen.search.Work
import com.classicfy.app.ui.screen.search.matchesSearch
import com.classicfy.app.ui.screen.search.previewCardTitle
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

    /** STEP 5-A U-1: the exact "Bach, JS:" credit is removed once; anything else stays as before. */
    @Test fun abbreviatedBachCreditIsNotRepeatedAndOtherTitlesAreUnchanged() {
        val bach = "Johann Sebastian Bach"
        val title = "Bach, JS: The Well-Tempered Clavier, Book I, Prelude and Fugue No. 2 in C Minor, BWV 847: Fugue"
        val expected = "Bach: The Well-Tempered Clavier, Book I, Prelude and Fugue No. 2 in C Minor, BWV 847: Fugue"
        assertEquals(expected, formatWorkDisplayTitle(bach, title))
        assertEquals(expected, work(bach, title).performanceHeaderTitle())
        assertEquals("Bach · The Well-Tempered Clavier", formatWorkDisplayTitle(bach, "bach, js:The Well-Tempered Clavier", " · "))
        assertEquals("Bach", formatWorkDisplayTitle(bach, "Bach, JS:"))
        // Home preview cards keep their earlier text.
        assertEquals(expected, work(bach, title).previewCardTitle())
        // Not the exact credit, another composer, or a title without a credit: unchanged behavior.
        assertEquals("Bach: English Suite No. 2 in A Minor, BWV 807", formatWorkDisplayTitle(bach, "English Suite No. 2 in A Minor, BWV 807"))
        assertEquals("Bach: Bach, CPE: Solfeggietto", formatWorkDisplayTitle(bach, "Bach, CPE: Solfeggietto"))
        assertEquals("Bach: Bachianas", formatWorkDisplayTitle(bach, "Bachianas"))
        assertEquals("Busoni: Bach, JS: Chaconne", formatWorkDisplayTitle("Busoni", "Bach, JS: Chaconne"))
        assertEquals("Debussy: Suite bergamasque, CD 82, L. 75: III. Clair de lune",
            formatWorkDisplayTitle("Claude Debussy", "Debussy: Suite bergamasque, CD 82, L. 75: III. Clair de lune"))
        assertEquals("Ravel: Sonatine, M. 40: I. Modéré", formatWorkDisplayTitle("Maurice Ravel", "Ravel: Sonatine, M. 40: I. Modéré"))
        assertEquals("Chopin: Ballade No. 1", formatWorkDisplayTitle("Frédéric Chopin", "Ballade No. 1"))
    }

    /** Every bundled Bach work: no repeated credit, and the rest of the title is kept as it is. */
    @Test fun bundledBachWorksShowTheirTitleOnce() {
        val service = AteppServiceCatalog(java.io.File("src/main/assets/atepp_catalog.csv").inputStream()
            .use(com.classicfy.app.data.atepp.AteppCatalog::fromCsv))
        val bachWorks = service.catalogWorks.filter { it.composer == "Johann Sebastian Bach" }
        assertTrue(bachWorks.isNotEmpty())
        val credited = bachWorks.filter { it.title.startsWith("Bach, JS:") }
        assertTrue(credited.isNotEmpty())
        bachWorks.forEach { work ->
            val shown = work.performanceHeaderTitle()
            assertTrue(shown, shown.startsWith("Bach: ") && !shown.contains("Bach, JS:"))
            assertTrue(shown, !shown.startsWith("Bach: Bach"))
            assertEquals(work.previewCardTitle(), shown)
        }
        credited.forEach { work ->
            assertEquals("Bach: " + work.title.removePrefix("Bach, JS:").trimStart(), work.performanceHeaderTitle())
        }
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
