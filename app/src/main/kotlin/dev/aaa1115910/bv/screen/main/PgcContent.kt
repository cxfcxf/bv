package dev.aaa1115910.bv.screen.main

import dev.aaa1115910.bv.component.TabbedSection
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusRequester
import dev.aaa1115910.bv.component.PgcTopNavItem
import dev.aaa1115910.bv.screen.main.pgc.AnimeContent
import dev.aaa1115910.bv.screen.main.pgc.DocumentaryContent
import dev.aaa1115910.bv.screen.main.pgc.GuoChuangContent
import dev.aaa1115910.bv.screen.main.pgc.MovieContent
import dev.aaa1115910.bv.screen.main.pgc.TvContent
import dev.aaa1115910.bv.screen.main.pgc.VarietyContent
import dev.aaa1115910.bv.viewmodel.pgc.PgcAnimeViewModel
import dev.aaa1115910.bv.viewmodel.pgc.PgcDocumentaryViewModel
import dev.aaa1115910.bv.viewmodel.pgc.PgcGuoChuangViewModel
import dev.aaa1115910.bv.viewmodel.pgc.PgcMovieViewModel
import dev.aaa1115910.bv.viewmodel.pgc.PgcTvViewModel
import dev.aaa1115910.bv.viewmodel.pgc.PgcVarietyViewModel
import org.koin.androidx.compose.koinViewModel

@Composable
fun PgcContent(
    navFocusRequester: FocusRequester,
    pgcAnimeViewModel: PgcAnimeViewModel = koinViewModel(),
    pgcGuoChuangViewModel: PgcGuoChuangViewModel = koinViewModel(),
    pgcMovieViewModel: PgcMovieViewModel = koinViewModel(),
    pgcDocumentaryViewModel: PgcDocumentaryViewModel = koinViewModel(),
    pgcTvViewModel: PgcTvViewModel = koinViewModel(),
    pgcVarietyViewModel: PgcVarietyViewModel = koinViewModel()
) {
    val animeState = rememberLazyListState()
    val guoChuangState = rememberLazyListState()
    val movieState = rememberLazyListState()
    val documentaryState = rememberLazyListState()
    val tvState = rememberLazyListState()
    val varietyState = rememberLazyListState()

    var selectedTab by rememberSaveable { mutableStateOf(PgcTopNavItem.Anime) }

    TabbedSection(
        navFocusRequester = navFocusRequester,
        items = PgcTopNavItem.entries,
        selected = selectedTab,
        onSelectedChanged = { selectedTab = it },
        onReload = { tab ->
            when (tab) {
                PgcTopNavItem.Anime -> pgcAnimeViewModel.reloadAll()
                PgcTopNavItem.GuoChuang -> pgcGuoChuangViewModel.reloadAll()
                PgcTopNavItem.Movie -> pgcMovieViewModel.reloadAll()
                PgcTopNavItem.Documentary -> pgcDocumentaryViewModel.reloadAll()
                PgcTopNavItem.Tv -> pgcTvViewModel.reloadAll()
                PgcTopNavItem.Variety -> pgcVarietyViewModel.reloadAll()
            }
        }
    ) { tab ->
        when (tab) {
            PgcTopNavItem.Anime -> AnimeContent(lazyListState = animeState)
            PgcTopNavItem.GuoChuang -> GuoChuangContent(lazyListState = guoChuangState)
            PgcTopNavItem.Movie -> MovieContent(lazyListState = movieState)
            PgcTopNavItem.Documentary -> DocumentaryContent(lazyListState = documentaryState)
            PgcTopNavItem.Tv -> TvContent(lazyListState = tvState)
            PgcTopNavItem.Variety -> VarietyContent(lazyListState = varietyState)
        }
    }
}
