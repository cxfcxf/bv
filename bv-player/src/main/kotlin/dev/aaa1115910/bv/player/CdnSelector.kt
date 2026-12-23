package dev.aaa1115910.bv.player

import android.content.Context
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.ConcurrentHashMap

/** 记录各 CDN 实测耗时，数值越小越快。纯逻辑，方便单测。 */
class CdnScores(private val now: () -> Long = System::currentTimeMillis) {
    private data class Score(val costMs: Long, val expiresAt: Long)

    private val scores = ConcurrentHashMap<String, Score>()

    fun record(host: String, costMs: Long) {
        scores[host] = Score(costMs, now() + SCORE_TTL_MS)
    }

    /** 播放中途出错的线路，短时间内排到最后 */
    fun markFailed(host: String) {
        scores[host] = Score(FAILED_COST_MS, now() + FAILED_TTL_MS)
    }

    fun isKnown(host: String): Boolean = valid(host) != null

    /** 已测的按耗时升序，没测过的排在其后，出错的垫底；同分保持接口给出的顺序 */
    fun sort(urls: List<String>): List<String> =
        urls.sortedBy { valid(hostOf(it))?.costMs ?: UNKNOWN_COST_MS }

    private fun valid(host: String): Score? = scores[host]?.takeIf { it.expiresAt > now() }

    companion object {
        private const val SCORE_TTL_MS = 10 * 60_000L
        private const val FAILED_TTL_MS = 2 * 60_000L
        private const val UNKNOWN_COST_MS = 1_000_000L
        private const val FAILED_COST_MS = Long.MAX_VALUE

        fun hostOf(url: String): String = url.substringAfter("://").substringBefore("/")
    }
}

/**
 * 实测选线。接口返回的主线路不一定最快（海外尤其明显，差距可达数倍），
 * 起播前让各镜像同时下载一小段，先完成的胜出，结果按域名缓存。
 */
object CdnSelector {
    private const val PROBE_BYTES = 256 * 1024
    private const val PROBE_BUDGET_MS = 800L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val scores = CdnScores()

    /**
     * 测试 [urls] 中尚无成绩的线路。任意一条完成即返回，不等慢的；
     * 其余的继续在后台跑完并记录成绩。
     */
    suspend fun probe(context: Context, urls: List<String>, userAgent: String?, referer: String?) {
        val candidates = urls.distinctBy { CdnScores.hostOf(it) }
        if (candidates.size < 2) return
        val pending = candidates.filterNot { scores.isKnown(CdnScores.hostOf(it)) }
        if (pending.isEmpty()) return

        val winner = CompletableDeferred<Unit>()
        val jobs = pending.map { url ->
            scope.launch {
                val host = CdnScores.hostOf(url)
                val cost = runCatching {
                    download(MediaNetwork.client(context), url, PROBE_BYTES, userAgent, referer)
                }.getOrNull()
                if (cost != null) {
                    scores.record(host, cost)
                    winner.complete(Unit)
                } else {
                    scores.markFailed(host)
                }
            }
        }
        // 全部失败时也要放行，交给播放器自己报错
        scope.launch {
            jobs.joinAll()
            winner.complete(Unit)
        }
        withTimeoutOrNull(PROBE_BUDGET_MS) { winner.await() }
    }

    /** 提前握手，让起播的第一个请求直接复用连接 */
    fun preconnect(context: Context, url: String, userAgent: String?, referer: String?) {
        scope.launch {
            runCatching { download(MediaNetwork.client(context), url, 1, userAgent, referer) }
        }
    }

    private fun download(
        client: OkHttpClient, url: String, bytes: Int, userAgent: String?, referer: String?
    ): Long {
        val request = Request.Builder().url(url)
            .header("Range", "bytes=0-${bytes - 1}")
            .apply {
                userAgent?.let { header("User-Agent", it) }
                referer?.let { header("Referer", it) }
            }
            .build()
        val startedAt = System.nanoTime()
        client.newCall(request).execute().use { response ->
            check(response.isSuccessful) { "HTTP ${response.code}" }
            val stream = response.body!!.byteStream()
            val buffer = ByteArray(16 * 1024)
            var received = 0
            // 个别节点忽略 Range 直接返回 200 整个文件，读够就停
            while (received < bytes) {
                val read = stream.read(buffer)
                if (read == -1) break
                received += read
            }
        }
        return (System.nanoTime() - startedAt) / 1_000_000
    }
}
