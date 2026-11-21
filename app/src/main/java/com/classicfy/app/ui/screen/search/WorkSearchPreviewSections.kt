package com.classicfy.app.ui.screen.search

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.classicfy.app.R
import com.classicfy.app.ui.theme.CompactUiSizes

// These exact composition IDs are curated from the bundled ATEPP Catalog.
private val previewWorkIds = listOf(
    "debussy_clair_de_lune", "atepp_composition_123", "atepp_composition_1656"
)
private val baroquePreviewWorkIds = listOf(
    "atepp_composition_546", "atepp_composition_526", "atepp_composition_465"
)

/** Catalog titles may already contain their composer, especially in the ATEPP data. */
internal fun Work.previewCardTitle(): String {
    val composerName = composer.trim()
    val workTitle = title.trim()
    if (composerName.isEmpty()) return workTitle
    if (workTitle.isEmpty()) return composerName
    val remainder = workTitle.drop(composerName.length)
    val alreadyPrefixed = workTitle.startsWith(composerName, ignoreCase = true) &&
        (remainder.isEmpty() || remainder.first().isWhitespace() ||
            remainder.first() in listOf(':', '：', '-', '–', '—'))
    return if (alreadyPrefixed) workTitle else "$composerName: $workTitle"
}

@Composable
internal fun WorkSearchPreviewSections(
    works: List<Work>,
    recentWorkIds: List<String>,
    onRecentWorkClick: (String) -> Unit,
    onWorkClick: (String) -> Unit
) {
    val byId = works.associateBy(Work::id)
    val recentWorks = recentWorkIds.take(5).mapNotNull(byId::get)
    Column(verticalArrangement = Arrangement.spacedBy(24.dp)) {
        if (recentWorks.isNotEmpty()) {
            PreviewMusicSection("이어서 탐색하기", recentWorks,
                baroqueArtwork = { it.era == MusicEra.BAROQUE },
                onWorkClick = onRecentWorkClick, recent = true)
        }
        PreviewMusicSection("추천 작품", previewWorkIds.mapNotNull(byId::get),
            baroqueArtwork = { false }, onWorkClick = onWorkClick,
            cardTagPrefix = "recommended_work_")
        PreviewMusicSection("바로크 시대", baroquePreviewWorkIds.mapNotNull(byId::get),
            baroqueArtwork = { true }, onWorkClick = onWorkClick,
            cardTagPrefix = "era_work_")
    }
}

@Composable
private fun PreviewMusicSection(
    title: String,
    cards: List<Work>,
    baroqueArtwork: (Work) -> Boolean,
    onWorkClick: (String) -> Unit,
    recent: Boolean = false,
    cardTagPrefix: String? = null
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge.copy(
                fontSize = CompactUiSizes.pageTitle, lineHeight = 24.sp
            ),
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(horizontal = 24.dp)
        )
        LazyRow(
            modifier = if (recent) Modifier.testTag("recent_work_row") else Modifier,
            contentPadding = PaddingValues(horizontal = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(cards, key = Work::id) { work ->
                PreviewMusicCard(work, baroqueArtwork(work),
                    if (recent) "recent_work_${work.id}"
                    else cardTagPrefix?.let { "$it${work.id}" }) { onWorkClick(work.id) }
            }
        }
    }
}

@Composable
private fun PreviewMusicCard(
    work: Work, baroqueArtwork: Boolean, testTag: String?, onClick: () -> Unit
) {
    Column(modifier = Modifier.width(144.dp)
        .then(if (testTag == null) Modifier else Modifier.testTag(testTag))
        .clickable(onClick = onClick)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            if (baroqueArtwork) BaroqueArtwork() else RhythmArtwork()
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = work.previewCardTitle(),
            style = MaterialTheme.typography.titleMedium.copy(
                fontSize = 12.sp, lineHeight = 17.sp),
            color = MaterialTheme.colorScheme.onBackground,
            minLines = 2,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun RhythmArtwork() {
    val gold = MaterialTheme.colorScheme.primary
    Box(modifier = Modifier.fillMaxWidth().aspectRatio(1f)) {
        Text(
            text = "CLASSICFY",
            style = MaterialTheme.typography.labelMedium,
            color = gold.copy(alpha = 0.7f),
            modifier = Modifier.align(Alignment.TopStart).padding(14.dp)
        )
        // Decorative rhythm bars; these are not interpretation measurements.
        Row(
            modifier = Modifier.align(Alignment.Center),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            listOf(24, 42, 32, 56, 36, 46, 24).forEach { height ->
                Box(
                    modifier = Modifier
                        .width(7.dp)
                        .height(height.dp)
                        .background(gold, RoundedCornerShape(4.dp))
                )
            }
        }
    }
}

@Composable
private fun BaroqueArtwork() {
    val gold = MaterialTheme.colorScheme.primary
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.width(68.dp).height(1.dp).background(gold.copy(alpha = 0.65f)))
        Spacer(Modifier.height(12.dp))
        Text(
            text = "BAROQUE",
            style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 1.sp),
            color = gold
        )
        Spacer(Modifier.height(10.dp))
        Icon(
            painter = painterResource(R.drawable.ic_music_note),
            contentDescription = null,
            tint = gold,
            modifier = Modifier.size(28.dp)
        )
        Spacer(Modifier.height(12.dp))
        Box(Modifier.width(68.dp).height(1.dp).background(gold.copy(alpha = 0.65f)))
    }
}
