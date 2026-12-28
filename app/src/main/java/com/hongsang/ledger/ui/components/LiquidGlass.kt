package com.hongsang.ledger.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.hongsang.ledger.ui.theme.GlassColors

/**
 * 苹果风液态玻璃：半透明底 + 顶部高光折射 + 边缘亮线（无实色块）。
 */
fun Modifier.liquidGlass(
    shape: Shape,
    tint: Color = Color.Unspecified,
    tintStrength: Float = 0.10f,
): Modifier = composed {
    val isDark = GlassColors.isDark
    val surfaceBrush = Brush.linearGradient(
        colors = if (isDark) {
            listOf(
                Color.White.copy(alpha = 0.13f),
                Color.White.copy(alpha = 0.045f),
                Color.White.copy(alpha = 0.07f),
            )
        } else {
            listOf(
                Color.White.copy(alpha = 1.00f),
                Color(0xFFFAFAFA).copy(alpha = 1.00f),
                Color(0xFFF5F5F5).copy(alpha = 1.00f),
            )
        },
    )
    val rimBrush = Brush.linearGradient(
        colors = if (isDark) {
            listOf(
                Color.White.copy(alpha = 0.46f),
                Color.White.copy(alpha = 0.10f),
                Color.White.copy(alpha = 0.06f),
                Color.White.copy(alpha = 0.24f),
            )
        } else {
            listOf(
                Color(0xFF000000).copy(alpha = 0.13f),
                Color(0xFF000000).copy(alpha = 0.07f),
                Color(0xFF000000).copy(alpha = 0.06f),
                Color(0xFF000000).copy(alpha = 0.11f),
            )
        },
    )

    var m = this
        .clip(shape)
        .background(surfaceBrush)
    if (tint != Color.Unspecified && tintStrength > 0f) {
        m = m.background(tint.copy(alpha = tintStrength))
    }
    m.border(width = 1.dp, brush = rimBrush, shape = shape)
}

/**
 * 液态玻璃按钮：按下时果冻缩放（松手带回弹），透明玻璃底。
 */
fun Modifier.liquidGlassClickable(
    shape: Shape,
    enabled: Boolean = true,
    tint: Color = Color.Unspecified,
    tintStrength: Float = 0.10f,
    onClick: () -> Unit,
): Modifier = composed {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale = remember { Animatable(1f) }

    LaunchedEffect(pressed, enabled) {
        scale.animateTo(
            targetValue = if (pressed && enabled) 0.78f else 1f,
            animationSpec = if (pressed) {
                spring(dampingRatio = 0.62f, stiffness = 1800f)
            } else {
                spring(dampingRatio = 0.42f, stiffness = 780f)
            },
        )
    }

    this
        .graphicsLayer {
            scaleX = scale.value
            scaleY = scale.value
        }
        .liquidGlass(shape = shape, tint = tint, tintStrength = tintStrength)
        .background(if (pressed && enabled) Color.Black.copy(alpha = if (GlassColors.isDark) 0.18f else 0.06f) else Color.Transparent, shape)
        .clickable(
            interactionSource = interactionSource,
            indication = null,
            enabled = enabled,
            onClick = onClick,
        )
}


/**
 * 通用重手感按压回弹（不改变背景，只做强缩放与弹簧回弹），适合卡片、胶囊和图标按钮。
 */
fun Modifier.pressBounceClickable(
    pressedScale: Float = 0.90f,
    enabled: Boolean = true,
    onClick: () -> Unit,
): Modifier = composed {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale = remember { Animatable(1f) }

    LaunchedEffect(pressed, enabled) {
        scale.animateTo(
            targetValue = if (pressed && enabled) pressedScale else 1f,
            animationSpec = if (pressed) {
                spring(dampingRatio = 0.62f, stiffness = 1900f)
            } else {
                spring(dampingRatio = 0.44f, stiffness = 820f)
            },
        )
    }

    this
        .graphicsLayer {
            scaleX = scale.value
            scaleY = scale.value
            alpha = if (pressed && enabled) 0.72f else 1f
        }
        .clickable(
            interactionSource = interactionSource,
            indication = null,
            enabled = enabled,
            onClick = onClick,
        )
}
