package com.classicfy.app.ui.catalog

/**
 * Turns a search typed in Korean into the English text the Backend can match (it matches `q` as a
 * case-insensitive substring of the title or the composer name and knows no Korean).
 *
 * This is deliberately small: the Korean names of the 16 composers in the real catalog and the
 * Korean names of the representative works the app already offered. It is not a search engine,
 * does no typo correction and has no general dictionary. Text without a known alias (English
 * included) is sent unchanged apart from trimming.
 */
internal object KoreanCatalogQuery {
    /** Backend `q` limit (max_length=100). Longer input is cut rather than sent to a sure 422. */
    const val MAX_QUERY_LENGTH = 100

    /** Composer surname as the Backend stores it in `composerName` (substring match). */
    private val composers: Map<String, String> = mapOf(
        "베토벤" to "Beethoven",
        "쇼팽" to "Chopin",
        "바흐" to "Bach",
        "슈만" to "Schumann",
        "모차르트" to "Mozart",
        "라벨" to "Ravel",
        "드뷔시" to "Debussy",
        "슈베르트" to "Schubert",
        "라흐마니노프" to "Rachmaninoff",
        "리스트" to "Liszt",
        "스크랴빈" to "Scriabin",
        "스크리아빈" to "Scriabin",
        "무소르그스키" to "Mussorgsky",
        "무소륵스키" to "Mussorgsky",
        "차이콥스키" to "Tchaikovsky",
        "차이코프스키" to "Tchaikovsky",
        "그리그" to "Grieg",
        "하이든" to "Haydn",
        "브람스" to "Brahms"
    )

    /** Korean names of works the app already showed, mapped to text in the Backend title. */
    private val works: Map<String, String> = mapOf(
        "달빛" to "Clair de lune",
        "월광" to "Moonlight",
        "피아노 소나타 14번 월광" to "Moonlight",
        "골드베르크" to "Goldberg",
        "골드베르크 변주곡" to "Goldberg",
        "녹턴" to "Nocturne",
        "도깨비불" to "Feux follets",
        "초절기교 연습곡 5번 도깨비불 S.139" to "Feux follets"
    )

    private fun key(text: String) = text.lowercase().filterNot(Char::isWhitespace)

    private val composerByKey = composers.mapKeys { key(it.key) }
    private val workByKey = works.mapKeys { key(it.key) }

    /** Korean names offered as typing suggestions next to the catalog's own titles. */
    val suggestionTerms: List<String> = (composers.keys + works.keys).distinct()

    /** The `q` to send, or null for a blank search (nothing is sent then). */
    fun toBackendQuery(input: String): String? {
        val text = input.trim().replace(Regex("\\s+"), " ")
        if (text.isEmpty()) return null
        val whole = key(text)
        workByKey[whole]?.let { return it }
        composerByKey[whole]?.let { return it }
        // "드뷔시 달빛": every word is a known name; the work is the narrower match.
        val words = text.split(' ').map(::key)
        if (words.size > 1) {
            val workTerms = words.mapNotNull(workByKey::get).distinct()
            val allKnown = words.all { it in workByKey || it in composerByKey }
            if (allKnown && workTerms.size == 1) return workTerms.single()
            val composerTerms = words.mapNotNull(composerByKey::get).distinct()
            if (allKnown && workTerms.isEmpty() && composerTerms.size == 1) return composerTerms.single()
        }
        partialAliasTarget(text)?.let { return it }
        return text.take(MAX_QUERY_LENGTH).trimEnd()
    }

    /**
     * A single Korean word that is only part of known names ("바" of "바흐"): the English target when
     * every alias containing it points to the same one. No alias, or aliases of different targets
     * ("슈" of 슈만 / 슈베르트), gives null so the text stays as typed and no alias is picked by order.
     */
    private fun partialAliasTarget(text: String): String? {
        if (text.isEmpty() || text.any { it !in HANGUL_SYLLABLES }) return null
        val targets = (composerByKey + workByKey).filterKeys { it.contains(text) }.values.toSet()
        return targets.singleOrNull()
    }

    private val HANGUL_SYLLABLES = '가'..'힣'
}
