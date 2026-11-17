package com.classicfy.app.data.atepp

import android.content.Context
import com.classicfy.app.ui.component.YouTubeHighlightMetadata

/** Loads the projected service dataset on demand, away from mock recommendation ranking. */
object AteppCatalogAssets {
    fun load(context: Context): AteppCatalog =
        context.assets.open("atepp_catalog.csv").use(AteppCatalog::fromCsv)
}

/** Reuses the current IFrame metadata without activating an automatic highlight range. */
fun AteppPerformance.playbackMetadata(): YouTubeHighlightMetadata? {
    val videoId = youtube.playableVideoId ?: return null
    val range = youtube.verifiedPlaybackRange()
    return YouTubeHighlightMetadata(
        performanceId = androidPerformanceId,
        videoId = videoId,
        startSeconds = range?.first?.toDouble(),
        endSeconds = range?.second?.toDouble(),
        ateppPerfId = perfId
    )
}
