package com.classicfy.app.ui.screen.youtube

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import com.classicfy.app.ui.component.YouTubePlayerController
import com.classicfy.app.ui.component.YouTubePlayerView

// Both IDs appear in Google's IFrame API reference. They are only player tests.
private const val TEST_VIDEO_ID = "M7lc1UVf-VE"
private const val ALTERNATE_TEST_VIDEO_ID = "bHQqvYy5KYo"

@Composable
fun YouTubeTestScreen(onBackClick: () -> Unit, modifier: Modifier = Modifier) {
    var useAlternateVideo by rememberSaveable { mutableStateOf(false) }
    val videoId = if (useAlternateVideo) ALTERNATE_TEST_VIDEO_ID else TEST_VIDEO_ID
    val controller = remember(videoId) { YouTubePlayerController() }
    var startInput by rememberSaveable { mutableStateOf("120") }
    var endInput by rememberSaveable { mutableStateOf("150") }
    val start = startInput.toIntOrNull()
    val end = endInput.toIntOrNull()
    val validRange = start != null && end != null && start >= 0 && end > start

    Column(
        modifier = modifier.fillMaxSize().padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        TextButton(onClick = onBackClick) { Text("← 뒤로") }
        Text("YouTube 플레이어 실험", style = MaterialTheme.typography.titleLarge)
        Text(
            "공식 IFrame API 문서의 예제 영상 ($videoId) · ClassicFy/ATEPP 연주 데이터가 아닙니다.",
            style = MaterialTheme.typography.bodySmall
        )
        TextButton(onClick = {
            useAlternateVideo = !useAlternateVideo
            startInput = if (useAlternateVideo) "0" else "120"
            endInput = if (useAlternateVideo) "20" else "150"
        }) {
            Text(if (useAlternateVideo) "기본 예제 영상으로" else "다른 예제 영상으로")
        }
        YouTubePlayerView(videoId = videoId, controller = controller)
        Row(modifier = Modifier.fillMaxWidth()) {
            OutlinedTextField(
                value = startInput,
                onValueChange = { startInput = it.filter(Char::isDigit) },
                label = { Text("시작 (초)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(12.dp))
            OutlinedTextField(
                value = endInput,
                onValueChange = { endInput = it.filter(Char::isDigit) },
                label = { Text("종료 (초)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
        }
        if (!validRange) {
            Text("0초 이상의 시작 지점과 그보다 큰 종료 지점을 입력하세요.")
        }
        Row {
            Button(
                onClick = { controller.playSegment(checkNotNull(start).toDouble(), checkNotNull(end).toDouble()) },
                enabled = validRange
            ) { Text("구간 재생") }
            Spacer(Modifier.width(8.dp))
            OutlinedButton(onClick = controller::pause) { Text("일시정지") }
            Spacer(Modifier.width(8.dp))
            OutlinedButton(onClick = controller::resume) { Text("이어 재생") }
        }
        Text(controller.status, style = MaterialTheme.typography.bodyMedium)
    }
}
