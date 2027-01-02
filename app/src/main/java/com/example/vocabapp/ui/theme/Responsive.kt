package com.example.vocabapp.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

enum class WindowClass { Compact, Medium, Expanded }

/**
 * 依据当前应用窗口尺寸（而非设备物理尺寸）判断布局档位：
 * 平板横竖屏、分屏与折叠屏展开状态都会实时反映到 widthDp / heightDp。
 */
data class AdaptiveWindow(val widthDp: Int, val heightDp: Int) {
    val windowClass: WindowClass
        get() = when {
            widthDp >= 840 -> WindowClass.Expanded
            widthDp >= 600 -> WindowClass.Medium
            else -> WindowClass.Compact
        }

    /** 短边达到 600dp 视为平板形态，避免把横屏手机误判为平板 */
    val isTablet: Boolean get() = minOf(widthDp, heightDp) >= 600

    /** 平板且宽度足够时启用首页双栏等分栏布局 */
    val useSplitLayout: Boolean get() = isTablet && widthDp >= 720

    val horizontalPadding: Dp
        get() = when {
            widthDp >= 840 && isTablet -> 28.dp
            windowClass != WindowClass.Compact -> 20.dp
            else -> 0.dp
        }

    val maxContentWidth: Dp
        get() = when {
            widthDp >= 1200 -> 1080.dp
            widthDp >= 840 -> 960.dp
            widthDp >= 600 -> 780.dp
            else -> Dp.Infinity
        }

    val cardSpacing: Dp get() = if (isTablet) 18.dp else 14.dp
    val fontBoost: Float get() = if (isTablet) 1.08f else 1f
    val iconButtonSize: Dp get() = if (isTablet) 48.dp else 40.dp
}

val LocalAdaptiveWindow = compositionLocalOf { AdaptiveWindow(360, 800) }

@Composable
fun rememberAdaptiveWindow(): AdaptiveWindow {
    val configuration = LocalConfiguration.current
    return remember(configuration.screenWidthDp, configuration.screenHeightDp) {
        AdaptiveWindow(configuration.screenWidthDp, configuration.screenHeightDp)
    }
}
