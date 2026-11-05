package com.classicfy.app.ui.screen.performance

import com.classicfy.app.ui.screen.search.mockWorks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AteppRecommendationTest {
    @Test
    fun debussyCardsKeepSourceIdentityAndTheirOwnVideo() {
        val work = requireNotNull(mockWorks.find { it.id == "debussy_clair_de_lune" })
        val expected = mapOf(
            "03104" to ("Emil Gilels" to "-w2XgZpMMwc"),
            "03108" to ("Daniel Barenboim" to "5U-SCt8XP5c"),
            "03117" to ("Alice Sara Ott" to "jINSPfJ6-Yc")
        )
        val cards = mockPerformancesFor(work)

        assertEquals(expected.keys, cards.mapNotNull { it.ateppPerfId }.toSet())
        assertEquals(3, cards.size)
        cards.forEach { card ->
            val sourceId = requireNotNull(card.ateppPerfId)
            val source = requireNotNull(expected[sourceId])
            val video = requireNotNull(videoForRecommendation(card))
            assertEquals("atepp_$sourceId", card.id)
            assertEquals(card.id, mockPerformanceById(card.id)?.id)
            assertEquals(work.id, card.workId)
            assertEquals(work.title, card.work)
            assertEquals(source.first, card.performer)
            assertEquals(source.second, video.videoId)
            assertEquals(sourceId, video.ateppPerfId)
            assertEquals(card.id, video.performanceId)
            assertNull(video.startSeconds)
            assertNull(video.endSeconds)
            assertNull(card.rank)
            assertNull(card.shortReason)
            assertNull(card.detailedReason)
            assertNull(audioAssetPathFor(card.id))
            assertEquals(video, videoForRecommendation(card.copy(rank = 99)))
        }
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
