package com.classicfy.app.ui.screen.search

import org.junit.Assert.assertEquals
import org.junit.Test

class WorkPreviewCardTitleTest {
    @Test fun composerIsAddedOnlyWhenMissingFromTheStartOfTheCatalogTitle() {
        fun work(composer: String, title: String) = Work("id", composer, title, null)

        assertEquals("Debussy: Clair de lune",
            work("Claude Debussy", "Clair de lune").previewCardTitle())
        assertEquals("Debussy: Suite bergamasque",
            work("Claude Debussy", "Claude Debussy: Suite bergamasque").previewCardTitle())
        assertEquals("Debussy: Suite bergamasque",
            work("Claude Debussy", "Claude Debussy Suite bergamasque").previewCardTitle())
        assertEquals("Bach: Bachianas",
            work("Bach", "Bachianas").previewCardTitle())
        assertEquals("Unattributed work", work("", "Unattributed work").previewCardTitle())
    }
}
