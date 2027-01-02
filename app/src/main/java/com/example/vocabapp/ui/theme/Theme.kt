package com.example.vocabapp.ui.theme

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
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
    extraSmall = RoundedCornerShape(12.dp),
    small = RoundedCornerShape(16.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

/** 现代柔和极光玻璃配色：清爽靛蓝主色、通透层叠面板与低刺激辅助色 */
private val AppColorScheme = lightColorScheme(
    primary = Color(0xFF4D5BD6),
    onPrimary = Color.White,
    primaryContainer = Color(0xFF6E82FF).copy(alpha = 0.18f),
    onPrimaryContainer = Color(0xFF1B285E),
    secondary = Color(0xFF5A5872),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFF8B85B4).copy(alpha = 0.16f),
    onSecondaryContainer = Color(0xFF2B2740),
    tertiary = Color(0xFFB96A8B),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFE6A3BF).copy(alpha = 0.22f),
    onTertiaryContainer = Color(0xFF4A1F30),
    background = Color(0xFFEEF2FF),
    onBackground = Color(0xFF191B2B),
    surface = Color(0xFFFFFFFF).copy(alpha = 0.72f),
    onSurface = Color(0xFF191B2B),
    surfaceVariant = Color(0xFFFFFFFF).copy(alpha = 0.80f),
    onSurfaceVariant = Color(0xFF3B4059),
    surfaceContainerLowest = Color(0xFFFFFFFF).copy(alpha = 0.94f),
    surfaceContainerLow = Color(0xFFFFFFFF).copy(alpha = 0.82f),
    surfaceContainer = Color(0xFFFFFFFF).copy(alpha = 0.88f),
    surfaceContainerHigh = Color(0xFFF7F9FF).copy(alpha = 0.96f),
    surfaceContainerHighest = Color(0xFFF3F6FF).copy(alpha = 0.98f),
    outline = Color(0xFF6E7392),
    outlineVariant = Color(0xFFCFD5EA),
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
        if (emphasized) 0.50f else 0.26f
    } else {
        if (emphasized) 0.90f else 0.76f
    }
    val bottomAlpha = if (dark) 0.08f else 0.18f
    val ambient = if (dark) Color.Black.copy(alpha = 0.45f) else Color(0xFF5260B8).copy(alpha = 0.10f)
    val spot = if (dark) Color.Black.copy(alpha = 0.60f) else Color(0xFF5260B8).copy(alpha = 0.14f)
    return this
        .shadow(
            elevation = if (emphasized) 8.dp else 3.dp,
            shape = shape,
            ambientColor = ambient,
            spotColor = spot
        )
        .border(
            width = 1.dp,
            brush = Brush.verticalGradient(
                listOf(Color.White.copy(alpha = topAlpha), Color.White.copy(alpha = bottomAlpha))
            ),
            shape = shape
        )
}

/** 现代层叠玻璃卡片：柔和投影 + 渐变半透明底 + 高光描边 */
@Composable
fun Modifier.glassCard(
    shape: Shape = MaterialTheme.shapes.large,
    emphasized: Boolean = false
): Modifier {
    val dark = LocalAppDarkTheme.current
    val tint = if (dark) {
        Color.White.copy(alpha = if (emphasized) 0.14f else 0.09f)
    } else {
        Color.White.copy(alpha = if (emphasized) 0.90f else 0.80f)
    }
    val ambient = if (dark) Color.Black.copy(alpha = 0.50f) else Color(0xFF5260B8).copy(alpha = 0.12f)
    val spot = if (dark) Color.Black.copy(alpha = 0.65f) else Color(0xFF5260B8).copy(alpha = 0.16f)
    return this
        .shadow(
            elevation = if (emphasized) 10.dp else 4.dp,
            shape = shape,
            ambientColor = ambient,
            spotColor = spot
        )
        .background(
            Brush.verticalGradient(listOf(tint, tint.copy(alpha = tint.alpha * 0.82f))),
            shape = shape
        )
        .border(
            width = 1.dp,
            brush = Brush.verticalGradient(
                listOf(
                    Color.White.copy(alpha = if (dark) if (emphasized) 0.48f else 0.24f else if (emphasized) 0.90f else 0.76f),
                    Color.White.copy(alpha = if (dark) 0.08f else 0.18f)
                )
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
    val window = rememberAdaptiveWindow()
    val effectiveFontScale = (fontScale * window.fontBoost).coerceAtMost(1.5f)
    CompositionLocalProvider(
        LocalAppFontScale provides effectiveFontScale,
        LocalAppDarkTheme provides darkTheme,
        LocalAdaptiveWindow provides window
    ) {
        MaterialTheme(
            colorScheme = if (darkTheme) AppDarkColorScheme else AppColorScheme,
            typography = scaledTypography(effectiveFontScale),
            shapes = AppShapes,
            content = content
        )
    }
}

/** 全局背景：柔和极光渐变光晕 + 可选自定义图片；大屏自动居中限制内容宽度，避免横向拉伸 */
@Composable
fun AppBackdrop(backgroundPath: String?, content: @Composable () -> Unit) {
    val dark = LocalAppDarkTheme.current
    val window = LocalAdaptiveWindow.current
    val bitmap by produceState<Bitmap?>(null, backgroundPath) {
        value = if (backgroundPath == null) null else withContext(Dispatchers.IO) {
            runCatching {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(backgroundPath, bounds)
                // 背景仅作模糊底图：低分辨率解码后由渲染器平滑放大，避免每帧 GPU 实时模糊
                val sample = maxOf(1, kotlin.math.ceil(maxOf(bounds.outWidth, bounds.outHeight) / 320.0).toInt())
                BitmapFactory.decodeFile(
                    backgroundPath,
                    BitmapFactory.Options().apply { inSampleSize = sample }
                )
            }.getOrNull()
        }
    }
    val baseBrush = if (dark) {
        Brush.linearGradient(listOf(Color(0xFF0C0F1A), Color(0xFF171B2E), Color(0xFF0F1626)))
    } else {
        Brush.linearGradient(listOf(Color(0xFFEDF1FF), Color(0xFFF9F3FF), Color(0xFFE6F7FF)))
    }
    val glowBrush = Brush.linearGradient(
        colors = if (dark) {
            listOf(
                Color(0xFF6B5CE7).copy(alpha = 0.16f),
                Color.Transparent,
                Color(0xFF3BB6D6).copy(alpha = 0.12f)
            )
        } else {
            listOf(
                Color(0xFF7D96FF).copy(alpha = 0.22f),
                Color.Transparent,
                Color(0xFFF2A8D8).copy(alpha = 0.20f)
            )
        }
    )
    val auroraBrush = Brush.radialGradient(
        colors = if (dark) {
            listOf(Color(0xFF8B7CFF).copy(alpha = 0.14f), Color.Transparent)
        } else {
            listOf(Color(0xFFB9C6FF).copy(alpha = 0.26f), Color.Transparent)
        }
    )
    Box(Modifier.fillMaxSize().background(baseBrush)) {
        Box(Modifier.fillMaxSize().background(glowBrush))
        Box(Modifier.fillMaxSize().background(auroraBrush))
        val bmp = bitmap
        if (bmp != null) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer(scaleX = 1.06f, scaleY = 1.06f)
            )
            Box(
                Modifier.fillMaxSize().background(
                    (if (dark) Color(0xFF10121C) else Color(0xFFF6F8FF)).copy(alpha = 0.52f)
                )
            )
        }
        Box(Modifier.fillMaxSize().clipToBounds(), contentAlignment = Alignment.TopCenter) {
            Box(
                Modifier
                    .fillMaxSize()
                    .widthIn(max = window.maxContentWidth)
                    .padding(horizontal = window.horizontalPadding)
            ) {
                content()
            }
        }
    }
}
