package dev.aaa1115910.bv.repository

import dev.aaa1115910.biliapi.entity.ApiType
import dev.aaa1115910.biliapi.entity.PlayData
import dev.aaa1115910.biliapi.repositories.VideoPlayRepository
import dev.aaa1115910.bv.BVApp
import dev.aaa1115910.bv.R
import dev.aaa1115910.bv.entity.proxy.ProxyArea
import dev.aaa1115910.bv.player.CdnSelector
import dev.aaa1115910.bv.player.MediaNetwork
import dev.aaa1115910.bv.util.Prefs
import dev.aaa1115910.bv.util.orderCdnUrls
import io.github.oshai.kotlinlogging.KotlinLogging
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import org.koin.core.annotation.Single

/** 唯一确定一次取流请求。设置或账号变化后 key 随之变化，不会误用旧结果 */
data class PlayDataRequest(
    val aid: Long,
    val cid: Long,
    val epid: Int = 0,
    val fromSeason: Boolean = false,
    val proxyArea: ProxyArea = ProxyArea.MainLand,
    val apiType: ApiType = Prefs.playbackApiType,
    val enableProxy: Boolean = Prefs.enableProxy,
    val uid: Long = Prefs.uid
)

/**
 * 取流地址的预取与短期缓存。
 *
 * 在详情页或上一集快结束时就把播放地址取好、测好线路并建立连接，
 * 真正点播放时省掉整个往返。
 */
@Single
class PlayDataRepository(private val videoPlayRepository: VideoPlayRepository) {
    private class Entry(val createdAt: Long, val data: Deferred<PlayData>)

    private val logger = KotlinLogging.logger { }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val entries = LinkedHashMap<PlayDataRequest, Entry>()

    fun prefetch(request: PlayDataRequest) {
        obtain(request)
    }

    suspend fun get(request: PlayDataRequest): PlayData = try {
        obtain(request).await()
    } catch (e: CancellationException) {
        throw e // 只是调用方不等了，请求本身仍然有效
    } catch (e: Exception) {
        // 失败的结果不能留着，否则重试永远拿到同一个错误
        invalidate(request)
        throw e
    }

    fun invalidate(request: PlayDataRequest) {
        synchronized(entries) { entries.remove(request) }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun obtain(request: PlayDataRequest): Deferred<PlayData> = synchronized(entries) {
        val now = System.currentTimeMillis()
        entries.entries.removeAll { (_, entry) ->
            now - entry.createdAt > TTL_MS ||
                (entry.data.isCompleted && entry.data.getCompletionExceptionOrNull() != null)
        }
        entries[request]?.let { return@synchronized it.data }

        val data = scope.async { fetch(request).also { prepareConnection(it) } }
        entries[request] = Entry(now, data)
        while (entries.size > MAX_ENTRIES) entries.remove(entries.keys.first())
        data
    }

    private suspend fun fetch(request: PlayDataRequest): PlayData = if (request.fromSeason) {
        videoPlayRepository.getPgcPlayData(
            aid = request.aid,
            cid = request.cid,
            epid = request.epid,
            preferCodec = Prefs.defaultVideoCodec.toBiliApiCodeType(),
            preferApiType = request.apiType,
            enableProxy = request.enableProxy,
            proxyArea = request.proxyArea.toQueryParam()
        )
    } else {
        videoPlayRepository.getPlayData(
            aid = request.aid,
            cid = request.cid,
            preferApiType = request.apiType
        )
    }

    /** 测速与预连接都只是锦上添花，失败不影响取流结果 */
    private suspend fun prepareConnection(playData: PlayData) {
        runCatching {
            val context = BVApp.context
            MediaNetwork.warmUp(context)

            val video = playData.dashVideos.firstOrNull() ?: return
            val urls = (listOf(video.baseUrl) + video.backUrl).distinct()
            val userAgent = mediaUserAgent()
            val referer = mediaReferer()
            // 指定了线路就尊重用户的选择，不必测速
            val keyword = Prefs.preferredCdn.urlKeyword
            if (keyword == null || urls.none { it.contains(keyword) }) {
                CdnSelector.probe(context, urls, userAgent, referer)
            }
            val best = orderCdnUrls(urls, keyword, Prefs.preferOfficialCdn, CdnSelector.scores)
            CdnSelector.preconnect(context, best.first(), userAgent, referer)
        }.onFailure { logger.warn { "Prepare media connection failed: $it" } }
    }

    companion object {
        // 地址本身有效期约 2 小时，留足余量，避免播放中途过期
        private const val TTL_MS = 15 * 60_000L
        private const val MAX_ENTRIES = 8

        fun mediaUserAgent(): String = BVApp.context.getString(
            when (Prefs.playbackApiType) {
                ApiType.Web -> R.string.video_player_user_agent_http
                ApiType.App -> R.string.video_player_user_agent_client
            }
        )

        fun mediaReferer(): String? = when (Prefs.playbackApiType) {
            ApiType.Web -> BVApp.context.getString(R.string.video_player_referer)
            ApiType.App -> null
        }
    }
}
