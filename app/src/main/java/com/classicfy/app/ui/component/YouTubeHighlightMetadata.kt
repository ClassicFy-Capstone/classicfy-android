package com.classicfy.app.ui.component

data class YouTubeHighlightMetadata(
    val performanceId: String,
    val videoId: String,
    val startSeconds: Int? = null,
    val endSeconds: Int? = null,
    val ateppPerfId: String? = null
) {
    init {
        require((startSeconds == null) == (endSeconds == null))
        require(startSeconds == null || (startSeconds >= 0 && endSeconds!! > startSeconds))
    }
}
