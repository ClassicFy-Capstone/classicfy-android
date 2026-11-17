package com.classicfy.app.ui.screen.performance

import com.classicfy.app.ui.component.YouTubeHighlightMetadata
import com.classicfy.app.ui.screen.search.mockWorks

// ATEPP 1.2 metadata CSV, composition_id 655. These IDs match the offline
// ATEPP verification index; no highlight ranges have been checked yet.
private val ateppVideoIdsByPerfId = mapOf(
    "03104" to "-w2XgZpMMwc",
    "03108" to "5U-SCt8XP5c",
    "03117" to "jINSPfJ6-Yc"
)

// Keep existing playback examples for other mock works, keyed by stable
// service card ID so a later display-rank change cannot switch their videos.
private data class MockHighlight(val videoId: String, val startSeconds: Int, val endSeconds: Int)

private val mockHighlightsByPerformanceId = mockWorks.flatMap { work ->
    listOf(
        "${work.id}_0" to MockHighlight("M7lc1UVf-VE", 120, 150),
        "${work.id}_1" to MockHighlight("bHQqvYy5KYo", 0, 20)
    )
}.toMap()

internal fun videoForRecommendation(performance: PerformanceItem): YouTubeHighlightMetadata? {
    performance.ateppPerfId?.let { perfId ->
        val videoId = ateppVideoIdsByPerfId[perfId] ?: return null
        return YouTubeHighlightMetadata(
            performanceId = performance.id,
            videoId = videoId,
            ateppPerfId = perfId
        )
    }
    val mock = mockHighlightsByPerformanceId[performance.id] ?: return null
    return YouTubeHighlightMetadata(
        performanceId = performance.id,
        videoId = mock.videoId,
        startSeconds = mock.startSeconds.toDouble(),
        endSeconds = mock.endSeconds.toDouble()
    )
}
