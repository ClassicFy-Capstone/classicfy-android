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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.classicfy.app.ui.component.ClassicFyRadioIndicator
import com.classicfy.app.ui.taste.InitialEraChoice
import com.classicfy.app.ui.theme.ClassicFyPrimaryButton

@Composable
internal fun EraSelectionScreen(
    onComplete: (InitialEraChoice) -> Unit,
    modifier: Modifier = Modifier
) {
    var selected by rememberSaveable { mutableStateOf<InitialEraChoice?>(null) }
    Column(
        modifier = modifier.fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(start = 24.dp, end = 24.dp, top = 40.dp, bottom = 32.dp)
    ) {
        Text(
            "어떤 시대를 선호하세요?",
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onBackground
        )
        Spacer(Modifier.height(32.dp))
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            InitialEraChoice.visibleChoices.forEach { choice ->
                val isSelected = choice == selected
                Row(
                    modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp)
                        .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(16.dp))
                        .border(
                            1.dp,
                            if (isSelected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.outline,
                            RoundedCornerShape(16.dp)
                        )
                        .selectable(selected = isSelected, role = Role.RadioButton) {
                            selected = choice
                        }
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ClassicFyRadioIndicator(isSelected)
                    Spacer(Modifier.width(12.dp))
                    Text(
                        choice.label(),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (choice == InitialEraChoice.UNSURE) {
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "시대 하나를 랜덤으로 골라드려요",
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
        Spacer(Modifier.height(34.dp))
        ClassicFyPrimaryButton(
            onClick = { selected?.let(onComplete) },
            enabled = selected != null,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth().height(58.dp)
        ) { Text("선택 완료", style = MaterialTheme.typography.labelLarge) }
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
