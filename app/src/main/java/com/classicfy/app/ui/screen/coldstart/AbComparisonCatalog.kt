package com.classicfy.app.ui.screen.coldstart

import com.classicfy.app.ui.component.YouTubeHighlightMetadata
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
    val videoA: YouTubeHighlightMetadata,
    val videoB: YouTubeHighlightMetadata
) {
    val videoAId: String get() = videoA.videoId
    val videoBId: String get() = videoB.videoId
}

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
    TasteEraGroup.ROMANTIC_IMPRESSIONIST to ("atepp_03104" to "atepp_03108")
)

// youtube_matches.csv, composition_id 655. Both matches and ranges are automatic,
// with youtube_human_verified=False. Keep them scoped to Cold Start playback.
private data class ProvisionalHighlight(
    val sourcePerfId: String,
    val videoId: String,
    val startSeconds: Double,
    val endSeconds: Double
)

private val coldStartHighlights = mapOf(
    "atepp_03104" to ProvisionalHighlight("03104", "-w2XgZpMMwc", 14.8329, 43.4766),
    "atepp_03108" to ProvisionalHighlight("03108", "5U-SCt8XP5c", 14.9674, 41.3867)
)

private fun withColdStartHighlight(
    performanceId: String,
    video: YouTubeHighlightMetadata
): YouTubeHighlightMetadata? {
    val source = coldStartHighlights[performanceId] ?: return null
    if (video.performanceId != performanceId || video.ateppPerfId != source.sourcePerfId ||
        video.videoId != source.videoId) return null
    return video.copy(
        startSeconds = source.startSeconds,
        endSeconds = source.endSeconds,
        matchStatus = "matched_auto",
        humanVerified = false
    )
}

internal fun comparisonFor(eraGroup: TasteEraGroup?): AbComparison? {
    val group = eraGroup ?: return null
    val (aId, bId) = configuredPairIds[group] ?: return null
    if (aId == bId) return null
    val a = mockPerformanceById(aId) ?: return null
    val b = mockPerformanceById(bId) ?: return null
    if (a.workId != b.workId || tasteEraGroupForPerformance(aId) != group ||
        tasteEraGroupForPerformance(bId) != group
    ) return null
    val videoA = videoForRecommendation(a)?.let { withColdStartHighlight(aId, it) } ?: return null
    val videoB = videoForRecommendation(b)?.let { withColdStartHighlight(bId, it) } ?: return null
    if (videoA.performanceId != aId || videoB.performanceId != bId ||
        videoA.videoId == videoB.videoId ||
        !Regex("[A-Za-z0-9_-]{11}").matches(videoA.videoId) ||
        !Regex("[A-Za-z0-9_-]{11}").matches(videoB.videoId)
    ) return null
    return AbComparison(group, a.workId, a.composer, a.work, aId, bId, videoA, videoB)
}
