package com.classicfy.app.ui.screen.taste

import com.classicfy.app.ui.screen.performance.PerformanceItem
import com.classicfy.app.ui.screen.performance.mockPerformanceById

// Display-only examples in debuggable builds; never seed TasteSessionState with these IDs.
private val exampleIds = listOf(
    "bach_goldberg_0",
    "beethoven_moonlight_0",
    "mozart_requiem_0"
)

internal fun debugTasteExamples(
    favoriteIds: Set<String>,
    isDebuggable: Boolean,
    previouslyFavoritedIds: Set<String> = emptySet()
): List<PerformanceItem> =
    if (!isDebuggable) emptyList()
    else exampleIds.filterNot { it in favoriteIds || it in previouslyFavoritedIds }
        .mapNotNull(::mockPerformanceById)
