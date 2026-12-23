package dev.aaa1115910.bv.component.controllers

import android.util.Log
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Button
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import dev.aaa1115910.biliapi.entity.video.VideoShot
import dev.aaa1115910.bv.R
import dev.aaa1115910.bv.component.ifElse
import dev.aaa1115910.bv.ui.state.SeekerState
import dev.aaa1115910.bv.ui.theme.BVTheme
import dev.aaa1115910.bv.util.VideoShotImageCache
import dev.aaa1115910.bv.util.formatHourMinSec
import kotlinx.coroutines.delay
import java.util.Calendar
import java.util.Locale

@Composable
fun ControllerVideoInfo(
    modifier: Modifier = Modifier,
    show: Boolean,
    isSeeking: Boolean,
    goTime: Long,
    seekerState: State<SeekerState>,
    isPlaying: Boolean,
    playSpeed: Float,
    title: String,
    clock: Pair<Int, Int>,
    videoShot: VideoShot?,
    videoShotCache: VideoShotImageCache,
    fromSeason: Boolean,
    danmakuEnabled: Boolean,
    isLooping: Boolean,
    onButtonRowFocusChanged: (Boolean) -> Unit,
    onPlayPause: () -> Unit,
    onDanmakuSwitchChange: () -> Unit,
    onShowSettings: () -> Unit,
    onShowRelatedVideos: () -> Unit,
    onGoToVideoInfo: () -> Unit,
    onToggleLoop: () -> Unit,
    onGoToUpPage: () -> Unit,
    hasVideoList: Boolean = false,
    onShowVideoList: () -> Unit = {},
    hasPreviousEpisode: Boolean = false,
    hasNextEpisode: Boolean = false,
    onPlayPreviousEpisode: () -> Unit = {},
    onPlayNextEpisode: () -> Unit = {}
) {
    Box(
        modifier = modifier.fillMaxSize()
    ) {
        if (show) Box(modifier = Modifier.align(Alignment.TopCenter)) {
            ControllerVideoInfoTop(
                modifier = Modifier.align(Alignment.TopCenter),
                title = title,
                clock = clock
            )
        }
        if (show) Box(modifier = Modifier.align(Alignment.BottomCenter)) {
            ControllerVideoInfoBottom(
                modifier = Modifier
                    .align(Alignment.BottomCenter),
                show = show,
                isSeeking = isSeeking,
                goTime = goTime,
                seekerState = seekerState,
                isPlaying = isPlaying,
                playSpeed = playSpeed,
                videoShot = videoShot,
                videoShotCache = videoShotCache,
                fromSeason = fromSeason,
                danmakuEnabled = danmakuEnabled,
                isLooping = isLooping,
                onButtonRowFocusChanged = onButtonRowFocusChanged,
                onPlayPause = onPlayPause,
                onDanmakuSwitchChange = onDanmakuSwitchChange,
                onShowSettings = onShowSettings,
                onShowRelatedVideos = onShowRelatedVideos,
                onGoToVideoInfo = onGoToVideoInfo,
                onToggleLoop = onToggleLoop,
                onGoToUpPage = onGoToUpPage,
                hasVideoList = hasVideoList,
                onShowVideoList = onShowVideoList,
                hasPreviousEpisode = hasPreviousEpisode,
                hasNextEpisode = hasNextEpisode,
                onPlayPreviousEpisode = onPlayPreviousEpisode,
                onPlayNextEpisode = onPlayNextEpisode
            )
        }
    }
}

@Composable
fun ControllerVideoInfoTop(
    modifier: Modifier = Modifier,
    title: String,
    clock: Pair<Int, Int>
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(
                MaterialTheme.shapes.large.copy(
                    topStart = CornerSize(0.dp),
                    topEnd = CornerSize(0.dp)
                )
            )
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.Black.copy(alpha = 0.5f), // 上部颜色较深
                        Color.Black.copy(alpha = 0f)  // 下部颜色较浅
                    )
                )
            )
            .padding(horizontal = 32.dp, vertical = 16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp),
                text = title,
                style = MaterialTheme.typography.headlineSmall.copy(
                    shadow = Shadow(
                        color = Color.Black,
                        blurRadius = 1f
                    ),
                ),
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Clock(
                hour = clock.first,
                minute = clock.second,
            )
        }
    }
}

@Composable
fun ControllerVideoInfoBottom(
    modifier: Modifier = Modifier,
    show: Boolean,
    isSeeking: Boolean,
    goTime: Long,
    seekerState: State<SeekerState>,
    isPlaying: Boolean,
    playSpeed: Float,
    videoShot: VideoShot?,
    videoShotCache: VideoShotImageCache,
    fromSeason: Boolean,
    danmakuEnabled: Boolean,
    isLooping: Boolean,
    onButtonRowFocusChanged: (Boolean) -> Unit,
    onPlayPause: () -> Unit,
    onDanmakuSwitchChange: () -> Unit,
    onShowSettings: () -> Unit,
    onShowRelatedVideos: () -> Unit,
    onGoToVideoInfo: () -> Unit,
    onToggleLoop: () -> Unit,
    onGoToUpPage: () -> Unit,
    hasVideoList: Boolean = false,
    onShowVideoList: () -> Unit = {},
    hasPreviousEpisode: Boolean = false,
    hasNextEpisode: Boolean = false,
    onPlayPreviousEpisode: () -> Unit = {},
    onPlayNextEpisode: () -> Unit = {}
) {
    val seekFocusRequester = remember { FocusRequester() }
    val buttonsFocusRequester = remember { FocusRequester() }

    var isSeekFocused by remember { mutableStateOf(false) }

    LaunchedEffect(show) {
        if (show) {
            delay(50)
            try {
                seekFocusRequester.requestFocus()
            } catch (e: IllegalStateException) {
                Log.d("ControllerVideoInfo", "requestFocus failed")
            }
        }
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            // 控件直接压在画面上，没有背景时亮场景下几乎看不清，
            // 这里用一层自下而上的渐变兜底
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.Transparent,
                        Color.Black.copy(alpha = 0.55f),
                        Color.Black.copy(alpha = 0.92f)
                    )
                )
            )
            .padding(start = 48.dp, end = 48.dp, top = 56.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.Bottom
    ) {
        if (isSeeking && videoShot != null) {
            VideoShot(
                modifier = Modifier.padding(bottom = 12.dp),
                videoShot = videoShot,
                imageCache = videoShotCache,
                position = goTime,
                duration = seekerState.value.totalDuration,
                coercedOffset = 0.dp
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                // onFocusChanged 必须排在 focusable 之前，否则收不到焦点变化，
                // 进度条就永远显示成未聚焦的样子
                .onFocusChanged {
                    isSeekFocused = it.isFocused
                }
                .onKeyEvent {
                    // 左右与确认键由 VideoPlayerController 统一处理
                    when (it.key) {
                        Key.DirectionDown -> {
                            if (it.type == KeyEventType.KeyUp) return@onKeyEvent true
                            buttonsFocusRequester.requestFocus()
                            return@onKeyEvent true
                        }
                    }
                    return@onKeyEvent false
                }
                .focusRequester(seekFocusRequester)
                .focusable(),
        ) {
            SeekSection(
                isSeeking = isSeeking,
                goTime = goTime,
                seekerState = seekerState,
                playSpeed = playSpeed,
                focused = isSeekFocused
            )
        }

        val actions = listOfNotNull(
            // 上一集/下一集：先走完当前视频的分P，再跳合集里相邻的视频
            if (hasPreviousEpisode) PlayerAction("previous", R.drawable.skip_previous_24px, "上一集", onPlayPreviousEpisode) else null,
            if (isPlaying) PlayerAction(PLAY_PAUSE_ACTION, R.drawable.pause_24px, "暂停", onPlayPause)
            else PlayerAction(PLAY_PAUSE_ACTION, R.drawable.play_arrow_24px, "播放", onPlayPause),
            if (hasNextEpisode) PlayerAction("next", R.drawable.skip_next_24px, "下一集", onPlayNextEpisode) else null,
            PlayerAction("danmaku", if (danmakuEnabled) R.drawable.danmaku_on_24px else R.drawable.danmaku_off_24px, "弹幕", onDanmakuSwitchChange),
            PlayerAction("settings", R.drawable.settings_24px, "设置", onShowSettings),
            // 只有多 P / 合集才给入口，单个视频不显示
            if (hasVideoList) PlayerAction("list", R.drawable.video_list_24px, "选集", onShowVideoList) else null,
            if (!fromSeason) PlayerAction("info", R.drawable.info_24px, "视频信息", onGoToVideoInfo) else null,
            if (!fromSeason) PlayerAction("up", R.drawable.contact_page_24px, "UP主页", onGoToUpPage) else null,
            if (!fromSeason) PlayerAction("related", R.drawable.related_videos_24px, "相关视频", onShowRelatedVideos) else null,
            PlayerAction("loop", if (isLooping) R.drawable.repeat_one_on_24px else R.drawable.repeat_one_24px, "循环播放", onToggleLoop),
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .onFocusChanged { onButtonRowFocusChanged(it.hasFocus) }
                .onKeyEvent {
                    if (it.key == Key.DirectionUp) {
                        if (it.type == KeyEventType.KeyUp) return@onKeyEvent true
                        seekFocusRequester.requestFocus()
                        return@onKeyEvent true
                    }
                    return@onKeyEvent false
                }
                .padding(top = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.Start),
            verticalAlignment = Alignment.CenterVertically
        ) {
            actions.forEach { action -> key(action.id) {
                var buttonFocused by remember { mutableStateOf(false) }
                Surface(
                    onClick = action.onClick,
                    modifier = Modifier
                        // 从进度条下来先落在播放键上，而不是最左边的"上一集"
                        .ifElse(
                            action.id == PLAY_PAUSE_ACTION,
                            Modifier.focusRequester(buttonsFocusRequester)
                        )
                        .onFocusChanged { buttonFocused = it.isFocused },
                    shape = ClickableSurfaceDefaults.shape(shape = RoundedCornerShape(50)),
                    colors = ClickableSurfaceDefaults.colors(
                        containerColor = Color.White.copy(alpha = 0.14f),
                        contentColor = Color.White,
                        // 跟随全局焦点色（主题里的粉色），别在播放器里另搞一套
                        focusedContainerColor = MaterialTheme.colorScheme.inverseSurface,
                        focusedContentColor = MaterialTheme.colorScheme.inverseOnSurface
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            painter = painterResource(id = action.icon),
                            contentDescription = action.label,
                            modifier = Modifier.size(24.dp)
                        )
                        // 只有聚焦的按钮显示文字，其余保持图标，避免一整排字
                        if (buttonFocused) {
                            Text(
                                text = action.label,
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1
                            )
                        }
                    }
                }
            } }
        }
    }
}

private const val PLAY_PAUSE_ACTION = "play_pause"

/** [id] 固定不变，图标和文字切换时按钮不会丢失焦点 */
private data class PlayerAction(
    val id: String,
    @DrawableRes val icon: Int,
    val label: String,
    val onClick: () -> Unit
)

/** 进度条与时间。只有这里读取高频更新的进度，其余控件不跟着重组 */
@Composable
private fun SeekSection(
    isSeeking: Boolean,
    goTime: Long,
    seekerState: State<SeekerState>,
    playSpeed: Float,
    focused: Boolean
) {
    val state = seekerState.value
    val position = if (isSeeking) goTime else state.currentTime
    val timeStyle = MaterialTheme.typography.titleMedium.copy(
        fontWeight = FontWeight.Medium,
        shadow = Shadow(color = Color.Black.copy(alpha = 0.6f), blurRadius = 6f)
    )

    Column(modifier = Modifier.fillMaxWidth()) {
        VideoProgressSeek(
            modifier = Modifier.fillMaxWidth(),
            duration = state.totalDuration,
            position = position,
            bufferedPercentage = state.bufferedPercentage,
            isPersistentSeek = false,
            focused = focused
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = position.formatHourMinSec(),
                color = if (isSeeking) MaterialTheme.colorScheme.inverseSurface else Color.White,
                style = timeStyle
            )
            Spacer(modifier = Modifier.weight(1f))
            if (state.totalDuration > 0) {
                Text(
                    text = "将于 ${endClockTime(position, state.totalDuration, playSpeed)} 结束",
                    color = Color.White.copy(alpha = 0.55f),
                    style = timeStyle
                )
            }
            Text(
                text = state.totalDuration.formatHourMinSec(),
                color = Color.White.copy(alpha = 0.8f),
                style = timeStyle
            )
        }
    }
}

private fun endClockTime(positionMs: Long, durationMs: Long, speed: Float): String {
    val remainingMs = ((durationMs - positionMs) / speed.coerceAtLeast(0.1f)).toLong()
    val end = Calendar.getInstance().apply { add(Calendar.MILLISECOND, remainingMs.toInt()) }
    return String.format(
        Locale.US, "%02d:%02d", end.get(Calendar.HOUR_OF_DAY), end.get(Calendar.MINUTE)
    )
}

@Composable
private fun Clock(
    modifier: Modifier = Modifier,
    hour: Int,
    minute: Int,
) {
    Text(
        modifier = modifier,
        color = Color.White,
        fontWeight = FontWeight.Bold,
        style = TextStyle(
            shadow = Shadow(color = Color.Black, blurRadius = 1f),
        ),
        text = buildAnnotatedString {
            withStyle(SpanStyle(fontSize = 32.sp)) {
                append("$hour".padStart(2, '0'))
                append(":")
                append("$minute".padStart(2, '0'))
            }
        }
    )
}

@Preview
@Composable
private fun ClockPreview() {
    val clock = Triple(12, 30, 30)
    BVTheme {
        Clock(
            hour = clock.first,
            minute = clock.second,
        )
    }
}

@Preview(device = "id:tv_1080p")
@Composable
private fun ControllerVideoInfoPreview() {
    var show by remember { mutableStateOf(true) }

    BVTheme {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.White),
            contentAlignment = Alignment.Center
        ) {
            Button(onClick = { show = !show }) {
                Text(text = "Switch")
            }
        }
        ControllerVideoInfo(
            modifier = Modifier.fillMaxSize(),
            show = show,
            isSeeking = false,
            goTime = 0,
            seekerState = remember { mutableStateOf(SeekerState(0, 0, 0, "")) },
            isPlaying = true,
            playSpeed = 1f,
            title = "【A320】民航史上最佳逆袭！A320的前世今生！民航史上最佳逆袭！A320的前世今生！",
            clock = Pair(12, 30),
            videoShot = null,
            videoShotCache = VideoShotImageCache(),
            fromSeason = false,
            danmakuEnabled = false,
            isLooping = false,
            onButtonRowFocusChanged = {},
            onPlayPause = {},
            onDanmakuSwitchChange = {},
            onShowSettings = {},
            onShowRelatedVideos = {},
            onGoToVideoInfo = {},
            onToggleLoop = {},
            onGoToUpPage = {},
        )
    }
}