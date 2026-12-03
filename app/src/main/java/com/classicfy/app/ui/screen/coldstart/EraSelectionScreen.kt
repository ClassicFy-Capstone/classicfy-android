package com.classicfy.app.ui.screen.coldstart

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.classicfy.app.ui.component.ClassicFyRadioIndicator
import com.classicfy.app.ui.taste.InitialEraChoice
import com.classicfy.app.ui.theme.CompactUiSizes

@Composable
internal fun EraSelectionScreen(
    onComplete: (InitialEraChoice) -> Unit,
    modifier: Modifier = Modifier,
    /** Choices the server lets start; the others are shown disabled. */
    enabledChoices: Set<InitialEraChoice> = InitialEraChoice.visibleChoices.toSet()
) {
    var picked by rememberSaveable { mutableStateOf<InitialEraChoice?>(null) }
    val selected = picked?.takeIf { it in enabledChoices }
    Column(
        modifier = modifier.fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(start = 24.dp, end = 24.dp, top = 32.dp, bottom = 24.dp)
    ) {
        Text(
            "어떤 시대를 선호하세요?",
            style = MaterialTheme.typography.headlineSmall.copy(
                fontSize = CompactUiSizes.pageTitle, lineHeight = 24.sp),
            color = MaterialTheme.colorScheme.onBackground
        )
        Spacer(Modifier.height(24.dp))
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            InitialEraChoice.visibleChoices.forEach { choice ->
                val isSelected = choice == selected
                val enabled = choice in enabledChoices
                Row(
                    modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp)
                        .alpha(if (enabled) 1f else 0.4f)
                        .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(16.dp))
                        .border(
                            1.dp,
                            if (isSelected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.outline,
                            RoundedCornerShape(16.dp)
                        )
                        .selectable(selected = isSelected, enabled = enabled, role = Role.RadioButton) {
                            picked = choice
                        }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ClassicFyRadioIndicator(isSelected)
                    Spacer(Modifier.width(12.dp))
                    Text(
                        choice.label(),
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 14.sp, lineHeight = 20.sp),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (choice == InitialEraChoice.UNSURE) {
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "시대를 하나 랜덤으로 골라드려요",
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontSize = 10.sp,
                                lineHeight = 14.sp
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.End,
                            maxLines = 2
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(24.dp))
        ColdStartCompactButton(
            label = "선택 완료",
            onClick = { selected?.let(onComplete) },
            enabled = selected != null,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

internal fun InitialEraChoice.label(): String = when (this) {
    InitialEraChoice.BAROQUE -> "바로크"
    InitialEraChoice.CLASSICAL -> "고전주의"
    InitialEraChoice.ROMANTIC_IMPRESSIONIST -> "낭만·인상주의"
    InitialEraChoice.UNSURE -> "잘 모르겠어요"
    InitialEraChoice.BAROQUE_CLASSICAL -> "바로크·고전주의"
    InitialEraChoice.ROMANTIC -> "낭만주의"
    InitialEraChoice.IMPRESSIONIST -> "인상주의"
}
