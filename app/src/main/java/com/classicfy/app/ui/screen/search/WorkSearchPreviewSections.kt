package com.classicfy.app.ui.screen.search

import androidx.compose.foundation.background
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.classicfy.app.R
import com.classicfy.app.ui.screen.performance.PerformanceItem
import com.classicfy.app.ui.display.formatWorkDisplayTitle
import com.classicfy.app.ui.theme.CompactUiSizes

internal fun Work.previewCardTitle(): String {
    // Two selected ATEPP Bach works already start with an abbreviated composer credit.
    val homeTitle = if (composer == "Johann Sebastian Bach" &&
        title.startsWith("Bach, JS:", ignoreCase = true)) {
        title.substringAfter(':').trimStart()
    } else title
    return formatWorkDisplayTitle(composer, homeTitle)
}

@Composable
internal fun WorkSearchPreviewSections(
    works: List<Work>,
    recentWorkIds: List<String>,
    recentCoverPerformanceIds: Map<String, String>,
    onRecentWorkClick: (String) -> Unit,
    onPerformanceClick: (String, String) -> Unit,
    previewPerformances: Map<String, PerformanceItem>
) {
    val byId = works.associateBy(Work::id)
    val recentWorks = recentWorkIds.take(5).mapNotNull(byId::get).map { work ->
        PreviewCard(work, coverFileName = recentHomeCoverFileName(
            work.id, recentCoverPerformanceIds[work.id]))
    }
    fun performanceCards(tracks: List<HomeCuratedTrack>) = tracks.mapNotNull { track ->
        val work = byId[track.workId] ?: return@mapNotNull null
        val performance = previewPerformances[track.performanceId]
            ?.takeIf { it.workId == track.workId && it.performer.isNotBlank() }
            ?: return@mapNotNull null
        PreviewCard(work, performance, track.coverFileName)
    }
    Column(verticalArrangement = Arrangement.spacedBy(24.dp)) {
        if (recentWorks.isNotEmpty()) {
            PreviewMusicSection("이어서 탐색하기", recentWorks,
                baroqueArtwork = { it.work.era == MusicEra.BAROQUE },
                onCardClick = { onRecentWorkClick(it.work.id) }, recent = true)
        }
        PreviewMusicSection("추천 연주", performanceCards(recommendedHomeTracks),
            baroqueArtwork = { false },
            onCardClick = { onPerformanceClick(it.work.id, requireNotNull(it.performance).id) },
            cardTagPrefix = "recommended_performance_")
        // The category names come from the team's selected home dataset.
        PreviewMusicSection("차분한 바로크", performanceCards(calmBaroqueHomeTracks),
            baroqueArtwork = { true },
            onCardClick = { onPerformanceClick(it.work.id, requireNotNull(it.performance).id) },
            cardTagPrefix = "baroque_performance_")
        PreviewMusicSection("부드러운 낭만주의", performanceCards(softRomanticHomeTracks),
            baroqueArtwork = { false },
            onCardClick = { onPerformanceClick(it.work.id, requireNotNull(it.performance).id) },
            cardTagPrefix = "romantic_performance_")
    }
}

private data class PreviewCard(
    val work: Work,
    val performance: PerformanceItem? = null,
    val coverFileName: String? = null
)

@Composable
private fun PreviewMusicSection(
    title: String,
    cards: List<PreviewCard>,
    baroqueArtwork: (PreviewCard) -> Boolean,
    onCardClick: (PreviewCard) -> Unit,
    recent: Boolean = false,
    cardTagPrefix: String? = null
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title,
            style = MaterialTheme.typography.titleLarge.copy(
                fontSize = CompactUiSizes.pageTitle, lineHeight = 24.sp),
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(horizontal = 24.dp))
        LazyRow(
            modifier = if (recent) Modifier.testTag("recent_work_row") else Modifier,
            contentPadding = PaddingValues(horizontal = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(cards, key = { it.performance?.id ?: it.work.id }) { card ->
                PreviewMusicCard(card, baroqueArtwork(card),
                    if (recent) "recent_work_${card.work.id}"
                    else cardTagPrefix?.let { "$it${card.performance?.id ?: card.work.id}" }) {
                    onCardClick(card)
                }
            }
        }
    }
}

@Composable
private fun PreviewMusicCard(
    card: PreviewCard, baroqueArtwork: Boolean, testTag: String?, onClick: () -> Unit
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
            val cover = homeCoverResource(LocalContext.current, card.coverFileName)
            if (cover != null) {
                Image(
                    painter = painterResource(cover),
                    contentDescription = "앨범 표지",
                    modifier = Modifier.fillMaxSize()
                        .testTag("home_cover_${card.coverFileName}"),
                    contentScale = ContentScale.Crop
                )
            } else if (baroqueArtwork) BaroqueArtwork() else RhythmArtwork()
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = card.work.previewCardTitle(),
            style = MaterialTheme.typography.titleMedium.copy(
                fontSize = 12.sp, lineHeight = 17.sp),
            color = MaterialTheme.colorScheme.onBackground,
            minLines = 2,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        card.performance?.let { performance ->
            Spacer(Modifier.height(4.dp))
            Text(performance.performer,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp,
                    lineHeight = 15.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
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
