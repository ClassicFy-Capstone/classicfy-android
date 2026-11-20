package com.classicfy.app.data.atepp

import java.io.InputStream
import kotlin.math.ceil
import kotlin.math.floor

/** Source IDs remain strings so perf_id values such as 03104 keep their leading zero. */
data class AteppFeatures(
    val tempoMean: Double?,
    val rubatoMedianAbs: Double?,
    val dynamicsMean: Double?,
    val articulationMean: Double?,
    val pedalDepthMean: Double?
)

data class AteppDisplayMetadata(
    val albumTitle: String,
    val trackDurationSeconds: Double
)

enum class AteppHighlightStatus { NONE, AUTOMATIC_PROVISIONAL, HUMAN_VERIFIED }

data class AteppYouTube(
    val url: String?,
    val videoId: String?,
    val matchStatus: String,
    val humanVerified: Boolean,
    val exactAccuracyMeasured: Boolean,
    val startSeconds: Double?,
    val endSeconds: Double?
) {
    val highlightStatus: AteppHighlightStatus get() = when {
        startSeconds == null || endSeconds == null || endSeconds <= startSeconds ->
            AteppHighlightStatus.NONE
        humanVerified -> AteppHighlightStatus.HUMAN_VERIFIED
        else -> AteppHighlightStatus.AUTOMATIC_PROVISIONAL
    }

    /** A failed or unavailable match must not be offered to the IFrame player. */
    val playableVideoId: String? get() =
        videoId.takeIf { matchStatus == "matched_auto" || matchStatus == "review_required" }

    /** Existing playback metadata uses integer seconds; provisional ranges stay inactive. */
    fun verifiedPlaybackRange(): Pair<Int, Int>? =
        if (highlightStatus == AteppHighlightStatus.HUMAN_VERIFIED && playableVideoId != null)
            floor(requireNotNull(startSeconds)).toInt() to ceil(requireNotNull(endSeconds)).toInt()
        else null
}

data class AteppPerformance(
    val perfId: String,
    val compositionId: String,
    val composer: String,
    val track: String,
    val artist: String,
    val youtube: AteppYouTube,
    val features: AteppFeatures,
    val displayMetadata: AteppDisplayMetadata? = null
) {
    val androidPerformanceId: String get() = "atepp_$perfId"
    val androidWorkId: String get() = AteppIds.androidWorkId(compositionId)
}

data class AteppComposition(
    val compositionId: String,
    val composer: String,
    val title: String,
    val titleVariants: List<String>,
    val performanceCount: Int
) {
    val androidWorkId: String get() = AteppIds.androidWorkId(compositionId)
}

/** Explicitly reviewed bridge to existing UI IDs. All other works stay namespaced. */
object AteppIds {
    private val existingWorkIds = mapOf("655" to "debussy_clair_de_lune")

    fun androidWorkId(compositionId: String): String =
        existingWorkIds[compositionId] ?: "atepp_composition_$compositionId"

    fun compositionId(androidWorkId: String): String? =
        existingWorkIds.entries.firstOrNull { it.value == androidWorkId }?.key
            ?: androidWorkId.removePrefix("atepp_composition_")
                .takeIf { androidWorkId.startsWith("atepp_composition_") && it.all(Char::isDigit) && it.isNotEmpty() }
}

class AteppCatalog private constructor(val performances: List<AteppPerformance>) {
    private val byPerfId = performances.associateBy { it.perfId }
    private val byCompositionId = performances.groupBy { it.compositionId }
    val compositions: List<AteppComposition> = byCompositionId.map { (id, candidates) ->
        val first = candidates.first()
        AteppComposition(id, first.composer, first.track,
            candidates.map { it.track }.distinct(), candidates.size)
    }
    private val compositionIndex = compositions.associateBy { it.compositionId }

    fun compositionById(compositionId: String): AteppComposition? = compositionIndex[compositionId]
    fun performanceBySourceId(perfId: String): AteppPerformance? = byPerfId[perfId]

    fun performanceByAndroidId(androidId: String): AteppPerformance? =
        androidId.removePrefix("atepp_")
            .takeIf { androidId.startsWith("atepp_") }?.let(byPerfId::get)

    fun performancesForComposition(compositionId: String): List<AteppPerformance> =
        byCompositionId[compositionId].orEmpty()

    fun performancesForAndroidWork(androidWorkId: String): List<AteppPerformance> =
        AteppIds.compositionId(androidWorkId)?.let(::performancesForComposition).orEmpty()

    companion object {
        private val columns = listOf(
            "perf_id", "composition_id", "composer", "track", "artist", "youtube_url",
            "youtube_video_id", "youtube_match_status", "youtube_human_verified",
            "youtube_exact_accuracy_measured", "youtube_start_seconds", "youtube_end_seconds",
            "tempo_mean", "rubato_median_abs", "dynamics_mean", "articulation_mean",
            "pedal_depth_mean"
        )
        private val videoIdPattern = Regex("[A-Za-z0-9_-]{11}")

        fun fromCsv(input: InputStream): AteppCatalog = fromCsv(input, null)

        fun fromCsv(input: InputStream, displayInput: InputStream?): AteppCatalog {
            val rows = input.bufferedReader(Charsets.UTF_8).use { parseCsv(it.readText()) }
            require(rows.isNotEmpty() && rows.first() == columns) { "Unexpected ATEPP catalog header" }
            val seen = HashSet<String>()
            val performances = rows.drop(1).filterNot { it.size == 1 && it[0].isEmpty() }.mapIndexed { index, cells ->
                require(cells.size == columns.size) { "ATEPP row ${index + 2}: wrong column count" }
                val value = columns.indices.associate { columns[it] to cells[it] }
                fun get(name: String) = requireNotNull(value[name])
                fun number(name: String) = get(name).takeIf(String::isNotBlank)?.toDoubleOrNull()
                    ?.takeIf(Double::isFinite)
                val perfId = get("perf_id")
                val compositionId = get("composition_id")
                require(perfId.isNotEmpty() && perfId.all(Char::isDigit) &&
                    compositionId.isNotEmpty() && compositionId.all(Char::isDigit)) {
                    "ATEPP row ${index + 2}: invalid ID"
                }
                require(seen.add(perfId)) { "Duplicate ATEPP perf_id: $perfId" }
                val videoId = get("youtube_video_id").takeIf(videoIdPattern::matches)
                AteppPerformance(
                    perfId, compositionId, get("composer"), get("track"), get("artist"),
                    AteppYouTube(
                        get("youtube_url").ifBlank { null }, videoId,
                        get("youtube_match_status"),
                        get("youtube_human_verified").equals("True", ignoreCase = true),
                        get("youtube_exact_accuracy_measured").equals("True", ignoreCase = true),
                        number("youtube_start_seconds"), number("youtube_end_seconds")
                    ),
                    AteppFeatures(
                        number("tempo_mean"), number("rubato_median_abs"),
                        number("dynamics_mean"), number("articulation_mean"),
                        number("pedal_depth_mean")
                    )
                )
            }
            if (displayInput == null) return AteppCatalog(performances)

            val displayRows = displayInput.bufferedReader(Charsets.UTF_8).use { parseCsv(it.readText()) }
            require(displayRows.firstOrNull() == listOf(
                "perf_id", "album_title", "track_duration_seconds"
            )) { "Unexpected ATEPP display metadata header" }
            val displayById = HashMap<String, AteppDisplayMetadata>()
            displayRows.drop(1).filterNot { it.size == 1 && it[0].isEmpty() }.forEachIndexed { index, cells ->
                require(cells.size == 3) { "ATEPP display row ${index + 2}: wrong column count" }
                val (perfId, albumTitle, durationText) = cells
                val duration = durationText.toDoubleOrNull()
                require(perfId in seen && albumTitle.isNotBlank() && duration != null &&
                    duration.isFinite() && duration > 0.0) {
                    "ATEPP display row ${index + 2}: invalid metadata"
                }
                require(displayById.put(perfId, AteppDisplayMetadata(albumTitle, duration)) == null) {
                    "Duplicate ATEPP display perf_id: $perfId"
                }
            }
            val playableIds = performances.filter { performance ->
                val youtube = performance.youtube
                val start = youtube.startSeconds
                val end = youtube.endSeconds
                youtube.matchStatus == "matched_auto" && youtube.videoId != null &&
                    start != null && end != null && start >= 0.0 && end > start
            }.mapTo(HashSet()) { it.perfId }
            require(displayById.keys == playableIds) {
                "ATEPP display metadata must cover exactly the playable service performances"
            }
            return AteppCatalog(performances.map { performance ->
                performance.copy(displayMetadata = displayById[performance.perfId])
            })
        }

        /** RFC 4180 quoting, including doubled quotes and line breaks in quoted text. */
        private fun parseCsv(text: String): List<List<String>> {
            val rows = ArrayList<List<String>>()
            var row = ArrayList<String>()
            val field = StringBuilder()
            var quoted = false
            var index = 0
            while (index < text.length) {
                val char = text[index]
                when {
                    char == '"' && quoted && index + 1 < text.length && text[index + 1] == '"' -> {
                        field.append('"')
                        index++
                    }
                    char == '"' -> quoted = !quoted
                    char == ',' && !quoted -> {
                        row.add(field.toString())
                        field.setLength(0)
                    }
                    (char == '\n' || char == '\r') && !quoted -> {
                        row.add(field.toString())
                        rows.add(row)
                        row = ArrayList()
                        field.setLength(0)
                        if (char == '\r' && index + 1 < text.length && text[index + 1] == '\n') index++
                    }
                    else -> field.append(char)
                }
                index++
            }
            require(!quoted) { "Unclosed ATEPP CSV field" }
            if (row.isNotEmpty() || field.isNotEmpty()) {
                row.add(field.toString())
                rows.add(row)
            }
            return rows
        }
    }
}
