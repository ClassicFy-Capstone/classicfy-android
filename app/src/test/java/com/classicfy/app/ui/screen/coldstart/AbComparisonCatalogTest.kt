package com.classicfy.app.ui.screen.coldstart

import com.classicfy.app.data.atepp.AteppCatalog
import com.classicfy.app.ui.component.formatHighlightRemaining
import com.classicfy.app.ui.component.highlightProgress
import com.classicfy.app.ui.component.highlightSeekSeconds
import com.classicfy.app.ui.screen.performance.AteppServiceCatalog
import com.classicfy.app.ui.taste.InitialEraChoice
import com.classicfy.app.ui.taste.TasteEraGroup
import com.classicfy.app.ui.taste.TasteSessionState
import java.io.File
import org.junit.Assert.*
import org.junit.Test

class AbComparisonCatalogTest {
    private val source by lazy {
        File("src/main/assets/atepp_catalog.csv").inputStream().use(AteppCatalog::fromCsv)
    }
    private val service by lazy { AteppServiceCatalog(source) }

    private data class ExpectedPair(
        val era: TasteEraGroup,
        val workId: String,
        val compositionId: String,
        val aId: String,
        val bId: String,
        val aVideo: String,
        val bVideo: String,
        val aStart: Double,
        val aEnd: Double,
        val bStart: Double,
        val bEnd: Double
    )

    private val expected = listOf(
        ExpectedPair(TasteEraGroup.BAROQUE, "composition_397", "397",
            "performance_2075", "performance_2077", "Th8hYK-E7io", "O2JpZCaipIU",
            295.2031, 330.6333, 286.8372, 318.0352),
        ExpectedPair(TasteEraGroup.CLASSICAL, "composition_1155", "1155",
            "performance_5753", "performance_5755", "s36kwRwMIrE", "ahkIj0Z38Mk",
            452.6815, 488.3696, 428.3159, 463.2450),
        ExpectedPair(TasteEraGroup.ROMANTIC_IMPRESSIONIST, "composition_76", "76",
            "performance_206", "performance_220", "tnnJUe4r6uo", "g5MQyldBHvw",
            6.9174, 22.4518, 7.8529, 25.8249)
    )

    @Test fun eachEraHasItsSelectedServicePairAndOriginalVideoMetadata() {
        assertNull(comparisonFor(null, service))
        assertNull(comparisonFor(TasteEraGroup.BAROQUE, null))
        assertNull(comparisonFor(TasteEraGroup.BAROQUE_CLASSICAL, service))
        expected.forEach { item ->
            val pair = requireNotNull(comparisonFor(item.era, service))
            assertEquals(item.era, pair.eraGroup)
            assertEquals(item.workId, pair.workId)
            assertEquals(item.era, service.works.single { it.id == item.workId }.tasteEraGroup)
            val firstServiceWorkId = if (item.era == TasteEraGroup.ROMANTIC_IMPRESSIONIST)
                "composition_655" else item.workId
            assertEquals(firstServiceWorkId, service.catalogWorks
                .first { it.tasteEraGroup == item.era }.id)
            assertEquals(item.aId, pair.performanceAId)
            assertEquals(item.bId, pair.performanceBId)
            assertNotEquals(pair.performanceAId, pair.performanceBId)
            assertNotEquals(pair.videoAId, pair.videoBId)
            assertEquals(item.aVideo, pair.videoAId)
            assertEquals(item.bVideo, pair.videoBId)
            listOf(pair.videoA, pair.videoB).forEach { video ->
                val performance = requireNotNull(source.performanceBySourceId(
                    requireNotNull(video.ateppPerfId)))
                assertEquals(item.compositionId, performance.compositionId)
                assertEquals(performance.androidPerformanceId, video.performanceId)
                assertEquals(performance.youtube.videoId, video.videoId)
                assertEquals(performance.youtube.startSeconds, video.startSeconds)
                assertEquals(performance.youtube.endSeconds, video.endSeconds)
                assertEquals("matched_auto", video.matchStatus)
                assertEquals(false, video.humanVerified)
                assertEquals(11, video.videoId.length)
                assertTrue(requireNotNull(video.endSeconds) > requireNotNull(video.startSeconds))
            }
            assertEquals(item.aStart, pair.videoA.startSeconds!!, 0.00001)
            assertEquals(item.aEnd, pair.videoA.endSeconds!!, 0.00001)
            assertEquals(item.bStart, pair.videoB.startSeconds!!, 0.00001)
            assertEquals(item.bEnd, pair.videoB.endSeconds!!, 0.00001)
        }
    }

    @Test fun debussyLeavesColdStartButRemainsInTheGeneralService() {
        assertTrue(expected.none { it.aId == "performance_3104" || it.bId == "performance_3108" })
        assertNotNull(service.performanceByAndroidId("performance_3104"))
        assertNotNull(service.performanceByAndroidId("performance_3108"))
        assertNotNull(service.metadataFor("performance_3104"))
        assertNotNull(service.metadataFor("performance_3108"))
    }

    @Test fun unsureUsesTheAssignedPairWithoutLosingTheSelectedOption() {
        assertNull(comparisonEraFor(InitialEraChoice.UNSURE))
        assertEquals(TasteEraGroup.CLASSICAL, comparisonEraFor(InitialEraChoice.CLASSICAL))
        assertEquals(TasteEraGroup.BAROQUE, comparisonEraFor(InitialEraChoice.BAROQUE))
        assertEquals(TasteEraGroup.ROMANTIC_IMPRESSIONIST,
            comparisonEraFor(InitialEraChoice.ROMANTIC_IMPRESSIONIST))
        expected.forEachIndexed { index, item ->
            val session = TasteSessionState()
            val assignedEra = session.assignUnsureEra { index }
            val pair = requireNotNull(comparisonFor(assignedEra, service))
            assertEquals(item.era, assignedEra)
            assertEquals(item.workId, pair.workId)
            assertEquals(item.aId, pair.performanceAId)
        }
    }

    @Test fun actualRangesDriveRelativeProgressAndRemainingTime() {
        expected.forEach { item ->
            val pair = requireNotNull(comparisonFor(item.era, service))
            val aStart = requireNotNull(pair.videoA.startSeconds)
            val aEnd = requireNotNull(pair.videoA.endSeconds)
            val bStart = requireNotNull(pair.videoB.startSeconds)
            val bEnd = requireNotNull(pair.videoB.endSeconds)
            assertEquals(0f, highlightProgress(aStart, aEnd, aStart.toFloat()), 0.00001f)
            assertEquals(.5f, highlightProgress(aStart, aEnd,
                ((aStart + aEnd) / 2).toFloat()), 0.0001f)
            assertEquals(1f, highlightProgress(bStart, bEnd, bEnd.toFloat()), 0.00001f)
            assertEquals(((aStart + aEnd) / 2).toFloat(),
                highlightSeekSeconds(aStart, aEnd, .5f), 0.00001f)
            assertTrue(formatHighlightRemaining(aStart, aEnd, 0f, false).startsWith("-"))
            assertEquals("-0:00", formatHighlightRemaining(aStart, aEnd, aEnd.toFloat(), true))
        }
    }

    @Test fun bothDistinctPlaybackEventsAndOneSelectionAreRequiredForEveryEra() {
        expected.forEach { item ->
            val pair = requireNotNull(comparisonFor(item.era, service))
            val initial = AbComparisonAttempt()
            assertFalse(initial.canComplete)
            val selectedFirst = initial.select(AbSide.A)
            assertFalse(selectedFirst.canComplete)
            val onlyA = selectedFirst.playbackStarted(AbSide.A).playbackStarted(AbSide.A)
            assertFalse(onlyA.canComplete)
            val onlyB = selectedFirst.playbackStarted(AbSide.B).playbackStarted(AbSide.B)
            assertFalse(onlyB.canComplete)
            val bothWithoutChoice = initial.playbackStarted(AbSide.A).playbackStarted(AbSide.B)
            assertFalse(bothWithoutChoice.canComplete)
            assertEquals(pair.performanceAId, onlyA.playbackStarted(AbSide.B)
                .selectedPerformanceId(pair))
            assertEquals(pair.performanceBId, bothWithoutChoice.select(AbSide.A)
                .select(AbSide.B).selectedPerformanceId(pair))
            assertNull(onlyA.selectedPerformanceId(pair))
        }
    }

    @Test fun completedEraAndColdStartCannotBeOverwritten() {
        val state = TasteSessionState()
        state.performanceResolver = service::performanceByAndroidId
        state.eraResolver = { id ->
            service.performanceByAndroidId(id)?.workId?.let { workId ->
                service.works.find { it.id == workId }?.tasteEraGroup
            }
        }
        state.completeColdStart(InitialEraChoice.ROMANTIC_IMPRESSIONIST,
            TasteEraGroup.ROMANTIC_IMPRESSIONIST, "performance_206")
        assertThrows(IllegalArgumentException::class.java) {
            state.recordCompletedAb(TasteEraGroup.ROMANTIC_IMPRESSIONIST, "performance_220")
        }
        assertThrows(IllegalArgumentException::class.java) {
            state.completeColdStart(InitialEraChoice.ROMANTIC_IMPRESSIONIST,
                TasteEraGroup.ROMANTIC_IMPRESSIONIST, "performance_220")
        }
        assertEquals("performance_206",
            state.completedAbByEra[TasteEraGroup.ROMANTIC_IMPRESSIONIST]?.performanceId)
        assertEquals("performance_206", state.coldStartRecord?.preference?.performanceId)
    }
}
