package com.classicfy.app.ui.screen.coldstart

import com.classicfy.app.ui.screen.performance.mockPerformanceById
import com.classicfy.app.ui.screen.performance.videoForRecommendation
import com.classicfy.app.ui.taste.TasteEraGroup
import com.classicfy.app.ui.taste.tasteEraGroupForPerformance

internal data class AbComparison(
    val eraGroup: TasteEraGroup,
    val workId: String,
    val composer: String,
    val workTitle: String,
    val performanceAId: String,
    val performanceBId: String,
    val videoAId: String,
    val videoBId: String
)

internal enum class AbSide { A, B }

/** Listening is counted only after the IFrame player reports PLAYING. */
internal data class AbComparisonAttempt(
    val playedA: Boolean = false,
    val playedB: Boolean = false,
    val selected: AbSide? = null
) {
    val canComplete: Boolean get() = playedA && playedB && selected != null
    fun playbackStarted(side: AbSide): AbComparisonAttempt = when (side) {
        AbSide.A -> copy(playedA = true)
        AbSide.B -> copy(playedB = true)
    }
    fun select(side: AbSide): AbComparisonAttempt = copy(selected = side)
    fun selectedPerformanceId(comparison: AbComparison): String? =
        if (!canComplete) null else when (selected) {
            AbSide.A -> comparison.performanceAId
            AbSide.B -> comparison.performanceBId
            null -> null
        }
}

// Only the existing ATEPP Clair de lune mappings have two distinct video IDs in the catalog.
private val configuredPairIds = mapOf(
    TasteEraGroup.IMPRESSIONIST to ("atepp_03104" to "atepp_03108")
)

internal fun comparisonFor(eraGroup: TasteEraGroup?): AbComparison? {
    val group = eraGroup ?: return null
    val (aId, bId) = configuredPairIds[group] ?: return null
    if (aId == bId) return null
    val a = mockPerformanceById(aId) ?: return null
    val b = mockPerformanceById(bId) ?: return null
    if (a.workId != b.workId || tasteEraGroupForPerformance(aId) != group ||
        tasteEraGroupForPerformance(bId) != group
    ) return null
    val videoA = videoForRecommendation(a)?.videoId ?: return null
    val videoB = videoForRecommendation(b)?.videoId ?: return null
    if (videoA == videoB || !Regex("[A-Za-z0-9_-]{11}").matches(videoA) ||
        !Regex("[A-Za-z0-9_-]{11}").matches(videoB)
    ) return null
    return AbComparison(group, a.workId, a.composer, a.work, aId, bId, videoA, videoB)
}
