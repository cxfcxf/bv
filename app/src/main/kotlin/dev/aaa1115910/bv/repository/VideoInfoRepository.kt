package dev.aaa1115910.bv.repository

import dev.aaa1115910.biliapi.entity.ApiType
import dev.aaa1115910.biliapi.entity.video.RelatedVideo
import dev.aaa1115910.biliapi.repositories.VideoDetailRepository
import dev.aaa1115910.bv.entity.VideoListItem
import dev.aaa1115910.bv.entity.carddata.VideoCardData
import dev.aaa1115910.bv.util.formatHourMinSec
import dev.aaa1115910.bv.util.toWanString
import dev.aaa1115910.bv.viewmodel.video.VideoDetailState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.koin.core.annotation.Single

@Single
class VideoInfoRepository(
    private val videoDetailRepository: VideoDetailRepository,
    private val playDataRepository: PlayDataRepository
) {
    private val _videoList = MutableStateFlow<List<VideoListItem>>(emptyList())
    private val _videoDetailState = MutableStateFlow<VideoDetailState?>(null)

    val videoList = _videoList.asStateFlow()
    val videoDetailState = _videoDetailState.asStateFlow()

    /**
     * 补齐合集内视频的分P。只补当前这集和下一集：播放下一集最多用到这两条，
     * 而合集动辄几十集，逐个拉取既慢又容易触发风控。
     */
    suspend fun updateUgcPages(currentAid: Long, preferApiType: ApiType = ApiType.Web) {
        val snapshot = _videoList.value
        val currentIndex = snapshot.indexOfFirst { it.aid == currentAid }
        if (currentIndex == -1) return

        val targetAids = listOfNotNull(
            snapshot.getOrNull(currentIndex),
            snapshot.getOrNull(currentIndex + 1)
        ).filter { it.ugcPages == null }
            .map { it.aid }
            .toSet()
        if (targetAids.isEmpty()) return

        val fetched = targetAids.associateWith { aid ->
            runCatching {
                videoDetailRepository.getUgcPages(aid = aid, preferApiType = preferApiType)
            }.getOrDefault(emptyList())
        }

        _videoList.update { oldList ->
            oldList.map { item ->
                val pages = fetched[item.aid]
                if (pages != null && pages.size > 1) item.copy(ugcPages = pages) else item
            }
        }
    }

    /** @param prefetchPlayData 顺带预取播放地址，用于打开详情页时 */
    suspend fun loadVideoDetail(
        aid: Long,
        preferApiType: ApiType,
        prefetchPlayData: Boolean = false
    ) {
        val videoDetail = videoDetailRepository.getVideoDetail(
            aid = aid,
            preferApiType = preferApiType,
            onCidResolved = { cid ->
                if (prefetchPlayData) playDataRepository.prefetch(PlayDataRequest(aid, cid))
            }
        )
        // 多 P 视频上次可能停在别的分P，那才是最可能要播放的
        val resumeCid = videoDetail.history.lastPlayedCid.takeIf { it != 0L } ?: videoDetail.cid
        if (prefetchPlayData && !videoDetail.redirectToEp) {
            playDataRepository.prefetch(PlayDataRequest(aid, resumeCid))
        }

        val videoDetailState = VideoDetailState(
            aid = videoDetail.aid,
            bvid = videoDetail.bvid,
            epid = videoDetail.epid,
            title = videoDetail.title,
            lastPlayedCid = videoDetail.history.lastPlayedCid,
            lastPlayedTime = videoDetail.history.progress,
            isLiked = videoDetail.userActions.like,
            isCoined = videoDetail.userActions.coin,
            isFavorite = videoDetail.userActions.favorite,
            cid = videoDetail.cid,
            cover = videoDetail.cover,
            publishDate = videoDetail.publishDate,
            stat = videoDetail.stat,
            author = videoDetail.author,
            tags = videoDetail.tags,
            isUpowerExclusive = videoDetail.isUpowerExclusive,
            redirectToEp = videoDetail.redirectToEp,
            argueTip = videoDetail.argueTip,
            description = videoDetail.description,
            pages = videoDetail.pages,
            relatedVideos = mapToVideoCardData(videoDetail.relatedVideos),
            ugcSeason = videoDetail.ugcSeason,
        )

        _videoDetailState.update { videoDetailState }
    }

    fun updateVideoList(videoListItem: List<VideoListItem>) {
        _videoList.update { videoListItem }
    }

    fun updateHistory(progress: Int, lastPlayedCid: Long) {
        _videoDetailState.update { it?.copy(lastPlayedCid = lastPlayedCid, lastPlayedTime = progress) }
    }

    fun reset(){
        _videoList.update { emptyList() }
        _videoDetailState.update { null }
    }

    private fun mapToVideoCardData(relatedVideos:List<RelatedVideo>): List<VideoCardData> {
        val relateVideoCardDataList = relatedVideos.map {
            VideoCardData(
                avid = it.aid,
                cid = it.cid,
                title = it.title,
                cover = it.cover,
                upName = it.author?.name ?: "",
                upMid = it.author?.mid,
                timeString = (it.duration * 1000L).formatHourMinSec(),
                playString = it.view.toWanString(),
                danmakuString = it.danmaku.toWanString(),
                jumpToSeason = it.jumpToSeason,
                epId = it.epid,
            )
        }

        return relateVideoCardDataList
    }
}