package com.classicfy.app.ui.navigation

import com.classicfy.app.ui.screen.performance.AteppServiceCatalog
import com.classicfy.app.ui.screen.search.exploringHomeTracks
import com.classicfy.app.ui.taste.TasteEraGroup

/** Debug demonstration route only. Release and other eras keep catalog navigation. */
internal fun demoColdStartWorkIds(
    era: TasteEraGroup?,
    isDebuggable: Boolean,
    catalog: AteppServiceCatalog?
): List<String>? {
    if (!isDebuggable || era != TasteEraGroup.ROMANTIC_IMPRESSIONIST || catalog == null)
        return null
    val ids = exploringHomeTracks.map { it.workId }
    if (ids.size != 5 || ids.distinct().size != ids.size) return null
    if (exploringHomeTracks.any { track ->
            !catalog.isCatalogWork(track.workId) ||
                catalog.performanceByAndroidId(track.performanceId)?.workId != track.workId
        }) return null
    return ids
}
