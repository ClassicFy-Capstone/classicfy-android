package com.classicfy.app.ui.taste

import com.classicfy.app.data.taste.PerformanceAnalysisCache
import com.classicfy.app.data.taste.PerformanceAnalysisLookup

/**
 * The own analysis of each era's selected A/B performance (at most one per active era). A selection
 * that is also in the like list uses the like list's analysis; otherwise [cache] answers it,
 * calling the performance detail API only for an ID it has not answered yet. Used by the MY era detail
 * screen (ClassicFyApp), which loads once per change of [TasteSessionState.completedAbByEra] or the likes.
 */
internal suspend fun TasteSessionState.abPerformanceAnalyses(
    cache: PerformanceAnalysisCache
): Map<TasteEraGroup, PerformanceAnalysisLookup> =
    completedAbByEra.filterKeys { it in TasteEraGroup.activeEntries }.mapValues { (_, record) ->
        val id = record.performanceId
        favoriteDetails[id]?.analysis?.takeIf { id in favoritePerformanceIds }
            ?.let { PerformanceAnalysisLookup.Found(it) }
            ?: cache.lookup(id)
    }
