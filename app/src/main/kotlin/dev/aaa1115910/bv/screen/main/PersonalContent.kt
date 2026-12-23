package dev.aaa1115910.bv.screen.main

import dev.aaa1115910.bv.component.TabbedSection
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusRequester
import dev.aaa1115910.bv.component.PersonalTopNavItem
import dev.aaa1115910.bv.screen.user.FavoriteScreen
import dev.aaa1115910.bv.screen.user.FollowingSeasonScreen
import dev.aaa1115910.bv.screen.user.HistoryScreen
import dev.aaa1115910.bv.screen.user.ToViewScreen
import dev.aaa1115910.bv.util.Prefs
import dev.aaa1115910.bv.viewmodel.user.FavoriteViewModel
import dev.aaa1115910.bv.viewmodel.user.FollowingSeasonViewModel
import dev.aaa1115910.bv.viewmodel.user.HistoryViewModel
import dev.aaa1115910.bv.viewmodel.user.ToViewViewModel
import org.koin.androidx.compose.koinViewModel

@Composable
fun PersonalContent(
    navFocusRequester: FocusRequester,
    favouriteViewModel: FavoriteViewModel = koinViewModel(),
    historyViewModel: HistoryViewModel = koinViewModel(),
    toViewViewModel: ToViewViewModel = koinViewModel(),
    followingSeasonViewModel: FollowingSeasonViewModel = koinViewModel()
) {
    val firstTab = remember { Prefs.firstPersonalTopNavItem }
    var selectedTab by rememberSaveable { mutableStateOf(firstTab) }

    val getReorderedItems: (PersonalTopNavItem) -> List<PersonalTopNavItem> = { item ->
        val allItems = PersonalTopNavItem.entries
        val startIndex = allItems.indexOf(item)
        if (startIndex == -1) emptyList()
        else allItems.drop(startIndex) + allItems.take(startIndex)
    }
    val reorderedItems = remember {
        getReorderedItems(firstTab)
    }

    fun refreshPageData(nav: PersonalTopNavItem) {
        when (nav) {
            PersonalTopNavItem.ToView -> {
                toViewViewModel.clearData()
                toViewViewModel.update()
            }

            PersonalTopNavItem.History -> {
                historyViewModel.clearData()
                historyViewModel.update()
            }

            PersonalTopNavItem.Favorite -> {
                favouriteViewModel.clearData()
                favouriteViewModel.updateFoldersInfo()
                favouriteViewModel.updateFolderItems(force = true)
            }

            PersonalTopNavItem.FollowingSeason -> {
                followingSeasonViewModel.clearData()
                followingSeasonViewModel.loadMore()
            }
        }
    }

    LaunchedEffect(Unit) {
        // 历史和稍后再看会随观看变化，每次进入都取最新的
        refreshPageData(PersonalTopNavItem.History)
        refreshPageData(PersonalTopNavItem.ToView)
        // 收藏和追番保留已加载的内容，否则每次切回来都会多加载一页
        if (favouriteViewModel.favorites.isEmpty()) favouriteViewModel.updateFolderItems()
        if (followingSeasonViewModel.followingSeasons.isEmpty()) followingSeasonViewModel.loadMore()
    }

    TabbedSection(
        navFocusRequester = navFocusRequester,
        items = reorderedItems,
        selected = selectedTab,
        onSelectedChanged = { selectedTab = it },
        onReload = ::refreshPageData
    ) { tab ->
        when (tab) {
            PersonalTopNavItem.ToView -> ToViewScreen()
            PersonalTopNavItem.History -> HistoryScreen()
            PersonalTopNavItem.Favorite -> FavoriteScreen()
            PersonalTopNavItem.FollowingSeason -> FollowingSeasonScreen()
        }
    }
}
