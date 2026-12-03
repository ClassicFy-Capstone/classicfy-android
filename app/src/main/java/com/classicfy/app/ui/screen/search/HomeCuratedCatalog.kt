package com.classicfy.app.ui.screen.search

import android.content.Context

/** Team-selected home content from classicfy_axy_demo_with_covers.zip (2026-11-26).
 * These selections are editorial content, not personalized AI ranking results.
 */
internal data class HomeCuratedTrack(
    val workId: String,
    val performanceId: String,
    val coverFileName: String
)

internal val recommendedHomeTracks = listOf(
    HomeCuratedTrack("composition_1141", "performance_5524", "album_01.jpg"),
    HomeCuratedTrack("composition_1132", "performance_5412", "album_02.jpg"),
    HomeCuratedTrack("composition_1560", "performance_10798", "album_03.jpg"),
    HomeCuratedTrack("composition_1068", "performance_4941", "album_04.jpg"),
    HomeCuratedTrack("composition_1135", "performance_5467", "album_05.jpg")
)

// These cards open a Work, while the supplied performance identifies its cover recording.
internal val exploringHomeTracks = listOf(
    HomeCuratedTrack("composition_723", "performance_3565", "album_06.jpg"),
    HomeCuratedTrack("composition_649", "performance_3035", "album_07.jpg"),
    HomeCuratedTrack("composition_1544", "performance_10699", "album_08.jpg"),
    HomeCuratedTrack("composition_667", "performance_3190", "album_09.jpg"),
    HomeCuratedTrack("composition_673", "performance_3238", "album_10.jpg")
)

internal val calmBaroqueHomeTracks = listOf(
    HomeCuratedTrack("composition_559", "performance_2700", "album_11.jpg"),
    HomeCuratedTrack("composition_501", "performance_2448", "album_12.jpg"),
    HomeCuratedTrack("composition_495", "performance_2424", "album_13.jpg"),
    HomeCuratedTrack("composition_555", "performance_2686", "album_11.jpg"),
    HomeCuratedTrack("composition_1531", "performance_10615", "album_14.jpg")
)

internal val softRomanticHomeTracks = listOf(
    HomeCuratedTrack("composition_220", "performance_1120", "album_15.jpg"),
    HomeCuratedTrack("composition_912", "performance_4347", "album_16.jpg"),
    HomeCuratedTrack("composition_1410", "performance_9409", "album_17.jpg"),
    HomeCuratedTrack("composition_1428", "performance_9677", "album_18.jpg"),
    HomeCuratedTrack("composition_1431", "performance_9756", "album_19.jpg")
)

internal val allHomeCuratedTracks = recommendedHomeTracks + exploringHomeTracks +
    calmBaroqueHomeTracks + softRomanticHomeTracks

internal val homePreviewWorkIds = allHomeCuratedTracks.map(HomeCuratedTrack::workId)

/** An exact recording wins; the five demo works have an explicit Work cover. */
internal fun recentHomeCoverFileName(workId: String, performanceId: String?): String? {
    if (performanceId != null) {
        allHomeCuratedTracks.firstOrNull {
            it.workId == workId && it.performanceId == performanceId
        }?.let { return it.coverFileName }
    }
    return exploringHomeTracks.firstOrNull { it.workId == workId }?.coverFileName
}

// The ZIP artwork is included in src/debug only. Release builds use the existing
// safe artwork fallback until distribution rights are confirmed.
internal fun homeCoverResource(context: Context, fileName: String?): Int? {
    val baseName = fileName?.removeSuffix(".jpg") ?: return null
    if (!Regex("album_(0[1-9]|1[0-9])").matches(baseName)) return null
    return context.resources.getIdentifier(baseName, "drawable", context.packageName)
        .takeIf { it != 0 }
}
