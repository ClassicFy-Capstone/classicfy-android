package com.classicfy.app.ui.screen.search

import androidx.compose.foundation.background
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.classicfy.app.R

// Presentation-only copy. These names do not identify the recordings in PerformanceCatalog.
private data class PreviewMusicCardData(val work: String, val performer: String)

private val tastePreviewCards = listOf(
    PreviewMusicCardData("쇼팽: 연습곡 Op.10 No.2", "마우리치오 폴리니"),
    PreviewMusicCardData("리스트: 초절기교 연습곡 5번", "다닐 트리포노프"),
    PreviewMusicCardData("베토벤: 피아노 소나타 30번 Op.109 1악장", "이반 소콜로프")
)

private val baroquePreviewCards = listOf(
    PreviewMusicCardData("바흐: 평균율 클라비어곡집 1권 1번 전주곡", "글렌 굴드"),
    PreviewMusicCardData("비발디: 사계 중 봄", "안네 소피 무터"),
    PreviewMusicCardData("헨델: 수상 음악", "트레버 피녹 · 잉글리시 콘서트")
)

@Composable
internal fun WorkSearchPreviewSections() {
    Column(verticalArrangement = Arrangement.spacedBy(24.dp)) {
        PreviewMusicSection("취향 맞춤 추천", tastePreviewCards, baroqueArtwork = false)
        PreviewMusicSection("바로크 시대", baroquePreviewCards, baroqueArtwork = true)
    }
}

@Composable
private fun PreviewMusicSection(
    title: String,
    cards: List<PreviewMusicCardData>,
    baroqueArtwork: Boolean
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge.copy(fontSize = 22.sp),
                color = MaterialTheme.colorScheme.onBackground
            )
            Icon(
                painter = painterResource(R.drawable.ic_chevron_right),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
        }
        LazyRow(
            contentPadding = PaddingValues(horizontal = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(cards, key = { it.work }) { card ->
                PreviewMusicCard(card, baroqueArtwork)
            }
        }
    }
}

@Composable
private fun PreviewMusicCard(card: PreviewMusicCardData, baroqueArtwork: Boolean) {
    Column(modifier = Modifier.width(144.dp)) {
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
            text = card.work,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
            minLines = 2,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = card.performer,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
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
