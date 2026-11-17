package com.classicfy.app.ui.screen.performance

import com.classicfy.app.data.atepp.AteppCatalog
import com.classicfy.app.ui.screen.search.mockWorks
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AteppRecommendationTest {
    private fun source() = File("src/main/assets/atepp_catalog.csv").inputStream()
        .use(AteppCatalog::fromCsv)

    @Test
    fun serviceCardsUseOnlyReviewedIdsAndPreciseSourceMetadata() {
        val service = AteppServiceCatalog(source())
        val work = requireNotNull(service.works.find { it.id == AteppServiceAllowlist.workId })
        assertEquals("Claude Debussy", work.composer)
        assertEquals("Suite bergamasque: III. Clair de lune", work.title)
        val tabs = recommendationsFor(work, service)
        assertEquals(listOf("atepp_03104", "atepp_03108"), tabs.all.map { it.performance.id })
        assertTrue(tabs.myStyle.isEmpty())
        assertTrue(tabs.differentStyle.isEmpty())
        assertTrue(tabs.all.all { it.similarityScore == null && it.category == null })
        val expected = listOf(
            Triple("Emil Gilels", "-w2XgZpMMwc", 14.8329 to 43.4766),
            Triple("Daniel Barenboim", "5U-SCt8XP5c", 14.9674 to 41.3867)
        )
        tabs.all.zip(expected).forEach { (card, checked) ->
            val item = card.performance
            val video = requireNotNull(service.metadataFor(item.id))
            assertEquals(checked.first, item.performer)
            assertEquals(checked.second, card.videoId)
            assertEquals(checked.third.first, card.highlightStartSeconds)
            assertEquals(checked.third.second, card.highlightEndSeconds)
            assertEquals(checked.third.first, video.startSeconds)
            assertEquals(checked.third.second, video.endSeconds)
            assertEquals(false, video.humanVerified)
            assertEquals("matched_auto", video.matchStatus)
            assertEquals(item.id, service.performanceByAndroidId(item.id)?.id)
            assertEquals(item.ateppPerfId, video.ateppPerfId)
        }
        assertNull(service.performanceByAndroidId("atepp_03117"))
        assertNull(mockPerformanceById("atepp_03117"))
    }

    @Test
    fun emptyAndUnapprovedCatalogsHaveNoVisibleCandidates() {
        val lines = File("src/main/assets/atepp_catalog.csv").readLines()
        val empty = AteppServiceCatalog(AteppCatalog.fromCsv((lines.first() + "\n").byteInputStream()))
        assertTrue(empty.performancesFor(AteppServiceAllowlist.workId).isEmpty())
        val sourceRow = lines.first { it.startsWith("03104,") }
        val reviewRow = sourceRow.replace(",matched_auto,", ",review_required,")
        val reviewOnly = AteppServiceCatalog(AteppCatalog.fromCsv(
            (lines.first() + "\n" + reviewRow + "\n").byteInputStream()
        ))
        assertTrue(reviewOnly.performancesFor(AteppServiceAllowlist.workId).isEmpty())
        val wrongVideo = sourceRow.replace("-w2XgZpMMwc", "jINSPfJ6-Yc")
        val changed = AteppServiceCatalog(AteppCatalog.fromCsv(
            (lines.first() + "\n" + wrongVideo + "\n").byteInputStream()
        ))
        assertTrue(changed.performancesFor(AteppServiceAllowlist.workId).isEmpty())
    }

    @Test
    fun otherMockVideosAndDemoAudioRemainAvailable() {
        val mockWork = requireNotNull(mockWorks.find { it.id == "beethoven_moonlight" })
        val mockCards = mockPerformancesFor(mockWork)
        assertEquals(4, mockCards.size)
        assertEquals("M7lc1UVf-VE", videoForRecommendation(mockCards[0])?.videoId)
        assertEquals("bHQqvYy5KYo", videoForRecommendation(mockCards[1])?.videoId)
        assertNull(videoForRecommendation(mockCards[2]))
        assertEquals(
            videoForRecommendation(mockCards[0]),
            videoForRecommendation(mockCards[0].copy(rank = 4))
        )
        assertTrue(audioAssetPathFor("asap_Hebert03M")?.endsWith("Hebert03M_2013.wav") == true)
        assertNotNull(mockPerformanceById("asap_Hebert03M"))
    }
}
