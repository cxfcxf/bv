package dev.aaa1115910.bv.viewmodel.home

import kotlinx.coroutines.launch
import kotlinx.coroutines.isActive
import kotlinx.coroutines.Job
import kotlinx.coroutines.CancellationException
import androidx.lifecycle.viewModelScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import dev.aaa1115910.biliapi.entity.rank.PopularVideoPage
import dev.aaa1115910.biliapi.entity.ugc.UgcItem
import dev.aaa1115910.biliapi.repositories.RecommendVideoRepository
import dev.aaa1115910.bv.BVApp
import dev.aaa1115910.bv.util.Prefs
import dev.aaa1115910.bv.util.addAllDistinctWithMainContext
import dev.aaa1115910.bv.util.fError
import dev.aaa1115910.bv.util.fInfo
import dev.aaa1115910.bv.util.toast
import io.github.oshai.kotlinlogging.KotlinLogging
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.koin.android.annotation.KoinViewModel

@KoinViewModel
class PopularViewModel(
    private val recommendVideoRepository: RecommendVideoRepository
) : ViewModel() {
    private val logger = KotlinLogging.logger {}
    val popularVideoList = mutableStateListOf<UgcItem>()

    private var nextPage = PopularVideoPage()
    var refreshing by mutableStateOf(false)
    var loading by mutableStateOf(false)
        private set

    private var loadJob: Job? = null

    /**
     * 加载下一页，需在主线程调用。
     *
     * 在 viewModelScope 里执行：离开页面不会中断加载，
     * 否则请求被取消后 loading 会一直停在 true，列表再也不会翻页
     */
    fun loadMore() {
        if (loading) return
        loading = true
        loadJob = viewModelScope.launch(Dispatchers.IO) {
            try {
                loadPage()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logger.fError { "Load popular video list failed: ${e.stackTraceToString()}" }
                withContext(Dispatchers.Main) {
                    "加载热门视频失败: ${e.localizedMessage}".toast(BVApp.context)
                }
            } finally {
                // 被 clearData 取消时由它负责复位，此时可能已经有新的加载在跑
                if (isActive) loading = false
            }
        }
    }

    private suspend fun loadPage() {
        logger.fInfo { "Load more popular videos" }
        val data = recommendVideoRepository.getPopularVideos(
            page = nextPage,
            preferApiType = Prefs.apiType
        )
        withContext(Dispatchers.Main) {
            popularVideoList.addAllDistinctWithMainContext(data.list) { it.aid }
            nextPage = data.nextPage
        }
    }

    fun clearData() {
        loadJob?.cancel()
        popularVideoList.clear()
        resetPage()
        loading = false
    }

    fun resetPage() {
        nextPage = PopularVideoPage()
        refreshing = true
    }
}