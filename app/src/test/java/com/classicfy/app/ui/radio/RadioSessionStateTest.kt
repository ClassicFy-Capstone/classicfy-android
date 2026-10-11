package com.classicfy.app.ui.radio

import com.classicfy.app.ui.screen.performance.allMockPerformances
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RadioSessionStateTest {
    private val seed = allMockPerformances().first()

    @Test
    fun nextAfterFollowsExistingQueueWithoutChangingSeedOrOrder() {
        val session = RadioSessionState(MockRadioRecommendationProvider)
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
        val session = RadioSessionState(MockRadioRecommendationProvider)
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
        val session = RadioSessionState(MockRadioRecommendationProvider)
        session.start(seed.id)
        val last = session.queuePerformanceIds.last()
        session.select(last)

        assertNull(session.nextAfter(last))
        assertEquals(last, session.currentPerformanceId)
        assertEquals(seed.id, session.seedPerformanceId)
    }

    @Test
    fun staleOrUnknownCompletionCannotAdvanceQueue() {
        val session = RadioSessionState(MockRadioRecommendationProvider)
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
}
