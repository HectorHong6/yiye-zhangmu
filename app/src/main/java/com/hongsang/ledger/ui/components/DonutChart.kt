package com.hongsang.ledger.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hongsang.ledger.ui.theme.GlassColors
import com.hongsang.ledger.ui.theme.SerifNumber
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.atan2
import kotlin.math.sqrt

private const val DEG_PER_RAD = 57.29578f

data class Slice(
    val label: String,
    val valueCents: Long,
    val color: Color,
)

/**
 * 液态玻璃圆环：
 * 1. 分段从正上方顺时针发射展开、互不重叠；
 * 2. 玻璃管质感：渐变管身 + 外缘高光 + 底部折射亮线；
 * 3. 点某一段，该段像果冻一样 Q 弹加粗放大（外扩），圆心显示该分类占比，再点一次或点圆心恢复。
 */
@Composable
fun DonutChart(
    slices: List<Slice>,
    modifier: Modifier = Modifier,
    size: Dp = 210.dp,
    strokeWidth: Dp = 16.dp,
    centerLabel: String = "",
    centerValue: String = "",
    centerFontSize: TextUnit = TextUnit.Unspecified,
    replayKey: Any? = null,
    interactive: Boolean = true,
) {
    val validSlices = slices.filter { it.valueCents > 0 }
    val total = validSlices.sumOf { it.valueCents }
    val anim = remember { Animatable(0f) }
    val popAnims = remember { mutableStateMapOf<Int, Animatable<Float, androidx.compose.animation.core.AnimationVector1D>>() }
    var selectedIndex by remember { mutableStateOf<Int?>(null) }

    LaunchedEffect(validSlices.map { it.valueCents to it.color }, replayKey) {
        selectedIndex = null
        popAnims.values.forEach { it.snapTo(0f) }
        anim.snapTo(0f)
        anim.animateTo(
            1f,
            tween(durationMillis = 1350, easing = CubicBezierEasing(0.22f, 0.85f, 0.28f, 1f)),
        )
    }

    // 所有分段并行启动，点击哪一段立刻动，不排队等待
    LaunchedEffect(selectedIndex, validSlices.size) {
        coroutineScope {
            for (i in validSlices.indices) {
                val a = popAnims.getOrPut(i) { Animatable(0f) }
                val target = if (i == selectedIndex) 1f else 0f
                launch {
                    a.animateTo(
                        targetValue = target,
                        animationSpec = if (i == selectedIndex) {
                            spring(dampingRatio = 0.80f, stiffness = 720f)
                        } else {
                            tween(durationMillis = 200, easing = CubicBezierEasing(0.2f, 0.8f, 0.2f, 1f))
                        },
                    )
                }
            }
        }
    }

    val trackColor = GlassColors.TrackColor
    val textPrimary = GlassColors.TextPrimary
    val textMuted = GlassColors.TextMuted
    val isDark = GlassColors.isDark

    // 预先算出每段的角度区间（从正上方 0° 起顺时针计算）
    val count = validSlices.size
    val density = androidx.compose.ui.platform.LocalDensity.current
    val baseStrokePx = with(density) { strokeWidth.toPx() }
    val outerDiameterPx = with(density) { size.toPx() }
    val padExtraPx = with(density) { (strokeWidth.value * 0.85f).dp.toPx() }
    val baseRadiusPx = (outerDiameterPx - baseStrokePx - padExtraPx * 2).coerceAtLeast(10f) / 2f

    val segments = remember(validSlices.map { it.valueCents }, outerDiameterPx, baseStrokePx, padExtraPx) {
        val pad = baseStrokePx / 2f + padExtraPx
        val r = (outerDiameterPx - pad * 2) / 2f
        val gapDeg = if (count > 1) 1.35f else 0f
        val availSweep = (360f - gapDeg * count).coerceAtLeast(1f)
        var cursor = 0f // 从正上方起算的顺时针角度
        validSlices.map { s ->
            val sweep = (s.valueCents.toFloat() / total.coerceAtLeast(1L).toFloat()) * availSweep
            val start = cursor
            val end = cursor + sweep
            cursor += sweep + gapDeg
            Triple(start, end, gapDeg)
        }
    }

    val currentSelected = selectedIndex?.takeIf { it in validSlices.indices }

    Box(
        modifier = modifier
            .size(size)
            .pointerInput(validSlices, segments, interactive) {
                if (!interactive) return@pointerInput
                detectTapGestures { tap ->
                    val cx = this.size.width / 2f
                    val cy = this.size.height / 2f
                    val dx = tap.x - cx
                    val dy = tap.y - cy
                    val dist = sqrt(dx * dx + dy * dy)
                    val r = baseRadiusPx
                    // 点在圆环带附近：识别分段；点在圆心：取消选中
                    if (dist < r - baseStrokePx * 1.6f) {
                        selectedIndex = null
                        return@detectTapGestures
                    }
                    if (dist > r + baseStrokePx * 2.1f) return@detectTapGestures
                    val tapDeg = ((Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat() + 90f) % 360f + 360f) % 360f
                    var hit: Int? = null
                    segments.forEachIndexed { i, seg ->
                        val s = seg.first - seg.third * 0.5f
                        val e = seg.second + seg.third * 0.5f
                        if (tapDeg >= s && tapDeg <= e) hit = i
                    }
                    selectedIndex = if (hit != null && hit == selectedIndex) null else hit
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(size)) {
            val stroke = baseStrokePx
            val pad = stroke / 2f + stroke * 0.85f
            val arcSize = Size(this.size.width - pad * 2, this.size.height - pad * 2)
            val topLeft = Offset(pad, pad)
            val r = arcSize.width / 2f

            // 玻璃底轨：极淡半透明圈 + 内圈细亮线
            drawArc(
                color = trackColor,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Butt),
            )
            if (total <= 0L) return@Canvas

            val headAngleFromTop = 360f * anim.value * 1.18f

            validSlices.forEachIndexed { idx, slice ->
                val seg = segments[idx]
                val startFromTop = seg.first
                val endFromTop = seg.second
                val drawnEnd = headAngleFromTop.coerceIn(startFromTop, endFromTop)
                val sweep = (drawnEnd - startFromTop).coerceAtLeast(0f)
                if (sweep <= 0.05f) return@forEachIndexed

                val pop = popAnims[idx]?.value ?: 0f
                // 克制的轻微放大（最多约 30%），内圈贴住轨道、只向外扩，不弹跳甩动
                val segStroke = stroke * (1f + 0.30f * pop)
                val curR = r + (segStroke - stroke) / 2f
                val curTopLeft = Offset(this.size.width / 2f - curR, this.size.height / 2f - curR)
                val curSize = Size(curR * 2, curR * 2)
                val startAngle = -90f + startFromTop
                val dimAlpha = if (currentSelected != null && currentSelected != idx) 0.34f else 1f

                // 极简玻璃主体：柔和、干净的颜色，不画发光晕和卡通粗高光条
                val bodyBrush = Brush.linearGradient(
                    colors = listOf(
                        slice.color.copy(alpha = 1.00f * dimAlpha),
                        slice.color.copy(alpha = 1.00f * dimAlpha),
                    ),
                    start = Offset(curTopLeft.x, curTopLeft.y),
                    end = Offset(curTopLeft.x + curSize.width, curTopLeft.y + curSize.height),
                )
                drawArc(
                    brush = bodyBrush,
                    startAngle = startAngle,
                    sweepAngle = sweep,
                    useCenter = false,
                    topLeft = curTopLeft,
                    size = curSize,
                    style = Stroke(width = segStroke, cap = StrokeCap.Butt),
                )

                // 极细、低透明度的外沿亮线，只留一点玻璃折光感
                val hiR = curR + segStroke * 0.40f
                drawArc(
                    color = Color.White.copy(alpha = (if (isDark) 0.26f else 0.42f) * dimAlpha),
                    startAngle = startAngle + 1.2f,
                    sweepAngle = (sweep - 2.4f).coerceAtLeast(0.1f),
                    useCenter = false,
                    topLeft = Offset(this.size.width / 2f - hiR, this.size.height / 2f - hiR),
                    size = Size(hiR * 2, hiR * 2),
                    style = Stroke(width = 1.2.dp.toPx(), cap = StrokeCap.Butt),
                )
            }
        }

        if (currentSelected != null) {
            val s = validSlices[currentSelected]
            val pct = if (total > 0) s.valueCents * 100.0 / total.toDouble() else 0.0
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    s.label,
                    color = textMuted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Light,
                    maxLines = 1,
                    letterSpacing = 1.sp,
                )
                Text(
                    "%.1f%%".format(pct),
                    color = textPrimary,
                    fontFamily = SerifNumber,
                    fontSize = if (centerFontSize != TextUnit.Unspecified) (centerFontSize.value * 1.1f).sp else 28.sp,
                )
            }
        } else if (centerLabel.isNotEmpty() || centerValue.isNotEmpty()) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (centerLabel.isNotEmpty()) {
                    Text(
                        centerLabel,
                        color = textMuted,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Light,
                        letterSpacing = 1.sp,
                    )
                }
                if (centerValue.isNotEmpty()) {
                    Text(
                        centerValue,
                        color = textPrimary,
                        fontFamily = SerifNumber,
                        fontSize = if (centerFontSize != TextUnit.Unspecified) centerFontSize else 26.sp,
                    )
                }
            }
        }
    }
}
