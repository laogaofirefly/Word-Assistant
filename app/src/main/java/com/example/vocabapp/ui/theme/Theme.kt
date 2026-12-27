package com.example.vocabapp.ui.theme

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.DeviceFontFamilyName
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.vocabapp.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

val LocalAppFontScale = compositionLocalOf { 1.0f }
val LocalAppDarkTheme = compositionLocalOf { false }

/** Plus Jakarta Sans 可变字体，英文更现代圆润；中文字符回退系统无衬线字体 */
@OptIn(ExperimentalTextApi::class)
private val AppFontFamily = FontFamily(
    Font(R.font.plus_jakarta_sans, FontWeight.Normal, variationSettings = FontVariation.Settings(FontVariation.weight(400))),
    Font(R.font.plus_jakarta_sans, FontWeight.Medium, variationSettings = FontVariation.Settings(FontVariation.weight(500))),
    Font(R.font.plus_jakarta_sans, FontWeight.SemiBold, variationSettings = FontVariation.Settings(FontVariation.weight(600))),
    Font(R.font.plus_jakarta_sans, FontWeight.Bold, variationSettings = FontVariation.Settings(FontVariation.weight(700))),
    Font(DeviceFontFamilyName("sans-serif"), FontWeight.Normal),
    Font(DeviceFontFamilyName("sans-serif"), FontWeight.Medium),
    Font(DeviceFontFamilyName("sans-serif"), FontWeight.SemiBold),
    Font(DeviceFontFamilyName("sans-serif"), FontWeight.Bold)
)

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(30.dp)
)

/** 半透明白/蓝紫磨砂面板，让圆角卡片呈现玻璃质感且保持清晰对比度 */
private val AppColorScheme = lightColorScheme(
    primary = Color(0xFF4F62D9),
    onPrimary = Color.White,
    primaryContainer = Color(0xFF6E82FF).copy(alpha = 0.20f),
    onPrimaryContainer = Color(0xFF1B285E),
    secondary = Color(0xFF5B546D),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFF8B7FA8).copy(alpha = 0.18f),
    onSecondaryContainer = Color(0xFF2B2340),
    tertiary = Color(0xFF865468),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFC77D9A).copy(alpha = 0.20f),
    onTertiaryContainer = Color(0xFF4A1F30),
    background = Color(0xFFEDF1FF),
    onBackground = Color(0xFF1A1A26),
    surface = Color(0xFFFFFFFF).copy(alpha = 0.68f),
    onSurface = Color(0xFF1A1A26),
    surfaceVariant = Color(0xFFFFFFFF).copy(alpha = 0.76f),
    onSurfaceVariant = Color(0xFF3C4056),
    surfaceContainerLowest = Color(0xFFFFFFFF).copy(alpha = 0.90f),
    surfaceContainerLow = Color(0xFFFFFFFF).copy(alpha = 0.78f),
    surfaceContainer = Color(0xFFFFFFFF).copy(alpha = 0.84f),
    surfaceContainerHigh = Color(0xFFF7F9FF).copy(alpha = 0.94f),
    surfaceContainerHighest = Color(0xFFF3F6FF).copy(alpha = 0.98f),
    outline = Color(0xFF6E7392),
    outlineVariant = Color(0xFFCCD2E8),
    error = Color(0xFFC5332B),
    onError = Color.White,
    errorContainer = Color(0xFFFFDAD6).copy(alpha = 0.92f),
    onErrorContainer = Color(0xFF7A1A14)
)

/** 深色玻璃：提高面板与文字对比，尤其保证底部导航栏在深色背景下清晰可辨 */
private val AppDarkColorScheme = darkColorScheme(
    primary = Color(0xFFBDC8FF),
    onPrimary = Color(0xFF15205A),
    primaryContainer = Color(0xFF7C91FF).copy(alpha = 0.32f),
    onPrimaryContainer = Color(0xFFF0F3FF),
    secondary = Color(0xFFD8CFEA),
    onSecondary = Color(0xFF332D41),
    secondaryContainer = Color(0xFFB9A8E6).copy(alpha = 0.24f),
    onSecondaryContainer = Color(0xFFF0E9FF),
    tertiary = Color(0xFFFFB8C8),
    onTertiary = Color(0xFF4C1228),
    tertiaryContainer = Color(0xFFFFB0C0).copy(alpha = 0.22f),
    onTertiaryContainer = Color(0xFFFFE0E8),
    background = Color(0xFF0E101A),
    onBackground = Color(0xFFF0F2FA),
    surface = Color(0xFFFFFFFF).copy(alpha = 0.10f),
    onSurface = Color(0xFFF0F2FA),
    surfaceVariant = Color(0xFFFFFFFF).copy(alpha = 0.12f),
    onSurfaceVariant = Color(0xFFD4D8EA),
    surfaceContainerLowest = Color(0xFF1C2032),
    surfaceContainerLow = Color(0xFFFFFFFF).copy(alpha = 0.10f),
    surfaceContainer = Color(0xFFFFFFFF).copy(alpha = 0.13f),
    surfaceContainerHigh = Color(0xFF2B3046).copy(alpha = 0.96f),
    surfaceContainerHighest = Color(0xFF353B54).copy(alpha = 0.98f),
    outline = Color(0xFFA7ACC4),
    outlineVariant = Color(0xFF4C5370),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6)
)

/** 底部导航栏专用配色，避免深色透明叠加导致几乎看不见 */
private val DarkNavContainer = Color(0xFF242A40).copy(alpha = 0.96f)
private val LightNavContainer = Color(0xFFFFFFFF).copy(alpha = 0.92f)
private val DarkNavActive = Color(0xFFDCE3FF)
private val DarkNavInactive = Color(0xFFB4BCD4)
private val DarkNavIndicator = Color(0xFF7186F5).copy(alpha = 0.38f)
private val LightNavIndicator = Color(0xFF6E82FF).copy(alpha = 0.22f)

@Composable
fun navBarContainerColor(): Color = if (LocalAppDarkTheme.current) DarkNavContainer else LightNavContainer

@Composable
fun navBarItemColors(): androidx.compose.material3.NavigationBarItemColors {
    val dark = LocalAppDarkTheme.current
    val scheme = MaterialTheme.colorScheme
    return androidx.compose.material3.NavigationBarItemDefaults.colors(
        selectedIconColor = if (dark) DarkNavActive else scheme.primary,
        selectedTextColor = if (dark) DarkNavActive else scheme.primary,
        indicatorColor = if (dark) DarkNavIndicator else LightNavIndicator,
        unselectedIconColor = if (dark) DarkNavInactive else scheme.onSurfaceVariant,
        unselectedTextColor = if (dark) DarkNavInactive else scheme.onSurfaceVariant
    )
}

private fun TextStyle.styled(
    factor: Float,
    weight: FontWeight? = null,
    spacingSp: Float? = null
): TextStyle = copy(
    fontFamily = AppFontFamily,
    fontWeight = weight ?: fontWeight,
    fontSize = fontSize * factor,
    lineHeight = lineHeight * factor,
    letterSpacing = spacingSp?.sp ?: letterSpacing
)

@Composable
fun scaledTypography(factor: Float): Typography = remember(factor) {
    buildTypography(factor)
}

private fun buildTypography(factor: Float): Typography {
    val base = Typography()
    return Typography(
        displayLarge = base.displayLarge.styled(factor, FontWeight.ExtraBold, -0.8f),
        displayMedium = base.displayMedium.styled(factor, FontWeight.Bold, -0.6f),
        displaySmall = base.displaySmall.styled(factor, FontWeight.Bold, -0.4f),
        headlineLarge = base.headlineLarge.styled(factor, FontWeight.Bold, -0.4f),
        headlineMedium = base.headlineMedium.styled(factor, FontWeight.Bold, -0.2f),
        headlineSmall = base.headlineSmall.styled(factor, FontWeight.SemiBold),
        titleLarge = base.titleLarge.styled(factor, FontWeight.SemiBold),
        titleMedium = base.titleMedium.styled(factor, FontWeight.SemiBold),
        titleSmall = base.titleSmall.styled(factor, FontWeight.SemiBold),
        bodyLarge = base.bodyLarge.styled(factor),
        bodyMedium = base.bodyMedium.styled(factor),
        bodySmall = base.bodySmall.styled(factor),
        labelLarge = base.labelLarge.styled(factor, FontWeight.SemiBold),
        labelMedium = base.labelMedium.styled(factor, FontWeight.Medium),
        labelSmall = base.labelSmall.styled(factor, FontWeight.Medium)
    )
}

/** 玻璃边缘高光：上亮下淡的细描边，与圆角卡片配合形成毛玻璃轮廓 */
@Composable
fun Modifier.glassEdge(
    shape: Shape = MaterialTheme.shapes.medium,
    emphasized: Boolean = false
): Modifier {
    val dark = LocalAppDarkTheme.current
    val topAlpha = if (dark) {
        if (emphasized) 0.58f else 0.32f
    } else {
        if (emphasized) 0.98f else 0.88f
    }
    val bottomAlpha = if (dark) 0.10f else 0.24f
    return border(
        width = 1.dp,
        brush = Brush.verticalGradient(
            listOf(Color.White.copy(alpha = topAlpha), Color.White.copy(alpha = bottomAlpha))
        ),
        shape = shape
    )
}

@Composable
fun VocabTheme(
    fontScale: Float = 1.0f,
    darkTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    CompositionLocalProvider(
        LocalAppFontScale provides fontScale,
        LocalAppDarkTheme provides darkTheme
    ) {
        MaterialTheme(
            colorScheme = if (darkTheme) AppDarkColorScheme else AppColorScheme,
            typography = scaledTypography(fontScale),
            shapes = AppShapes,
            content = content
        )
    }
}

/** 全局背景：柔和渐变光晕 + 可选自定义图片（Android 12+ 静态磨砂模糊），保证前景文字清晰 */
@Composable
fun AppBackdrop(backgroundPath: String?, content: @Composable () -> Unit) {
    val dark = LocalAppDarkTheme.current
    val bitmap by produceState<Bitmap?>(null, backgroundPath) {
        value = if (backgroundPath == null) null else withContext(Dispatchers.IO) {
            runCatching {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(backgroundPath, bounds)
                val sample = maxOf(1, kotlin.math.ceil(maxOf(bounds.outWidth, bounds.outHeight) / 1600.0).toInt())
                BitmapFactory.decodeFile(backgroundPath, BitmapFactory.Options().apply { inSampleSize = sample })
            }.getOrNull()
        }
    }
    val baseBrush = if (dark) {
        Brush.linearGradient(listOf(Color(0xFF0D0F1B), Color(0xFF171A2C), Color(0xFF101626)))
    } else {
        Brush.linearGradient(listOf(Color(0xFFEDF1FF), Color(0xFFF8F2FF), Color(0xFFE7F6FF)))
    }
    val glowBrush = Brush.linearGradient(
        colors = if (dark) {
            listOf(
                Color(0xFF6B5CE7).copy(alpha = 0.14f),
                Color.Transparent,
                Color(0xFF3BB6D6).copy(alpha = 0.10f)
            )
        } else {
            listOf(
                Color(0xFF7D96FF).copy(alpha = 0.20f),
                Color.Transparent,
                Color(0xFFF2A8D8).copy(alpha = 0.18f)
            )
        }
    )
    Box(Modifier.fillMaxSize().background(baseBrush)) {
        Box(Modifier.fillMaxSize().background(glowBrush))
        val bmp = bitmap
        if (bmp != null) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer(scaleX = 1.06f, scaleY = 1.06f)
                    .blur(18.dp)
            )
            Box(
                Modifier.fillMaxSize().background(
                    (if (dark) Color(0xFF10121C) else Color(0xFFF6F8FF)).copy(alpha = 0.52f)
                )
            )
        }
        content()
    }
}
