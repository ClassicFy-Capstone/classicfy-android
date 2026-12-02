package com.classicfy.app.ui.screen.performance

import com.classicfy.app.data.atepp.AteppFeatures
import com.classicfy.app.data.atepp.AteppPerformance
import kotlin.math.abs

internal enum class AteppTagSource { ATEPP_DERIVED }

internal enum class AteppTagFeature(val label: String, val value: (AteppFeatures) -> Double?) {
    TEMPO("템포지표", { it.tempoMean }),
    RUBATO("루바토지표", { it.rubatoMedianAbs }),
    DYNAMICS("강약지표", { it.dynamicsMean }),
    ARTICULATION("아티큘레이션지표", { it.articulationMean }),
    PEDALING("페달지표", { it.pedalDepthMean })
}

internal data class AteppFeatureTag(
    val performanceId: String,
    val feature: AteppTagFeature,
    val label: String,
    val source: AteppTagSource,
    val referenceCompositionId: String,
    val ruleVersion: String,
    val percentile: Double
)

/** Input must contain service-visible performances only; the index is built once per catalog. */
internal class AteppFeatureTagIndex(performances: List<AteppPerformance>) {
    private val tagsByPerformanceId: Map<String, List<AteppFeatureTag>> = buildMap {
        performances.groupBy(AteppPerformance::compositionId).forEach { (compositionId, work) ->
            if (work.size < 5) return@forEach
            val candidates = HashMap<String, MutableList<AteppFeatureTag>>()
            for (feature in AteppTagFeature.entries) {
                val sorted = work.mapNotNull { performance ->
                    feature.value(performance.features)?.takeIf(Double::isFinite)?.let { value ->
                        performance.androidPerformanceId to value
                    }
                }.sortedWith(compareBy<Pair<String, Double>> { it.second }.thenBy { it.first })
                val n = sorted.size
                if (n < 5) continue
                var start = 0
                while (start < n) {
                    var end = start + 1
                    while (end < n && sorted[end].second == sorted[start].second) end++
                    val midrank = (start + 1 + end) / 2.0
                    val percentile = (midrank - 0.5) / n
                    val side = when {
                        percentile <= 0.20 -> "하위20%"
                        percentile >= 0.80 -> "상위20%"
                        else -> null
                    }
                    if (side != null) {
                        for (index in start until end) {
                            val id = sorted[index].first
                            candidates.getOrPut(id, ::mutableListOf).add(AteppFeatureTag(
                                performanceId = id,
                                feature = feature,
                                label = "#${feature.label}_$side",
                                source = AteppTagSource.ATEPP_DERIVED,
                                referenceCompositionId = compositionId,
                                ruleVersion = RULE_VERSION,
                                percentile = percentile
                            ))
                        }
                    }
                    start = end
                }
            }
            candidates.forEach { (id, tags) ->
                put(id, tags.sortedWith(compareByDescending<AteppFeatureTag> {
                    abs(it.percentile - 0.5)
                }.thenBy { it.feature.ordinal }).take(3))
            }
        }
    }

    fun tagsFor(performanceId: String): List<AteppFeatureTag> =
        tagsByPerformanceId[performanceId].orEmpty()

    companion object { const val RULE_VERSION = "ATEPP_WORK_PERCENTILE_V1" }
}
