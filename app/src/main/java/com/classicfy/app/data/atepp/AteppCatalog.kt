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
    val androidPerformanceId: String get() = AteppIds.androidPerformanceId(perfId)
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

/**
 * The app uses the Backend's IDs everywhere. The ATEPP CSV maps onto them deterministically, as the
 * Backend import does: `perf_id` 03104 -> `performance_3104`, `composition_id` 655 ->
 * `composition_655`. Anything else (mock works such as `bach_goldberg`, demo audio `asap_*`) is
 * not a Backend ID and must never be sent to the API.
 */
object AteppIds {
    private const val COMPOSITION_PREFIX = "composition_"
    private const val PERFORMANCE_PREFIX = "performance_"
    private val canonicalNumber = Regex("0|[1-9][0-9]{0,8}")

    private fun canonical(sourceId: String): String {
        require(sourceId.isNotEmpty() && sourceId.length <= 9 && sourceId.all { it in '0'..'9' }) {
            "Invalid ATEPP source ID"
        }
        return sourceId.toInt().toString()
    }

    private fun number(id: String, prefix: String): String? =
        id.removePrefix(prefix).takeIf { id.startsWith(prefix) && canonicalNumber.matches(it) }

    /** CSV `composition_id` -> Backend `compositionID`. */
    fun androidWorkId(compositionId: String): String = COMPOSITION_PREFIX + canonical(compositionId)

    /** CSV `perf_id` (zero-padded) -> Backend `performanceID`. */
    fun androidPerformanceId(perfId: String): String = PERFORMANCE_PREFIX + canonical(perfId)

    /** The CSV `composition_id` of a Backend composition ID, or null for any other ID. */
    fun compositionId(androidWorkId: String): String? = number(androidWorkId, COMPOSITION_PREFIX)

    /** The numeric source ID of a Backend performance ID, or null for any other ID. */
    fun sourcePerformanceNumber(performanceId: String): Int? =
        number(performanceId, PERFORMANCE_PREFIX)?.toInt()

    fun isBackendCompositionId(id: String): Boolean = compositionId(id) != null
    fun isBackendPerformanceId(id: String): Boolean = sourcePerformanceNumber(id) != null
}

class AteppCatalog private constructor(val performances: List<AteppPerformance>) {
    private val byPerfId = performances.associateBy { it.perfId }
    private val byPerfNumber = performances.associateBy { it.perfId.toInt() }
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
        AteppIds.sourcePerformanceNumber(androidId)?.let(byPerfNumber::get)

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
            val seenNumbers = HashSet<Int>()
            val performances = rows.drop(1).filterNot { it.size == 1 && it[0].isEmpty() }.mapIndexed { index, cells ->
                require(cells.size == columns.size) { "ATEPP row ${index + 2}: wrong column count" }
                val value = columns.indices.associate { columns[it] to cells[it] }
                fun get(name: String) = requireNotNull(value[name])
                fun number(name: String) = get(name).takeIf(String::isNotBlank)?.toDoubleOrNull()
                    ?.takeIf(Double::isFinite)
                val perfId = get("perf_id")
                val compositionId = get("composition_id")
                require(perfId.isNotEmpty() && perfId.length <= 9 && perfId.all { it in '0'..'9' } &&
                    compositionId.isNotEmpty() && compositionId.length <= 9 &&
                    compositionId.all { it in '0'..'9' }) {
                    "ATEPP row ${index + 2}: invalid ID"
                }
                require(seen.add(perfId)) { "Duplicate ATEPP perf_id: $perfId" }
                // Backend IDs drop the zero padding, so two padded forms of one number would collide.
                require(seenNumbers.add(perfId.toInt())) { "Duplicate ATEPP perf_id number: $perfId" }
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
