package dev.aaa1115910.bv.screen.main

import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.Key
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.OndemandVideo
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme

import coil.compose.AsyncImage
import dev.aaa1115910.bv.ui.theme.BVTheme
import dev.aaa1115910.bv.util.isKeyDown
import dev.aaa1115910.bv.ui.theme.LocalFocusColor

/** 侧栏宽度，内容区据此留出左边距 */
val LeftNaviWidth = 48.dp

/**
 * 左侧导航栏。只显示图标，宽度固定，获得焦点时也不展开。
 * 左右键都按高度对应：标签栏 <-> 头像，列表 <-> 旁边的图标。
 * 列表自己会记住上次停留的卡片
 */
@Composable
fun LeftNaviContent(
    modifier: Modifier = Modifier,
    isLogin: Boolean = false,
    avatar: String = "",
    selectedItem: LeftNaviItem,
    onLeftNaviItemChanged: (LeftNaviItem) -> Unit,
    onOpenSettings: () -> Unit,
    onShowUserPanel: () -> Unit,
    onFocusToTabs: () -> Unit,
    onLogin: () -> Unit
) {
    val focusManager = LocalFocusManager.current
    var avatarFocused by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxHeight()
            .width(LeftNaviWidth)
            .background(sidebarColor)
            .focusGroup()
            .onPreviewKeyEvent { keyEvent ->
                when (keyEvent.key) {
                    Key.DirectionRight -> {
                        if (keyEvent.isKeyDown()) {
                            // 旁边没有可聚焦的内容（如列表还在加载）时也去标签栏
                            if (avatarFocused || !focusManager.moveFocus(FocusDirection.Right)) {
                                onFocusToTabs()
                            }
                        }
                        true
                    }

                    Key.DirectionLeft -> true
                    else -> false
                }
            }
            .padding(horizontal = 4.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        NavEntry(
            modifier = Modifier.onFocusChanged { avatarFocused = it.hasFocus },
            icon = if (!isLogin) Icons.Default.AccountCircle else null,
            avatarUrl = if (isLogin) avatar else null,
            label = if (isLogin) "我" else "登录",
            isSelected = false,
            onClick = { if (isLogin) onShowUserPanel() else onLogin() }
        )

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically)
        ) {
            LeftNaviItem.entries.forEach { item ->
                NavEntry(
                    icon = item.displayIcon,
                    label = item.displayName,
                    isSelected = item == selectedItem,
                    onClick = { onLeftNaviItemChanged(item) }
                )
            }
        }

        NavEntry(
            icon = Icons.Default.Settings,
            label = "设置",
            isSelected = false,
            onClick = onOpenSettings
        )
    }
}

private val sidebarColor = Color(0xFF2F2F32)

@Composable
private fun NavEntry(
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    avatarUrl: String? = null,
    label: String,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    val focusColor = LocalFocusColor.current
    val contentColor = when {
        isFocused -> MaterialTheme.colorScheme.inverseOnSurface
        isSelected -> focusColor
        else -> Color.White.copy(alpha = 0.8f)
    }

    Box(
        modifier = modifier
            .size(40.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (isFocused) focusColor else Color.Transparent)
            .onFocusChanged { isFocused = it.hasFocus }
            .selectionIndicator(if (isSelected && !isFocused) focusColor else Color.Transparent)
            .clickable(interactionSource = null, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        if (avatarUrl != null) {
            AsyncImage(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape),
                model = avatarUrl,
                contentDescription = label,
                contentScale = ContentScale.FillBounds
            )
        } else if (icon != null) {
            Icon(
                modifier = Modifier.size(24.dp),
                imageVector = icon,
                contentDescription = label,
                tint = contentColor
            )
        }
    }
}

enum class LeftNaviItem(
    val displayIcon: ImageVector,
    val displayName: String
) {
    Search(displayIcon = Icons.Default.Search, displayName = "搜索"),
    Personal(displayIcon = Icons.Default.Person, displayName = "个人"),
    Home(displayIcon = Icons.Default.Home, displayName = "主页"),
    UGC(displayIcon = Icons.Default.OndemandVideo, displayName = "分区"),
    PGC(displayIcon = Icons.Default.Movie, displayName = "影视"),
    Live(displayIcon = Icons.Default.Sensors, displayName = "直播"),
}

fun Modifier.selectionIndicator(color: Color): Modifier {
    return this.drawBehind {
        val strokeWidth = 4.dp.toPx()
        drawRect(
            color = color,
            topLeft = Offset.Zero,
            size = Size(width = strokeWidth, height = size.height)
        )
    }
}

@Preview(device = "id:tv_1080p")
@Composable
private fun LeftNaviContentPreview() {
    BVTheme {
        LeftNaviContent(
            selectedItem = LeftNaviItem.Home,
            onLeftNaviItemChanged = {},
            onOpenSettings = {},
            onShowUserPanel = {},
            onFocusToTabs = {},
            onLogin = {},
        )
    }
}
