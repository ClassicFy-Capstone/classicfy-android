package com.classicfy.app.ui.screen.my

import com.classicfy.app.ui.display.formatWorkDisplayTitle

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.classicfy.app.R
import com.classicfy.app.ui.theme.CompactUiSizes
import com.classicfy.app.ui.navigation.ClassicFyBottomBar
import com.classicfy.app.ui.navigation.ClassicFyBottomDestination
import com.classicfy.app.ui.screen.performance.PerformanceItem
import com.classicfy.app.ui.taste.EraTasteUiState
import com.classicfy.app.ui.taste.TasteAnalysisSource
import com.classicfy.app.ui.taste.TasteAxis
import com.classicfy.app.ui.taste.TasteAxisResult
import com.classicfy.app.ui.taste.TasteEraGroup
import com.classicfy.app.ui.taste.TasteFeaturePosition
import com.classicfy.app.ui.taste.displayName
import com.classicfy.app.ui.taste.indicatorColor
import com.classicfy.app.ui.taste.opposite

@Composable
internal fun EraTasteDetailScreen(
    nickname: String,
    eraGroup: TasteEraGroup,
    state: EraTasteUiState,
    performances: List<PerformanceItem>,
    onBackClick: () -> Unit,
    onSearchTabClick: () -> Unit,
    onTasteTabClick: () -> Unit,
    onMyTabClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val result = state.result
    var selectedAxis by rememberSaveable(eraGroup) { mutableStateOf(TasteAxis.ENERGY) }
    var expandedPerformanceId by rememberSaveable(eraGroup) {
        mutableStateOf(performances.firstOrNull()?.id)
    }
    Column(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBackClick) {
                Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = "뒤로가기",
                    tint = MaterialTheme.colorScheme.onBackground)
            }
            Text("취향 상세 설명", style = MaterialTheme.typography.titleLarge.copy(
                fontSize = CompactUiSizes.myPageTitle, lineHeight = 26.sp),
                color = MaterialTheme.colorScheme.onBackground)
        }
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
        ) {
            Spacer(Modifier.height(10.dp))
            if (result == null) {
                Text("이 시대의 취향 분석은 준비 중이에요.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                // All three axes without a keyword: the summary sentence is left out entirely.
                val keywords = result.axes.mapNotNull { it.keyword }
                if (keywords.isNotEmpty()) {
                    val emphasis = SpanStyle(fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    val connector = SpanStyle(fontSize = 16.sp, fontWeight = FontWeight.Normal)
                    val intro = buildAnnotatedString {
                        withStyle(emphasis) { append(nickname) }
                        withStyle(connector) { append("님은 ") }
                        withStyle(emphasis) { append(eraGroup.displayName()) }
                        withStyle(connector) { append("에서") }
                    }
                    Text(intro,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 16.sp, lineHeight = 30.sp, fontWeight = FontWeight.Normal
                        ), color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.testTag("taste_summary_intro"))
                    val keywordLine = buildAnnotatedString {
                        keywords.forEachIndexed { index, keyword ->
                            if (index > 0) append(" ")
                            withStyle(SpanStyle(color = keyword.color,
                                fontSize = 20.sp, fontWeight = FontWeight.Bold)) {
                                append(keyword.label)
                            }
                        }
                    }
                    Text(keywordLine, style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 20.sp, lineHeight = 30.sp, fontWeight = FontWeight.Bold
                    ), color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.testTag("taste_summary_keywords"))
                    Text("연주를 좋아해요", style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 16.sp, lineHeight = 24.sp, fontWeight = FontWeight.Normal
                    ), color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.testTag("taste_summary_ending"))
                    Spacer(Modifier.height(18.dp))
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically) {
                    result.axes.forEachIndexed { index, axis ->
                        val selected = selectedAxis == axis.axis
                        Box(Modifier.weight(1f).heightIn(min = 48.dp).selectable(
                            selected = selected, role = Role.Tab
                        ) {
                            selectedAxis = axis.axis
                        }.testTag("taste_axis_${axis.axis.name}"),
                            contentAlignment = Alignment.Center) {
                            // An axis without an era keyword is labelled with its axis name (not a keyword).
                            Text(axis.keyword?.label ?: axis.axis.displayName(),
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontSize = 14.sp, lineHeight = 20.sp,
                                    fontWeight = if (selected) FontWeight.Bold
                                    else FontWeight.Medium
                                ),
                                color = if (selected) axis.keyword?.color ?: MaterialTheme.colorScheme.onBackground
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 2.dp)
                                    .testTag("taste_axis_label_${axis.axis.name}"))
                        }
                        if (index < result.axes.lastIndex) {
                            Box(Modifier.width(1.dp).height(18.dp)
                                .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(
                                    alpha = 0.45f
                                )).testTag("taste_axis_divider_$index"))
                        }
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                Spacer(Modifier.height(14.dp))
                Text("연주 취향은 이렇게 결정돼요",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 14.sp, lineHeight = 20.sp),
                    color = MaterialTheme.colorScheme.onBackground)
                Spacer(Modifier.height(8.dp))
                val axis = result.axes.first { it.axis == selectedAxis }
                val counts = if (result.source == TasteAnalysisSource.MOCK) {
                    "초기 A/B에서 선택한 연주 ${result.comparedPerformanceIds.size}개"
                } else if (axis.countKeyword != null && axis.preferredPerformanceCount != null &&
                    axis.oppositePerformanceCount != null) {
                    "${axis.countKeyword.label} 연주 ${axis.preferredPerformanceCount}개 | " +
                        "${axis.countKeyword.opposite().label} 연주 ${axis.oppositePerformanceCount}개"
                } else "연주 개수 정보가 준비 중이에요."
                Text(counts,
                    style = MaterialTheme.typography.bodyMedium.copy(
                    fontSize = 12.sp, lineHeight = 17.sp
                ), color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.testTag("taste_axis_counts"))
                axis.explanation?.takeIf { it.isNotBlank() }?.let { explanation ->
                    Spacer(Modifier.height(8.dp))
                    Text(explanation, style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(Modifier.height(16.dp))
                if (performances.isEmpty()) {
                    Text("이 시대에 연결된 분석 연주가 없어요.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                performances.forEach { performance ->
                    PerformanceAnalysisRow(
                        performance = performance,
                        axis = axis,
                        expanded = expandedPerformanceId == performance.id,
                        onClick = {
                            expandedPerformanceId = if (expandedPerformanceId == performance.id) null
                            else performance.id
                        }
                    )
                }
                Spacer(Modifier.height(24.dp))
            }
        }
        if (result?.source == TasteAnalysisSource.MOCK) {
            Text("데모 모드 · 초기 A/B 선택을 바탕으로 표시한 취향 요약입니다.",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 6.dp)
                    .testTag("taste_demo_notice"))
        }
        ClassicFyBottomBar(
            activeDestination = ClassicFyBottomDestination.MY,
            onSearchClick = onSearchTabClick,
            onTasteClick = onTasteTabClick,
            onMyClick = onMyTabClick
        )
    }
}

@Composable
private fun PerformanceAnalysisRow(
    performance: PerformanceItem,
    axis: TasteAxisResult,
    expanded: Boolean,
    onClick: () -> Unit
) {
    Column {
        Row(Modifier.fillMaxWidth().height(62.dp)
            .clickable(onClick = onClick)
            .testTag("taste_performance_${performance.id}"),
            verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(formatWorkDisplayTitle(performance.composer, performance.work),
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = CompactUiSizes.listWork, lineHeight = 20.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(4.dp))
                Text(performance.performer,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = CompactUiSizes.performer, lineHeight = 19.sp
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text(if (expanded) "⌃" else "›", color = MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.titleLarge)
        }
        if (expanded) {
            Column(Modifier.fillMaxWidth()
                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f),
                    RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(12.dp))
                .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(22.dp)) {
                axis.featuresFor(performance.id).forEach { position ->
                    FeaturePositionDisplay(position)
                }
            }
            Spacer(Modifier.height(10.dp))
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
    }
}

@Composable
private fun FeaturePositionDisplay(position: TasteFeaturePosition) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(position.feature.label, style = MaterialTheme.typography.titleMedium.copy(
                fontSize = CompactUiSizes.performer, lineHeight = 19.sp
            ), color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.size(8.dp))
            Text(position.feature.description, modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 10.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(10.dp))
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val labelWidth = minOf((36f * LocalDensity.current.fontScale).dp, maxWidth * 0.25f)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.width(labelWidth).testTag("feature_low_slot_${position.feature.name}")) {
                    Text(position.feature.lowLabel, modifier = Modifier.fillMaxWidth(),
                        style = MaterialTheme.typography.labelMedium.copy(fontSize = 10.sp),
                        color = position.feature.lowKeyword.color, textAlign = TextAlign.End,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                val indicatorColor = position.indicatorColor(
                    MaterialTheme.colorScheme.onSurfaceVariant
                )
                Canvas(Modifier.weight(1f).height(24.dp).testTag("feature_${position.feature.name}")) {
                    val y = size.height / 2f
                    drawLine(Color.White.copy(alpha = 0.8f), Offset(0f, y),
                        Offset(size.width, y), strokeWidth = 1.dp.toPx())
                    position.normalizedReferenceAverage?.let { average ->
                        val x = size.width * average.coerceIn(0f, 1f)
                        drawLine(Color.White.copy(alpha = 0.65f), Offset(x, 0f),
                            Offset(x, size.height), strokeWidth = 1.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(
                                2.dp.toPx(), 2.dp.toPx()
                            )))
                    }
                    position.normalizedPosition?.let { value ->
                        val x = size.width * value.coerceIn(0f, 1f)
                        drawRoundRect(indicatorColor ?: Color.White,
                            topLeft = Offset(x - 3.dp.toPx(), y - 7.dp.toPx()),
                            size = androidx.compose.ui.geometry.Size(6.dp.toPx(), 14.dp.toPx()),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(2.dp.toPx()))
                    }
                }
                Box(Modifier.width(labelWidth).testTag("feature_high_slot_${position.feature.name}")) {
                    Text(position.feature.highLabel, modifier = Modifier.fillMaxWidth(),
                        style = MaterialTheme.typography.labelMedium.copy(fontSize = 10.sp),
                        color = position.feature.highKeyword.color, textAlign = TextAlign.Start,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

internal fun TasteEraGroup.displayName(): String = when (this) {
    TasteEraGroup.BAROQUE -> "바로크"
    TasteEraGroup.CLASSICAL -> "고전주의"
    TasteEraGroup.ROMANTIC_IMPRESSIONIST -> "낭만·인상주의"
    TasteEraGroup.BAROQUE_CLASSICAL -> "바로크·고전주의"
    TasteEraGroup.ROMANTIC -> "낭만주의"
    TasteEraGroup.IMPRESSIONIST -> "인상주의"
}
