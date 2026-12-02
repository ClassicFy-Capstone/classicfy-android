package com.classicfy.app.ui.display

/** Names in the bundled ATEPP catalog. Unknown names remain unchanged. */
internal fun composerDisplayName(composer: String): String = when (composer.trim()) {
    "Alexander Scriabin" -> "Scriabin"
    "Claude Debussy" -> "Debussy"
    "Edvard Grieg" -> "Grieg"
    "Franz Joseph Haydn" -> "Haydn"
    "Franz Liszt" -> "Liszt"
    "Franz Schubert" -> "Schubert"
    "Frédéric Chopin" -> "Chopin"
    "Johann Sebastian Bach" -> "Bach"
    "Johannes Brahms" -> "Brahms"
    "Ludwig van Beethoven" -> "Beethoven"
    "Maurice Ravel" -> "Ravel"
    "Modest Mussorgsky" -> "Mussorgsky"
    "Pyotr Ilyich Tchaikovsky" -> "Tchaikovsky"
    "Robert Schumann" -> "Schumann"
    "Sergei Rachmaninoff" -> "Rachmaninoff"
    "Wolfgang Amadeus Mozart" -> "Mozart"
    else -> composer.trim()
}

/** Formats UI text without changing the source composer or title. */
internal fun formatWorkDisplayTitle(
    composer: String,
    title: String,
    separator: String = ": "
): String {
    val fullName = composer.trim()
    val workTitle = title.trim()
    if (fullName.isEmpty()) return workTitle
    val displayName = composerDisplayName(fullName)
    if (workTitle.isEmpty()) return displayName

    val existingPrefix = listOf(fullName, displayName).distinct().firstOrNull { name ->
        if (!workTitle.startsWith(name, ignoreCase = true)) return@firstOrNull false
        val remainder = workTitle.drop(name.length)
        remainder.isEmpty() || remainder.first().isWhitespace() ||
            remainder.first() in listOf(':', '：', '-', '–', '—')
    }
    if (existingPrefix == null) return "$displayName$separator$workTitle"

    val remainder = workTitle.drop(existingPrefix.length).trimStart()
    val workName = if (remainder.firstOrNull() in listOf(':', '：', '-', '–', '—'))
        remainder.drop(1).trimStart() else remainder
    return if (workName.isEmpty()) displayName else "$displayName$separator$workName"
}
