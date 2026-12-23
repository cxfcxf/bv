package dev.aaa1115910.bv.util

/**
 * 观看进度换算成 0..1。B 站用 -1 表示已看完；还没开始看或时长未知时返回 null
 */
fun watchedFraction(progressSeconds: Int, durationSeconds: Int): Float? = when {
    progressSeconds == -1 -> 1f
    progressSeconds <= 0 || durationSeconds <= 0 -> null
    else -> (progressSeconds.toFloat() / durationSeconds).coerceIn(0f, 1f)
}
