package dev.aaa1115910.bv.component

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type

/**
 * 顶部标签 + 内容的通用骨架，统一各分区的遥控器行为：
 * - 返回键：内容 -> 标签栏，再按才轮到外层处理
 * - 菜单键：刷新当前标签
 * - 切换标签时保留每个标签各自的滚动位置
 */
@Composable
fun <T : TopNavItem> TabbedSection(
    modifier: Modifier = Modifier,
    navFocusRequester: FocusRequester,
    items: List<T>,
    selected: T,
    onSelectedChanged: (T) -> Unit,
    onReload: (T) -> Unit,
    content: @Composable (T) -> Unit
) {
    val tabStates = rememberSaveableStateHolder()
    var contentFocused by remember { mutableStateOf(false) }

    BackHandler(contentFocused) { navFocusRequester.requestFocus() }

    Column(modifier = modifier.fillMaxSize()) {
        TopNav(
            modifier = Modifier.focusRequester(navFocusRequester),
            items = items,
            initialIndex = items.indexOf(selected),
            onSelectedChanged = {
                @Suppress("UNCHECKED_CAST")
                onSelectedChanged(it as T)
            },
            onClick = {
                @Suppress("UNCHECKED_CAST")
                onReload(it as T)
            }
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .onFocusChanged { contentFocused = it.hasFocus }
                .onPreviewKeyEvent {
                    if (it.key != Key.Menu) return@onPreviewKeyEvent false
                    if (it.type == KeyEventType.KeyUp) {
                        navFocusRequester.requestFocus()
                        onReload(selected)
                    }
                    true
                }
        ) {
            // 直接切换，不做交叉淡出：动画期间两屏内容会同时参与绘制
            tabStates.SaveableStateProvider(selected.stateKey) {
                content(selected)
            }
        }
    }
}
