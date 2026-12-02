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
    HomeCuratedTrack("atepp_composition_1141", "atepp_05524", "album_01.jpg"),
    HomeCuratedTrack("atepp_composition_1132", "atepp_05412", "album_02.jpg"),
    HomeCuratedTrack("atepp_composition_1560", "atepp_10798", "album_03.jpg"),
    HomeCuratedTrack("atepp_composition_1068", "atepp_04941", "album_04.jpg"),
    HomeCuratedTrack("atepp_composition_1135", "atepp_05467", "album_05.jpg")
)

// These cards open a Work, while the supplied performance identifies its cover recording.
internal val exploringHomeTracks = listOf(
    HomeCuratedTrack("atepp_composition_723", "atepp_03565", "album_06.jpg"),
    HomeCuratedTrack("atepp_composition_649", "atepp_03035", "album_07.jpg"),
    HomeCuratedTrack("atepp_composition_1544", "atepp_10699", "album_08.jpg"),
    HomeCuratedTrack("atepp_composition_667", "atepp_03190", "album_09.jpg"),
    HomeCuratedTrack("atepp_composition_673", "atepp_03238", "album_10.jpg")
)

internal val calmBaroqueHomeTracks = listOf(
    HomeCuratedTrack("atepp_composition_559", "atepp_02700", "album_11.jpg"),
    HomeCuratedTrack("atepp_composition_501", "atepp_02448", "album_12.jpg"),
    HomeCuratedTrack("atepp_composition_495", "atepp_02424", "album_13.jpg"),
    HomeCuratedTrack("atepp_composition_555", "atepp_02686", "album_11.jpg"),
    HomeCuratedTrack("atepp_composition_1531", "atepp_10615", "album_14.jpg")
)

internal val softRomanticHomeTracks = listOf(
    HomeCuratedTrack("atepp_composition_220", "atepp_01120", "album_15.jpg"),
    HomeCuratedTrack("atepp_composition_912", "atepp_04347", "album_16.jpg"),
    HomeCuratedTrack("atepp_composition_1410", "atepp_09409", "album_17.jpg"),
    HomeCuratedTrack("atepp_composition_1428", "atepp_09677", "album_18.jpg"),
    HomeCuratedTrack("atepp_composition_1431", "atepp_09756", "album_19.jpg")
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
