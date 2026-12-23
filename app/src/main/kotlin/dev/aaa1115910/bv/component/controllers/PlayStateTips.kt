package dev.aaa1115910.bv.component.controllers

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.SurfaceDefaults
import androidx.tv.material3.Text
import dev.aaa1115910.bv.ui.theme.BVTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import java.util.Locale

@Composable
fun PlayStateTips(
    modifier: Modifier = Modifier,
    isPaused: Boolean,
    isBuffering: Boolean,
    isEnded: Boolean,
    isError: Boolean,
    errorMessage: String? = null,
    networkSpeed: () -> Long = { 0L }
) {
    Box(
        modifier = modifier.fillMaxSize()
    ) {
        when {
            isError -> PlayErrorTip(
                modifier = Modifier.align(Alignment.Center),
                errorMessage = errorMessage
            )

            isPaused && !isEnded -> PauseIcon(modifier = Modifier.align(Alignment.Center))

            isBuffering -> DelayedBufferingTip(
                modifier = Modifier.align(Alignment.Center),
                networkSpeed = networkSpeed
            )
        }
    }
}

/** 很快就能缓冲好的情况不提示，否则每次拖动都会闪一下 */
@Composable
private fun DelayedBufferingTip(modifier: Modifier = Modifier, networkSpeed: () -> Long) {
    val currentNetworkSpeed by rememberUpdatedState(networkSpeed)
    var visible by remember { mutableStateOf(false) }
    var speed by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        currentNetworkSpeed() // 首次读取只用来建立基准
        delay(400)
        visible = true
        while (isActive) {
            speed = currentNetworkSpeed().formatNetworkSpeed()
            delay(800)
        }
    }

    if (visible) BufferingTip(modifier = modifier, speed = speed)
}

internal fun Long.formatNetworkSpeed(): String = when {
    this >= 1024 * 1024 -> String.format(Locale.US, "%.1f MB/s", this / 1024f / 1024f)
    else -> "${this / 1024} KB/s"
}

@Composable
fun PauseIcon(
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        colors = SurfaceDefaults.colors(
            containerColor = Color.Black.copy(0.5f)
        ),
        shape = MaterialTheme.shapes.medium
    ) {
        Icon(
            modifier = Modifier
                .padding(12.dp, 4.dp)
                .size(50.dp),
            imageVector = Icons.Rounded.Pause,
            contentDescription = null,
            tint = Color.White
        )
    }
}

@Composable
fun BufferingTip(
    modifier: Modifier = Modifier,
    speed: String
) {
    Surface(
        modifier = modifier,
        colors = SurfaceDefaults.colors(
            containerColor = Color.Black.copy(0.5f)
        ),
        shape = MaterialTheme.shapes.medium
    ) {
        Row(
            modifier = Modifier.padding(16.dp, 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CircularProgressIndicator(
                modifier = Modifier
                    .size(36.dp)
                    .padding(8.dp),
                color = Color.White,
                strokeWidth = 2.dp
            )
            Text(
                modifier = Modifier,
                text = "缓冲中  $speed",
                fontSize = 20.sp,
                color = Color.White
            )
        }
    }
}

@Composable
fun PlayErrorTip(
    modifier: Modifier = Modifier,
    errorMessage: String?
) {
    Surface(
        modifier = modifier,
        colors = SurfaceDefaults.colors(
            containerColor = Color.Black.copy(0.5f)
        ),
        shape = MaterialTheme.shapes.medium
    ) {
        Column(
            modifier = Modifier.padding(16.dp, 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "播放器正在抽风",
                style = MaterialTheme.typography.titleLarge
            )
            Text(text = " _(:з」∠)_")
            Spacer(modifier = Modifier.height(12.dp))
            Text(text = "错误信息：${errorMessage ?: "未知错误"}")
            Spacer(modifier = Modifier.height(12.dp))
            Text(text = "按确认键重试", style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Preview
@Composable
private fun PauseIconPreview() {
    BVTheme {
        Box(modifier = Modifier.padding(10.dp)) {
            PauseIcon()
        }
    }
}

@Preview
@Composable
private fun BufferingTipPreview() {
    BVTheme {
        BufferingTip(
            modifier = Modifier.padding(10.dp),
            speed = ""
        )
    }
}

@Preview
@Composable
private fun PlayErrorTipPreview() {
    BVTheme {
        PlayErrorTip(errorMessage = "This is a test error.")
    }
}