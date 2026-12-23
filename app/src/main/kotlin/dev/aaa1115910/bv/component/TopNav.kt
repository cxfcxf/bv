package dev.aaa1115910.bv.component

import kotlinx.coroutines.launch
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import dev.aaa1115910.biliapi.entity.pgc.PgcType
import dev.aaa1115910.biliapi.entity.ugc.UgcTypeV2
import dev.aaa1115910.bv.BVApp
import dev.aaa1115910.bv.ui.theme.LocalFocusColor
import dev.aaa1115910.bv.util.getDisplayName
import kotlinx.coroutines.delay
import java.util.Calendar
import java.util.Locale

private const val TAB_SETTLE_MS = 150L

/** 顶部标签栏。高度固定、没有动画，焦点进出时下方的列表不需要重新布局 */
@Composable
fun TopNav(
    modifier: Modifier = Modifier,
    items: List<TopNavItem>,
    initialIndex: Int = 0,
    onSelectedChanged: (TopNavItem) -> Unit = {},
    onClick: (TopNavItem) -> Unit = {}
) {
    val selectedRequester = remember { FocusRequester() }
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val currentOnSelectedChanged by rememberUpdatedState(onSelectedChanged)
    var selectedTabIndex by remember { mutableIntStateOf(initialIndex.coerceAtLeast(0)) }
    // 内容真正切换到的标签。快速划过一排标签时只加载最后停下的那个
    var committedIndex by remember { mutableIntStateOf(selectedTabIndex) }

    fun commit() {
        if (committedIndex == selectedTabIndex) return
        committedIndex = selectedTabIndex
        items.getOrNull(selectedTabIndex)?.let { currentOnSelectedChanged(it) }
    }

    LaunchedEffect(selectedTabIndex) {
        delay(TAB_SETTLE_MS)
        commit()
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 24.dp, end = 30.dp, top = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = modifier
                .weight(1f)
                .onPreviewKeyEvent {
                    val pending = committedIndex != selectedTabIndex
                    if (pending && it.type == KeyEventType.KeyDown && it.key == Key.DirectionDown) {
                        // 还没切换完就按下：先切过去，等新内容就位再移动焦点，
                        // 否则焦点会落到即将消失的旧列表上
                        commit()
                        scope.launch {
                            repeat(2) { withFrameNanos { } }
                            focusManager.moveFocus(FocusDirection.Down)
                        }
                        true
                    } else false
                }
                .focusRestorer(selectedRequester)
                .focusGroup()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            items.forEachIndexed { index, tab ->
                val selected = index == selectedTabIndex
                NavItemTab(
                    modifier = Modifier.ifElse(
                        selected,
                        Modifier.focusRequester(selectedRequester)
                    ),
                    topNavItem = tab,
                    selected = selected,
                    onFocus = { selectedTabIndex = index },
                    onClick = { onClick(tab) }
                )
            }
        }
        NavClock(modifier = Modifier.padding(start = 24.dp))
    }
}

@Composable
private fun NavItemTab(
    modifier: Modifier = Modifier,
    topNavItem: TopNavItem,
    selected: Boolean,
    onClick: () -> Unit,
    onFocus: () -> Unit
) {
    val context = LocalContext.current
    val focusColor = LocalFocusColor.current
    var focused by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .onFocusChanged {
                if (it.isFocused && !focused) onFocus()
                focused = it.isFocused
            }
            .clip(RoundedCornerShape(8.dp))
            .drawBehind {
                when {
                    focused -> drawRect(focusColor)
                    // 焦点在内容里时，用下划线标出当前所在的标签
                    selected -> {
                        val lineWidth = 20.dp.toPx()
                        val lineHeight = 3.dp.toPx()
                        drawRoundRect(
                            color = focusColor,
                            topLeft = Offset((size.width - lineWidth) / 2, size.height - lineHeight),
                            size = Size(lineWidth, lineHeight),
                            cornerRadius = CornerRadius(lineHeight / 2)
                        )
                    }
                }
            }
            .clickable(interactionSource = null, indication = null, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 7.dp)
    ) {
        Text(
            text = topNavItem.getDisplayName(context),
            color = when {
                focused -> MaterialTheme.colorScheme.inverseOnSurface
                selected -> Color.White
                else -> Color.White.copy(alpha = 0.55f)
            },
            style = MaterialTheme.typography.titleMedium,
            fontWeight = if (focused || selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1
        )
    }
}

@Composable
private fun NavClock(modifier: Modifier = Modifier) {
    var time by remember { mutableStateOf(currentClockText()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000 - System.currentTimeMillis() % 60_000)
            time = currentClockText()
        }
    }
    Text(
        modifier = modifier,
        text = time,
        color = Color.White,
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold
    )
}

private fun currentClockText(): String {
    val now = Calendar.getInstance()
    return String.format(
        Locale.US, "%02d:%02d", now.get(Calendar.HOUR_OF_DAY), now.get(Calendar.MINUTE)
    )
}

interface TopNavItem {
    /** 用于保存该标签的滚动位置，必须能存进 Bundle */
    val stateKey: String get() = toString()

    fun getDisplayName(context: Context = BVApp.context): String
}


enum class HomeTopNavItem(val code: Int, private val displayName: String) : TopNavItem {
    Dynamics(0, "动态"),
    Recommend(1, "推荐"),
    Popular(2, "热门");

    companion object{
        fun fromCode(code: Int): HomeTopNavItem {
            return HomeTopNavItem.entries.find { it.code == code } ?: Dynamics
        }
    }

    override fun getDisplayName(context: Context): String {
        return displayName
    }
}

enum class UgcTopNavItem(val ugcTypeV2: UgcTypeV2) : TopNavItem {
    Douga(UgcTypeV2.Douga),
    Game(UgcTypeV2.Game),
    Kichiku(UgcTypeV2.Kichiku),
    Music(UgcTypeV2.Music),
    Dance(UgcTypeV2.Dance),
    Cinephile(UgcTypeV2.Cinephile),
    Ent(UgcTypeV2.Ent),
    Knowledge(UgcTypeV2.Knowledge),
    Tech(UgcTypeV2.Tech),
    Information(UgcTypeV2.Information),
    Food(UgcTypeV2.Food),
    Life(UgcTypeV2.LifeJoy),
    Car(UgcTypeV2.Car),
    Fashion(UgcTypeV2.Fashion),
    Sports(UgcTypeV2.Sports),
    Animal(UgcTypeV2.Animal);

    override fun getDisplayName(context: Context): String {
        return ugcTypeV2.getDisplayName(context)
    }
}

enum class PgcTopNavItem(private val pgcType: PgcType) : TopNavItem {
    Anime(PgcType.Anime),
    GuoChuang(PgcType.GuoChuang),
    Movie(PgcType.Movie),
    Documentary(PgcType.Documentary),
    Tv(PgcType.Tv),
    Variety(PgcType.Variety);

    override fun getDisplayName(context: Context): String {
        return pgcType.getDisplayName(context)
    }
}

enum class PersonalTopNavItem : TopNavItem {
    History,
    Favorite,
    ToView,
    FollowingSeason;

    override fun getDisplayName(context: Context): String {
        return when (this) {
            ToView -> "稍后再看"
            History -> "历史"
            Favorite -> "收藏"
            FollowingSeason -> "我追的番"
        }
    }
}

enum class SearchTypeTopNavItem: TopNavItem {
    Video,
    MediaBangumi,
    MediaFt,
    BiliUser;
    override fun getDisplayName(context: Context): String {
        return when (this) {
            Video -> "视频"
            MediaBangumi -> "番剧"
            MediaFt -> "影视"
            BiliUser -> "用户"
        }
    }
}