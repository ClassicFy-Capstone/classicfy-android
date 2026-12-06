package com.classicfy.app.ui.screen.performance

import com.classicfy.app.data.atepp.AteppIds
import com.classicfy.app.data.taste.PerformanceAnalysis
import com.classicfy.app.ui.screen.search.Work
import com.classicfy.app.ui.screen.search.mockWorks

internal data class PerformanceItem(
    val id: String,
    val workId: String,
    val composer: String,
    val work: String,
    val performer: String,
    val rank: Int? = null,
    val shortReason: String? = null,
    val detailedReason: String? = null,
    val audioAssetPath: String? = null,
    val ateppPerfId: String? = null,
    val albumTitle: String? = null,
    val trackDurationSeconds: Double? = null,
    /** This performance's own Backend features/keywords; null when the Backend has none. */
    val analysis: PerformanceAnalysis? = null
)

private data class MockReason(val short: String, val detailed: String)

private val mockReasons = listOf(
    MockReason(
        "안정적인 템포와 또렷한 프레이징이 선택한 취향과 잘 맞아요.",
        "일정한 템포를 유지하면서 선율의 흐름을 또렷하게 들려주는 연주예요. " +
            "강약의 변화가 자연스럽고 각 구절의 연결이 분명해, 선택한 연주에서 드러난 취향과 비슷한 인상을 줍니다."
    ),
    MockReason(
        "자유로운 호흡과 섬세한 강약 변화가 돋보여요.",
        "구절마다 호흡을 유연하게 조절해 음악의 흐름을 살린 연주예요. " +
            "섬세한 강약 변화가 선율에 표정을 더하며, 익숙한 작품도 새롭게 들을 수 있게 해줍니다."
    ),
    MockReason(
        "선명한 아티큘레이션으로 작품의 구조가 잘 드러나요.",
        "음 하나하나의 시작과 끝을 분명하게 표현해 작품의 구조를 따라가기 좋아요. " +
            "빠른 부분에서도 소리가 흐려지지 않고, 중요한 선율이 자연스럽게 앞으로 나옵니다."
    ),
    MockReason(
        "절제된 표현 속에서 부드러운 음색을 느낄 수 있어요.",
        "과장된 효과보다 균형 잡힌 음색과 차분한 흐름에 집중한 연주예요. " +
            "잔향과 악기 사이의 균형을 절제해, 작품의 분위기를 편안하게 감상할 수 있습니다."
    )
)

private val mockPerformersByWork = mapOf(
    "bach_goldberg" to listOf("글렌 굴드", "안드라스 시프", "머리 페라이어", "앙겔라 휴이트"),
    "bach_cello_suites" to listOf("요요 마", "파블로 카잘스", "미샤 마이스키", "장 기엔 케라스"),
    "beethoven_moonlight" to listOf("빌헬름 켐프", "알프레트 브렌델", "다니엘 바렌보임", "미츠코 우치다"),
    "beethoven_symphony_5" to listOf("카를로스 클라이버", "헤르베르트 폰 카라얀", "레너드 번스타인", "빌헬름 푸르트벵글러"),
    "chopin_nocturne" to listOf("아르투르 루빈스타인", "마리아 주앙 피르스", "클라우디오 아라우", "조성진"),
    "mozart_requiem" to listOf("카를 뵘", "니콜라우스 아르농쿠르", "존 엘리엇 가디너", "헤르베르트 폰 카라얀"),
    "vivaldi_four_seasons" to listOf("안네 소피 무터", "나이절 케네디", "야니네 얀선", "레이첼 포저"),
    "rachmaninoff_piano_concerto_2" to listOf("블라디미르 아슈케나지", "마르타 아르헤리치", "유자 왕", "스비아토슬라프 리히테르"),
    "tchaikovsky_swan_lake" to listOf("발레리 게르기예프", "헤르베르트 폰 카라얀", "구스타보 두다멜", "예브게니 스베틀라노프")
)

private val mockPerformances = mockWorks.filter { it.id in mockPerformersByWork }.flatMap { work ->
    requireNotNull(mockPerformersByWork[work.id]).mapIndexed { index, performer ->
        val reason = mockReasons[index]
        PerformanceItem(
            id = "${work.id}_$index",
            workId = work.id,
            composer = work.composer,
            work = work.title,
            performer = performer,
            rank = index + 1,
            shortReason = reason.short,
            detailedReason = reason.detailed
        )
    }
}

// Legacy Debussy IDs remain available to existing sessions and mock lookups.
// Current Cold Start and general service selection resolve through AteppServiceCatalog.
private val ateppDebussyPerformances = listOf(
    "03104" to "Emil Gilels",
    "03108" to "Daniel Barenboim"
).map { (perfId, artist) ->
    val work = requireNotNull(mockWorks.find { it.id == "composition_655" })
    PerformanceItem(
        id = AteppIds.androidPerformanceId(perfId),
        workId = work.id,
        composer = work.composer,
        work = work.title,
        performer = artist,
        ateppPerfId = perfId
    )
}

// ASAP labels identify the recordings; they are not inferred pianist names.
private val demoPerformances = listOf(
    PerformanceItem(
        id = "asap_Hebert03M",
        workId = "chopin_etude_op10_no2",
        composer = "쇼팽",
        work = "연습곡 Op.10 No.2",
        performer = "ASAP ID: Hebert03M",
        audioAssetPath = "demo_audio/01_Chopin_Op10_No2_Hebert03M_2013.wav"
    ),
    PerformanceItem(
        id = "asap_JeonH02M",
        workId = "chopin_etude_op10_no2",
        composer = "쇼팽",
        work = "연습곡 Op.10 No.2",
        performer = "ASAP ID: JeonH02M",
        audioAssetPath = "demo_audio/02_Chopin_Op10_No2_JeonH02M_2015.wav"
    ),
    PerformanceItem(
        id = "asap_Huang16M",
        workId = "liszt_feux_follets_s139_no5",
        composer = "리스트",
        work = "초절기교 연습곡 5번 도깨비불 S.139",
        performer = "ASAP ID: Huang16M",
        audioAssetPath = "demo_audio/03_Liszt_S139_No5_Feux_Follets_Huang16M_2008.wav"
    ),
    PerformanceItem(
        id = "asap_LiuY06M",
        workId = "liszt_feux_follets_s139_no5",
        composer = "리스트",
        work = "초절기교 연습곡 5번 도깨비불 S.139",
        performer = "ASAP ID: LiuY06M",
        audioAssetPath = "demo_audio/04_Liszt_S139_No5_Feux_Follets_LiuY06M_2014.wav"
    ),
    PerformanceItem(
        id = "asap_MaslovV02M",
        workId = "beethoven_sonata_op109_movement1",
        composer = "베토벤",
        work = "피아노 소나타 30번 Op.109 1악장",
        performer = "ASAP ID: MaslovV02M",
        audioAssetPath = "demo_audio/05_Beethoven_Op109_Movement1_MaslovV02M_2018.wav"
    )
)

private val catalogPerformances = mockPerformances + ateppDebussyPerformances + demoPerformances

internal fun mockTastePerformances(favoriteIds: Set<String>): List<PerformanceItem> =
    catalogPerformances.filter { it.id in favoriteIds }

internal fun mockPerformancesFor(work: Work): List<PerformanceItem> =
    catalogPerformances.filter { it.workId == work.id }

internal fun allMockPerformances(): List<PerformanceItem> = catalogPerformances

internal fun mockPerformanceById(id: String): PerformanceItem? =
    catalogPerformances.find { it.id == id }

internal fun audioAssetPathFor(id: String): String? =
    mockPerformanceById(id)?.audioAssetPath
