package com.classicfy.app.ui.navigation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.mapSaver
import androidx.compose.runtime.setValue
import com.classicfy.app.ui.screen.performance.PerformanceScreenSnapshot
import com.classicfy.app.ui.screen.performance.RecommendationSort
import com.classicfy.app.ui.taste.TasteEraGroup

/** The position changes on previous/next; the visit order does not. */
internal data class WorkBrowseTrail(
    val workIds: List<String>,
    val cursor: Int
) {
    val currentWorkId: String? get() = workIds.getOrNull(cursor)
    val previousWorkId: String? get() = workIds.getOrNull(cursor - 1)
    val forwardWorkId: String? get() = workIds.getOrNull(cursor + 1)
    val recentWorkIds: List<String> get() = workIds.takeLast(MAX_WORKS).asReversed()

    fun previous(): WorkBrowseTrail =
        if (previousWorkId == null) this else copy(cursor = cursor - 1)

    fun next(catalogNextWorkId: String?, navigationLimit: Int = MAX_WORKS): WorkBrowseTrail {
        if (forwardWorkId != null) return copy(cursor = cursor + 1)
        if (catalogNextWorkId.isNullOrBlank() || catalogNextWorkId in workIds) return this
        val limited = (workIds + catalogNextWorkId).takeLast(navigationLimit)
        return WorkBrowseTrail(limited, limited.lastIndex)
    }

    /** The home continuation card can later select an entry without reordering the trail. */
    fun select(workId: String): WorkBrowseTrail = workIds.indexOf(workId)
        .takeIf { it >= 0 }?.let { copy(cursor = it) } ?: this

    companion object {
        const val MAX_WORKS = 5
        val Empty = WorkBrowseTrail(emptyList(), 0)

        fun start(workId: String) = WorkBrowseTrail(listOf(workId), 0)

        fun restore(workIds: List<String>, cursor: Int,
                    navigationLimit: Int = MAX_WORKS): WorkBrowseTrail {
            val limited = workIds.distinct().takeLast(navigationLimit)
            return if (limited.isEmpty()) Empty
            else WorkBrowseTrail(limited, cursor.coerceIn(0, limited.lastIndex))
        }
    }
}

/** Lives above NavHost so tab changes do not erase the last browsing path. */
internal class WorkBrowseSession {
    var trail by mutableStateOf(WorkBrowseTrail.Empty)
        private set
    var entrySource by mutableStateOf(PerformanceEntrySource.BACK_STACK)
        private set
    var eraGroup by mutableStateOf<TasteEraGroup?>(null)
        private set
    private var navigationLimit = WorkBrowseTrail.MAX_WORKS
    private var homeWorkId by mutableStateOf<String?>(null)
    private var homePerformanceId by mutableStateOf<String?>(null)
    private val snapshots = mutableStateMapOf<String, PerformanceScreenSnapshot>()

    fun start(workId: String, source: PerformanceEntrySource,
              era: TasteEraGroup? = null, selectedPerformanceId: String? = null,
              navigationLimit: Int = WorkBrowseTrail.MAX_WORKS) {
        trail = WorkBrowseTrail.start(workId)
        this.navigationLimit = navigationLimit.coerceIn(WorkBrowseTrail.MAX_WORKS,
            WorkBrowseTrail.MAX_WORKS + 1)
        entrySource = source
        eraGroup = era
        homeWorkId = workId.takeIf { source == PerformanceEntrySource.HOME_PERFORMANCE &&
            selectedPerformanceId != null }
        homePerformanceId = selectedPerformanceId.takeIf { homeWorkId != null }
        snapshots.clear()
        if (selectedPerformanceId != null) {
            snapshots[workId] = PerformanceScreenSnapshot(selectedPerformanceId = selectedPerformanceId)
        }
    }

    fun snapshotFor(workId: String): PerformanceScreenSnapshot? = snapshots[workId]

    fun sourceFor(workId: String): PerformanceEntrySource =
        if (entrySource == PerformanceEntrySource.HOME_PERFORMANCE && workId == homeWorkId)
            PerformanceEntrySource.HOME_PERFORMANCE
        else if (entrySource == PerformanceEntrySource.HOME_PERFORMANCE)
            PerformanceEntrySource.SEARCH else entrySource

    fun homeSelectionFor(workId: String): String? =
        homePerformanceId.takeIf {
            entrySource == PerformanceEntrySource.HOME_PERFORMANCE && workId == homeWorkId
        }

    /** Retains only the exact home recording while its selected snapshot still matches. */
    fun coverPerformanceFor(workId: String): String? =
        homePerformanceId.takeIf { workId == homeWorkId &&
            snapshots[workId]?.selectedPerformanceId == it }

    fun useGeneralEntryForContinuation() {
        entrySource = PerformanceEntrySource.SEARCH
        eraGroup = null
    }

    fun saveSnapshot(workId: String, snapshot: PerformanceScreenSnapshot) {
        if (workId in trail.workIds) snapshots[workId] = snapshot
    }

    fun previous(): String? {
        val oldTrail = trail
        trail = trail.previous()
        return trail.currentWorkId?.takeIf { trail != oldTrail }
    }

    fun next(catalogNextWorkId: String?): String? {
        val oldTrail = trail
        trail = trail.next(catalogNextWorkId, navigationLimit)
        snapshots.keys.toList().filter { it !in trail.workIds }.forEach(snapshots::remove)
        if (homeWorkId !in trail.workIds) {
            homeWorkId = null
            homePerformanceId = null
        }
        return trail.currentWorkId?.takeIf { trail != oldTrail }
    }

    fun select(workId: String): String? {
        val selected = trail.select(workId)
        if (selected == trail && trail.currentWorkId != workId) return null
        trail = selected
        return trail.currentWorkId
    }

    fun clearForLogout() {
        trail = WorkBrowseTrail.Empty
        entrySource = PerformanceEntrySource.BACK_STACK
        eraGroup = null
        navigationLimit = WorkBrowseTrail.MAX_WORKS
        homeWorkId = null
        homePerformanceId = null
        snapshots.clear()
    }

    companion object {
        private const val SNAPSHOT_FIELDS = 9

        val Saver = mapSaver(
            save = { session ->
                mapOf(
                    "workIds" to ArrayList(session.trail.workIds),
                    "cursor" to session.trail.cursor,
                    "navigationLimit" to session.navigationLimit,
                    "source" to session.entrySource.name,
                    "era" to session.eraGroup?.name.orEmpty(),
                    "homeWorkId" to session.homeWorkId.orEmpty(),
                    "homePerformanceId" to session.homePerformanceId.orEmpty(),
                    "snapshots" to ArrayList(session.snapshots.flatMap { (workId, state) ->
                        listOf(workId, state.selectedPerformanceId.orEmpty(),
                            state.allMode.toString(), state.expandedPerformanceId.orEmpty(),
                            state.sort.name, state.contentScroll.toString(),
                            state.listIndex.toString(), state.listOffset.toString(),
                            state.tabScroll.toString())
                    })
                )
            },
            restore = { saved ->
                WorkBrowseSession().apply {
                    navigationLimit = (saved["navigationLimit"] as? Int
                        ?: WorkBrowseTrail.MAX_WORKS).coerceIn(WorkBrowseTrail.MAX_WORKS,
                        WorkBrowseTrail.MAX_WORKS + 1)
                    trail = WorkBrowseTrail.restore(
                        (saved["workIds"] as? ArrayList<*>)?.filterIsInstance<String>().orEmpty(),
                        saved["cursor"] as? Int ?: 0, navigationLimit
                    )
                    entrySource = runCatching {
                        PerformanceEntrySource.valueOf(saved["source"] as String)
                    }.getOrDefault(PerformanceEntrySource.BACK_STACK)
                    eraGroup = runCatching {
                        TasteEraGroup.valueOf(saved["era"] as String)
                    }.getOrNull()
                    homeWorkId = (saved["homeWorkId"] as? String)?.takeIf { it in trail.workIds }
                    homePerformanceId = (saved["homePerformanceId"] as? String)
                        ?.takeIf { it.isNotBlank() && homeWorkId != null }
                    (saved["snapshots"] as? ArrayList<*>)?.filterIsInstance<String>()
                        ?.chunked(SNAPSHOT_FIELDS)?.filter { it.size == SNAPSHOT_FIELDS }
                        ?.forEach { fields ->
                            val workId = fields[0]
                            if (workId in trail.workIds) snapshots[workId] = PerformanceScreenSnapshot(
                                selectedPerformanceId = fields[1].ifEmpty { null },
                                allMode = fields[2].toBoolean(),
                                expandedPerformanceId = fields[3].ifEmpty { null },
                                sort = runCatching { RecommendationSort.valueOf(fields[4]) }
                                    .getOrDefault(RecommendationSort.NEAR),
                                contentScroll = fields[5].toIntOrNull()?.coerceAtLeast(0) ?: 0,
                                listIndex = fields[6].toIntOrNull()?.coerceAtLeast(0) ?: 0,
                                listOffset = fields[7].toIntOrNull()?.coerceAtLeast(0) ?: 0,
                                tabScroll = fields[8].toIntOrNull()?.coerceAtLeast(0) ?: 0
                            )
                        }
                }
            }
        )
    }
}
