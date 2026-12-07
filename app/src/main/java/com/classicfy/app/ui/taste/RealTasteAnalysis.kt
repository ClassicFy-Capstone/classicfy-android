package com.classicfy.app.ui.taste

import com.classicfy.app.data.taste.KeywordAxis
import com.classicfy.app.data.taste.PerformanceAnalysis
import com.classicfy.app.data.taste.PerformanceFeatures

private fun TasteAxis.keywordAxis(): KeywordAxis = when (this) {
    TasteAxis.ENERGY -> KeywordAxis.ENERGY
    TasteAxis.RUBATO -> KeywordAxis.FLEXIBILITY
    TasteAxis.CONNECTION -> KeywordAxis.TEXTURE
}

/** The keyword counted first when the era has none on an axis. */
private fun TasteAxis.defaultCountKeyword(): TasteKeyword = when (this) {
    TasteAxis.ENERGY -> TasteKeyword.DYNAMIC
    TasteAxis.RUBATO -> TasteKeyword.PUSH_PULL
    TasteAxis.CONNECTION -> TasteKeyword.SOFT
}

private fun PerformanceFeatures.of(feature: TasteFeature): Double = when (feature) {
    TasteFeature.TEMPO -> tempo
    TasteFeature.DYNAMICS -> dynamics
    TasteFeature.RUBATO -> rubato
    TasteFeature.ARTICULATION -> articulation
    TasteFeature.PEDALING -> pedaling
}

/** g in [-1, 1] to the bar position: -1 -> 0, 0 -> 0.5, +1 -> 1. The reference line stays at 0.5. */
internal fun realFeaturePosition(feature: TasteFeature, g: Double?) = TasteFeaturePosition(
    feature = feature,
    normalizedPosition = g?.let { ((it + 1.0) / 2.0).toFloat() },
    normalizedReferenceAverage = 0.5f,
    source = TasteAnalysisSource.REAL
)

/**
 * The MY detail of one era from Backend data only. [eraKeywords] are the era's keywords
 * (eraKeyword, null axes left out). Each performance keeps its own features (no average, weight or
 * decay); a performance without data shows no position. The counts are the performances of
 * [performanceIds] whose own keyword on the axis is the counted one or its opposite; a null axis
 * keyword or missing data counts for neither.
 */
internal fun realTasteAnalysisFor(
    eraGroup: TasteEraGroup,
    eraKeywords: List<TasteKeyword>,
    performanceIds: Set<String>,
    analysisOf: (String) -> PerformanceAnalysis?
): TasteAnalysisResult {
    val analyses = performanceIds.associateWith(analysisOf)
    return TasteAnalysisResult(
        eraGroup = eraGroup,
        source = TasteAnalysisSource.REAL,
        comparedPerformanceIds = performanceIds,
        axes = TasteAxis.entries.map { axis ->
            val keyword = eraKeywords.firstOrNull { it.axis == axis }
            val counted = keyword ?: axis.defaultCountKeyword()
            val ownKeywords = analyses.values.mapNotNull { it?.keywords?.of(axis.keywordAxis()) }
            TasteAxisResult(
                keyword = keyword,
                axis = axis,
                countKeyword = counted,
                features = axis.features().map { realFeaturePosition(it, null) },
                preferredPerformanceCount = ownKeywords.count { it == counted.label },
                oppositePerformanceCount = ownKeywords.count { it == counted.opposite().label },
                performanceFeatures = analyses.mapNotNull { (id, analysis) ->
                    analysis?.let { id to axis.features().map { f -> realFeaturePosition(f, it.features.of(f)) } }
                }.toMap()
            )
        }
    )
}
