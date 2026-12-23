package dev.aaa1115910.bv.component.buttons

import androidx.compose.runtime.Composable
import androidx.tv.material3.ButtonColors
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.MaterialTheme

/** 聚焦时使用全局焦点色的按钮配色。tv-material 默认聚焦是白底，和应用其他地方不一致 */
@Composable
fun focusButtonColors(): ButtonColors = ButtonDefaults.colors(
    focusedContainerColor = MaterialTheme.colorScheme.inverseSurface,
    focusedContentColor = MaterialTheme.colorScheme.inverseOnSurface,
    pressedContainerColor = MaterialTheme.colorScheme.inverseSurface,
    pressedContentColor = MaterialTheme.colorScheme.inverseOnSurface
)
