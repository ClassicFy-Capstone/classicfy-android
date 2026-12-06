package com.classicfy.app.ui.screen.performance

import com.classicfy.app.data.taste.KeywordAxis
import com.classicfy.app.data.taste.PerformanceAnalysis

/** One gold tag above the video: a keyword the Backend gave this performance, as `#keyword`. */
internal data class PerformanceKeywordTag(val axis: KeywordAxis, val label: String)

/**
 * The performance's own Backend keywords in axis order (energy, flexibility, texture). A null axis
 * is left out; no analysis or no keyword gives no tag. Nothing is computed or filled in here.
 */
internal fun PerformanceAnalysis?.keywordTags(): List<PerformanceKeywordTag> {
    val keywords = this?.keywords ?: return emptyList()
    return KeywordAxis.entries.mapNotNull { axis ->
        keywords.of(axis)?.let { PerformanceKeywordTag(axis, "#$it") }
    }
}
