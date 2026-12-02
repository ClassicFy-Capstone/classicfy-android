package com.classicfy.app.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Decorative indicator; the parent selectable row owns the click and accessibility state. */
@Composable
internal fun ClassicFyRadioIndicator(
    selected: Boolean,
    modifier: Modifier = Modifier,
    outerSize: Dp = 22.dp,
    innerSize: Dp = 10.dp
) {
    val accent = MaterialTheme.colorScheme.primary
    Box(
        modifier = modifier
            .size(outerSize)
            .border(
                width = if (selected) 2.dp else 1.5.dp,
                color = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                shape = CircleShape
            )
            .clearAndSetSemantics {},
        contentAlignment = Alignment.Center
    ) {
        if (selected) {
            Box(Modifier.size(innerSize).background(accent, CircleShape))
        }
    }
}
