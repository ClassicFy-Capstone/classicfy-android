package com.classicfy.app.ui.radio

import com.classicfy.app.ui.screen.performance.allMockPerformances
import com.classicfy.app.ui.screen.performance.mockPerformanceById
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RadioSessionStateTest {
    private val seed = allMockPerformances().first()
    private val orderedCandidates = allMockPerformances()
        .asSequence()
        .filter { it.workId != seed.workId && it.audioAssetPath == null }
        .distinctBy { it.workId }
        .take(4)
        .map { RadioRecommendation(it.id) }
        .toList()

    private fun session() = RadioSessionState(RadioRecommendationProvider { orderedCandidates })

    @Test
    fun nextAfterFollowsExistingQueueWithoutChangingSeedOrOrder() {
        val session = session()
        session.start(seed.id)
        val originalQueue = session.queuePerformanceIds.toList()
        val second = originalQueue[0]
        val third = originalQueue[1]

        assertEquals(second, session.nextAfter(seed.id))
        session.select(second)
        assertEquals(third, session.nextAfter(second))
        assertEquals(seed.id, session.seedPerformanceId)
        assertEquals(originalQueue, session.queuePerformanceIds)
    }

    @Test
    fun selectingMiddleItemContinuesFromItsOwnPosition() {
        val session = session()
        session.start(seed.id)
        val originalQueue = session.queuePerformanceIds.toList()
        val middle = originalQueue[2]

        session.select(middle)

        assertEquals(originalQueue[3], session.nextAfter(middle))
        assertEquals(seed.id, session.seedPerformanceId)
        assertEquals(originalQueue, session.queuePerformanceIds)
    }

    @Test
    fun lastItemHasNoSuccessorAndRemainsSelected() {
        val session = session()
        session.start(seed.id)
        val last = session.queuePerformanceIds.last()
        session.select(last)

        assertNull(session.nextAfter(last))
        assertEquals(last, session.currentPerformanceId)
        assertEquals(seed.id, session.seedPerformanceId)
    }

    @Test
    fun staleOrUnknownCompletionCannotAdvanceQueue() {
        val session = session()
        session.start(seed.id)
        val next = session.queuePerformanceIds.first()
        session.select(next)

        assertNull(session.nextAfter(seed.id))
        assertNull(session.nextAfter("unknown_performance"))

        session.start(next)
        assertNull(session.nextAfter(seed.id))
        session.clear()
        assertNull(session.nextAfter(next))
    }

    @Test
    fun emptyQueueDoesNotSelectAnotherItem() {
        val session = RadioSessionState(RadioRecommendationProvider { emptyList() })
        session.start(seed.id)

        assertNull(session.nextAfter(seed.id))
        assertEquals(seed.id, session.currentPerformanceId)
    }

    @Test
    fun demoRecommendationsContainOnlyPlayableDifferentWorks() {
        val demoSeed = allMockPerformances().first { it.audioAssetPath != null }
        val candidates = MockRadioRecommendationProvider.recommendationsFor(demoSeed)
        val performances = candidates.map { requireNotNull(mockPerformanceById(it.performanceId)) }

        assertTrue(performances.isNotEmpty())
        assertEquals(
            listOf("asap_Huang16M", "asap_MaslovV02M"),
            candidates.map { it.performanceId }
        )
        assertTrue(performances.all { it.audioAssetPath != null && it.workId != demoSeed.workId })
        assertEquals(performances.size, performances.map { it.workId }.distinct().size)
    }
}
