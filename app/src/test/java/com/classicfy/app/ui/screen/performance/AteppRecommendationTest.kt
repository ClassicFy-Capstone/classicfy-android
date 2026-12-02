package com.classicfy.app.ui.screen.performance

import com.classicfy.app.data.atepp.AteppCatalog
import com.classicfy.app.ui.screen.search.mockWorks
import com.classicfy.app.ui.screen.search.matchesSearch
import com.classicfy.app.ui.screen.search.homePreviewWorkIds
import com.classicfy.app.ui.screen.search.allHomeCuratedTracks
import com.classicfy.app.ui.screen.search.recommendedHomeTracks
import com.classicfy.app.ui.screen.search.exploringHomeTracks
import com.classicfy.app.ui.screen.search.calmBaroqueHomeTracks
import com.classicfy.app.ui.screen.search.softRomanticHomeTracks
import com.classicfy.app.ui.screen.search.previewCardTitle
import com.classicfy.app.ui.screen.search.recentHomeCoverFileName
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AteppRecommendationTest {
    private fun source() = File("src/main/assets/atepp_catalog.csv").inputStream()
        .use(AteppCatalog::fromCsv)

    private fun sourceWithDisplay() = File("src/main/assets/atepp_catalog.csv")
        .inputStream().use { catalog ->
            File("src/main/assets/atepp_performance_display_metadata.csv")
                .inputStream().use { display -> AteppCatalog.fromCsv(catalog, display) }
        }

    @Test fun recentArtworkRequiresExactRecordingExceptForFiveDemoWorks() {
        assertEquals(listOf("album_06.jpg", "album_07.jpg", "album_08.jpg",
            "album_09.jpg", "album_10.jpg"), exploringHomeTracks.map {
            recentHomeCoverFileName(it.workId, null)
        })
        for (track in recommendedHomeTracks + calmBaroqueHomeTracks + softRomanticHomeTracks) {
            assertEquals(track.coverFileName,
                recentHomeCoverFileName(track.workId, track.performanceId))
            assertNull(recentHomeCoverFileName(track.workId, "atepp_unknown"))
        }
        assertNull(recentHomeCoverFileName("atepp_composition_unknown", null))
    }

    @Test fun homeSelectionUsesTheClickedCatalogPerformanceWithoutDuplicateTabs() {
        val service = AteppServiceCatalog(source())
        val work = requireNotNull(service.catalogWorks.find { it.id == "atepp_composition_123" })
        val selected = requireNotNull(service.performanceByAndroidId("atepp_00445"))
        val tabs = recommendationsFor(work, service)
        val home = homePerformanceRecommendations(tabs.all, selected.id)
        assertEquals(listOf("선택한 연주", "내 스타일 1", "다른 스타일 1",
            "다른 스타일 2"), home.map { it.first })
        assertEquals(selected.id, home.first().second.performance.id)
        assertEquals(selected.performer, home.first().second.performance.performer)
        assertEquals(service.metadataFor(selected.id)?.videoId, home.first().second.videoId)
        assertEquals(4, home.map { it.second.performance.id }.distinct().size)
        assertTrue(home.all { it.second.similarityScore == null })
        assertTrue(homePerformanceRecommendations(tabs.all, "atepp_missing").isEmpty())
    }

    @Test fun everyHomePreviewWorkHasAnActualPlayableCatalogPerformance() {
        val service = AteppServiceCatalog(source())
        listOf(recommendedHomeTracks, exploringHomeTracks, calmBaroqueHomeTracks,
            softRomanticHomeTracks).forEach { assertEquals(5, it.size) }
        assertEquals(20, homePreviewWorkIds.size)
        assertEquals(20, allHomeCuratedTracks.map { it.performanceId }.distinct().size)
        assertEquals(19, allHomeCuratedTracks.map { it.coverFileName }.distinct().size)
        allHomeCuratedTracks.forEach { track ->
            val work = requireNotNull(service.catalogWorks.find { it.id == track.workId })
            val item = requireNotNull(service.performanceByAndroidId(track.performanceId))
            assertEquals(work.id, item.workId)
            assertTrue(item.performer.isNotBlank())
            assertNotNull(service.metadataFor(item.id))
        }
        listOf("atepp_composition_559", "atepp_composition_555").forEach { workId ->
            val work = requireNotNull(service.catalogWorks.find { it.id == workId })
            assertTrue(work.previewCardTitle().startsWith("Bach: The Well-Tempered Clavier"))
            assertFalse(work.previewCardTitle().contains("Bach: Bach, JS:"))
        }
    }

    @Test fun generalServiceTabsFollowCatalogOrderAndAvailableCandidateCount() {
        val service = AteppServiceCatalog(source())
        val cases = listOf(
            "atepp_composition_1082" to listOf("내 스타일 1"),
            "atepp_composition_1256" to listOf("내 스타일 1", "내 스타일 2"),
            "atepp_composition_108" to listOf("내 스타일 1", "내 스타일 2", "다른 스타일 1"),
            "atepp_composition_1125" to listOf("내 스타일 1", "내 스타일 2",
                "다른 스타일 1", "다른 스타일 2")
        )
        cases.forEach { (workId, labels) ->
            val work = requireNotNull(service.works.find { it.id == workId })
            val all = recommendationsFor(work, service).all
            val selected = generalPerformanceRecommendations(all, workId)
            assertEquals(labels, selected.map { it.first })
            assertEquals(all.take(4).map { it.performance.id },
                selected.map { it.second.performance.id })
            assertEquals(selected.size, selected.map { it.second.performance.id }.distinct().size)
            assertTrue(selected.all { it.second.performance.workId == workId &&
                it.second.similarityScore == null })
        }
        val noPlayableWork = requireNotNull(service.works.find {
            it.id == "atepp_composition_1163"
        })
        assertTrue(generalPerformanceRecommendations(
            recommendationsFor(noPlayableWork, service).all, noPlayableWork.id).isEmpty())
    }

    @Test
    fun displayMetadataDoesNotChangeServiceOrderOrPlayback() {
        val original = AteppServiceCatalog(source())
        val enriched = AteppServiceCatalog(sourceWithDisplay())
        assertEquals(original.catalogWorks.map { it.id }, enriched.catalogWorks.map { it.id })
        val workId = "atepp_composition_1067"
        assertEquals(original.performancesFor(workId).map { it.id },
            enriched.performancesFor(workId).map { it.id })
        val item = requireNotNull(enriched.performanceByAndroidId("atepp_04932"))
        assertEquals(496.373, requireNotNull(item.trackDurationSeconds), 0.000001)
        assertTrue(requireNotNull(item.albumTitle).contains("Philadelphia"))
        assertEquals(original.metadataFor(item.id), enriched.metadataFor(item.id))
    }

    @Test
    fun fullCatalogIsIndexedWithoutDuplicateWorksOrPerformances() {
        val service = AteppServiceCatalog(source())
        assertEquals(479, service.catalogPerformances.map { it.compositionId }.toSet().size)
        assertEquals(471, service.catalogWorks.size)
        assertEquals(471, service.catalogWorks.map { it.id }.toSet().size)
        assertEquals(4619, service.catalogPerformances.size)
        assertEquals(4619, service.catalogPerformances.map { it.androidPerformanceId }.toSet().size)
        assertEquals(4120, service.catalogWorks.sumOf { service.performancesFor(it.id).size })
        assertTrue(service.catalogPerformances.all { performance ->
            (service.performanceByAndroidId(performance.androidPerformanceId) != null) ==
                (service.playbackFor(performance.androidPerformanceId)?.metadata != null)
        })
        assertEquals(4120, service.catalogPerformances.count {
            service.playbackFor(it.androidPerformanceId)?.metadata != null
        })
        assertEquals(443, service.catalogPerformances.count {
            service.playbackFor(it.androidPerformanceId)?.state == AteppPlaybackState.REVIEW_REQUIRED
        })
        assertEquals(56, service.catalogPerformances.count {
            service.playbackFor(it.androidPerformanceId)?.state == AteppPlaybackState.UNAVAILABLE
        })
        assertEquals(54, service.catalogPerformances.count {
            it.youtube.matchStatus == "failed" && service.performanceByAndroidId(it.androidPerformanceId) == null
        })
        assertEquals(2, service.catalogPerformances.count {
            it.youtube.matchStatus == "video_unavailable" &&
                service.performanceByAndroidId(it.androidPerformanceId) == null
        })
        assertEquals(0, service.catalogPerformances.count {
            service.playbackFor(it.androidPerformanceId)?.state == AteppPlaybackState.INVALID_METADATA
        })
    }

    @Test
    fun debussyKeepsExistingWorkIdAndReviewedRangesWithoutHumanVerification() {
        val service = AteppServiceCatalog(source())
        val work = requireNotNull(service.catalogWorks.find { it.id == "debussy_clair_de_lune" })
        assertEquals("Claude Debussy", work.composer)
        assertEquals("Suite bergamasque: III. Clair de lune", work.title)
        assertTrue(work.matchesSearch("Suite bergamasque: III. Clair de lune"))
        assertTrue(work.matchesSearch("Claude Debussy"))
        assertTrue(work.matchesSearch("드뷔시"))
        assertTrue(work.matchesSearch("달빛"))
        listOf("atepp_03104", "atepp_03108").forEach { id ->
            val item = requireNotNull(service.performanceByAndroidId(id))
            assertEquals(work.composer, item.composer)
            assertEquals(work.title, item.work)
        }
        assertEquals("Suite bergamasque, L. 75: III. Clair de lune",
            source().performanceBySourceId("03108")?.track)
        val tabs = recommendationsFor(work, service)
        assertEquals(service.performancesFor(work.id).size, tabs.all.size)
        assertTrue(tabs.myStyle.isEmpty())
        assertTrue(tabs.differentStyle.isEmpty())
        assertTrue(tabs.all.all { it.similarityScore == null && it.category == null })
        val expected = listOf(
            Triple("atepp_03104", "-w2XgZpMMwc", 14.8329 to 43.4766),
            Triple("atepp_03108", "5U-SCt8XP5c", 14.9674 to 41.3867)
        )
        expected.forEach { (id, videoId, range) ->
            val card = requireNotNull(tabs.all.find { it.performance.id == id })
            val metadata = requireNotNull(service.metadataFor(id))
            assertEquals(AteppPlaybackState.SERVICE_REVIEWED, card.playbackState)
            assertEquals(videoId, card.videoId)
            assertEquals(range.first, card.highlightStartSeconds)
            assertEquals(range.second, card.highlightEndSeconds)
            assertEquals(false, metadata.humanVerified)
            assertEquals("matched_auto", metadata.matchStatus)
        }
        assertNotNull(service.performanceByAndroidId("atepp_03117"))
        assertNull(mockPerformanceById("atepp_03117"))
    }

    @Test
    fun reviewAndUnavailableCandidatesRemainInSourceButNotService() {
        val service = AteppServiceCatalog(source())
        assertTrue(service.catalogPerformances.any { it.compositionId == "580" })
        assertEquals(1, service.performancesFor("atepp_composition_580").size)
        val noPlayable = service.performancesFor("atepp_composition_1163")
        assertTrue(noPlayable.isEmpty())
        assertFalse(service.catalogWorks.any { it.id == "atepp_composition_1163" })
        assertTrue(service.works.any { it.id == "atepp_composition_1163" })
        assertNull(service.performanceByAndroidId("atepp_05798"))
        assertEquals(AteppPlaybackState.REVIEW_REQUIRED,
            service.playbackFor("atepp_05798")?.state)
        val lines = File("src/main/assets/atepp_catalog.csv").readLines()
        val row = lines.first { it.startsWith("03104,") }
        val review = AteppServiceCatalog(AteppCatalog.fromCsv(
            (lines.first() + "\n" + row.replace(",matched_auto,", ",review_required,") + "\n")
                .byteInputStream()
        ))
        assertEquals(1, review.catalogPerformances.size)
        assertTrue(review.catalogWorks.isEmpty())
        assertTrue(review.performancesFor("debussy_clair_de_lune").isEmpty())
        assertNull(review.performanceByAndroidId("atepp_03104"))
        assertEquals(AteppPlaybackState.REVIEW_REQUIRED, review.playbackFor("atepp_03104")?.state)
        assertNull(review.playbackFor("atepp_03104")?.metadata)
        val wrongVideo = AteppServiceCatalog(AteppCatalog.fromCsv(
            (lines.first() + "\n" + row.replace("-w2XgZpMMwc", "jINSPfJ6-Yc") + "\n")
                .byteInputStream()
        ))
        assertEquals(AteppPlaybackState.AUTO_CANDIDATE,
            wrongVideo.playbackFor("atepp_03104")?.state)
        val invalid = AteppServiceCatalog(AteppCatalog.fromCsv(
            (lines.first() + "\n" + row.replace("-w2XgZpMMwc", "invalid") + "\n")
                .byteInputStream()
        ))
        assertEquals(AteppPlaybackState.INVALID_METADATA,
            invalid.playbackFor("atepp_03104")?.state)
        assertTrue(invalid.catalogWorks.isEmpty())
        assertNull(invalid.performanceByAndroidId("atepp_03104"))
        val badRange = AteppServiceCatalog(AteppCatalog.fromCsv(
            (lines.first() + "\n" + row.replace(",14.8329,43.4766,", ",43.4766,14.8329,") + "\n")
                .byteInputStream()
        ))
        assertEquals(AteppPlaybackState.INVALID_METADATA,
            badRange.playbackFor("atepp_03104")?.state)
        assertTrue(badRange.performancesFor("debussy_clair_de_lune").isEmpty())
        val empty = AteppServiceCatalog(AteppCatalog.fromCsv((lines.first() + "\n").byteInputStream()))
        assertTrue(empty.catalogWorks.isEmpty())
        assertTrue(empty.performancesFor("debussy_clair_de_lune").isEmpty())
    }

    @Test
    fun compositionSearchAndDefaultOrderingAreStable() {
        val source = source()
        val service = AteppServiceCatalog(source)
        val debussy = requireNotNull(service.catalogWorks.find { it.id == "debussy_clair_de_lune" })
        assertEquals(10, service.performancesFor(debussy.id).size)
        assertEquals(source.performancesForComposition("655")
            .filter { it.youtube.matchStatus == "matched_auto" }.map { it.androidPerformanceId },
            recommendationsFor(debussy, service).all.map { it.performance.id })
        assertEquals(1, service.works.count { it.id == debussy.id })
        assertEquals(1, service.catalogWorks.count { it.matchesSearch("Clair de lune") &&
            it.id == debussy.id })
        val alternateTitle = debussy.searchAliases.first()
        assertTrue(debussy.matchesSearch(alternateTitle))
        val newWork = requireNotNull(service.catalogWorks.find { it.id == "atepp_composition_580" })
        assertNull(newWork.era)
        assertEquals(1, recommendationsFor(newWork, service).all.size)
        val many = requireNotNull(service.catalogWorks.find { it.id == "atepp_composition_1222" })
        assertEquals(55, recommendationsFor(many, service).all.size)
        assertEquals(source.performancesForComposition("1222")
            .filter { it.youtube.matchStatus == "matched_auto" }.map { it.androidPerformanceId },
            recommendationsFor(many, service).all.map { it.performance.id })
    }

    @Test
    fun nextServiceWorkTraversesOnlyPlayableCatalogWorks() {
        val service = AteppServiceCatalog(source())
        val visited = generateSequence(service.catalogWorks.first()) { service.nextWork(it.id) }
            .map { it.id }.toList()
        assertEquals(service.catalogWorks.map { it.id }, visited)
        assertEquals(471, visited.size)
        val debussyIndex = visited.indexOf("debussy_clair_de_lune")
        assertTrue(debussyIndex in 0 until visited.lastIndex)
        assertEquals(visited[debussyIndex + 1], service.nextWork("debussy_clair_de_lune")?.id)
        assertNotNull(service.nextWork(visited[debussyIndex + 1]))
        assertTrue(visited.all { service.performancesFor(it).isNotEmpty() })
        assertNull(service.nextWork(visited.last()))
        assertNull(service.nextWork("atepp_composition_1163"))
    }

    @Test
    fun mozartK576ExposesOnlyFivePlayableMatchesInSourceOrder() {
        val source = source()
        val service = AteppServiceCatalog(source)
        assertEquals(13, source.performancesForComposition("1115").size)
        val work = requireNotNull(service.catalogWorks.find { it.id == "atepp_composition_1115" })
        val visible = recommendationsFor(work, service).all
        assertEquals(listOf("atepp_05165", "atepp_05192", "atepp_05221",
            "atepp_05226", "atepp_05232"), visible.map { it.performance.id })
        assertTrue(visible.all { it.videoId != null && it.highlightStartSeconds != null &&
            it.highlightEndSeconds != null })
        assertEquals(7, source.performancesForComposition("1115").count {
            it.youtube.matchStatus == "review_required" })
        assertEquals(1, source.performancesForComposition("1115").count {
            it.youtube.matchStatus == "failed" })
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
