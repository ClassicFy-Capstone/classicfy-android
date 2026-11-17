package com.classicfy.app.ui.component

data class YouTubeHighlightMetadata(
    val performanceId: String,
    val videoId: String,
    val startSeconds: Double? = null,
    val endSeconds: Double? = null,
    val ateppPerfId: String? = null,
    val matchStatus: String? = null,
    val humanVerified: Boolean? = null
) {
    init {
        require((startSeconds == null) == (endSeconds == null))
        require(startSeconds == null || (startSeconds.isFinite() && endSeconds!!.isFinite() &&
            startSeconds >= 0.0 && endSeconds > startSeconds))
    }
}
