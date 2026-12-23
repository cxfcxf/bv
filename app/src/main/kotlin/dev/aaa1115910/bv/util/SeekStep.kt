package dev.aaa1115910.bv.util

private const val TAP_STEP_MS = 10_000L
private const val SHORT_VIDEO_MS = 120_000L
private const val SHORT_VIDEO_TAP_STEP_MS = 5_000L

/**
 * 单次按键的快进/快退步长。
 *
 * 点按固定 10 秒（两分钟以内的短视频 5 秒），可以预期；长按时系统约每 50ms 重复一次按键，
 * 步长随视频总长变化并逐渐加速，无论几分钟还是几小时的视频，都能在十秒左右拖完。
 *
 * @param repeatCount 按住期间的重复次数，点按为 0
 */
internal fun seekStepMs(repeatCount: Int, durationMs: Long): Long {
    if (repeatCount == 0) {
        return if (durationMs in 1..SHORT_VIDEO_MS) SHORT_VIDEO_TAP_STEP_MS else TAP_STEP_MS
    }
    val base = (durationMs / 300).coerceIn(1_000L, 20_000L)
    val acceleration = when {
        repeatCount < 20 -> 1
        repeatCount < 60 -> 2
        else -> 3
    }
    return base * acceleration
}
