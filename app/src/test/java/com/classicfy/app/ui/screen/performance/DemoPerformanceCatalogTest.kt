package com.classicfy.app.ui.screen.performance

import com.classicfy.app.ui.screen.search.mockWorks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DemoPerformanceCatalogTest {
    private val expectedAssets = mapOf(
        "asap_Hebert03M" to "01_Chopin_Op10_No2_Hebert03M_2013.wav",
        "asap_JeonH02M" to "02_Chopin_Op10_No2_JeonH02M_2015.wav",
        "asap_Huang16M" to "03_Liszt_S139_No5_Feux_Follets_Huang16M_2008.wav",
        "asap_LiuY06M" to "04_Liszt_S139_No5_Feux_Follets_LiuY06M_2014.wav",
        "asap_MaslovV02M" to "05_Beethoven_Op109_Movement1_MaslovV02M_2018.wav"
    )

    @Test
    fun eachDemoIdResolvesToItsOwnAudioAsset() {
        val demo = allMockPerformances().filter { it.audioAssetPath != null }

        assertEquals(expectedAssets.keys, demo.map { it.id }.toSet())
        expectedAssets.forEach { (id, fileName) ->
            assertEquals("demo_audio/$fileName", audioAssetPathFor(id))
            val performance = requireNotNull(mockPerformanceById(id))
            assertTrue(performance.performer.startsWith("ASAP ID: "))
            assertNull(performance.rank)
            assertNull(performance.shortReason)
            assertNull(performance.detailedReason)
            val work = requireNotNull(mockWorks.find { it.id == performance.workId })
            assertTrue(mockPerformancesFor(work).any { it.id == id })
        }
        assertEquals(expectedAssets.size, demo.mapNotNull { it.audioAssetPath }.distinct().size)
    }

    @Test
    fun existingMockPerformancesHaveNoDemoAudio() {
        val mocks = allMockPerformances().filter { it.id !in expectedAssets }

        assertFalse(mocks.isEmpty())
        assertTrue(mocks.all { it.audioAssetPath == null })
        assertNull(audioAssetPathFor("bach_goldberg_0"))
        assertNull(audioAssetPathFor("unknown_performance"))
    }
}
