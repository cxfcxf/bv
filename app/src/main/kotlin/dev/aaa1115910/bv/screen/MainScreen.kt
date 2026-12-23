package dev.aaa1115910.bv.screen

import dev.aaa1115910.bv.screen.main.LeftNaviWidth
import androidx.tv.material3.MaterialTheme
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.focusRequester
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.focusGroup
import android.app.Activity
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.aaa1115910.bv.R
import dev.aaa1115910.bv.activities.settings.SettingsActivity
import dev.aaa1115910.bv.activities.user.FollowActivity
import dev.aaa1115910.bv.activities.user.LoginActivity
import dev.aaa1115910.bv.activities.user.UserSwitchActivity
import dev.aaa1115910.bv.component.UserPanel
import dev.aaa1115910.bv.screen.main.HomeContent
import dev.aaa1115910.bv.screen.main.LeftNaviContent
import dev.aaa1115910.bv.screen.main.LeftNaviItem
import dev.aaa1115910.bv.screen.main.LiveContent
import dev.aaa1115910.bv.screen.main.PersonalContent
import dev.aaa1115910.bv.screen.main.PgcContent
import dev.aaa1115910.bv.screen.main.UgcContent
import dev.aaa1115910.bv.screen.search.SearchInputScreen
import dev.aaa1115910.bv.util.Prefs
import dev.aaa1115910.bv.util.fException
import dev.aaa1115910.bv.util.fInfo
import dev.aaa1115910.bv.util.toast
import dev.aaa1115910.bv.viewmodel.UserViewModel
import io.github.oshai.kotlinlogging.KotlinLogging
import org.koin.androidx.compose.koinViewModel

@Composable
fun MainScreen(
    modifier: Modifier = Modifier,
    userViewModel: UserViewModel = koinViewModel()
) {
    val context = LocalContext.current
    val logger = KotlinLogging.logger("MainScreen")
    var showUserPanel by remember { mutableStateOf(false) }
    var lastPressBack: Long by remember { mutableLongStateOf(0L) }
    val startItem = remember { Prefs.homeLeftNaviItem }
    var selectedDrawerItem by rememberSaveable { mutableStateOf(startItem) }
    // 每个分区各自保留标签和滚动位置，切走再切回来不会从头开始
    val sectionStates = rememberSaveableStateHolder()
    val contentFocusRequester = remember { FocusRequester() }
    // 从侧栏或返回键切换分区后，把焦点交给新分区的标签栏
    var pendingFocusItem: LeftNaviItem? by remember { mutableStateOf(null) }

    val personalFocusRequester = remember { FocusRequester() }
    val mainFocusRequester = remember { FocusRequester() }
    val ugcFocusRequester = remember { FocusRequester() }
    val pgcFocusRequester = remember { FocusRequester() }
    val searchFocusRequester = remember { FocusRequester() }
    val liveFocusRequester = remember { FocusRequester() }

    val handleBack = {
        val currentTime = System.currentTimeMillis()
        if (currentTime - lastPressBack < 1000 * 3) {
            logger.fInfo { "Exiting bug video" }
            (context as Activity).finish()
        } else {
            lastPressBack = currentTime
            R.string.home_press_back_again_to_exit.toast(context)
        }
    }

    val requestSectionTop: () -> Unit = {
        when (selectedDrawerItem) {
            LeftNaviItem.Home -> mainFocusRequester.requestFocus()
            LeftNaviItem.UGC -> ugcFocusRequester.requestFocus()
            LeftNaviItem.PGC -> pgcFocusRequester.requestFocus()
            LeftNaviItem.Search -> searchFocusRequester.requestFocus()
            LeftNaviItem.Personal -> personalFocusRequester.requestFocus()
            LeftNaviItem.Live -> liveFocusRequester.requestFocus()
            else -> {}
        }
    }

    // 从侧栏进入内容区时，内容区的 focusRestorer 会把第一次请求改到上次的卡片上；
    // 焦点进到内容区以后不再拦截，所以第二次请求才会真正落到标签栏
    val focusSectionTop: () -> Unit = {
        requestSectionTop()
        requestSectionTop()
    }

    LaunchedEffect(Unit) {
        runCatching {
            focusSectionTop()
        }.onFailure {
            logger.fException(it) { "request default focus requester failed" }
        }
    }

    LaunchedEffect(pendingFocusItem) {
        if (pendingFocusItem == null) return@LaunchedEffect
        withFrameNanos { }
        runCatching { focusSectionTop() }
        pendingFocusItem = null
    }

    fun switchTo(item: LeftNaviItem) {
        selectedDrawerItem = item
        pendingFocusItem = item
    }

    // 内容区自己先处理返回键（列表 -> 标签栏），到这里时先回起始分区，再提示退出
    BackHandler {
        if (selectedDrawerItem != startItem) switchTo(startItem) else handleBack()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = LeftNaviWidth)
                .focusRequester(contentFocusRequester)
                .focusRestorer()
                .focusGroup()
        ) {
            sectionStates.SaveableStateProvider(selectedDrawerItem.name) {
                when (selectedDrawerItem) {
                    LeftNaviItem.Search -> SearchInputScreen(defaultFocusRequester = searchFocusRequester)
                    LeftNaviItem.Personal -> PersonalContent(navFocusRequester = personalFocusRequester)
                    LeftNaviItem.Home -> HomeContent(navFocusRequester = mainFocusRequester)
                    LeftNaviItem.UGC -> UgcContent(navFocusRequester = ugcFocusRequester)
                    LeftNaviItem.PGC -> PgcContent(navFocusRequester = pgcFocusRequester)
                    LeftNaviItem.Live -> LiveContent(navFocusRequester = liveFocusRequester)
                    else -> {}
                }
            }
        }

        LeftNaviContent(
            isLogin = userViewModel.isLogin,
            avatar = userViewModel.face,
            selectedItem = selectedDrawerItem,
            onLeftNaviItemChanged = ::switchTo,
            onOpenSettings = {
                context.startActivity(Intent(context, SettingsActivity::class.java))
            },
            onFocusToTabs = focusSectionTop,
            onFocusToContent = { contentFocusRequester.requestFocus() },
            onShowUserPanel = { showUserPanel = true },
            onLogin = {
                context.startActivity(Intent(context, LoginActivity::class.java))
            }
        )

        if (showUserPanel) {
            BackHandler { showUserPanel = false }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.6f))
            ) {
                UserPanel(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(12.dp),
                    username = userViewModel.username,
                    face = userViewModel.face,
                    level = userViewModel.responseData?.level ?: 0,
                    currentExp = userViewModel.responseData?.levelExp?.currentExp ?: 0,
                    nextLevelExp = with(userViewModel.responseData?.levelExp?.nextExp) {
                        if (this == null) {
                            1
                        } else if (this <= 0) {
                            userViewModel.responseData?.levelExp?.currentExp ?: 1
                        } else {
                            (userViewModel.responseData?.levelExp?.currentExp ?: 1)
                            +(userViewModel.responseData?.levelExp?.nextExp ?: 0)
                        }
                    },
                    onHide = { showUserPanel = false },
                    onGoUserSwitch = {
                        context.startActivity(Intent(context, UserSwitchActivity::class.java))
                    },
                    onGoFollowingUp = {
                        context.startActivity(Intent(context, FollowActivity::class.java))
                    },
                )
            }
        }
    }
}
