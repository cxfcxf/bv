package dev.aaa1115910.bv.component.controllers

import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import dev.aaa1115910.biliapi.entity.video.Subtitle
import dev.aaa1115910.bv.BuildConfig
import dev.aaa1115910.bv.R
import dev.aaa1115910.bv.activities.video.VideoInfoActivity
import dev.aaa1115910.bv.entity.VideoAspectRatio
import dev.aaa1115910.bv.entity.VideoListItem
import dev.aaa1115910.bv.entity.carddata.VideoCardData
import dev.aaa1115910.bv.entity.proxy.ProxyArea
import dev.aaa1115910.bv.ui.state.PlayerState
import dev.aaa1115910.bv.ui.state.PlayerUiState
import dev.aaa1115910.bv.ui.state.adjacentEpisode
import dev.aaa1115910.bv.ui.state.SeekerState
import dev.aaa1115910.bv.util.VideoShotImageCache
import dev.aaa1115910.bv.util.seekStepMs
import dev.aaa1115910.bv.util.toast
import dev.aaa1115910.bv.viewmodel.player.DanmakuSettingAction
import dev.aaa1115910.bv.viewmodel.player.MediaProfileSettingAction
import dev.aaa1115910.bv.viewmodel.player.SubtitleSettingAction
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun VideoPlayerController(
    modifier: Modifier = Modifier,
    aid: Long,
    fromSeason: Boolean,
    proxyArea: ProxyArea,

    // play state
    isLooping: Boolean,
    /** 用户是否希望播放，缓冲时仍为 true */
    isPlaying: Boolean,
    networkSpeed: () -> Long,

    // UI related state
    videoShotCache: VideoShotImageCache,
    uiState: PlayerUiState,
    seekerState: State<SeekerState>,

    // player events
    onPlay: () -> Unit,
    onPause: () -> Unit,
    onExit: () -> Unit,
    onGoTime: (time: Long) -> Unit,
    onBackToStart: () -> Unit,
    onPlayNextNow: () -> Unit,
    onCancelSkipToNextEp: () -> Unit,
    onPlayNewVideo: (VideoListItem) -> Unit,
    onPlayAdjacentEpisode: (Boolean) -> Unit,
    onToggleLoop: () -> Unit,
    onGoToUpPage: () -> Unit,

    //menu events
    onMediaProfileSettingChange: (MediaProfileSettingAction) -> Unit,
    onAspectRatioChange: (VideoAspectRatio) -> Unit,
    onPlaySpeedChange: (Float) -> Unit,
    onDanmakuSettingChange: (DanmakuSettingAction) -> Unit,
    onSubtitleChange: (Subtitle) -> Unit,
    onSubtitleSettingChange: (SubtitleSettingAction) -> Unit,
    onRelatedVideoClicked: (VideoCardData) -> Unit,

    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var showListController by remember { mutableStateOf(false) }
    var showMenuController by remember { mutableStateOf(false) }
    var showInfoSeekController by remember { mutableStateOf(false) }
    var showRelatedVideosController by remember { mutableStateOf(false) }
    val showClickableControllers by remember { derivedStateOf { showListController || showMenuController || showInfoSeekController || showRelatedVideosController } }

    var lastPressBack by remember { mutableLongStateOf(0L) }
    var goTime by remember { mutableLongStateOf(0L) }
    var isSeeking by remember { mutableStateOf(false) }
    var seekCommitJob: Job? by remember { mutableStateOf(null) }

    var isButtonRowFocused by remember { mutableStateOf(false) }
    // 确认键在松开时才生效，且必须是在播放器里按下的，避免把别处按下的松开事件算进来
    var confirmArmed by remember { mutableStateOf(false) }
    // 每次按键递增，用来重置控件的自动隐藏倒计时
    var interactionCount by remember { mutableIntStateOf(0) }

    val controllerFocusRequester = remember { FocusRequester() }

    LaunchedEffect(showInfoSeekController) {
        if (!showInfoSeekController) isButtonRowFocused = false
    }

    // 控件收起后把焦点收回来，否则之后的按键没有接收者
    LaunchedEffect(showClickableControllers) {
        if (!showClickableControllers) runCatching { controllerFocusRequester.requestFocus() }
    }

    // 暂停或正在拖动时控件常驻，其余情况一段时间没有按键就收起
    LaunchedEffect(showInfoSeekController, isPlaying, isSeeking, interactionCount) {
        if (!showInfoSeekController || !isPlaying || isSeeking) return@LaunchedEffect
        delay(if (isButtonRowFocused) 6_000 else 4_000)
        showInfoSeekController = false
    }

    fun commitSeek() {
        seekCommitJob?.cancel()
        if (!isSeeking) return
        onGoTime(goTime)
        isSeeking = false
    }

    fun cancelSeek() {
        seekCommitJob?.cancel()
        isSeeking = false
    }

    /** 连续按键只移动目标位置，停手后再真正跳转一次，避免每按一下就重新缓冲 */
    fun scheduleSeekCommit(delayMs: Long) {
        seekCommitJob?.cancel()
        seekCommitJob = scope.launch {
            delay(delayMs)
            commitSeek()
        }
    }

    fun onSeekKey(event: KeyEvent, forward: Boolean) {
        if (event.type == KeyEventType.KeyUp) {
            if (isSeeking) scheduleSeekCommit(SEEK_COMMIT_AFTER_RELEASE_MS)
            return
        }
        val duration = seekerState.value.totalDuration
        if (duration <= 0) return

        if (uiState.showSkipToNextEp) onCancelSkipToNextEp()
        if (!isSeeking) {
            goTime = seekerState.value.currentTime
            isSeeking = true
        }
        showInfoSeekController = true
        val step = seekStepMs(event.nativeKeyEvent.repeatCount, duration)
        // 末尾留一点，拖到底是看结尾而不是直接触发播放结束
        goTime = (goTime + if (forward) step else -step)
            .coerceIn(0L, (duration - SEEK_END_MARGIN_MS).coerceAtLeast(0L))
        // 正常由松手触发；个别遥控器收不到松开事件，靠这个兜底
        scheduleSeekCommit(SEEK_COMMIT_FALLBACK_MS)
    }

    fun onPlayPause() {
        if (isPlaying) {
            onPause()
            if (!showClickableControllers) showInfoSeekController = true
        } else {
            onPlay()
        }
    }

    fun onConfirm() {
        when {
            isSeeking -> {
                commitSeek()
                if (!isPlaying) onPlay()
            }

            uiState.showSkipToNextEp -> onPlayNextNow()
            uiState.showBackToStart -> onBackToStart()
            else -> onPlayPause()
        }
    }

    fun handleBack() {
        when {
            isSeeking -> cancelSeek()
            showClickableControllers -> {
                showMenuController = false
                showListController = false
                showInfoSeekController = false
                showRelatedVideosController = false
            }

            uiState.showSkipToNextEp -> onCancelSkipToNextEp()
            else -> {
                val currentTime = System.currentTimeMillis()
                if (currentTime - lastPressBack < 3000) {
                    onExit()
                } else {
                    lastPressBack = currentTime
                    R.string.video_player_press_back_again_to_exit.toast(context)
                }
            }
        }
    }

    fun handleKeyEvent(event: KeyEvent): Boolean {
        val isKeyUp = event.type == KeyEventType.KeyUp
        val isFirstDown = !isKeyUp && event.nativeKeyEvent.repeatCount == 0
        val isPanelOpen = showListController || showMenuController || showRelatedVideosController

        // 只要焦点不在面板或按钮上，左右键就是拖动进度。
        // 在这里统一处理，控件弹出、焦点还没落稳时的按键才不会丢
        val isPlayerFocused = !isPanelOpen && !isButtonRowFocused

        when (event.key) {
            Key.MediaRewind, Key.MediaFastForward -> {
                if (!isPanelOpen) onSeekKey(event, forward = event.key == Key.MediaFastForward)
                return true
            }

            Key.DirectionLeft, Key.DirectionRight -> if (isPlayerFocused) {
                onSeekKey(event, forward = event.key == Key.DirectionRight)
                return true
            }

            Key.DirectionCenter, Key.Enter, Key.Spacebar -> if (isPlayerFocused) {
                when {
                    isFirstDown -> confirmArmed = true
                    isKeyUp -> {
                        if (confirmArmed) onConfirm()
                        confirmArmed = false
                    }

                    event.nativeKeyEvent.isLongPress && confirmArmed && !isSeeking -> {
                        confirmArmed = false
                        showInfoSeekController = false
                        showMenuController = true
                    }
                }
                return true
            }
        }

        // 其余按键都在按下时处理，松开事件直接吃掉；确认键要留给有焦点的按钮
        val isConfirmKey =
            event.key == Key.DirectionCenter || event.key == Key.Enter || event.key == Key.Spacebar
        if (isKeyUp) return !isConfirmKey

        when (event.key) {
            Key.Back -> {
                if (isFirstDown) handleBack()
                return true
            }

            Key.Menu -> {
                if (isFirstDown) {
                    showInfoSeekController = false
                    showMenuController = !showMenuController
                }
                return true
            }

            Key(763) -> {
                showInfoSeekController = false
                showMenuController = true
                return true
            }

            Key.MediaPlayPause -> {
                if (isFirstDown) onPlayPause()
                return true
            }

            Key.MediaPlay -> {
                if (isFirstDown && !isPlaying) onPlay()
                return true
            }

            Key.MediaPause -> {
                if (isFirstDown && isPlaying) onPlayPause()
                return true
            }

            Key.MediaNext, Key.MediaPrevious -> {
                if (isFirstDown) onPlayAdjacentEpisode(event.key == Key.MediaNext)
                return true
            }

            // 上下都唤出播放控件；分P/选集改由控件里的按钮进入，
            // 免得上键唤出一个和当前视频未必相关的列表
            Key.DirectionUp, Key.DirectionDown -> if (!showClickableControllers) {
                showInfoSeekController = true
                return true
            }
        }

        return false
    }

    Box(
        modifier = modifier
            .background(Color.Black)
            .focusRequester(controllerFocusRequester)
            .focusable()
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown) interactionCount++
                handleKeyEvent(event)
            }
    ) {
        content()
        if (BuildConfig.DEBUG) {
            DebugInfo(
                modifier = Modifier.align(Alignment.TopStart),
                seekerState = seekerState
            )
        }
        if (uiState.subtitleId != -1L) {
            BottomSubtitle(
                subtitleData = uiState.subtitleData,
                seekerState = seekerState,
                fontSize = uiState.subtitleState.fontSize,
                opacity = uiState.subtitleState.opacity,
                padding = uiState.subtitleState.bottomPadding,
            )
        }

        SkipTips(
            // 拖动时让位给预览图
            showBackToStart = uiState.showBackToStart && !isSeeking,
            showSkipToNextEp = uiState.showSkipToNextEp,
            showPreviewTip = uiState.showPreviewTip,
            isControllerVisible = showInfoSeekController,
        )

        PlayStateTips(
            // 控件里已经有播放/暂停按钮和进度，拖动时别再用大图标挡画面
            isPaused = !uiState.playWhenReady && !isSeeking && !showInfoSeekController,
            isBuffering = uiState.isBuffering,
            isEnded = uiState.playerState == PlayerState.Ended,
            isError = uiState.playerState is PlayerState.Error,
            errorMessage = (uiState.playerState as? PlayerState.Error)?.message,
            networkSpeed = networkSpeed,
        )

        RelatedVideosController(
            show = showRelatedVideosController,
            relatedVideos = uiState.relatedVideos,
            onVideoClicked = {
                onRelatedVideoClicked(it)
                showRelatedVideosController = false
            }
        )

        ControllerVideoInfo(
            modifier = Modifier.focusable(),
            show = showInfoSeekController,
            isSeeking = isSeeking,
            goTime = goTime,
            seekerState = seekerState,
            isPlaying = isPlaying,
            playSpeed = uiState.playSpeed,
            title = uiState.title,
            clock = uiState.clock,
            videoShot = uiState.videoShot,
            videoShotCache = videoShotCache,
            fromSeason = fromSeason,
            danmakuEnabled = uiState.danmakuState.enabledTypes.isNotEmpty(),
            isLooping = isLooping,
            onButtonRowFocusChanged = { isButtonRowFocused = it },
            onPlayPause = { onPlayPause() },
            onDanmakuSwitchChange = {
                if (uiState.danmakuState.enabledTypes.isEmpty()) {
                    onDanmakuSettingChange(DanmakuSettingAction.SetEnabledTypes(DanmakuType.entries))
                } else {
                    onDanmakuSettingChange(DanmakuSettingAction.SetEnabledTypes(emptyList()))
                }
            },
            onShowSettings = {
                showInfoSeekController = false
                showMenuController = true
            },
            onShowRelatedVideos = {
                if (isPlaying) onPause()

                showInfoSeekController = false
                showRelatedVideosController = true
            },
            onGoToVideoInfo = {
                VideoInfoActivity.actionStart(
                    context = context,
                    aid = aid,
                    fromSeason = fromSeason,
                    fromController = true,
                    proxyArea = proxyArea
                )
            },
            onToggleLoop = onToggleLoop,
            onGoToUpPage = onGoToUpPage,
            // 单条记录也可能带着多个分P，这时同样要给选集入口
            hasVideoList = uiState.availableVideoList.size > 1 ||
                (uiState.availableVideoList.firstOrNull()?.ugcPages?.size ?: 0) > 1,
            hasPreviousEpisode = uiState.adjacentEpisode(forward = false) != null,
            hasNextEpisode = uiState.adjacentEpisode(forward = true) != null,
            onPlayPreviousEpisode = { onPlayAdjacentEpisode(false) },
            onPlayNextEpisode = { onPlayAdjacentEpisode(true) },
            onShowVideoList = {
                showInfoSeekController = false
                showListController = true
            }
        )

        VideoListController(
            show = showListController,
            currentCid = uiState.cid,
            videoList = uiState.availableVideoList,
            onPlayNewVideo = onPlayNewVideo
        )

        MenuController(
            show = showMenuController,
            uiState = uiState,
            onResolutionChange = { qualityId ->
                onMediaProfileSettingChange(
                    MediaProfileSettingAction.SetQuality(qualityId)
                )
            },
            onCodecChange = { codec ->
                onMediaProfileSettingChange(
                    MediaProfileSettingAction.SetVideoCodec(codec)
                )
            },
            onAudioChange = { audio ->
                onMediaProfileSettingChange(
                    MediaProfileSettingAction.SetAudio(audio)
                )
            },
            onAspectRatioChange = onAspectRatioChange,
            onPlaySpeedChange = onPlaySpeedChange,
            onDanmakuSwitchChange = { danmakuTypes ->
                onDanmakuSettingChange(DanmakuSettingAction.SetEnabledTypes(danmakuTypes))
            },
            onDanmakuSizeChange = { scale ->
                onDanmakuSettingChange(DanmakuSettingAction.SetScale(scale))
            },
            onDanmakuOpacityChange = { opacity ->
                onDanmakuSettingChange(DanmakuSettingAction.SetOpacity(opacity))
            },
            onDanmakuSpeedFactorChange = { factor ->
                onDanmakuSettingChange(DanmakuSettingAction.SetSpeedFactor(factor))
            },
            onDanmakuAreaChange = { area ->
                onDanmakuSettingChange(DanmakuSettingAction.SetArea(area))
            },
            onDanmakuMaskChange = { enabled ->
                onDanmakuSettingChange(DanmakuSettingAction.SetMaskEnabled(enabled))
            },
            onSubtitleChange = onSubtitleChange,
            onSubtitleSizeChange = { size ->
                onSubtitleSettingChange(SubtitleSettingAction.SetFontSize(size))
            },
            onSubtitleBackgroundOpacityChange = { opacity ->
                onSubtitleSettingChange(SubtitleSettingAction.SetOpacity(opacity))
            },
            onSubtitleBottomPadding = { padding ->
                onSubtitleSettingChange(SubtitleSettingAction.SetBottomPadding(padding))
            }
        )
    }
}

/** 单独成组件，只让它自己随进度重组 */
@Composable
private fun DebugInfo(modifier: Modifier = Modifier, seekerState: State<SeekerState>) {
    Box(
        modifier = modifier
            .padding(8.dp)
            .clip(MaterialTheme.shapes.medium)
            .background(Color.Black.copy(alpha = 0.3f))
    ) {
        Text(
            modifier = Modifier.padding(8.dp),
            text = seekerState.value.debugInfo
        )
    }
}

private const val SEEK_COMMIT_AFTER_RELEASE_MS = 300L
private const val SEEK_COMMIT_FALLBACK_MS = 1_200L
private const val SEEK_END_MARGIN_MS = 2_000L
