package com.classicfy.app.ui.screen.my

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import com.classicfy.app.R
import com.classicfy.app.ui.navigation.ClassicFyBottomBar
import com.classicfy.app.ui.navigation.ClassicFyBottomDestination
import com.classicfy.app.ui.screen.performance.PerformanceItem
import com.classicfy.app.ui.taste.TasteEraGroup
import com.classicfy.app.ui.taste.EraTasteUiState
import com.classicfy.app.ui.taste.TasteAnalysisStatus

@Composable
internal fun MyPageScreen(
    savedNickname: String,
    savedId: String,
    onProfileClick: () -> Unit,
    onLogoutClick: () -> Unit,
    onSearchTabClick: () -> Unit,
    onTasteTabClick: () -> Unit,
    eraStates: Map<TasteEraGroup, EraTasteUiState>,
    onCreateTaste: (TasteEraGroup) -> Unit,
    onTasteDetail: (TasteEraGroup) -> Unit,
    favoritePerformances: List<PerformanceItem> = emptyList(),
    onFavoritesClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
        ) {
            Spacer(Modifier.height(20.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Text(
                    text = stringResource(R.string.my_page_title),
                    style = MaterialTheme.typography.headlineLarge.copy(
                        fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold
                    ),
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.padding(start = 24.dp)
                )
                TextButton(
                    onClick = onLogoutClick,
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = 16.dp)
                ) {
                    Text(
                        text = stringResource(R.string.my_logout),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
            Spacer(Modifier.height(20.dp))
            Row(
                modifier = Modifier.padding(horizontal = 24.dp).fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .clickable(role = Role.Button, onClick = onProfileClick)
                    .heightIn(min = 76.dp).padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(savedNickname,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(2.dp))
                    Text(savedId,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Normal
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Icon(painterResource(R.drawable.ic_chevron_right), contentDescription = null,
                    modifier = Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (favoritePerformances.isNotEmpty()) {
                Spacer(Modifier.height(20.dp))
                Column(
                    Modifier.padding(horizontal = 24.dp).fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .clickable(role = Role.Button, onClick = onFavoritesClick)
                        .testTag("my_favorites")
                        .padding(16.dp)
                ) {
                    Text("찜한 연주 ${favoritePerformances.size}개 · 전체 보기",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface)
                    favoritePerformances.lastOrNull()?.let { latest ->
                        Text("${latest.composer}: ${latest.work} · ${latest.performer}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            Spacer(Modifier.height(32.dp))
            Text("나의 연주 취향", style = MaterialTheme.typography.titleLarge.copy(
                fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.Bold
            ),
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(horizontal = 24.dp))
            if (eraStates.values.any { it.status == TasteAnalysisStatus.MOCK_READY }) {
                Text("개발용 예시 · 실제 AI 취향 분석이 아닙니다.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 6.dp))
            }
            Spacer(Modifier.height(10.dp))
            MyEraTasteCards(
                eraStates = eraStates,
                onCreateTaste = onCreateTaste,
                onTasteDetail = onTasteDetail,
                modifier = Modifier.padding(horizontal = 24.dp)
            )
            Spacer(Modifier.height(24.dp))
        }
        ClassicFyBottomBar(
            activeDestination = ClassicFyBottomDestination.MY,
            onSearchClick = onSearchTabClick,
            onTasteClick = onTasteTabClick,
            onMyClick = {}
        )
    }
}

private val myEraOrder = TasteEraGroup.activeEntries

@Composable
internal fun MyEraTasteCards(
    eraStates: Map<TasteEraGroup, EraTasteUiState>,
    onCreateTaste: (TasteEraGroup) -> Unit,
    onTasteDetail: (TasteEraGroup) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        myEraOrder.forEach { era ->
            val state = eraStates[era] ?: EraTasteUiState(era, emptySet())
            val shape = RoundedCornerShape(16.dp)
            val action = when (state.status) {
                TasteAnalysisStatus.EMPTY -> { { onCreateTaste(era) } }
                TasteAnalysisStatus.MOCK_READY, TasteAnalysisStatus.REAL_READY ->
                    { { onTasteDetail(era) } }
                TasteAnalysisStatus.PENDING -> null
            }
            val cardModifier = Modifier.fillMaxWidth().height(88.dp)
                .clip(shape).background(MaterialTheme.colorScheme.surface)
                .then(if (action == null) Modifier else Modifier.clickable(
                    role = Role.Button, onClick = action
                )).testTag("my_taste_${era.name}")
            Box(cardModifier) {
                Image(
                    painter = painterResource(era.cardArtwork()),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    alignment = Alignment.TopCenter,
                    alpha = if (era == TasteEraGroup.BAROQUE) 0.8f else 1f,
                    modifier = Modifier.fillMaxSize()
                )
                Row(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(era.cardTitle(), modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 18.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold
                        ), color = MaterialTheme.colorScheme.onSurface, maxLines = 2,
                        overflow = TextOverflow.Ellipsis)
                    when (state.status) {
                        TasteAnalysisStatus.EMPTY -> Spacer(Modifier.width(124.dp))
                        TasteAnalysisStatus.PENDING -> Text(
                            "취향 분석\n준비 중",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 12.sp, lineHeight = 17.sp
                            ), color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 8.dp)
                        )
                        TasteAnalysisStatus.MOCK_READY, TasteAnalysisStatus.REAL_READY -> {
                            Column(horizontalAlignment = Alignment.End,
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                                modifier = Modifier.padding(start = 8.dp)) {
                                state.result?.axes?.forEach { axis ->
                                    Text(axis.keyword.label,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 14.sp, lineHeight = 18.sp,
                                            fontWeight = FontWeight.SemiBold
                                        ), color = axis.keyword.color, maxLines = 1)
                                }
                            }
                        }
                    }
                }
                if (state.status == TasteAnalysisStatus.EMPTY) {
                    Box(Modifier.align(Alignment.BottomEnd)
                        .padding(end = 16.dp, bottom = 14.dp)
                        .testTag("my_create_prompt")) {
                        CreateTastePrompt()
                    }
                }
            }
        }
    }
}

@Composable
private fun CreateTastePrompt() {
    val accent = MaterialTheme.colorScheme.primary
    Row(verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(16.dp).testTag("my_create_plus")) {
            val stroke = 1.5.dp.toPx()
            drawCircle(accent, radius = (size.minDimension - stroke) / 2f,
                style = Stroke(stroke))
            val center = Offset(size.width / 2f, size.height / 2f)
            val arm = 3.5.dp.toPx()
            drawLine(accent, Offset(center.x - arm, center.y),
                Offset(center.x + arm, center.y), stroke)
            drawLine(accent, Offset(center.x, center.y - arm),
                Offset(center.x, center.y + arm), stroke)
        }
        Spacer(Modifier.width(4.dp))
        Text("연주 취향 찾기", style = MaterialTheme.typography.labelSmall.copy(
            fontSize = 12.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium
        ), color = accent, maxLines = 1)
    }
}

private fun TasteEraGroup.cardTitle(): String = when (this) {
    TasteEraGroup.BAROQUE -> "바로크"
    TasteEraGroup.CLASSICAL -> "고전주의"
    TasteEraGroup.ROMANTIC_IMPRESSIONIST -> "낭만·인상주의"
    TasteEraGroup.BAROQUE_CLASSICAL -> "바로크·고전주의"
    TasteEraGroup.ROMANTIC -> "낭만주의"
    TasteEraGroup.IMPRESSIONIST -> "인상주의"
}

private fun TasteEraGroup.cardArtwork(): Int = when (this) {
    TasteEraGroup.BAROQUE -> R.drawable.my_baroque_bg
    TasteEraGroup.CLASSICAL -> R.drawable.my_classical_bg
    TasteEraGroup.ROMANTIC_IMPRESSIONIST -> R.drawable.my_romantic_impressionist_bg
    else -> error("Legacy era group has no MY card artwork: $this")
}
