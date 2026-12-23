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
import dev.aaa1115910.biliapi.entity.home.RecommendPage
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
class RecommendViewModel(
    private val recommendVideoRepository: RecommendVideoRepository
) : ViewModel() {
    private val logger = KotlinLogging.logger {}
    val recommendVideoList = mutableStateListOf<UgcItem>()

    private var nextPage = RecommendPage()
    var refreshing by mutableStateOf(true)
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
                // 首次加载时一页可能不够铺满屏幕，最多连续取 3 页
                val pages = if (recommendVideoList.isEmpty()) 3 else 1
                for (page in 1..pages) {
                    loadPage()
                    if (recommendVideoList.size >= 24) break
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logger.fError { "Load recommend video list failed: ${e.stackTraceToString()}" }
                withContext(Dispatchers.Main) {
                    "加载推荐视频失败: ${e.localizedMessage}".toast(BVApp.context)
                }
            } finally {
                // 被 clearData 取消时由它负责复位，此时可能已经有新的加载在跑
                if (isActive) loading = false
            }
        }
    }

    private suspend fun loadPage() {
        logger.fInfo { "Load more recommend videos" }
        val data = recommendVideoRepository.getRecommendVideos(
            page = nextPage,
            preferApiType = Prefs.apiType
        )
        withContext(Dispatchers.Main) {
            recommendVideoList.addAllDistinctWithMainContext(data.items) { it.aid }
            nextPage = data.nextPage
        }
    }

    fun clearData() {
        loadJob?.cancel()
        recommendVideoList.clear()
        resetPage()
        loading = false
    }

    fun resetPage() {
        nextPage = RecommendPage()
        refreshing = true
    }
}