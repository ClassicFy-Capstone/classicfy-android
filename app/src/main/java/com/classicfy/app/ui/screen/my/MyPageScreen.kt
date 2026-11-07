package com.classicfy.app.ui.screen.my

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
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
import com.classicfy.app.ui.taste.TasteEraGroup

/** Optional AI output. No summary is shown until one is supplied for a taste era. */
internal data class EraTasteSummary(
    val eraGroup: TasteEraGroup,
    val keywords: List<String>,
    val description: String,
    val basedOnRevision: String
)

@Composable
internal fun MyPageScreen(
    savedNickname: String,
    savedId: String,
    onProfileClick: () -> Unit,
    onLogoutClick: () -> Unit,
    onSearchTabClick: () -> Unit,
    onTasteTabClick: () -> Unit,
    hasTasteForEra: (TasteEraGroup) -> Boolean,
    onCreateTaste: (TasteEraGroup) -> Unit,
    summariesByEra: Map<TasteEraGroup, EraTasteSummary> = emptyMap(),
    modifier: Modifier = Modifier
) {
    var showDataCredits by rememberSaveable { mutableStateOf(false) }
    val uriHandler = LocalUriHandler.current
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
                    style = MaterialTheme.typography.headlineLarge,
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
            Spacer(Modifier.height(32.dp))
            Text("나의 연주 취향", style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(horizontal = 24.dp))
            Spacer(Modifier.height(16.dp))
            MyEraTasteCards(
                hasTasteForEra = hasTasteForEra,
                summariesByEra = summariesByEra,
                onCreateTaste = onCreateTaste,
                modifier = Modifier.padding(horizontal = 24.dp)
            )
            Spacer(Modifier.height(24.dp))
            TextButton(onClick = { showDataCredits = true },
                modifier = Modifier.padding(horizontal = 24.dp)) {
                Text("데이터 출처 및 라이선스",
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.height(24.dp))
        }
        ClassicFyBottomBar(
            activeDestination = ClassicFyBottomDestination.MY,
            onSearchClick = onSearchTabClick,
            onTasteClick = onTasteTabClick,
            onMyClick = {}
        )
    }
    if (showDataCredits) {
        AlertDialog(
            onDismissRequest = { showDataCredits = false },
            title = { Text("데이터 출처 및 라이선스") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text("ATEPP 1.2 · ISMIR 2022\n\n" +
                        "ATEPP: A Dataset of Automatically Transcribed Expressive Piano Performance\n\n" +
                        "Huan Zhang, Jingjing Tang, Syed Rifat Mahmud Rafee, Simon Dixon, George Fazekas\n\n" +
                        "CC BY 4.0. 연주자·연주 식별자·영상 연결 메타데이터 일부를 선별하여 사용하며, " +
                        "앱 표시용 작품명은 한국어로 제공합니다.\n\n" +
                        "원 데이터는 정확성 등에 대한 보증 없이 제공됩니다. " +
                        "제공자의 면책 및 책임 제한은 아래 원문에서 확인할 수 있습니다. " +
                        "이 데이터 라이선스는 YouTube 영상 자체의 이용 허락을 의미하지 않습니다.")
                    TextButton(onClick = { uriHandler.openUri("https://github.com/tangjjbetsy/ATEPP") }) {
                        Text("원 데이터 및 출처")
                    }
                    TextButton(onClick = { uriHandler.openUri("https://creativecommons.org/licenses/by/4.0/") }) {
                        Text("CC BY 4.0 라이선스")
                    }
                    TextButton(onClick = { uriHandler.openUri("https://github.com/tangjjbetsy/ATEPP/blob/master/disclaimer.md") }) {
                        Text("원 데이터 면책 고지")
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showDataCredits = false }) { Text("닫기") } }
        )
    }
}

// UI demonstration placeholder only. This is not an AI-generated taste summary.
private const val SHOW_IMPRESSIONIST_DEMO_KEYWORD = true
private const val IMPRESSIONIST_DEMO_KEYWORD = "부드러운"

private val myEraOrder = listOf(
    TasteEraGroup.BAROQUE_CLASSICAL,
    TasteEraGroup.ROMANTIC,
    TasteEraGroup.IMPRESSIONIST
)

@Composable
internal fun MyEraTasteCards(
    hasTasteForEra: (TasteEraGroup) -> Boolean,
    onCreateTaste: (TasteEraGroup) -> Unit,
    modifier: Modifier = Modifier,
    summariesByEra: Map<TasteEraGroup, EraTasteSummary> = emptyMap()
) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        myEraOrder.forEach { era ->
            val hasTaste = hasTasteForEra(era)
            val summary = summariesByEra[era]?.takeIf { it.eraGroup == era && hasTaste }
            val shape = RoundedCornerShape(16.dp)
            val cardModifier = Modifier.weight(1f).height(152.dp)
                .clip(shape).background(MaterialTheme.colorScheme.surface)
                .then(if (hasTaste) Modifier else Modifier.clickable(role = Role.Button) {
                    onCreateTaste(era)
                }).testTag("my_taste_${era.name}")
            Column(
                modifier = cardModifier.padding(horizontal = 8.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Text(era.cardTitle(), style = MaterialTheme.typography.labelMedium.copy(
                    fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold
                ), color = MaterialTheme.colorScheme.onSurface, maxLines = 2)
                if (summary != null) {
                    Column {
                        Text(summary.keywords.joinToString(" · "),
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                            color = MaterialTheme.colorScheme.primary, maxLines = 2,
                            overflow = TextOverflow.Ellipsis)
                        Spacer(Modifier.height(4.dp))
                        Text(summary.description,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontSize = 10.sp, lineHeight = 13.sp
                            ), color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 3, overflow = TextOverflow.Ellipsis)
                    }
                } else if (!hasTaste) {
                    CreateTastePrompt()
                } else if (era == TasteEraGroup.IMPRESSIONIST &&
                    SHOW_IMPRESSIONIST_DEMO_KEYWORD
                ) {
                    Text(IMPRESSIONIST_DEMO_KEYWORD,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontSize = 14.sp, lineHeight = 20.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = MaterialTheme.colorScheme.primary)
                } else {
                    Text("취향 분석\n준비 중",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 12.sp, lineHeight = 17.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun CreateTastePrompt() {
    val accent = MaterialTheme.colorScheme.primary
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val narrow = maxWidth < 84.dp
        val icon: @Composable () -> Unit = {
            Canvas(Modifier.size(16.dp).testTag("my_create_plus")) {
                val stroke = 1.5.dp.toPx()
                drawCircle(accent, radius = (size.minDimension - stroke) / 2f,
                    style = Stroke(stroke))
                val center = Offset(size.width / 2f, size.height / 2f)
                val arm = 3.5.dp.toPx()
                drawLine(accent,
                    Offset(center.x - arm, center.y),
                    Offset(center.x + arm, center.y), stroke)
                drawLine(accent,
                    Offset(center.x, center.y - arm),
                    Offset(center.x, center.y + arm), stroke)
            }
        }
        val prompt: @Composable () -> Unit = {
            Text("취향 만들기",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 12.sp, lineHeight = 18.sp,
                    fontWeight = FontWeight.Medium
                ),
                color = accent)
        }
        if (narrow) {
            Column {
                icon()
                Spacer(Modifier.height(4.dp))
                prompt()
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                icon()
                Spacer(Modifier.width(4.dp))
                prompt()
            }
        }
    }
}

private fun TasteEraGroup.cardTitle(): String = when (this) {
    TasteEraGroup.BAROQUE_CLASSICAL -> "바로크·\n고전주의"
    TasteEraGroup.ROMANTIC -> "낭만주의"
    TasteEraGroup.IMPRESSIONIST -> "인상주의"
}
