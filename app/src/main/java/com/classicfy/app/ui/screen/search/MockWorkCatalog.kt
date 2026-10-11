package com.classicfy.app.ui.screen.search

internal data class Work(
    val id: String,
    val composer: String,
    val title: String,
    val listenCount: Int
)

internal val mockWorks = listOf(
    Work("bach_goldberg", "바흐", "골드베르크 변주곡", 127),
    Work("bach_cello_suites", "바흐", "무반주 첼로 모음곡", 72),
    Work("beethoven_moonlight", "베토벤", "피아노 소나타 14번 월광", 118),
    Work("beethoven_symphony_5", "베토벤", "교향곡 5번 운명", 94),
    Work("chopin_nocturne", "쇼팽", "녹턴 2번", 141),
    Work("mozart_requiem", "모차르트", "레퀴엠", 83),
    Work("debussy_clair_de_lune", "드뷔시", "달빛", 105),
    Work("vivaldi_four_seasons", "비발디", "사계", 67),
    Work("rachmaninoff_piano_concerto_2", "라흐마니노프", "피아노 협주곡 2번", 56),
    Work("tchaikovsky_swan_lake", "차이콥스키", "백조의 호수", 39)
)
