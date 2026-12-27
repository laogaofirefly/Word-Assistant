package com.example.vocabapp.ui.theme

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

val LocalAppFontScale = compositionLocalOf { 1.0f }

private val AppColorScheme = lightColorScheme(
    primary = Color(0xFF5B6EE1),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE2E8FF),
    onPrimaryContainer = Color(0xFF182259),
    secondary = Color(0xFF625B71),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE8DEF8),
    onSecondaryContainer = Color(0xFF1D192B),
    tertiary = Color(0xFF7D5260),
    onTertiary = Color.White,
    surface = Color(0xFFFDFDFF),
    onSurface = Color(0xFF1C1B1F),
    surfaceVariant = Color(0xFFF2F4FA),
    onSurfaceVariant = Color(0xFF49454F),
    outline = Color(0xFF79747E),
    error = Color(0xFFB3261E)
)

private val AppDarkColorScheme = darkColorScheme(
    primary = Color(0xFFB4C0FF),
    onPrimary = Color(0xFF1A2660),
    primaryContainer = Color(0xFF33407A),
    onPrimaryContainer = Color(0xFFE2E8FF),
    secondary = Color(0xFFCBC2DB),
    onSecondary = Color(0xFF332D41),
    secondaryContainer = Color(0xFF3A3548),
    onSecondaryContainer = Color(0xFFE8DEF8),
    tertiary = Color(0xFFFFB0C0),
    onTertiary = Color(0xFF4C1228),
    background = Color(0xFF121318),
    onBackground = Color(0xFFE5E1E6),
    surface = Color(0xFF15161C),
    onSurface = Color(0xFFE5E1E6),
    surfaceVariant = Color(0xFF2A2C36),
    onSurfaceVariant = Color(0xFFC7C5D0),
    outline = Color(0xFF90909C),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6)
)

private fun TextStyle.scale(factor: Float): TextStyle = copy(
    fontSize = fontSize * factor,
    lineHeight = lineHeight * factor
)

@Composable
fun scaledTypography(factor: Float): Typography {
    val base = Typography()
    return base.copy(
        displayLarge = base.displayLarge.scale(factor),
        displayMedium = base.displayMedium.scale(factor),
        displaySmall = base.displaySmall.scale(factor),
        headlineLarge = base.headlineLarge.scale(factor),
        headlineMedium = base.headlineMedium.scale(factor),
        headlineSmall = base.headlineSmall.scale(factor),
        titleLarge = base.titleLarge.scale(factor),
        titleMedium = base.titleMedium.scale(factor),
        titleSmall = base.titleSmall.scale(factor),
        bodyLarge = base.bodyLarge.scale(factor),
        bodyMedium = base.bodyMedium.scale(factor),
        bodySmall = base.bodySmall.scale(factor),
        labelLarge = base.labelLarge.scale(factor),
        labelMedium = base.labelMedium.scale(factor),
        labelSmall = base.labelSmall.scale(factor)
    )
}

@Composable
fun VocabTheme(
    fontScale: Float = 1.0f,
    darkTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    CompositionLocalProvider(LocalAppFontScale provides fontScale) {
        MaterialTheme(
            colorScheme = if (darkTheme) AppDarkColorScheme else AppColorScheme,
            typography = scaledTypography(fontScale),
            content = content
        )
    }
}

/** 全局背景：可选自定义图片 + 柔和遮罩，保证前景文字始终清晰 */
@Composable
fun AppBackdrop(backgroundPath: String?, content: @Composable () -> Unit) {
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
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
        val bmp = bitmap
        if (bmp != null) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.76f))
            )
        }
        content()
    }
}
