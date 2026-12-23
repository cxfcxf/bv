package dev.aaa1115910.bv.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Typography
import androidx.tv.material3.darkColorScheme
import dev.aaa1115910.bv.component.FpsMonitor
import dev.aaa1115910.bv.entity.FocusColor
import dev.aaa1115910.bv.util.Prefs

/** 中性深灰，不带主题紫的底色，封面颜色看起来更准 */
private val backgroundColor = Color(0xFF242426)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BVTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val fontScale = LocalDensity.current.fontScale
    val view = LocalView.current

    // 焦点色跟着设置走，用 flow 收，改完立刻生效而不用重启
    val focusColor = if (view.isInEditMode) {
        FocusColor.Pink
    } else {
        FocusColor.fromCode(Prefs.focusColorFlow.collectAsState(FocusColor.Pink.code).value)
    }
    val colorSchemeTv = remember(focusColor) {
        darkColorScheme(
            background = backgroundColor,
            surface = backgroundColor,
            // 默认的 surfaceVariant / secondaryContainer 带紫，和中性底色放一起显脏
            surfaceVariant = Color(0xFF3A3A3E),
            onSurfaceVariant = Color(0xFFE6E6E8),
            secondaryContainer = Color(0xFF3A3A3E),
            onSecondaryContainer = Color(0xFFE6E6E8),
            border = focusColor.color,
            inverseSurface = focusColor.color,
            inverseOnSurface = focusColor.onColor
        )
    }
    val colorSchemeCommon = remember {
        androidx.compose.material3.darkColorScheme(
            background = backgroundColor,
            surface = backgroundColor
        )
    }
    val typographyTv =
        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.M) android6AndBelowTypographyTv else Typography()
    val typographyCommon =
        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.M) android6AndBelowTypographyCommon else androidx.compose.material3.Typography()



    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            window.statusBarColor = colorSchemeTv.primary.toArgb()
            WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = darkTheme
        }
    }

    val density = if (view.isInEditMode)
        LocalDensity.current.density
    else
        Prefs.densityFlow.collectAsState(context.resources.displayMetrics.widthPixels / 960f).value

    val showFps by remember { mutableStateOf(if (!view.isInEditMode) Prefs.showFps else false) }

    MaterialTheme(
        colorScheme = colorSchemeTv,
        typography = typographyTv
    ) {
        androidx.compose.material3.MaterialTheme(
            colorScheme = colorSchemeCommon,
            typography = typographyCommon
        ) {
            CompositionLocalProvider(
                LocalRippleConfiguration provides null,
                LocalFocusColor provides focusColor.color,
                LocalDensity provides Density(density = density, fontScale = fontScale)
            ) {
                androidx.compose.material3.Surface(color = Color.Transparent) {
                    Surface(
                        shape = RoundedCornerShape(0.dp),
                    ) {
                        if (showFps) {
                            FpsMonitor {
                                content()
                            }
                        } else {
                            content()
                        }
                    }
                }
            }
        }
    }
}
