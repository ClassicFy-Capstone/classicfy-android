package com.classicfy.app.ui.screen.coldstart

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.classicfy.app.ui.theme.ClassicFyPrimaryButton

@Composable
internal fun ColdStartCompleteScreen(onContinue: () -> Unit, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        // Keep a readable gap on compact screens, then spread the content on taller screens.
        val titleButtonGap = maxOf(32.dp, maxHeight * 0.11f)
        val groupLift = minOf(40.dp, maxHeight * 0.1f)
        Column(
            modifier = Modifier.fillMaxSize().offset(y = -groupLift).padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.weight(0.58f))
            Text(
                text = "취향을 반영한 연주를\n추천해드릴게요!",
                modifier = Modifier.fillMaxWidth(),
                style = MaterialTheme.typography.headlineLarge.copy(
                    fontSize = 26.sp, lineHeight = 36.sp, fontWeight = FontWeight.Bold
                ),
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(titleButtonGap))
            ClassicFyPrimaryButton(
                onClick = onContinue,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().height(58.dp)
            ) { Text("추천 보러 가기", style = MaterialTheme.typography.labelLarge) }
            Spacer(Modifier.weight(0.42f))
        }
    }
}
