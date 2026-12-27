package com.example.vocabapp.ui.theme

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer

private val Ease = FastOutSlowInEasing

/** 页面间转场：淡入 + 轻微横向位移，轻量不拖慢切页 */
fun <T> AnimatedContentTransitionScope<T>.screenTransition(): ContentTransform =
    (fadeIn(animationSpec = tween(220, easing = Ease)) +
        slideInHorizontally(animationSpec = tween(260, easing = Ease)) { it / 16 }) togetherWith
        (fadeOut(animationSpec = tween(140)) +
            slideOutHorizontally(animationSpec = tween(180)) { -it / 20 })

/** 主标签页切换：淡入 + 轻微纵向位移 */
fun <T> AnimatedContentTransitionScope<T>.tabTransition(): ContentTransform =
    (fadeIn(animationSpec = tween(200, easing = Ease)) +
        slideInVertically(animationSpec = tween(220, easing = Ease)) { it / 28 }) togetherWith
        fadeOut(animationSpec = tween(120))

/** 单词/卡片内容切换：横向滑入淡入 */
fun <T> AnimatedContentTransitionScope<T>.cardTransition(reverse: Boolean = false): ContentTransform {
    val sign = if (reverse) -1 else 1
    return (fadeIn(animationSpec = tween(200, easing = Ease)) +
        slideInHorizontally(animationSpec = tween(240, easing = Ease)) { sign * it / 20 }) togetherWith
        (fadeOut(animationSpec = tween(130)) +
            slideOutHorizontally(animationSpec = tween(160)) { -sign * it / 24 })
}

/** 带按压缩放反馈的可点击 Modifier，替代 plain clickable */
fun Modifier.pressClickable(
    scale: Float = 0.965f,
    enabled: Boolean = true,
    onClick: () -> Unit
): Modifier = composed {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val animatedScale = remember { Animatable(1f) }
    LaunchedEffect(pressed, enabled) {
        animatedScale.animateTo(
            targetValue = if (pressed && enabled) scale else 1f,
            animationSpec = tween(if (pressed) 90 else 180, easing = Ease)
        )
    }
    this
        .clickable(
            interactionSource = interactionSource,
            indication = null,
            enabled = enabled,
            onClick = onClick
        )
        .graphicsLayer {
            scaleX = animatedScale.value
            scaleY = animatedScale.value
        }
}
