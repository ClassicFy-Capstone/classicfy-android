package com.classicfy.app.ui.screen.search

import com.classicfy.app.ui.taste.TasteEraGroup

internal data class Work(
    val id: String,
    val composer: String,
    val title: String,
    val listenCount: Int?,
    val era: MusicEra? = null,
    val tasteEraGroup: TasteEraGroup? = null
)

internal enum class MusicEra { ROMANTIC }

internal val mockWorks = listOf(
    Work("bach_goldberg", "바흐", "골드베르크 변주곡", 127, tasteEraGroup = TasteEraGroup.BAROQUE_CLASSICAL),
    Work("bach_cello_suites", "바흐", "무반주 첼로 모음곡", 72, tasteEraGroup = TasteEraGroup.BAROQUE_CLASSICAL),
    Work("beethoven_moonlight", "베토벤", "피아노 소나타 14번 월광", 118, tasteEraGroup = TasteEraGroup.BAROQUE_CLASSICAL),
    Work("beethoven_symphony_5", "베토벤", "교향곡 5번 운명", 94, tasteEraGroup = TasteEraGroup.BAROQUE_CLASSICAL),
    Work("chopin_nocturne", "쇼팽", "녹턴 2번", 141, tasteEraGroup = TasteEraGroup.ROMANTIC),
    Work("mozart_requiem", "모차르트", "레퀴엠", 83, tasteEraGroup = TasteEraGroup.BAROQUE_CLASSICAL),
    Work("debussy_clair_de_lune", "드뷔시", "달빛", 105, tasteEraGroup = TasteEraGroup.IMPRESSIONIST),
    Work("vivaldi_four_seasons", "비발디", "사계", 67, tasteEraGroup = TasteEraGroup.BAROQUE_CLASSICAL),
    Work("rachmaninoff_piano_concerto_2", "라흐마니노프", "피아노 협주곡 2번", 56, tasteEraGroup = TasteEraGroup.ROMANTIC),
    Work("tchaikovsky_swan_lake", "차이콥스키", "백조의 호수", 39, tasteEraGroup = TasteEraGroup.ROMANTIC),
    // Classify only the two unambiguous Romantic demo works; Op.109 remains unclassified.
    Work("chopin_etude_op10_no2", "쇼팽", "연습곡 Op.10 No.2", null, MusicEra.ROMANTIC, TasteEraGroup.ROMANTIC),
    Work("liszt_feux_follets_s139_no5", "리스트", "초절기교 연습곡 5번 도깨비불 S.139", null, MusicEra.ROMANTIC, TasteEraGroup.ROMANTIC),
    Work("beethoven_sonata_op109_movement1", "베토벤", "피아노 소나타 30번 Op.109 1악장", null)
)
