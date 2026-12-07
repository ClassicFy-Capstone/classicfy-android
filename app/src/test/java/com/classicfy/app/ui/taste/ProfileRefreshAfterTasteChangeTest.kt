package com.classicfy.app.ui.taste

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Fake clock and made-up keyword lists only; no account, server or real profile is involved. */
class ProfileRefreshAfterTasteChangeTest {
    private val before: List<List<String?>>? = listOf(listOf("차분한", null, null))
    private val after: List<List<String?>>? = listOf(listOf("차분한", "밀당하는", null))

    private class Env(var keywords: List<List<String?>>?, var lastRead: Long = Long.MIN_VALUE / 2) {
        var now = 0L
        var reads = 0
        val waits = mutableListOf<Long>()
        var onRead: (Env) -> Unit = {}
        suspend fun wait(ms: Long) { waits += ms; now += ms }
        suspend fun read() { reads++; lastRead = now; onRead(this) }
    }

    private suspend fun run(env: Env, change: RecentTasteChange) = refreshProfileAfterTasteChange(
        change, now = { env.now }, wait = env::wait, currentKeywords = { env.keywords },
        lastReadAtMs = { env.lastRead }, read = env::read
    )

    @Test fun unchangedKeywordsStopAtTheThreeReadLimit() = runBlocking {
        val env = Env(before)
        val change = RecentTasteChange(0L, before)
        assertFalse(run(env, change))
        assertEquals(3, env.reads)
        assertEquals(listOf(4_000L, 5_000L, 6_000L), env.waits) // 4 s, 9 s, 15 s after the change
        // Once used up, a later call (re-entering MY) reads nothing more.
        assertFalse(run(env, change))
        assertEquals(3, env.reads)
    }

    @Test fun anObservedChangeStopsFurtherReads() = runBlocking {
        val env = Env(before)
        env.onRead = { if (it.reads == 1) it.keywords = after }
        val change = RecentTasteChange(0L, before)
        assertTrue(run(env, change))
        assertEquals(1, env.reads)
    }

    @Test fun aSameValueAfterComputationIsNotTreatedAsAFailure() = runBlocking {
        // Nothing differs from the baseline: no change is claimed, the old keywords stay as shown.
        val env = Env(before)
        assertFalse(run(env, RecentTasteChange(0L, before)))
        assertEquals(before, env.keywords)
    }

    @Test fun aReadJustMadeOnEnteringMyIsNotRepeated() = runBlocking {
        val env = Env(before)
        env.lastRead = 3_500L
        env.now = 3_500L
        assertFalse(run(env, RecentTasteChange(0L, before)))
        // The 4 s attempt falls within 1.5 s of the entry read and is skipped; the other two read.
        assertEquals(2, env.reads)
    }

    @Test fun leavingMyCancelsWithoutSpendingTheRemainingAttempts() = runBlocking {
        val env = Env(before)
        val change = RecentTasteChange(0L, before)
        env.onRead = { throw CancellationException("MY left") }
        try { run(env, change) } catch (_: CancellationException) {}
        assertEquals(1, env.reads)
        // Re-entering later continues the same schedule (attempts are not reset); the two overdue
        // attempts fall at the same moment, so they share one read.
        env.onRead = {}
        env.now = 60_000L
        run(env, change)
        assertEquals(3, change.attempts)
        assertEquals(2, env.reads)
    }

    @Test fun aNewChangeStartsItsOwnSchedule() = runBlocking {
        val env = Env(before)
        val first = RecentTasteChange(0L, before)
        run(env, first)
        val second = RecentTasteChange(env.now, before)
        val readsBefore = env.reads
        run(env, second)
        assertEquals(readsBefore + 3, env.reads)
        assertEquals(3, first.attempts)
    }

    @Test fun anAllNullAnswerCountsAsAChangeAndIsNeverReplacedByTheOldKeywords() = runBlocking {
        val allNull: List<List<String?>>? = listOf(listOf(null, null, null))
        val env = Env(before)
        env.onRead = { it.keywords = allNull }
        assertTrue(run(env, RecentTasteChange(0L, before)))
        // The helper only reads; it never writes keywords, so what the server answered stays.
        assertEquals(allNull, env.keywords)
    }
}
