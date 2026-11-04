package com.classicfy.app.ui.screen.performance

import com.classicfy.app.ui.component.YouTubeHighlightMetadata

// The IFrame API documentation's example video is only for playback integration testing.
// It does not represent this performance or an ATEPP recording.
internal fun mockHighlightForFirstRecommendation(performanceId: String) =
    YouTubeHighlightMetadata(
        performanceId = performanceId,
        videoId = "M7lc1UVf-VE",
        startSeconds = 120,
        endSeconds = 150
    )
