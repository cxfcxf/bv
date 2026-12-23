package dev.aaa1115910.bv.player

interface VideoPlayerListener {
    /** 异常 */
    fun onError(error: Exception)

    /**
     * 准备
     */
    fun onReady()

    /** 播放 */
    fun onPlay()

    /** 暂停 */
    fun onPause()

    /** 播放意图变化，与是否正在缓冲无关 */
    fun onPlayWhenReadyChanged(playWhenReady: Boolean) {}

    /** 缓冲中 */
    fun onBuffering()

    /** 播放结束 */
    fun onEnd()

    /** 后退 */
    fun onSeekBack(seekBackIncrementMs: Long)

    /** 前进 */
    fun onSeekForward(seekForwardIncrementMs: Long)

}