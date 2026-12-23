package dev.aaa1115910.bv.player

import android.content.Context
import android.net.TrafficStats
import android.os.Process
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.CacheKeyFactory
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * 全进程共用的媒体网络层。
 *
 * 之前每次打开播放器都会新建 OkHttpClient：主线程重建一遍 KeyStore（SHIELD 上约 200ms），
 * 连接池也从零开始，每个视频都要重新 TCP + TLS 握手。共用之后换集、换清晰度都能复用连接。
 */
@OptIn(UnstableApi::class)
object MediaNetwork {
    private const val TAG = "MediaNetwork"
    private const val CACHE_DIR = "media_cache"
    private const val MAX_CACHE_BYTES = 512L * 1024 * 1024
    private const val MIN_CACHE_BYTES = 64L * 1024 * 1024

    @Volatile
    private var client: OkHttpClient? = null

    private var cache: SimpleCache? = null
    private var cacheInitialized = false

    fun client(context: Context): OkHttpClient = client ?: synchronized(this) {
        client ?: OkHttpUtil.generateCustomSslOkHttpClient(context.applicationContext)
            .newBuilder()
            .connectionPool(ConnectionPool(8, 5, TimeUnit.MINUTES))
            // 有备用线路可切，没必要在坏线路上等满默认的 10s
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .build()
            .also { client = it }
    }

    /**
     * 同一目录只允许存在一个 SimpleCache 实例，因此必须是进程级单例。
     * 剩余空间不足时返回 null，直接走网络。
     */
    private fun cache(context: Context): SimpleCache? = synchronized(this) {
        if (cacheInitialized) return cache
        cacheInitialized = true
        cache = runCatching {
            val dir = File(context.cacheDir, CACHE_DIR)
            // 已缓存的部分也算可用空间，否则缓存越满上限越小
            val used = dir.walkBottomUp().filter { it.isFile }.sumOf { it.length() }
            val limit = minOf(MAX_CACHE_BYTES, (context.cacheDir.usableSpace + used) / 5)
            if (limit < MIN_CACHE_BYTES) return@runCatching null
            SimpleCache(
                dir,
                LeastRecentlyUsedCacheEvictor(limit),
                StandaloneDatabaseProvider(context.applicationContext)
            )
        }.onFailure { Log.w(TAG, "Media cache unavailable", it) }.getOrNull()
        cache
    }

    /** 给点播用：先查磁盘缓存，回看、后退、换线路都不必重新下载 */
    fun cachedFactory(context: Context, upstream: DataSource.Factory): DataSource.Factory {
        val cache = cache(context) ?: return upstream
        return CacheDataSource.Factory()
            .setCache(cache)
            .setUpstreamDataSourceFactory(upstream)
            .setCacheKeyFactory(CacheKeyFactory { mediaCacheKey(it.uri.toString()) })
            // 缓存出问题时退回网络，不能影响播放
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
    }

    /** 在后台线程提前完成初始化，避免首次打开播放器时卡主线程 */
    fun warmUp(context: Context) {
        client(context)
        cache(context)
    }

    fun cacheSize(context: Context): Long = cache(context)?.cacheSpace ?: 0L

    /** 不能直接删目录，SimpleCache 还持有索引，必须逐条移除 */
    fun clearCache(context: Context) {
        val cache = cache(context) ?: return
        cache.keys.toList().forEach { cache.removeResource(it) }
    }

    /** 本应用累计下行字节数，用于计算缓冲时显示的网速 */
    internal fun receivedBytes(): Long = TrafficStats.getUidRxBytes(Process.myUid())
}

private val mediaFileName = Regex("""\d+[-_][\w-]+\.(m4s|mp4|flv)""")

/**
 * 同一个文件在不同 CDN、不同签名下 URL 都不一样，但文件名（cid-版本-清晰度编码）唯一。
 * 只用文件名作 key，换线路或签名过期后缓存仍然有效。
 */
internal fun mediaCacheKey(url: String): String {
    val base = url.substringBefore('?').substringBefore('#')
    val fileName = base.substringAfterLast('/')
    return if (mediaFileName.matches(fileName)) fileName else base
}
