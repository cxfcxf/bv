package dev.aaa1115910.bv.viewmodel.player

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.media3.datasource.HttpDataSource
import dev.aaa1115910.bv.player.DashTrack
import dev.aaa1115910.bv.util.DashSources
import dev.aaa1115910.bv.util.PlaybackSources
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kuaishou.akdanmaku.DanmakuConfig
import com.kuaishou.akdanmaku.data.DanmakuItemData
import com.kuaishou.akdanmaku.ecs.component.filter.TypeFilter
import com.kuaishou.akdanmaku.render.SimpleRenderer
import com.kuaishou.akdanmaku.ui.DanmakuPlayer
import dev.aaa1115910.biliapi.entity.ApiType
import dev.aaa1115910.biliapi.entity.PlayData
import dev.aaa1115910.biliapi.entity.video.HeartbeatVideoType
import dev.aaa1115910.biliapi.entity.video.VideoPage
import dev.aaa1115910.biliapi.http.BiliHttpApi
import dev.aaa1115910.biliapi.repositories.VideoPlayRepository
import dev.aaa1115910.bilisubtitle.SubtitleParser
import dev.aaa1115910.bv.BVApp
import dev.aaa1115910.bv.BuildConfig
import dev.aaa1115910.bv.component.controllers.DanmakuType
import dev.aaa1115910.bv.entity.Audio
import dev.aaa1115910.bv.entity.PlayerType
import dev.aaa1115910.bv.entity.Resolution
import dev.aaa1115910.bv.entity.VideoAspectRatio
import dev.aaa1115910.bv.entity.VideoCodec
import dev.aaa1115910.bv.entity.VideoListItem
import dev.aaa1115910.bv.entity.proxy.ProxyArea
import dev.aaa1115910.bv.player.AbstractVideoPlayer
import dev.aaa1115910.bv.player.CdnScores
import dev.aaa1115910.bv.player.CdnSelector
import dev.aaa1115910.bv.player.VideoPlayerListener
import dev.aaa1115910.bv.player.VideoPlayerOptions
import dev.aaa1115910.bv.player.impl.exo.ExoPlayerFactory
import dev.aaa1115910.bv.repository.PlayDataRepository
import dev.aaa1115910.bv.repository.PlayDataRequest
import dev.aaa1115910.bv.repository.VideoInfoRepository
import dev.aaa1115910.bv.screen.settings.content.ActionAfterPlayItems
import dev.aaa1115910.bv.ui.effect.PlayerUiEffect
import dev.aaa1115910.bv.ui.state.DanmakuState
import dev.aaa1115910.bv.ui.state.MediaProfileState
import dev.aaa1115910.bv.ui.state.PlayerState
import dev.aaa1115910.bv.ui.state.AdjacentEpisode
import dev.aaa1115910.bv.ui.state.PlayerUiState
import dev.aaa1115910.bv.ui.state.adjacentEpisode
import dev.aaa1115910.bv.ui.state.SeekerState
import dev.aaa1115910.bv.ui.state.SubtitleState
import dev.aaa1115910.bv.util.Prefs
import dev.aaa1115910.bv.util.fException
import dev.aaa1115910.bv.util.fInfo
import dev.aaa1115910.bv.util.fWarn
import dev.aaa1115910.bv.util.formatHourMinSec
import dev.aaa1115910.bv.util.orderCdnUrls
import io.github.oshai.kotlinlogging.KotlinLogging
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.koin.android.annotation.KoinViewModel
import java.net.URI
import java.util.Calendar
import kotlin.coroutines.cancellation.CancellationException

@KoinViewModel

class VideoPlayerV3ViewModel(
    private val videoInfoRepository: VideoInfoRepository,
    private val videoPlayRepository: VideoPlayRepository,
    private val playDataRepository: PlayDataRepository
) : ViewModel() {
    private val logger = KotlinLogging.logger { }

    var videoPlayer: AbstractVideoPlayer? by mutableStateOf(null)
        private set
    var danmakuPlayer: DanmakuPlayer? by mutableStateOf(null)
        private set

    private var playData: PlayData? = null

    private var danmakuConfig = DanmakuConfig()
    private val danmakuTypeFilter = TypeFilter()

    private val _uiState = MutableStateFlow(PlayerUiState())
    val uiState = _uiState.asStateFlow()
    private val _seekerState = MutableStateFlow(SeekerState())
    val seekerState = _seekerState.asStateFlow()

    private val _uiEffect = MutableSharedFlow<PlayerUiEffect>()
    val uiEffect = _uiEffect.asSharedFlow()

    private var seekerUpdateJob: Job? = null
    private var clockUpdateJob: Job? = null
    private var heartbeatJob: Job? = null
    private var loadVideoJob: Job? = null

    private var activeSources: PlaybackSources? = null

    /** 跳转后要等缓冲完才真正开始播放，届时让弹幕重新对齐到实际位置 */
    private var danmakuNeedsSync = false
    private var pendingResumeTip = false
    private var nextEpisodeTarget: NextPlayTarget? = null
    private var prefetchedForCid = 0L

    private var backToStartCountdownJob: Job? = null
    private var playNextCountdownJob: Job? = null
    private var previewTipCountdownJob: Job? = null

    private val videoPlayerListener = object : VideoPlayerListener {
        override fun onError(error: Exception) {
            logger.error(error) { "Playback failed" }
            if (recoverSource(error)) return
            _uiState.update {
                it.copy(
                    playerState = PlayerState.Error(
                        error.message ?: "Unknown error"
                    ),
                    isBuffering = false
                )
            }
        }

        override fun onReady() {
            logger.info { "onReady" }
            // 暂停时拖动不会再触发 onPlay，缓冲状态必须在这里清掉
            _uiState.update {
                it.copy(
                    playerState = if (it.playWhenReady) PlayerState.Ready else PlayerState.Paused,
                    isBuffering = false
                )
            }

            updatePlaySpeed(forceUpdate = true)
            startSeekerUpdater()
        }

        override fun onPlay() {
            logger.info { "onPlay" }
            danmakuPlayer?.start()
            if (danmakuNeedsSync) {
                danmakuNeedsSync = false
                videoPlayer?.let { danmakuPlayer?.seekTo(it.currentPosition) }
            }
            _uiState.update {
                it.copy(playerState = PlayerState.Playing, isBuffering = false, lastPlayed = 0)
            }
            if (pendingResumeTip) {
                pendingResumeTip = false
                showBackToStartTip()
            }
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean) {
            _uiState.update { it.copy(playWhenReady = playWhenReady) }
        }

        override fun onPause() {
            logger.info { "onPause" }
            danmakuPlayer?.pause()
            _uiState.update {
                // 播完和出错时播放器也会紧跟着回调"停止播放"，不能把这两个状态盖掉
                val finished =
                    it.playerState == PlayerState.Ended || it.playerState is PlayerState.Error
                if (finished) it else it.copy(playerState = PlayerState.Paused)
            }
        }

        override fun onBuffering() {
            logger.info { "onBuffering" }
            danmakuPlayer?.pause()
            _uiState.update { it.copy(isBuffering = true) }
        }

        override fun onEnd() {
            logger.info { "onEnd" }
            danmakuPlayer?.pause()
            stopSeekerUpdater()

            _uiState.update { it.copy(playerState = PlayerState.Ended, isBuffering = false) }
            viewModelScope.launch {
                _uiEffect.emit(PlayerUiEffect.PlayEnded)
            }
        }

        override fun onSeekBack(seekBackIncrementMs: Long) {
        }

        override fun onSeekForward(seekForwardIncrementMs: Long) {
        }
    }

    fun init(
        aid: Long,
        cid: Long,
        epid: Int?,
        title: String,
        lastPlayed: Int,
        fromSeason: Boolean,
        subType: Int,
        seasonId: Int,
        proxyArea: ProxyArea = ProxyArea.MainLand,
        authorMid: Long = 0,
        authorName: String
    ) {
        _uiState.update {
            it.copy(
                aid = aid,
                cid = cid,
                epid = epid.takeIf { epid -> epid != 0 },
                seasonId = seasonId,
                title = title,
                lastPlayed = lastPlayed,
                fromSeason = fromSeason,
                subType = subType,
                proxyArea = proxyArea,
                authorMid = authorMid,
                authorName = authorName,
                mediaProfileState = MediaProfileState(
                    qualityId = Prefs.defaultQuality.code,
                    videoCodec = Prefs.defaultVideoCodec,
                    audio = Prefs.defaultAudio
                ),
                playSpeed = Prefs.defaultPlaySpeed.speed,
                danmakuState = DanmakuState(
                    scale = Prefs.defaultDanmakuScale,
                    opacity = Prefs.defaultDanmakuOpacity,
                    area = Prefs.defaultDanmakuArea,
                    speedFactor = Prefs.defaultDanmakuSpeedFactor,
                    maskEnabled = Prefs.defaultDanmakuMask,
                    enabledTypes = Prefs.defaultDanmakuTypes,
                ),
                subtitleState = SubtitleState(
                    fontSize = Prefs.defaultSubtitleFontSize,
                    opacity = Prefs.defaultSubtitleBackgroundOpacity,
                    bottomPadding = Prefs.defaultSubtitleBottomPadding
                )
            )
        }

        startClockUpdater()

        videoInfoRepository.videoList
            .onEach { newList ->
                // 过滤DetailViewModel销毁时repo重置
                if (newList.isEmpty()) return@onEach

                _uiState.update { currentState ->
                    currentState.copy(availableVideoList = newList)
                }
                logger.fInfo { "Sync video list from repo, size: ${newList.size}" }
            }
            .launchIn(viewModelScope)

        videoInfoRepository.videoDetailState
            .filter { it?.aid == _uiState.value.aid }
            .onEach { newDetail ->
                // 过滤DetailViewModel销毁时repo重置
                if (newDetail == null) return@onEach

                _uiState.update { currentState ->
                    currentState.copy(relatedVideos = newDetail.relatedVideos)
                }
                logger.fInfo { "Sync related videos from repo" }
            }
            .launchIn(viewModelScope)
    }

    fun initVideoPlayer(context: Context) {
        logger.info { "Init video player: ${Prefs.playerType.name}" }

        // Activity 重建等场景下重复初始化时，先释放旧实例，避免泄漏播放线程与解码器
        videoPlayer?.release()
        videoPlayer = null

        val options = VideoPlayerOptions(
            userAgent = PlayDataRepository.mediaUserAgent(),
            referer = PlayDataRepository.mediaReferer(),
            enableFfmpegAudioRenderer = Prefs.enableFfmpegAudioRenderer,
            enableSoftwareVideoDecoder = Prefs.enableSoftwareVideoDecoder
        )

        val newVideoPlayer = when (Prefs.playerType) {
            PlayerType.Media3 -> ExoPlayerFactory().create(context.applicationContext, options)
        }

        newVideoPlayer.setPlayerEventListener(videoPlayerListener)
        videoPlayer = newVideoPlayer
    }

    fun detachPlayer() {
        // 走到这里时 viewModelScope 已经取消，退出前最后一次进度必须交给应用级 scope，否则发不出去
        syncProgress(scope = BVApp.applicationScope, isDetaching = true)

        activeSources = null
        videoPlayer?.release()
        videoPlayer = null
    }

    fun initDanmakuPlayer() {
        danmakuPlayer?.release()
        danmakuPlayer = DanmakuPlayer(SimpleRenderer())
        initDanmakuConfig()
    }

    fun releaseDanmakuPlayer() {
        danmakuPlayer?.release()
        danmakuPlayer = null
    }

    fun loadSubtitle(id: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            if (id == -1L) {
                _uiState.update {
                    it.copy(
                        subtitleId = -1,
                        subtitleData = emptyList()
                    )
                }
                return@launch
            }
            var subtitleName = ""
            runCatching {
                val subtitle =
                    _uiState.value.subtitleList.find { it.id == id } ?: return@runCatching
                subtitleName = subtitle.langDoc
                logger.info { "Subtitle url: ${subtitle.url}" }
                val responseText = HttpClient(OkHttp).use { client ->
                    client.get(subtitle.url).bodyAsText()
                }
                val subtitleData = SubtitleParser.fromBccString(responseText)
                _uiState.update {
                    it.copy(
                        subtitleId = id,
                        subtitleData = subtitleData
                    )
                }
            }.onFailure {
                logger.fInfo { "Load subtitle failed: ${it.stackTraceToString()}" }
            }.onSuccess {
                logger.fInfo { "Load subtitle $subtitleName success" }
            }
        }
    }

    fun updatePlaySpeed(
        speed: Float? = null,
        forceUpdate: Boolean = false
    ) {
        val currentSpeed = _uiState.value.playSpeed
        val targetSpeed = speed ?: currentSpeed

        if (!forceUpdate && currentSpeed == targetSpeed) return

        _uiState.update { it.copy(playSpeed = targetSpeed) }
        videoPlayer?.speed = targetSpeed
        danmakuPlayer?.updatePlaySpeed(targetSpeed)
    }

    fun updateVideoAspectRatio(aspectRatio: VideoAspectRatio) {
        _uiState.update {
            it.copy(aspectRatio = aspectRatio)
        }
    }

    fun updateMediaProfile(action: MediaProfileSettingAction) {
        val old = _uiState.value.mediaProfileState
        val new = when (action) {
            is MediaProfileSettingAction.SetQuality -> old.copy(qualityId = action.value)
            is MediaProfileSettingAction.SetVideoCodec -> old.copy(videoCodec = action.value)
            is MediaProfileSettingAction.SetAudio -> old.copy(audio = action.value)
        }

        if (old == new) return

        _uiState.update { it.copy(mediaProfileState = new) }

        videoPlayer?.let { player ->
            player.pause()
            val currentPosition = player.currentPosition

            // 解析新配置下的 URL
            val mediaUrls = resolvePlaybackSources(new.qualityId, new.videoCodec, new.audio)

            if (mediaUrls != null) {
                // 执行播放逻辑
                activeSources = mediaUrls
                player.setSources(mediaUrls)
                danmakuNeedsSync = true
                player.prepare(currentPosition)
                player.start()
            }
        }
    }

    fun updateDanmakuState(action: DanmakuSettingAction) {
        val old = _uiState.value.danmakuState
        val new = when (action) {
            is DanmakuSettingAction.SetScale -> old.copy(scale = action.value)
            is DanmakuSettingAction.SetOpacity -> old.copy(opacity = action.value)
            is DanmakuSettingAction.SetArea -> old.copy(area = action.value)
            is DanmakuSettingAction.SetSpeedFactor -> old.copy(speedFactor = action.value)
            is DanmakuSettingAction.SetMaskEnabled -> old.copy(maskEnabled = action.enabled)
            is DanmakuSettingAction.SetEnabledTypes -> old.copy(enabledTypes = action.types)
        }

        if (old == new) return

        // 首先更新UI
        _uiState.update { it.copy(danmakuState = new) }

        // ===== 副作用处理 =====
        if (new.enabledTypes != old.enabledTypes) {
            updateDanmakuConfigTypeFilter(new.enabledTypes)
            Prefs.defaultDanmakuTypes = new.enabledTypes
        }
        if (new.scale != old.scale) {
            updateDanmakuScale(new.scale)
            Prefs.defaultDanmakuScale = new.scale
        }
        if (new.speedFactor != old.speedFactor) {
            updateDanmakuSpeedFactor(new.speedFactor)
            Prefs.defaultDanmakuSpeedFactor = new.speedFactor
        }
        if (new.area != old.area) {
            updateDanmakuArea(new.area)
            Prefs.defaultDanmakuArea = new.area
        }
        if (new.opacity != old.opacity) {
            Prefs.defaultDanmakuOpacity = new.opacity
        }
        if (new.maskEnabled != old.maskEnabled) {
            Prefs.defaultDanmakuMask = new.maskEnabled
        }
    }

    fun updateSubtitleState(action: SubtitleSettingAction) {
        val old = _uiState.value.subtitleState
        val new = when (action) {
            is SubtitleSettingAction.SetFontSize -> old.copy(fontSize = action.value)
            is SubtitleSettingAction.SetOpacity -> old.copy(opacity = action.value)
            is SubtitleSettingAction.SetBottomPadding -> old.copy(bottomPadding = action.value)
        }

        if (old == new) return

        _uiState.update { it.copy(subtitleState = new) }

        // ===== 持久化副作用 =====
        if (new.fontSize != old.fontSize) {
            Prefs.defaultSubtitleFontSize = new.fontSize
        }

        if (new.opacity != old.opacity) {
            Prefs.defaultSubtitleBackgroundOpacity = new.opacity
        }

        if (new.bottomPadding != old.bottomPadding) {
            Prefs.defaultSubtitleBottomPadding = new.bottomPadding
        }
    }

    /**
     * 触发播放结束后的检查逻辑
     */
    fun checkAndPlayNext() {
        when (Prefs.actionAfterPlay) {
            ActionAfterPlayItems.Pause -> return
            ActionAfterPlayItems.Exit -> {
                viewModelScope.launch {
                    _uiEffect.emit(PlayerUiEffect.FinishActivity)
                }

                return
            }

            ActionAfterPlayItems.PlayRelated -> {
                val firstRelatedVideo = _uiState.value.relatedVideos.firstOrNull()
                firstRelatedVideo?.cid?.let {
                    val nextVideo = VideoListItem(
                        aid = firstRelatedVideo.avid,
                        cid = firstRelatedVideo.cid,
                        title = firstRelatedVideo.title
                    )
                    playNewVideo(newVideo = nextVideo)

                    // 因为番剧无相关视频，需要继续播放，所以在这里return
                    return
                }
            }

            ActionAfterPlayItems.PlayNext -> {
                /* 继续执行 */
            }
        }

        // 与控件上的上一集/下一集共用同一套规则：先走分P，再跳相邻视频
        val nextTarget = _uiState.value.adjacentEpisode(forward = true)?.toPlayTarget()

        if (nextTarget != null) {
            startNextEpisodeCountdown(nextTarget)
        } else {
            // 没有下一集了，发送事件关闭页面
            viewModelScope.launch {
                _uiEffect.emit(PlayerUiEffect.FinishActivity)
            }
        }
    }

    fun cancelPlayNext() {
        playNextCountdownJob?.cancel()
        nextEpisodeTarget = null
        _uiState.update { it.copy(showSkipToNextEp = false) }
    }

    /** 倒计时期间按确认键，不等了直接播 */
    fun playNextNow() {
        val target = nextEpisodeTarget ?: return
        cancelPlayNext()
        playNextTarget(target)
    }

    /** 播放。已播完则从头重播，出错则重新取流 */
    fun play() {
        when (_uiState.value.playerState) {
            is PlayerState.Error -> retryPlayback()
            PlayerState.Ended -> {
                cancelPlayNext()
                seekToTime(0)
                videoPlayer?.start()
            }

            else -> videoPlayer?.start()
        }
    }

    /** 重新获取播放地址，从出错的位置继续 */
    fun retryPlayback() {
        val state = _uiState.value
        // 还没拿到片源就失败时，播放器里留着的是上一个视频的进度，不能用
        val sourceLoaded = activeSources != null
        val position = if (sourceLoaded) videoPlayer?.currentPosition ?: 0L else 0L
        logger.fInfo { "Retry playback at ${position}ms" }

        playDataRepository.invalidate(playDataRequest(state.aid, state.cid, state.epid))
        _uiState.update {
            it.copy(
                playerState = PlayerState.Ready,
                lastPlayed = if (position > 0) position.toInt() else it.lastPlayed
            )
        }
        loadVideoWithResources(reloadExtras = !sourceLoaded)
    }

    fun backToStart() {
        backToStartCountdownJob?.cancel()
        _uiState.update { it.copy(showBackToStart = false) }

        seekToTime(0)
    }

    /**
     * 开始周期性更新播放进度
     */
    fun startSeekerUpdater() {
        // 防止重复启动
        if (seekerUpdateJob?.isActive == true) return

        seekerUpdateJob = viewModelScope.launch(Dispatchers.Main) {
            while (isActive) {
                updateSeekerState()
                delay(100)
            }
        }
    }

    fun seekToTime(time: Long) {
        videoPlayer?.seekTo(time)
        _seekerState.update { it.copy(currentTime = time) }
        danmakuPlayer?.seekTo(time)
        // akdanmaku 会在跳转后立即播放，如果需要缓冲则会导致弹幕不同步
        danmakuPlayer?.pause()
        danmakuNeedsSync = true
    }

    fun playNewVideo(newVideo: VideoListItem) {
        videoPlayer?.pause()
        cancelPlayNext()

        val state = _uiState.value

        val shouldUpdateVideoDetail = state.aid != newVideo.aid
        val shouldUpdateVideoList = !state.availableVideoList.any { it.aid == newVideo.aid }

        // 切换视频时更新detail
        if (shouldUpdateVideoDetail) {
            viewModelScope.launch(Dispatchers.IO) {
                videoInfoRepository.loadVideoDetail(newVideo.aid, Prefs.apiType)
            }
        }

        // 新视频不在当前视频列表时更新列表
        if (shouldUpdateVideoList) {
            videoInfoRepository.updateVideoList(listOf(newVideo))
        }

        // 更新播放历史并上传
        syncProgress(viewModelScope)

        // 重置弹幕
        releaseDanmakuPlayer()
        initDanmakuPlayer()

        // 更新UiState
        _uiState.update {
            it.copy(
                aid = newVideo.aid,
                cid = newVideo.cid,
                epid = newVideo.epid,
                seasonId = newVideo.seasonId ?: 0,
                title = newVideo.title,
                playerState = PlayerState.Ready,
                lastPlayed = 0,
                showBackToStart = false,
                videoShot = null,
                danmakuMask = null,
                subtitleList = emptyList(),
                subtitleData = emptyList(),
                relatedVideos = emptyList(),
            )
        }

        // 加载新播放url
        loadVideoWithResources()
    }

    fun trySendHeartbeat() {
        syncProgress(scope = viewModelScope, updateLocal = false)
    }

    /** @param reloadExtras 是否一并加载弹幕、字幕等附属资源 */
    fun loadVideoWithResources(reloadExtras: Boolean = true) {
        val state = _uiState.value
        val avid = state.aid
        val cid = state.cid
        val epid = state.epid

        activeSources = null
        pendingResumeTip = false
        _uiState.update { it.copy(isBuffering = true) }
        loadVideoJob?.cancel()
        loadVideoJob = viewModelScope.launch(Dispatchers.IO) {
            try {
                resolveUrlsAndPlay(avid, cid, epid, showResumeTip = reloadExtras)
                if (!reloadExtras) return@launch

                launch {
                    updateSubtitle()
                    val lastPlayEnabledSubtitle = _uiState.value.subtitleId != -1L
                    if (lastPlayEnabledSubtitle) {
                        logger.info { "Subtitle is enabled, auto-enabling first subtitle..." }
                        enableFirstSubtitle()
                    }
                }
                launch { loadDanmaku(cid) }
                launch { updateDanmakuMask() }
                launch { updateVideoShot() }
                launch { updateVideoPages() }
            } catch (e: CancellationException) {
                throw e // 让结构化并发正常取消，不作为播放错误处理
            } catch (e: Exception) {
                logger.error(e) { "Loading video data error: $e" }

                _uiState.update {
                    it.copy(
                        playerState = PlayerState.Error(e.message ?: "未知错误"),
                        isBuffering = false
                    )
                }
            }
        }
    }

    private suspend fun resolveUrlsAndPlay(
        avid: Long, cid: Long, epid: Int?, showResumeTip: Boolean
    ) {
        try {
            val mediaUrls = fetchPlaybackSources(avid, cid, epid ?: 0)

            withContext(Dispatchers.Main) {
                executePlayback(mediaUrls, showResumeTip)
                logger.info { "Video source loaded successfully" }
            }
        } catch (e: CancellationException) {
            throw e // 重新抛出，让结构化并发正常传播取消信号
        } catch (e: Exception) {
            logger.error(e) { "Failed to load media: ${e.message}" }
            // 保留原始异常作为 cause，上层 catch 可通过 e.cause 获取根因
            throw IllegalStateException("${e.message}", e)
        }

    }

    private suspend fun fetchPlaybackSources(avid: Long, cid: Long, epid: Int): PlaybackSources {
        val config = loadPlaybackConfig(
            avid, cid, epid,
            Prefs.playbackApiType,
            _uiState.value.proxyArea
        )

        return resolvePlaybackSources(
            config.qn,
            config.codec,
            config.audio
        ) ?: throw IllegalStateException("视频源解析失败")
    }

    private suspend fun loadPlaybackConfig(
        avid: Long,
        cid: Long,
        epid: Int = 0,
        preferApi: ApiType = Prefs.playbackApiType,
        proxyArea: ProxyArea = ProxyArea.MainLand
    ): PlaybackConfig {
        logger.fInfo { "Load play url: [av=$avid, cid=$cid, preferApi=$preferApi, proxyArea=$proxyArea]" }

        return runCatching {
            // 1. 获取播放数据
            val playData = playDataRepository.get(
                playDataRequest(avid, cid, epid, preferApi, proxyArea)
            )
            this@VideoPlayerV3ViewModel.playData = playData

            logger.fInfo { "Load play data success: videos=${playData.dashVideos.size}, " +
                    "audios=${playData.dashAudios.size}, duration=${playData.durationSeconds}s" }

            // 2. 解析并去重可用的清晰度 (使用 associate 替代 forEach + mutableMap)
            val resolutionMap = buildMap {
                // 自适应需要 DASH 分段索引，只有 Web 接口（且非代理）才拿得到
                if (supportsAdaptiveStreaming(playData)) {
                    put(
                        Resolution.RAuto.code,
                        Resolution.RAuto.getShortDisplayName(BVApp.context)
                    )
                }
                playData.dashVideos.forEach { video ->
                    put(
                        video.quality,
                        Resolution.fromCode(video.quality).getShortDisplayName(BVApp.context)
                    )
                }
            }
            logger.fInfo { "Video available resolution: $resolutionMap" }

            // 3. 解析并去重可用的音质 (使用 buildList 和 distinct 替代 forEach + mutableList)
            val availableAudioList = buildList {
                addAll(playData.dashAudios.map { Audio.fromCode(it.codecId) })
                playData.dolby?.let { add(Audio.fromCode(it.codecId)) }
                playData.flac?.let { add(Audio.fromCode(it.codecId)) }
            }.distinct()

            logger.fInfo { "Video available audio: $availableAudioList" }

            // 4. 计算目标清晰度、音质和编码 (已抽取业务逻辑)
            val targetQualityId =
                calculateTargetQuality(resolutionMap.keys, Prefs.defaultQuality.code)
            val targetAudio = calculateTargetAudio(availableAudioList, Prefs.defaultAudio)
            val targetCodec = getTargetVideoCodec()

            // 5. 统一批量更新 UI State (避免多次触发重组)
            _uiState.update {
                it.copy(
                    availableQuality = resolutionMap,
                    availableAudio = availableAudioList,
                    mediaProfileState = it.mediaProfileState.copy(
                        qualityId = targetQualityId,
                        audio = targetAudio
                    )
                )
            }

            // 6. 付费视频预览状态提示
            if (playData.needPay) {
                startShowPreviewTipCountdown()
            }

            PlaybackConfig(
                qn = targetQualityId,
                codec = targetCodec,
                audio = targetAudio
            )
        }.onFailure { throwable ->
            logger.fException(throwable) { "Load video failed" }
        }.onSuccess {
            logger.fInfo { "Load play url success" }
        }.getOrThrow()
    }

    private fun playDataRequest(
        aid: Long,
        cid: Long,
        epid: Int?,
        apiType: ApiType = Prefs.playbackApiType,
        proxyArea: ProxyArea = _uiState.value.proxyArea
    ) = PlayDataRequest(
        aid = aid,
        cid = cid,
        epid = epid ?: 0,
        fromSeason = _uiState.value.fromSeason,
        proxyArea = proxyArea,
        apiType = apiType
    )

    /**
     * 自适应要求同一编码下有多条带分段索引的流。代理播放必须固定线路，
     * App 接口也不返回 segmentBase，这两种情况都不提供"自动"。
     */
    private fun supportsAdaptiveStreaming(
        playData: dev.aaa1115910.biliapi.entity.PlayData
    ): Boolean {
        val proxied = Prefs.enableProxy && _uiState.value.proxyArea != ProxyArea.MainLand
        if (proxied || playData.durationSeconds <= 0) return false
        return playData.dashVideos.count { it.segmentBase != null } > 1
    }

    private fun calculateTargetQuality(availableQualities: Set<Int>, defaultQualityCode: Int): Int {
        if (availableQualities.contains(defaultQualityCode)) return defaultQualityCode

        val sortedQualities = availableQualities.sorted()

        // 默认为"自动"但当前源不支持自适应（App 接口、代理）时，退回最高清晰度，
        // 否则 code=0 会匹配不到任何"不高于默认值"的档位而掉到最低画质
        if (defaultQualityCode == Resolution.RAuto.code) return sortedQualities.lastOrNull() ?: 0

        return sortedQualities.findLast { it <= defaultQualityCode }
            ?: sortedQualities.firstOrNull()
            ?: 0
    }

    private fun calculateTargetAudio(availableAudio: List<Audio>, defaultAudio: Audio): Audio {
        if (availableAudio.contains(defaultAudio)) return defaultAudio

        // Fallback 逻辑
        return when {
            defaultAudio == Audio.ADolbyAtoms && availableAudio.contains(Audio.AHiRes) -> Audio.AHiRes
            defaultAudio == Audio.AHiRes && availableAudio.contains(Audio.ADolbyAtoms) -> Audio.ADolbyAtoms
            availableAudio.contains(Audio.A192K) -> Audio.A192K
            availableAudio.contains(Audio.A132K) -> Audio.A132K
            availableAudio.contains(Audio.A64K) -> Audio.A64K
            else -> availableAudio.firstOrNull() ?: Audio.A132K
        }
    }

    private fun getTargetVideoCodec(): VideoCodec? {
        val state = _uiState.value
        val playData = playData ?: return null

        if (Prefs.playbackApiType == ApiType.App && playData.codec.isEmpty()) {
            val videoItem = playData.dashVideos
                .find { it.quality == state.mediaProfileState.qualityId }
                ?: playData.dashVideos.firstOrNull()
                ?: return null

            val codec = VideoCodec.fromCodecId(videoItem.codecId)
            _uiState.update {
                it.copy(
                    availableVideoCodec = listOf(codec),
                    mediaProfileState = it.mediaProfileState.copy(
                        videoCodec = VideoCodec.fromCodecId(videoItem.codecId)
                    )
                )
            }
            return codec
        }

        val supportedCodec = playData.codec
        val codecList = supportedCodec[state.mediaProfileState.qualityId]
            ?.mapNotNull { VideoCodec.fromCodecString(it) }
            ?.takeIf { it.isNotEmpty() }
            ?: return null

        val targetVideoCodec = if (codecList.contains(Prefs.defaultVideoCodec)) {
            Prefs.defaultVideoCodec
        } else {
            codecList.minByOrNull { it.ordinal } ?: return null
        }

        _uiState.update {
            it.copy(
                availableVideoCodec = codecList,
                mediaProfileState = it.mediaProfileState.copy(videoCodec = targetVideoCodec)
            )
        }
        logger.fInfo { "Select codec: $targetVideoCodec" }
        return targetVideoCodec
    }

    private fun resolvePlaybackSources(
        qn: Int? = null,
        codec: VideoCodec? = null,
        audio: Audio? = null
    ): PlaybackSources? {
        val currentPlayData = playData ?: return null

        val state = _uiState.value

        val targetQn = qn ?: state.mediaProfileState.qualityId
        val targetCodec = codec ?: state.mediaProfileState.videoCodec
        val targetAudio = audio ?: state.mediaProfileState.audio

        logger.fInfo {
            "Video quality：${state.availableQuality[targetQn]}, video encoding：$targetCodec"
        }

        val matchesCodec: (dev.aaa1115910.biliapi.entity.DashVideo) -> Boolean = {
            when (Prefs.playbackApiType) {
                ApiType.Web -> it.codecs?.startsWith(targetCodec.prefix) == true
                ApiType.App -> {
                    if (currentPlayData.codec.isEmpty()) true
                    else it.codecs?.startsWith(targetCodec.prefix) == true
                }
            }
        }

        // "自动"下把同编码的各档清晰度一起交给播放器，由它按网速切换
        val isAdaptive = targetQn == Resolution.RAuto.code
        val adaptiveItems = if (isAdaptive) {
            currentPlayData.dashVideos
                .filter { matchesCodec(it) && it.segmentBase != null }
                .sortedByDescending { it.quality }
        } else {
            emptyList()
        }

        val foundVideoItem = if (isAdaptive) {
            adaptiveItems.firstOrNull()
        } else {
            currentPlayData.dashVideos.find { it.quality == targetQn && matchesCodec(it) }
        }

        val actualVideoItem = foundVideoItem ?: currentPlayData.dashVideos.firstOrNull() ?: run {
            logger.fWarn { "No available video stream found" }
            return null
        }

        // 自动档没凑齐多条流时退回单条，避免建出只有一个 representation 的自适应集
        val videoItems = adaptiveItems.takeIf { it.size > 1 } ?: listOf(actualVideoItem)

        var videoUrl = actualVideoItem.baseUrl
        val videoUrls = mutableListOf<String?>()
        videoUrls.add(actualVideoItem.baseUrl)
        videoUrls.addAll(actualVideoItem.backUrl)

        val audioItem = currentPlayData.dashAudios.find { it.codecId == targetAudio.code }
            ?: currentPlayData.dolby.takeIf { it?.codecId == targetAudio.code }
            ?: currentPlayData.flac.takeIf { it?.codecId == targetAudio.code }
            ?: currentPlayData.dashAudios.minByOrNull { it.codecId }

        var audioUrl: String? = audioItem?.baseUrl
        val audioUrls = mutableListOf<String>()
        audioItem?.baseUrl?.let { audioUrls.add(it) }
        audioUrls.addAll(audioItem?.backUrl ?: emptyList())

        logger.fInfo { "all video hosts: ${videoUrls.map { with(URI(it)) { "$scheme://$authority" } }}" }
        logger.fInfo { "all audio hosts: ${audioUrls.map { with(URI(it)) { "$scheme://$authority" } }}" }

        //replace cdn
        if (Prefs.enableProxy && state.proxyArea != ProxyArea.MainLand) {
            videoUrl = videoUrl.replaceUrlDomainWithAliCdn()
            audioUrl = audioUrl?.replaceUrlDomainWithAliCdn()
        } else {
            // 如果未通过网络代理获得播放地址，才判断是否应该替换为官方 cdn
            videoUrl = orderedCdnUrls(videoUrls.filterNotNull()).first()
            audioUrl = orderedCdnUrls(audioUrls).firstOrNull()
        }

        logger.fInfo { "Audio encoding：${(Audio.fromCode(audioItem?.codecId ?: 0))}" }
        logger.fInfo {
            "Selected cdn: video=${CdnScores.hostOf(videoUrl)}, audio=${audioUrl?.let(CdnScores::hostOf)}"
        }

        _uiState.update {
            it.copy(
                videoHeight = actualVideoItem.height,
                videoWidth = actualVideoItem.width
            )
        }

        // Keep the API-provided mirrors for each track. Proxy URLs must stay on
        // their configured route, so do not mix direct backups into proxy playback.
        val proxied = Prefs.enableProxy && state.proxyArea != ProxyArea.MainLand
        val resolvedVideoUrls =
            if (proxied) listOf(videoUrl) else orderedCdnUrls(videoUrls.filterNotNull())
        val resolvedAudioUrls =
            if (proxied) listOfNotNull(audioUrl) else orderedCdnUrls(audioUrls)
        return PlaybackSources(
            videoUrls = resolvedVideoUrls,
            audioUrls = resolvedAudioUrls,
            // 代理播放必须保持在配置的线路上，不混入直连镜像，也就不走 DASH
            dash = if (proxied) null else buildDashSources(
                videos = videoItems,
                audio = audioItem,
                durationSeconds = currentPlayData.durationSeconds,
                selectedVideoUrls = resolvedVideoUrls,
                selectedVideo = actualVideoItem,
                audioUrls = resolvedAudioUrls
            )
        )
    }

    /** DASH 有分段索引时按 byte range 请求，否则退回整条流式拉取。 */
    private fun AbstractVideoPlayer.setSources(sources: PlaybackSources) {
        val dash = sources.dash
        if (dash != null) {
            logger.info {
                "Play as DASH, duration=${dash.durationMs}ms, " +
                    "renditions=${dash.videos.map { "${it.height}p@${it.bandwidth}" }}"
            }
            playDash(dash.videos, dash.audio, dash.durationMs)
        } else {
            playUrl(sources.videoUrl, sources.audioUrl)
        }
    }

    /** 主线流优先，其余镜像跟在后面，全部写进 manifest 供播放器故障转移 */
    private fun orderedCdnUrls(urls: List<String>): List<String> = orderCdnUrls(
        urls = urls,
        preferredKeyword = Prefs.preferredCdn.urlKeyword,
        preferOfficial = Prefs.preferOfficialCdn,
        scores = CdnSelector.scores
    )

    /**
     * 只有 Web 接口返回 segmentBase。所有镜像地址都写进 manifest，播放器可自行
     * 在其间故障转移，因此这条路径不再需要 [recoverSource]。
     *
     * [videos] 多于一条时即为自适应，播放器会按网速在各档之间切换。
     */
    private fun buildDashSources(
        videos: List<dev.aaa1115910.biliapi.entity.DashVideo>,
        selectedVideo: dev.aaa1115910.biliapi.entity.DashVideo,
        selectedVideoUrls: List<String>,
        audio: dev.aaa1115910.biliapi.entity.DashAudio?,
        durationSeconds: Int,
        audioUrls: List<String>
    ): DashSources? {
        if (durationSeconds <= 0) return null
        val audioSegment = audio?.segmentBase
        // 音轨存在却没有索引时整体退回，避免只有一路走 DASH
        if (audio != null && (audioSegment == null || audioUrls.isEmpty())) return null

        val videoTracks = videos.mapNotNull { item ->
            val segment = item.segmentBase ?: return@mapNotNull null
            // 选中的那条已经按 CDN 偏好排好序了，直接复用
            val urls = if (item == selectedVideo) {
                selectedVideoUrls
            } else {
                orderedCdnUrls(listOf(item.baseUrl) + item.backUrl)
            }
            if (urls.isEmpty()) return@mapNotNull null
            DashTrack(
                urls = urls,
                codecs = item.codecs,
                bandwidth = item.bandwidth,
                initializationRange = segment.initialization,
                indexRange = segment.indexRange,
                width = item.width,
                height = item.height,
                frameRate = item.frameRate.toFloatOrNull() ?: 0f
            )
        }
        if (videoTracks.isEmpty()) return null

        return DashSources(
            videos = videoTracks,
            audio = audio?.let {
                DashTrack(
                    urls = audioUrls,
                    codecs = it.codecs,
                    bandwidth = it.bandwidth,
                    initializationRange = audioSegment!!.initialization,
                    indexRange = audioSegment.indexRange
                )
            },
            durationMs = durationSeconds * 1000L
        )
    }

    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    private fun recoverSource(error: Exception): Boolean {
        val failure = generateSequence<Throwable>(error) { it.cause }
            .filterIsInstance<HttpDataSource.HttpDataSourceException>()
            .firstOrNull() ?: return false
        val current = activeSources ?: return false
        val failedUrl = failure.dataSpec.uri.toString()
        val failedHost = failure.dataSpec.uri.host
        logger.warn {
            "Media request failed: host=$failedHost, " +
                "position=${failure.dataSpec.position}, cause=${failure.cause}"
        }

        CdnSelector.scores.markFailed(CdnScores.hostOf(failedUrl))

        // DASH 的 manifest 里已经列了所有镜像，但播放器内部的转移并不总能兜住
        // "unexpected end of stream" 这类错误，仍需在这里剔除故障站点后重建。
        val currentDash = current.dash
        val next = if (currentDash != null) {
            val host = failedHost ?: return false
            currentDash.withoutHost(host)?.let { current.copy(dash = it) } ?: return false
        } else {
            current.afterFailure(failedUrl) ?: return false
        }

        val player = videoPlayer ?: return false
        val position = player.currentPosition.coerceAtLeast(0L)

        val isVideo = currentDash != null || failedUrl == current.videoUrl
        val nextHost = if (currentDash != null) {
            next.dash?.videos?.firstOrNull()?.urls?.firstOrNull()?.let { Uri.parse(it).host }
        } else {
            (if (isVideo) next.videoUrl else next.audioUrl)?.let { Uri.parse(it).host }
        }
        logger.info { "Retrying alternate CDN at ${position}ms: host=$nextHost" }

        // 先消费掉失败的候选再 prepare；不要在 onPlay 里重置，
        // 否则播放几秒后才失败的流会无限循环。
        activeSources = next
        viewModelScope.launch {
            _uiEffect.emit(PlayerUiEffect.SwitchingCdn(isVideo, nextHost.orEmpty()))
        }
        _uiState.update { it.copy(isBuffering = true) }
        player.setSources(next)
        danmakuNeedsSync = true
        player.prepare(position)
        player.start()
        return true
    }

    private fun executePlayback(mediaUrls: PlaybackSources, showResumeTip: Boolean) {
        val player = videoPlayer ?: run {
            logger.error { "VideoPlayer is not initialized!" }
            return
        }

        val startPosition = resumePositionMs(
            lastPlayedMs = _uiState.value.lastPlayed.toLong(),
            durationMs = (playData?.durationSeconds ?: 0) * 1000L
        )
        logger.fInfo { "Execute playback from ${startPosition.formatHourMinSec()}" }
        activeSources = mediaUrls
        pendingResumeTip = showResumeTip && startPosition > 0
        danmakuNeedsSync = startPosition > 0
        player.setSources(mediaUrls)
        player.prepare(startPosition)
        player.start()
    }

    // 加载合集内的分P
    private suspend fun updateVideoPages() {
        videoInfoRepository.updateUgcPages(
            currentAid = _uiState.value.aid,
            preferApiType = Prefs.apiType
        )
    }

    private suspend fun loadDanmaku(cid: Long) {
        runCatching {
            val danmakuXmlData = BiliHttpApi.getDanmakuXml(cid = cid, sessData = Prefs.sessData)

            danmakuXmlData.data.map {
                DanmakuItemData(
                    danmakuId = it.dmid,
                    position = (it.time * 1000).toLong(),
                    content = it.text,
                    mode = when (it.type) {
                        4 -> DanmakuItemData.DANMAKU_MODE_CENTER_BOTTOM
                        5 -> DanmakuItemData.DANMAKU_MODE_CENTER_TOP
                        else -> DanmakuItemData.DANMAKU_MODE_ROLLING
                    },
                    textSize = it.size,
                    textColor = Color(it.color).toArgb()
                )
            }
        }.onSuccess { list ->
            danmakuPlayer?.updateData(list)
            logger.fInfo { "Load danmaku success, size: ${list.size}" }
        }.onFailure { error ->
            logger.fWarn { "Load danmaku failed: ${error.stackTraceToString()}" }
        }
    }

    private suspend fun updateSubtitle() {
        val state = _uiState.value

        runCatching {
            val subtitleList = videoPlayRepository.getSubtitle(
                aid = state.aid,
                cid = state.cid,
                preferApiType = Prefs.apiType
            )
            _uiState.update { currentState ->
                currentState.copy(
                    subtitleList = subtitleList
                )
            }
            logger.fInfo { "Update subtitle size: ${subtitleList.size}" }
        }.onFailure {
            logger.fWarn { "Update subtitle failed: ${it.stackTraceToString()}" }
        }
    }

    private fun enableFirstSubtitle() {
        runCatching {
            logger.info { "Load first subtitle" }
            logger.info { "availableSubtitle: ${_uiState.value.subtitleList.toList()}" }
            loadSubtitle(
                _uiState.value.subtitleList
                    .firstOrNull { it.id != -1L }?.id
                    ?: throw IllegalStateException("No available subtitle")
            )
        }.onFailure {
            logger.error { "Load first subtitle failed: ${it.stackTraceToString()}" }
        }
    }

    private fun syncProgress(
        scope: CoroutineScope,
        updateLocal: Boolean = true,
        isDetaching: Boolean = false
    ) {
        val player = videoPlayer ?: return
        val state = _uiState.value

        val currentTime = (player.currentPosition.coerceAtLeast(0) / 1000).toInt()
        val totalTime = (player.duration.coerceAtLeast(0) / 1000).toInt()
        // 还没加载出来就退出时时长为 0，此时上报会被当成"已看完"，把原有进度冲掉
        if (totalTime <= 0) return
        val reportTime = if (currentTime >= totalTime) -1 else currentTime

        if (updateLocal) {
            videoInfoRepository.updateHistory(
                progress = reportTime,
                lastPlayedCid = state.cid
            )
        }

        if (!Prefs.incognitoMode) {
            heartbeatJob?.cancel()
            heartbeatJob = scope.launch(Dispatchers.IO) {
                try {
                    if (isDetaching) {
                        withTimeout(3000L) { uploadHistory(state, reportTime) }
                    } else {
                        uploadHistory(state, reportTime)
                    }
                } catch (e: Exception) {
                    logger.warn { "Failed to upload history: $e" }
                }
            }
        }
    }

    private suspend fun uploadHistory(uiState: PlayerUiState, time: Int) {
        try {
            with(uiState) {
                val currentApiType = Prefs.apiType

                if (!fromSeason) {
                    logger.info { "Send heartbeat: [avid=$aid, cid=$cid, time=$time]" }
                    videoPlayRepository.sendHeartbeat(
                        aid = aid,
                        cid = cid,
                        time = time,
                        preferApiType = currentApiType
                    )
                } else {
                    logger.info { "Send heartbeat: [avid=$aid, cid=$cid, epid=$epid, sid=$seasonId, time=$time]" }
                    videoPlayRepository.sendHeartbeat(
                        aid = aid,
                        cid = cid,
                        time = time,
                        type = HeartbeatVideoType.Season,
                        subType = subType,
                        epid = epid,
                        seasonId = seasonId,
                        preferApiType = currentApiType
                    )
                }
            }
            logger.info { "Send heartbeat success" }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logger.warn { "Send heartbeat failed: ${e.stackTraceToString()}" }
        }
    }

    private suspend fun updateDanmakuMask() {
        val state = _uiState.value

        runCatching {
            val mask = videoPlayRepository.getDanmakuMask(
                aid = state.aid,
                cid = state.cid,
                preferApiType = Prefs.apiType
            )

            _uiState.update { it.copy(danmakuMask = mask) }

            logger.fInfo { "Load danmaku mask segments: ${mask?.segmentCount ?: 0}" }
        }.onFailure {
            logger.fWarn { "Load danmaku mask failed: ${it.stackTraceToString()}" }
        }
    }

    private suspend fun updateVideoShot() {
        val state = _uiState.value
        runCatching {
            val videoShot = videoPlayRepository.getVideoShot(
                aid = state.aid,
                cid = state.cid,
                preferApiType = Prefs.apiType
            )
            _uiState.update { it.copy(videoShot = videoShot) }
            logger.fInfo { "Load video shot success" }
        }.onFailure { err ->
            logger.fWarn { "Load video shot failed: ${err.stackTraceToString()}" }
        }
    }

    private fun initDanmakuConfig() {
        val danmakuTypes = Prefs.defaultDanmakuTypes
        val area = Prefs.defaultDanmakuArea
        val scale = Prefs.defaultDanmakuScale
        val factor = Prefs.defaultDanmakuSpeedFactor

        danmakuTypeFilter.clear()
        if (!danmakuTypes.contains(DanmakuType.All)) {
            val types = DanmakuType.entries.toMutableList()
            types.remove(DanmakuType.All)
            types.removeAll(danmakuTypes)
            val filterTypes = types.mapNotNull {
                when (it) {
                    DanmakuType.Rolling -> DanmakuItemData.DANMAKU_MODE_ROLLING
                    DanmakuType.Top -> DanmakuItemData.DANMAKU_MODE_CENTER_TOP
                    DanmakuType.Bottom -> DanmakuItemData.DANMAKU_MODE_CENTER_BOTTOM
                    else -> null
                }
            }
            filterTypes.forEach { danmakuTypeFilter.addFilterItem(it) }
        }
        danmakuConfig = danmakuConfig.copy(
            density = 120,
            textSizeScale = scale,
            screenPart = area,
            dataFilter = listOf(danmakuTypeFilter),
            rollingSpeedFactor = factor
        )
        danmakuConfig.updateFilter()
        logger.info { "Init danmaku config: $danmakuConfig" }
        danmakuPlayer?.updateConfig(danmakuConfig)
    }

    private fun updateDanmakuConfigTypeFilter(enabledDanmakuTypes: List<DanmakuType>) {
        danmakuTypeFilter.clear()

        if (!enabledDanmakuTypes.contains(DanmakuType.All)) {
            val types = DanmakuType.entries.toMutableList()
            types.remove(DanmakuType.All)
            types.removeAll(enabledDanmakuTypes)
            val filterTypes = types.mapNotNull {
                when (it) {
                    DanmakuType.Rolling -> DanmakuItemData.DANMAKU_MODE_ROLLING
                    DanmakuType.Top -> DanmakuItemData.DANMAKU_MODE_CENTER_TOP
                    DanmakuType.Bottom -> DanmakuItemData.DANMAKU_MODE_CENTER_BOTTOM
                    else -> null
                }
            }
            filterTypes.forEach { danmakuTypeFilter.addFilterItem(it) }
        }
        logger.info { "Update danmaku type filters: ${danmakuTypeFilter.filterSet}" }
        danmakuConfig.updateFilter()
        danmakuPlayer?.updateConfig(danmakuConfig)
    }

    private fun updateDanmakuArea(area: Float) {
        logger.info { "Update danmaku area: $area" }

        danmakuConfig = danmakuConfig.copy(
            screenPart = area
        )
        danmakuPlayer?.updateConfig(danmakuConfig)

        // 更新弹幕库之后updateConfig会导致滚动速度被重置，所以这里需要重新设置
        danmakuPlayer?.setDanmakuRollingSpeed(_uiState.value.danmakuState.speedFactor)
    }

    private fun updateDanmakuScale(scale: Float) {
        logger.info { "Update danmaku config: $danmakuConfig" }

        danmakuConfig = danmakuConfig.copy(
            textSizeScale = scale,
        )
        danmakuPlayer?.updateConfig(danmakuConfig)

        // 更新弹幕库之后updateConfig会导致滚动速度被重置，所以这里需要重新设置
        danmakuPlayer?.setDanmakuRollingSpeed(_uiState.value.danmakuState.speedFactor)
    }

    private fun updateDanmakuSpeedFactor(factor: Float) {
        logger.info { "Update danmaku rolling speed factor: $factor" }
        _uiState.update { it.copy(danmakuState = it.danmakuState.copy(speedFactor = factor)) }

        danmakuPlayer?.setDanmakuRollingSpeed(factor)
    }

    private fun startNextEpisodeCountdown(target: NextPlayTarget) {
        playNextCountdownJob?.cancel()
        nextEpisodeTarget = target

        playNextCountdownJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    showSkipToNextEp = true,
                )
            }
            delay(5000)

            playNextTarget(target)
        }
    }

    private fun startShowPreviewTipCountdown() {
        previewTipCountdownJob?.cancel()

        previewTipCountdownJob = viewModelScope.launch {
            _uiState.update {
                it.copy(showPreviewTip = true)
            }

            delay(5000)

            _uiState.update {
                it.copy(showPreviewTip = false)
            }
        }
    }

    private fun AdjacentEpisode.toPlayTarget(): NextPlayTarget = when (this) {
        is AdjacentEpisode.Page -> NextPlayTarget.UgcPage(parent, page)
        is AdjacentEpisode.Video -> NextPlayTarget.VideoItem(video)
    }

    /** 控件上的上一集/下一集，立即切换，不走倒计时 */
    fun playAdjacentEpisode(forward: Boolean) {
        val target = _uiState.value.adjacentEpisode(forward) ?: return
        logger.info { "Jump to ${if (forward) "next" else "previous"} episode: ${target.title}" }
        playNextTarget(target.toPlayTarget())
    }

    private fun playNextTarget(target: NextPlayTarget) {
        when (target) {
            is NextPlayTarget.UgcPage -> {
                logger.info { "Play next UGC page: ${target.page.title}" }
                playNewVideo(
                    VideoListItem(
                        aid = target.parentVideo.aid,
                        cid = target.page.cid,
                        title = target.title
                    )
                )
            }

            is NextPlayTarget.VideoItem -> {
                logger.info { "Play next video item: ${target.video.title}" }
                playNewVideo(
                    VideoListItem(
                        aid = target.video.aid,
                        cid = target.video.cid,
                        title = target.title,
                        epid = target.video.epid,
                        seasonId = target.video.seasonId,
                    )
                )
            }
        }
    }

    private fun showBackToStartTip() {
        _uiState.update { it.copy(showBackToStart = true) }

        backToStartCountdownJob?.cancel()
        backToStartCountdownJob = viewModelScope.launch {
            delay(5000)
            _uiState.update { it.copy(showBackToStart = false) }
        }
    }

    private fun stopSeekerUpdater() {
        seekerUpdateJob?.cancel()
        seekerUpdateJob = null
    }

    private fun updateSeekerState() {
        val player = videoPlayer ?: return

        val currentPos = player.currentPosition.coerceAtLeast(0L)
        val duration = player.duration.coerceAtLeast(0L)
        _seekerState.update {
            it.copy(
                totalDuration = duration,
                currentTime = currentPos,
                bufferedPercentage = player.bufferedPercentage,
                debugInfo = if (BuildConfig.DEBUG) player.debugInfo else ""
            )
        }
        if (duration > 0 && duration - currentPos < PREFETCH_NEXT_BEFORE_END_MS) prefetchNext()
    }

    /** 快播完时提前取好下一集的地址，衔接时不用再等 */
    private fun prefetchNext() {
        val state = _uiState.value
        if (prefetchedForCid == state.cid) return
        prefetchedForCid = state.cid

        val related = state.relatedVideos.firstOrNull()
        val relatedCid = related?.cid
        when (Prefs.actionAfterPlay) {
            ActionAfterPlayItems.Pause, ActionAfterPlayItems.Exit -> return
            ActionAfterPlayItems.PlayRelated -> if (related != null && relatedCid != null) {
                playDataRepository.prefetch(playDataRequest(related.avid, relatedCid, null))
                return
            }

            ActionAfterPlayItems.PlayNext -> {}
        }
        val request = when (val next = state.adjacentEpisode(forward = true)) {
            is AdjacentEpisode.Page -> playDataRequest(next.parent.aid, next.page.cid, null)
            is AdjacentEpisode.Video ->
                playDataRequest(next.video.aid, next.video.cid, next.video.epid)

            null -> return
        }
        playDataRepository.prefetch(request)
    }

    private fun startClockUpdater() {
        clockUpdateJob?.cancel()
        clockUpdateJob = viewModelScope.launch(Dispatchers.Main) {
            while (isActive) {
                updateClock()
                delay(1000)
            }
        }
    }

    private fun updateClock() {
        val calendar = Calendar.getInstance()
        val hour = calendar.get(Calendar.HOUR_OF_DAY)
        val minute = calendar.get(Calendar.MINUTE)
        _uiState.update { it.copy(clock = Pair(hour, minute)) }
    }

    private fun String.replaceUrlDomainWithAliCdn(): String {
        val replaceDomainKeywords = listOf(
            "mirroraliov",
            "mirrorakam"
        )
        if (replaceDomainKeywords.none { this.contains(it) }) return this

        return Uri.parse(this)
            .buildUpon()
            .authority("upos-sz-mirrorali.bilivideo.com")
            .build()
            .toString()
    }

    private sealed interface NextPlayTarget {
        val title: String

        data class UgcPage(val parentVideo: VideoListItem, val page: VideoPage) : NextPlayTarget {
            override val title: String = page.title
        }

        data class VideoItem(val video: VideoListItem) : NextPlayTarget {
            override val title: String = video.title
        }
    }

    private data class PlaybackConfig(
        val qn: Int,           // 画质 ID
        val codec: VideoCodec?,     // 编码格式
        val audio: Audio      // 音频配置
    )

    companion object {
        private const val PREFETCH_NEXT_BEFORE_END_MS = 30_000L
        private const val RESTART_IF_REMAINING_MS = 5_000L

        /** 上次几乎看完的，从头播放，免得一打开就结束 */
        internal fun resumePositionMs(lastPlayedMs: Long, durationMs: Long): Long = when {
            lastPlayedMs <= 0 -> 0
            durationMs > 0 && lastPlayedMs > durationMs - RESTART_IF_REMAINING_MS -> 0
            else -> lastPlayedMs
        }
    }

}

sealed interface DanmakuSettingAction {
    data class SetScale(val value: Float) : DanmakuSettingAction
    data class SetOpacity(val value: Float) : DanmakuSettingAction
    data class SetArea(val value: Float) : DanmakuSettingAction
    data class SetSpeedFactor(val value: Float) : DanmakuSettingAction
    data class SetMaskEnabled(val enabled: Boolean) : DanmakuSettingAction
    data class SetEnabledTypes(val types: List<DanmakuType>) : DanmakuSettingAction
}

sealed interface SubtitleSettingAction {
    data class SetFontSize(val value: TextUnit) : SubtitleSettingAction
    data class SetOpacity(val value: Float) : SubtitleSettingAction
    data class SetBottomPadding(val value: Dp) : SubtitleSettingAction
}

sealed interface MediaProfileSettingAction {
    data class SetQuality(val value: Int) : MediaProfileSettingAction
    data class SetVideoCodec(val value: VideoCodec) : MediaProfileSettingAction
    data class SetAudio(val value: Audio) : MediaProfileSettingAction
}