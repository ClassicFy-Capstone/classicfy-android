package com.classicfy.app.ui.screen.search

import com.classicfy.app.ui.taste.TasteEraGroup

internal data class Work(
    val id: String,
    val composer: String,
    val title: String,
    val listenCount: Int?,
    val era: MusicEra? = null,
    val searchAliases: List<String> = emptyList()
) {
    val tasteEraGroup: TasteEraGroup? get() = era?.tasteGroup()
}

internal enum class MusicEra { BAROQUE, CLASSICAL, ROMANTIC, IMPRESSIONIST }

internal fun MusicEra.tasteGroup(): TasteEraGroup = when (this) {
    MusicEra.BAROQUE -> TasteEraGroup.BAROQUE
    MusicEra.CLASSICAL -> TasteEraGroup.CLASSICAL
    MusicEra.ROMANTIC, MusicEra.IMPRESSIONIST -> TasteEraGroup.ROMANTIC_IMPRESSIONIST
}

/** Preserve Korean search aliases while the supported card displays the source CSV title. */
internal fun Work.matchesSearch(term: String): Boolean = searchTerms().any {
    it.contains(term, ignoreCase = true)
}

internal fun Work.searchTerms(): List<String> = listOf(composer, title) + searchAliases +
    if (id == "composition_655") verifiedSearchAliases else emptyList()

/** Aliases of `composition_655` that the Backend search also finds (Korean ones via KoreanCatalogQuery). */
internal val verifiedSearchAliases = listOf("드뷔시", "달빛", "Debussy", "Clair de lune")

internal val mockWorks = listOf(
    Work("bach_goldberg", "바흐", "골드베르크 변주곡", 127, MusicEra.BAROQUE),
    Work("bach_cello_suites", "바흐", "무반주 첼로 모음곡", 72, MusicEra.BAROQUE),
    Work("beethoven_moonlight", "베토벤", "피아노 소나타 14번 월광", 118, MusicEra.CLASSICAL),
    Work("beethoven_symphony_5", "베토벤", "교향곡 5번 운명", 94, MusicEra.CLASSICAL),
    Work("chopin_nocturne", "쇼팽", "녹턴 2번", 141, MusicEra.ROMANTIC),
    Work("mozart_requiem", "모차르트", "레퀴엠", 83, MusicEra.CLASSICAL),
    Work("composition_655", "드뷔시", "달빛", 105, MusicEra.IMPRESSIONIST),
    Work("vivaldi_four_seasons", "비발디", "사계", 67, MusicEra.BAROQUE),
    Work("rachmaninoff_piano_concerto_2", "라흐마니노프", "피아노 협주곡 2번", 56, MusicEra.ROMANTIC),
    Work("tchaikovsky_swan_lake", "차이콥스키", "백조의 호수", 39, MusicEra.ROMANTIC),
    // Op.109 remains unclassified; this avoids assigning a transitional work without review.
    Work("chopin_etude_op10_no2", "쇼팽", "연습곡 Op.10 No.2", null, MusicEra.ROMANTIC),
    Work("liszt_feux_follets_s139_no5", "리스트", "초절기교 연습곡 5번 도깨비불 S.139", null, MusicEra.ROMANTIC),
    Work("beethoven_sonata_op109_movement1", "베토벤", "피아노 소나타 30번 Op.109 1악장", null)
)
