package dev.aaa1115910.bv.player.impl.exo

import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import java.io.IOException

/**
 * 默认策略只在特定 HTTP 状态码下换线路，超时、断流这类最常见的 CDN 故障
 * 只会在原线路上反复重试。这里让所有网络错误都立即切到下一条线路，
 * 已缓冲的内容保留，通常不会中断播放。
 */
@OptIn(UnstableApi::class)
internal class CdnFallbackPolicy : DefaultLoadErrorHandlingPolicy() {
    override fun isEligibleForFallback(exception: IOException): Boolean {
        if (exception is HttpDataSource.InvalidResponseCodeException) {
            return super.isEligibleForFallback(exception) || exception.responseCode >= 500
        }
        return exception is HttpDataSource.HttpDataSourceException
    }
}
