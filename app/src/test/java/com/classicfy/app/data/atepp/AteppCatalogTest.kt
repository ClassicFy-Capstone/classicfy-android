package com.classicfy.app.data.atepp

import java.io.File
import org.junit.Assert.*
import org.junit.Test

class AteppCatalogTest {
    private fun catalog(): AteppCatalog =
        File("src/main/assets/atepp_catalog.csv").inputStream().use(AteppCatalog::fromCsv)

    private fun catalogWithDisplay(): AteppCatalog =
        File("src/main/assets/atepp_catalog.csv").inputStream().use { catalog ->
            File("src/main/assets/atepp_performance_display_metadata.csv").inputStream().use { display ->
                AteppCatalog.fromCsv(catalog, display)
            }
        }

    @Test fun displayMetadataCoversPlayablePerformancesWithoutLabelCollisions() {
        val catalog = catalogWithDisplay()
        val playable = catalog.performances.filter { performance ->
            val youtube = performance.youtube
            youtube.matchStatus == "matched_auto" && youtube.videoId != null &&
                youtube.startSeconds != null && youtube.endSeconds != null &&
                youtube.startSeconds >= 0.0 && youtube.endSeconds > youtube.startSeconds
        }
        assertEquals(4619, catalog.performances.size)
        assertEquals(4120, playable.size)
        assertEquals(4120, catalog.performances.count { it.displayMetadata != null })
        assertTrue(playable.all { it.displayMetadata != null })
        val labels = playable.groupBy { performance ->
            val display = requireNotNull(performance.displayMetadata)
            listOf(performance.compositionId, performance.artist,
                display.albumTitle.trim().lowercase(),
                kotlin.math.round(display.trackDurationSeconds).toLong().toString())
        }
        assertTrue(labels.values.all { it.size == 1 })
        val horowitz = requireNotNull(catalog.performanceBySourceId("04932")?.displayMetadata)
        assertEquals("Vladimir Horowitz in Recital at Academy of Music, Philadelphia, December 1, 1968",
            horowitz.albumTitle)
        assertEquals(496.373, horowitz.trackDurationSeconds, 0.000001)
        assertNull(catalog.performanceBySourceId("05798")?.displayMetadata)
    }

    @Test fun sourceCatalogPreservesIdsAndColdStartMetadata() {
        val catalog = catalog()
        assertEquals(4619, catalog.performances.size)
        assertEquals(479, catalog.performances.map { it.compositionId }.toSet().size)
        val a = requireNotNull(catalog.performanceBySourceId("03104"))
        val b = requireNotNull(catalog.performanceByAndroidId("atepp_03108"))
        assertEquals("atepp_03104", a.androidPerformanceId)
        assertEquals("655", a.compositionId)
        assertEquals("debussy_clair_de_lune", a.androidWorkId)
        assertEquals("Emil Gilels", a.artist)
        assertEquals("Daniel Barenboim", b.artist)
        assertEquals("-w2XgZpMMwc", a.youtube.videoId)
        assertEquals("5U-SCt8XP5c", b.youtube.playableVideoId)
        assertEquals("matched_auto", a.youtube.matchStatus)
        assertFalse(a.youtube.humanVerified)
        assertFalse(a.youtube.exactAccuracyMeasured)
        assertEquals(AteppHighlightStatus.AUTOMATIC_PROVISIONAL, a.youtube.highlightStatus)
        assertEquals(14.8329, a.youtube.startSeconds!!, 0.00001)
        assertEquals(43.4766, a.youtube.endSeconds!!, 0.00001)
        assertEquals(14.9674, b.youtube.startSeconds!!, 0.00001)
        assertEquals(41.3867, b.youtube.endSeconds!!, 0.00001)
        assertNull(a.youtube.verifiedPlaybackRange())
        val playback = requireNotNull(a.playbackMetadata())
        assertEquals("atepp_03104", playback.performanceId)
        assertEquals("-w2XgZpMMwc", playback.videoId)
        assertNull(playback.startSeconds)
        assertNull(playback.endSeconds)
        assertNotNull(a.features.tempoMean)
        assertNotNull(a.features.rubatoMedianAbs)
        assertNotNull(a.features.dynamicsMean)
        assertNotNull(a.features.articulationMean)
        assertNotNull(a.features.pedalDepthMean)
    }

    @Test fun workAndPerformanceLookupsRemainExplicit() {
        val catalog = catalog()
        val work = catalog.performancesForComposition("655")
        assertTrue(work.size > 1)
        assertTrue(work.any { it.perfId == "03104" })
        assertTrue(work.any { it.perfId == "03108" })
        assertEquals(work, catalog.performancesForAndroidWork("debussy_clair_de_lune"))
        assertEquals("655", AteppIds.compositionId("debussy_clair_de_lune"))
        assertEquals("atepp_composition_1067", AteppIds.androidWorkId("1067"))
        assertEquals("1067", AteppIds.compositionId("atepp_composition_1067"))
        assertNull(catalog.performanceByAndroidId("03104"))
        assertNull(catalog.performanceBySourceId("3104"))
        assertTrue(catalog.performancesForAndroidWork("bach_goldberg").isEmpty())
    }

    @Test fun csvQuotesMissingValuesAndVerificationStates() {
        val header = "perf_id,composition_id,composer,track,artist,youtube_url,youtube_video_id,youtube_match_status,youtube_human_verified,youtube_exact_accuracy_measured,youtube_start_seconds,youtube_end_seconds,tempo_mean,rubato_median_abs,dynamics_mean,articulation_mean,pedal_depth_mean"
        val verified = "00001,1,\"X, Y\",\"A \"\"quoted\"\" track\",Artist,https://youtu.be/5U-SCt8XP5c,5U-SCt8XP5c,review_required,True,False,1.2,5.7,,,,,"
        val missing = "00002,1,X,Track,Artist,invalid,,failed,False,False,,,,,,,"
        val catalog = AteppCatalog.fromCsv("$header\n$verified\n$missing\n".byteInputStream())
        val first = requireNotNull(catalog.performanceBySourceId("00001"))
        assertEquals("X, Y", first.composer)
        assertEquals("A \"quoted\" track", first.track)
        assertEquals(AteppHighlightStatus.HUMAN_VERIFIED, first.youtube.highlightStatus)
        assertEquals(1 to 6, first.youtube.verifiedPlaybackRange())
        assertNull(first.features.tempoMean)
        val second = requireNotNull(catalog.performanceBySourceId("00002"))
        assertEquals(AteppHighlightStatus.NONE, second.youtube.highlightStatus)
        assertNull(second.youtube.playableVideoId)
        assertNull(second.youtube.startSeconds)
        assertNull(second.features.pedalDepthMean)
    }

    @Test fun duplicatePerformanceIdsAreRejected() {
        val header = "perf_id,composition_id,composer,track,artist,youtube_url,youtube_video_id,youtube_match_status,youtube_human_verified,youtube_exact_accuracy_measured,youtube_start_seconds,youtube_end_seconds,tempo_mean,rubato_median_abs,dynamics_mean,articulation_mean,pedal_depth_mean"
        val row = "00001,1,X,T,A,,,,False,False,,,,,,,"
        assertThrows(IllegalArgumentException::class.java) {
            AteppCatalog.fromCsv("$header\n$row\n$row\n".byteInputStream())
        }
    }
}
