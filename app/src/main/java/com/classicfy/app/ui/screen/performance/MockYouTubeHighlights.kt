package com.classicfy.app.ui.screen.performance

import com.classicfy.app.ui.component.YouTubeHighlightMetadata

// Playback-only examples. These videos do not represent the listed performances.
private data class MockHighlight(val videoId: String, val startSeconds: Int, val endSeconds: Int)

private val mockHighlightsByRank = mapOf(
    1 to MockHighlight("M7lc1UVf-VE", 120, 150),
    2 to MockHighlight("bHQqvYy5KYo", 0, 20)
)

internal fun mockHighlightForRecommendation(
    performanceId: String,
    rank: Int?
): YouTubeHighlightMetadata? = mockHighlightsByRank[rank]?.let { mock ->
    YouTubeHighlightMetadata(
        performanceId = performanceId,
        videoId = mock.videoId,
        startSeconds = mock.startSeconds,
        endSeconds = mock.endSeconds
    )
}
