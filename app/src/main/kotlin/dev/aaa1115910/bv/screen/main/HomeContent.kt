package dev.aaa1115910.bv.screen.main

import dev.aaa1115910.bv.component.TabbedSection
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusRequester
import dev.aaa1115910.bv.component.HomeTopNavItem
import dev.aaa1115910.bv.screen.main.home.DynamicsScreen
import dev.aaa1115910.bv.screen.main.home.PopularScreen
import dev.aaa1115910.bv.screen.main.home.RecommendScreen
import dev.aaa1115910.bv.util.Prefs
import dev.aaa1115910.bv.util.fInfo
import dev.aaa1115910.bv.viewmodel.UserViewModel
import dev.aaa1115910.bv.viewmodel.home.DynamicViewModel
import dev.aaa1115910.bv.viewmodel.home.PopularViewModel
import dev.aaa1115910.bv.viewmodel.home.RecommendViewModel
import io.github.oshai.kotlinlogging.KotlinLogging
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.koin.androidx.compose.koinViewModel

@Composable
fun HomeContent(
    navFocusRequester: FocusRequester,
    recommendViewModel: RecommendViewModel = koinViewModel(),
    popularViewModel: PopularViewModel = koinViewModel(),
    dynamicViewModel: DynamicViewModel = koinViewModel(),
    userViewModel: UserViewModel = koinViewModel()
) {
    val scope = rememberCoroutineScope()
    val logger = KotlinLogging.logger("HomeContent")

    val firstTab = remember { Prefs.firstHomeTopNavItem }
    var selectedTab by rememberSaveable { mutableStateOf(firstTab) }

    val getReorderedItems: (HomeTopNavItem) -> List<HomeTopNavItem> = { item ->
        val allItems = HomeTopNavItem.entries
        val startIndex = allItems.indexOf(item)
        if (startIndex == -1) emptyList()
        else allItems.drop(startIndex) + allItems.take(startIndex)
    }
    val reorderedItems = remember {
        getReorderedItems(firstTab)
    }

    // 首次进入时加载；从其他分区切回来时保留已有列表和位置
    LaunchedEffect(Unit) {
        if (recommendViewModel.recommendVideoList.isEmpty()) recommendViewModel.loadMore()
        if (popularViewModel.popularVideoList.isEmpty()) popularViewModel.loadMore()
        if (dynamicViewModel.dynamicList.isEmpty()) dynamicViewModel.loadMore()
        scope.launch(Dispatchers.IO) {
            userViewModel.updateUserInfo()
        }
    }

    //监听登录变化
    LaunchedEffect(userViewModel.isLogin) {
        if (userViewModel.isLogin) {
            //login
            userViewModel.updateUserInfo()
        } else {
            //logout
            userViewModel.clearUserInfo()
        }
    }

    fun reload(tab: HomeTopNavItem) {
        logger.fInfo { "reload $tab" }
        when (tab) {
            HomeTopNavItem.Recommend -> {
                recommendViewModel.clearData()
                recommendViewModel.loadMore()
            }

            HomeTopNavItem.Popular -> {
                popularViewModel.clearData()
                popularViewModel.loadMore()
            }

            HomeTopNavItem.Dynamics -> {
                dynamicViewModel.clearData()
                dynamicViewModel.loadMore()
            }
        }
    }

    TabbedSection(
        navFocusRequester = navFocusRequester,
        items = reorderedItems,
        selected = selectedTab,
        onSelectedChanged = { tab ->
            selectedTab = tab
            if (tab == HomeTopNavItem.Dynamics && !dynamicViewModel.loading &&
                dynamicViewModel.isLogin && dynamicViewModel.dynamicList.isEmpty()
            ) {
                dynamicViewModel.loadMore()
            }
        },
        onReload = ::reload
    ) { tab ->
        when (tab) {
            HomeTopNavItem.Recommend -> RecommendScreen()
            HomeTopNavItem.Popular -> PopularScreen()
            HomeTopNavItem.Dynamics -> DynamicsScreen()
        }
    }
}
