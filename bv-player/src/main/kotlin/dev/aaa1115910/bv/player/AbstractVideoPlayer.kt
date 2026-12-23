package dev.aaa1115910.bv.player

abstract class AbstractVideoPlayer {
    /** 播放器事件回调 */
    protected var mPlayerEventListener: VideoPlayerListener? = null

    /**
     * 初始化播放器实例
     * 视频播放器第一步：创建视频播放器
     */
    abstract fun initPlayer()

    /** 设置请求头 */
    abstract fun setHeader(headers: Map<String, String>)

    /** 设置播放地址 */
    abstract fun playUrl(videoUrl: String? = null, audioUrl: String? = null)

    /** 设置直播拉流地址（HLS 或 FLV） */
    open fun playLiveUrl(url: String) {}

    /**
     * 以 DASH 方式播放，按 byte range 分段请求。仅 Web 接口返回分段索引，
     * 没有索引时仍需走 [playUrl]。
     *
     * [videos] 传入多条清晰度即开启自适应码率，播放器会在网速变化时自行切换；
     * 只传一条则固定在该清晰度。
     */
    abstract fun playDash(videos: List<DashTrack>, audio: DashTrack?, durationMs: Long)

    /** 准备开始播放，[startPositionMs] 大于 0 时直接从该位置开始加载 */
    abstract fun prepare(startPositionMs: Long = 0L)

    /** 播放 */
    abstract fun start()

    /** 暂停 */
    abstract fun pause()

    /** 停止 */
    abstract fun stop()

    /** 重置播放器 */
    abstract fun reset()

    /** 是否正在播放 */
    abstract val isPlaying: Boolean

    /** 用户是否希望播放。缓冲期间 [isPlaying] 为 false，但这里仍为 true */
    abstract val playWhenReady: Boolean

    /** 跳转播放位置 */
    abstract fun seekTo(time: Long)

    /** 释放播放器 */
    abstract fun release()

    /** 当前播放位置 */
    abstract val currentPosition: Long

    /** 视频总时长 */
    abstract val duration: Long

    /** 缓冲百分比 */
    abstract val bufferedPercentage: Int

    /** 设置其他播放配置 */
    abstract fun setOptions()

    /** 播放速度 */
    abstract var speed: Float

    /** 当前缓冲的网速 */
    abstract val tcpSpeed: Long

    /** 调试信息 */
    abstract val debugInfo: String

    /** 视频宽度 */
    abstract val videoWidth: Int

    /** 视频高度 */
    abstract val videoHeight: Int

    /**
     * 绑定VideoView，监听播放异常，完成，开始准备，视频size变化，视频信息等操作
     */
    fun setPlayerEventListener(playerEventListener: VideoPlayerListener?) {
        mPlayerEventListener = playerEventListener
    }
}