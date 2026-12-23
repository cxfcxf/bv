package dev.aaa1115910.bv.screen.main

import dev.aaa1115910.bv.component.TabbedSection
import androidx.compose.runtime.saveable.rememberSaveable
import android.util.Log
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalContext
import dev.aaa1115910.bv.activities.video.UpInfoActivity
import dev.aaa1115910.bv.activities.video.VideoInfoActivity
import dev.aaa1115910.bv.component.UgcTopNavItem
import dev.aaa1115910.bv.screen.main.ugc.UgcRegionScaffold
import dev.aaa1115910.bv.screen.main.ugc.UgcScaffoldState
import dev.aaa1115910.bv.ui.effect.UiEffect
import dev.aaa1115910.bv.util.toast
import dev.aaa1115910.bv.viewmodel.ugc.UgcViewModel
import dev.aaa1115910.bv.viewmodel.user.ToViewViewModel
import org.koin.androidx.compose.koinViewModel

@Composable
fun UgcContent(
    navFocusRequester: FocusRequester,
    ugcViewModel: UgcViewModel = koinViewModel(),
    toViewViewModel: ToViewViewModel = koinViewModel(),
) {
    val context = LocalContext.current

    var selectedTab by rememberSaveable { mutableStateOf(UgcTopNavItem.Douga) }
    val ugcTopNavItems = UgcTopNavItem.entries

    LaunchedEffect(Unit) {
        toViewViewModel.uiEvent.collect { event ->
            when (event) {
                is UiEffect.ShowToast -> {
                    event.message.toast(context)
                }
            }
        }
    }

    TabbedSection(
        navFocusRequester = navFocusRequester,
        items = ugcTopNavItems,
        selected = selectedTab,
        onSelectedChanged = { selectedTab = it },
        onReload = { ugcViewModel.reloadAll(it) }
    ) { screen ->
        val range = (screen.ordinal)..minOf(screen.ordinal + 2, ugcTopNavItems.size - 1)
        for (i in range) {
            val item = ugcTopNavItems[i]
            if (item !in ugcViewModel.ugcScaffoldStateMap) {
                Log.d("UgcContent", "rememberUgcScaffoldState: $item")
                ugcViewModel.addUgcScaffoldState(
                    item, UgcScaffoldState(
                        lazyGridState = rememberLazyGridState(),
                        ugcType = item.ugcTypeV2
                    )
                )
            }
        }

        UgcRegionScaffold(
            state = ugcViewModel.ugcScaffoldStateMap[screen]!!,
            onLoadMore = { ugcViewModel.loadMoreData(screen) },
            onAddWatchLater = { aid ->
                toViewViewModel.addToView(aid)
            },
            onGoToDetailPage = { aid ->
                VideoInfoActivity.actionStart(
                    context = context,
                    fromController = true,
                    aid = aid
                )
            },
            onGoToUpPage = { mid, upName ->
                UpInfoActivity.actionStart(context, mid, upName)
            }
        )
    }
}
