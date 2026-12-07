package com.classicfy.app.ui.taste

/** Reads of `GET /users/me` after a taste change, counted from the change: at most one per entry. */
internal val PROFILE_REFRESH_DELAYS_MS = listOf(4_000L, 9_000L, 15_000L)

/** A read this close to the previous one (for example the one made on entering MY) is not repeated. */
internal const val PROFILE_REFRESH_MIN_GAP_MS = 1_500L

/**
 * An A/B submit or like change the Backend accepted. The Backend computes the era keywords a few
 * seconds later and the profile has no "computed" marker, so the only evidence of an update is a
 * different [baseline] (the keywords at the time of the change). [attempts] lives with the change,
 * so leaving and re-entering MY never gives it more reads.
 */
internal class RecentTasteChange(
    val changedAtMs: Long,
    val baseline: List<List<String?>>?
) {
    var attempts: Int = 0
        private set

    internal fun countAttempt() { attempts++ }
}

/**
 * The bounded extra profile reads for [change]; runs only while MY is on screen (the caller's
 * coroutine is cancelled when it leaves, a newer change or a session change). Returns true when
 * the keywords differ from the baseline (no more reads), false when the attempts are used up.
 * A failed or unchanged read is never retried beyond the fixed schedule.
 */
internal suspend fun refreshProfileAfterTasteChange(
    change: RecentTasteChange,
    now: () -> Long,
    wait: suspend (Long) -> Unit,
    currentKeywords: () -> List<List<String?>>?,
    lastReadAtMs: () -> Long,
    read: suspend () -> Unit,
    delaysMs: List<Long> = PROFILE_REFRESH_DELAYS_MS,
    minGapMs: Long = PROFILE_REFRESH_MIN_GAP_MS
): Boolean {
    while (change.attempts < delaysMs.size) {
        val remaining = change.changedAtMs + delaysMs[change.attempts] - now()
        if (remaining > 0) wait(remaining)
        if (currentKeywords() != change.baseline) return true
        change.countAttempt()
        if (now() - lastReadAtMs() >= minGapMs) read()
    }
    return currentKeywords() != change.baseline
}
