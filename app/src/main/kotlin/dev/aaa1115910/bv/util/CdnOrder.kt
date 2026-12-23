package dev.aaa1115910.bv.util

import dev.aaa1115910.bv.player.CdnScores

private val ipHost = Regex("""\d{1,3}(\.\d{1,3}){3}(:\d{1,5})?""")

/** mcdn / szbdyd / 裸 IP 都是 PCDN 节点，质量不稳定 */
internal fun isOfficialCdn(url: String): Boolean {
    val host = CdnScores.hostOf(url)
    return !host.contains(".mcdn.bilivideo.") &&
        !host.contains(".szbdyd.com") &&
        !ipHost.matches(host)
}

/**
 * 决定镜像的使用顺序，靠前的先用，其余作为故障转移。
 *
 * 用户指定的线路 > 官方线路（若开启）> 实测更快的线路。
 * 只调整顺序不剔除，保证任何情况下都还有备用线路。
 */
internal fun orderCdnUrls(
    urls: List<String>,
    preferredKeyword: String?,
    preferOfficial: Boolean,
    scores: CdnScores
): List<String> = scores.sort(urls.distinct()).sortedWith(
    compareBy(
        { preferredKeyword == null || !it.contains(preferredKeyword) },
        { preferOfficial && !isOfficialCdn(it) }
    )
)
