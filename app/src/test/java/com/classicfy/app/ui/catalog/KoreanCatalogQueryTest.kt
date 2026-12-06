package com.classicfy.app.ui.catalog

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class KoreanCatalogQueryTest {
    private fun q(text: String) = KoreanCatalogQuery.toBackendQuery(text)

    @Test fun koreanNamesOfAllSixteenComposersBecomeBackendNames() {
        mapOf(
            "베토벤" to "Beethoven", "쇼팽" to "Chopin", "바흐" to "Bach", "슈만" to "Schumann",
            "모차르트" to "Mozart", "라벨" to "Ravel", "드뷔시" to "Debussy", "슈베르트" to "Schubert",
            "라흐마니노프" to "Rachmaninoff", "리스트" to "Liszt", "스크랴빈" to "Scriabin",
            "무소르그스키" to "Mussorgsky", "차이콥스키" to "Tchaikovsky", "그리그" to "Grieg",
            "하이든" to "Haydn", "브람스" to "Brahms"
        ).forEach { (korean, english) -> assertEquals(korean, english, q(korean)) }
    }

    @Test fun representativeWorksTheAppAlreadyOfferedAreConverted() {
        assertEquals("Clair de lune", q("달빛"))
        assertEquals("Moonlight", q("월광"))
        assertEquals("Moonlight", q("피아노 소나타 14번 월광"))
        assertEquals("Goldberg", q("골드베르크 변주곡"))
        assertEquals("Goldberg", q("골드베르크변주곡"))
        assertEquals("Nocturne", q("녹턴"))
        assertEquals("Feux follets", q("도깨비불"))
    }

    @Test fun composerAndWorkTogetherSearchTheWork() {
        assertEquals("Clair de lune", q("드뷔시 달빛"))
        assertEquals("Nocturne", q("  쇼팽   녹턴 "))
    }

    @Test fun englishAndUnknownTextIsSentUnchangedAndBlankSendsNothing() {
        assertEquals("Chopin", q("  Chopin "))
        assertEquals("clair de lune", q("clair  de lune"))
        assertEquals("슈만 피아노", q("슈만 피아노"))
        assertEquals("쇼팽 베토벤", q("쇼팽 베토벤"))
        assertNull(q("   "))
        assertEquals(KoreanCatalogQuery.MAX_QUERY_LENGTH, q("a".repeat(150))!!.length)
    }

    @Test fun partialKoreanWordWithOneEnglishTargetIsConverted() {
        assertEquals("Bach", q("바"))
        assertEquals("Chopin", q("쇼"))
        assertEquals("Scriabin", q("스크"))
        assertEquals("Goldberg", q("골"))
        assertEquals("Moonlight", q("월"))
        assertEquals("Nocturne", q(" 녹 "))
    }

    @Test fun partialKoreanWordWithSeveralTargetsOrNoneStaysAsTyped() {
        assertEquals("흐", q("흐")) // 바흐 and 라흐마니노프
        assertEquals("슈", q("슈")) // 슈만 and 슈베르트
        assertEquals("라", q("라")) // 라벨 and 라흐마니노프
        assertEquals("가나다", q("가나다"))
        assertEquals("바a", q("바a"))
    }

    @Test fun exactAndEnglishInputKeepTheirOwnResult() {
        assertEquals("Bach", q("바흐"))
        assertEquals("Chopin", q("쇼팽"))
        assertEquals("Bach", q("Bach"))
        assertEquals("Beethoven", q("Beethoven"))
    }
}
