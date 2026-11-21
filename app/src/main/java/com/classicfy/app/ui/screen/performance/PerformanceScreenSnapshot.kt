package com.classicfy.app.ui.screen.performance

/** UI state only. The YouTube player and its playback position are intentionally excluded. */
internal data class PerformanceScreenSnapshot(
    val selectedPerformanceId: String? = null,
    val allMode: Boolean = false,
    val expandedPerformanceId: String? = null,
    val sort: RecommendationSort = RecommendationSort.NEAR,
    val contentScroll: Int = 0,
    val listIndex: Int = 0,
    val listOffset: Int = 0,
    val tabScroll: Int = 0
)
