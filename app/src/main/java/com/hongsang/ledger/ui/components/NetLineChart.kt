package com.hongsang.ledger.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hongsang.ledger.ui.theme.ChineseLight
import com.hongsang.ledger.ui.theme.GlassColors
import com.hongsang.ledger.ui.theme.SerifNumber
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class NetPoint(val label: String, val netCents: Long)

@Composable
fun NetLineChart(
    points: List<NetPoint>,
    progressKey: Any,
    modifier: Modifier = Modifier,
    yearLabel: String = "",
    metricMode: Int = 0,
    onMetricChange: (Int) -> Unit = {},
) {
    val accentColor = when (metricMode) {
        1 -> GlassColors.Negative
        2 -> GlassColors.Positive
        else -> Color(0xFF9CB8F2)
    }

    val progress = remember { Animatable(0f) }
    var selectedIndex by remember { mutableStateOf<Int?>(null) }
    val selAlpha = remember { Animatable(0f) }
    val dotPop = remember { Animatable(1f) }
    val scaleLo = remember { Animatable(0f) }
    val scaleHi = remember { Animatable(1000f) }
    var scaleInit by remember { mutableStateOf(false) }

    fun targetRange(): Pair<Float, Float> {
        val vals = points.map { it.netCents.toFloat() / 100f }
        if (vals.isEmpty()) return Pair(0f, 1000f)
        val active = vals.filter { it != 0f }
        val basis = if (active.size >= 3) active else vals
        var hi = basis.maxOrNull() ?: 1000f
        var lo = if (metricMode == 0) min(0f, basis.minOrNull() ?: 0f) else basis.minOrNull() ?: 0f
        if (hi <= 0f && lo <= 0f) hi = 1000f
        if (hi == lo) {
            hi += 500f
            lo -= 500f
        }
        val span = (hi - lo).coerceAtLeast(200f)
        val paddedLo = if (metricMode == 0) lo - span * 0.14f else maxOf(0f, lo - span * 0.18f)
        val paddedHi = hi + span * 0.20f
        val (ticks, _) = niceTicks(paddedLo, paddedHi, 4)
        return Pair(ticks.first(), ticks.last())
    }

    LaunchedEffect(progressKey) {
        selectedIndex = null
        selAlpha.snapTo(0f)
        progress.snapTo(0f)
        progress.animateTo(1f, tween(durationMillis = 1100, easing = FastOutSlowInEasing))
    }

    val range = targetRange()
    LaunchedEffect(range.first, range.second, metricMode, progressKey) {
        if (!scaleInit) {
            scaleInit = true
            scaleLo.snapTo(range.first)
            scaleHi.snapTo(range.second)
        } else {
            coroutineScope {
                launch { scaleLo.animateTo(range.first, tween(durationMillis = 420, easing = FastOutSlowInEasing)) }
                launch { scaleHi.animateTo(range.second, tween(durationMillis = 420, easing = FastOutSlowInEasing)) }
            }
        }
    }

    LaunchedEffect(selectedIndex) {
        val idx = selectedIndex
        if (idx == null) {
            selAlpha.animateTo(0f, tween(durationMillis = 100))
        } else {
            val alreadyShowing = selAlpha.value > 0.5f
            coroutineScope {
                launch { selAlpha.animateTo(1f, tween(durationMillis = 80)) }
                if (!alreadyShowing) {
                    launch {
                        dotPop.snapTo(0.45f)
                        dotPop.animateTo(1f, spring(dampingRatio = 0.58f, stiffness = 1050f))
                    }
                } else {
                    dotPop.snapTo(1f)
                }
            }
        }
    }

    val textMeasurer = rememberTextMeasurer()
    val metricTitles = listOf("净增减趋势", "支出趋势", "收入趋势")
    val metricChips = listOf("净增减", "支出", "收入")

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                metricTitles.getOrElse(metricMode) { "净增减趋势" },
                color = GlassColors.TextPrimary,
                fontWeight = FontWeight.Light,
                fontSize = 15.sp,
            )
            if (yearLabel.isNotEmpty()) {
                Text(
                    "  $yearLabel",
                    color = GlassColors.TextSecondary,
                    fontFamily = SerifNumber,
                    fontSize = 18.sp,
                    modifier = Modifier.padding(start = 4.dp),
                )
            }
            Spacer(Modifier.weight(1f))
            Row(
                modifier = Modifier.liquidGlass(RoundedCornerShape(16.dp)).padding(2.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                metricChips.forEachIndexed { idx, label ->
                    val sel = metricMode == idx
                    val chipAccent = when (idx) {
                        1 -> GlassColors.Negative
                        2 -> GlassColors.Positive
                        else -> Color(0xFF9CB8F2)
                    }
                    Box(
                        modifier = Modifier
                            .pressBounceClickable(pressedScale = 0.82f) { onMetricChange(idx) }
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (sel) chipAccent.copy(alpha = 0.20f) else Color.Transparent)
                            .padding(horizontal = 9.dp, vertical = 5.dp),
                    ) {
                        Text(
                            label,
                            color = if (sel) chipAccent else GlassColors.TextSecondary,
                            fontFamily = ChineseLight,
                            fontWeight = if (sel) FontWeight.Normal else FontWeight.Light,
                            fontSize = 11.sp,
                        )
                    }
                }
            }
        }

        val axisColor = GlassColors.AxisColor
        val gridColor = GlassColors.GridColor
        val dotBgColor = GlassColors.BgTop
        val secondaryColor = GlassColors.TextSecondary
        val posColor = GlassColors.Positive
        val negColor = GlassColors.Negative
        val textPrimary = GlassColors.TextPrimary
        val bubbleBg = if (GlassColors.isDark) Color(0xF5181A22) else Color(0xFCFFFFFF)

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(188.dp)
                .pointerInput(points) {
                    if (points.isEmpty()) return@pointerInput
                    val slopPx = 12.dp.toPx()
                    awaitPointerEventScope {
                        while (true) {
                            val first = awaitPointerEvent(PointerEventPass.Initial)
                            val down = first.changes.firstOrNull { it.pressed && !it.previousPressed }
                            if (down != null) {
                                val leftPadPx = 34.dp.toPx()
                                val rightPadPx = 8.dp.toPx()
                                val plotW = (size.width - leftPadPx - rightPadPx).coerceAtLeast(1f)
                                val startYVal = down.position.y
                                fun idxFor(x: Float): Int {
                                    val r = ((x - leftPadPx) / plotW).coerceIn(0f, 1f)
                                    return (r * points.lastIndex).roundToInt().coerceIn(0, points.lastIndex)
                                }
                                val startX = down.position.x
                                val downIdx = idxFor(startX)
                                val tapOnSame = selectedIndex == downIdx
                                var moved = false
                                if (!tapOnSame) selectedIndex = downIdx

                                while (true) {
                                    val ev = awaitPointerEvent(PointerEventPass.Initial)
                                    val pressedChanges = ev.changes.filter { it.pressed }
                                    if (pressedChanges.isEmpty()) {
                                        if (tapOnSame && !moved) selectedIndex = null
                                        break
                                    }
                                    val c = pressedChanges.first()
                                    val dx = c.position.x - startX
                                    val dy = c.position.y - startYVal
                                    if (!moved && abs(dx) > slopPx && abs(dx) > abs(dy)) moved = true
                                    if (moved) {
                                        // 吃掉横向拖动位移，避免外层 HorizontalPager 抢走手势翻面
                                        c.consume()
                                        val idx = idxFor(c.position.x)
                                        if (idx != selectedIndex) selectedIndex = idx
                                    }
                                }
                            }
                        }
                    }
                },
        ) {
            if (points.isEmpty()) return@Canvas
            val leftPad = 34.dp.toPx()
            val rightPad = 8.dp.toPx()
            val topPad = 10.dp.toPx()
            val bottomPad = 26.dp.toPx()
            val plotW = size.width - leftPad - rightPad
            val plotH = size.height - topPad - bottomPad

            val lo = scaleLo.value
            val hi = scaleHi.value
            val span = (hi - lo).coerceAtLeast(1f)

            fun xAt(i: Int): Float =
                leftPad + if (points.size <= 1) plotW / 2 else plotW * i / (points.size - 1)
            fun yAt(vYuan: Float): Float = (topPad + plotH * (1f - (vYuan - lo) / span)).coerceIn(topPad, size.height - bottomPad)

            val axisStyle = TextStyle(color = secondaryColor, fontSize = 10.sp, fontFamily = SerifNumber)
            val labelStyle = TextStyle(color = secondaryColor, fontSize = 9.5.sp, fontFamily = ChineseLight)

            val (ticks, axisFmt) = niceTicks(lo, hi, 4)
            var lastLabelY = Float.NaN
            val minLabelGapPx = 15.dp.toPx()
            ticks.forEachIndexed { g, v ->
                if (v < lo - span * 0.005f || v > hi + span * 0.005f) return@forEachIndexed
                val y = yAt(v).coerceIn(topPad, size.height - bottomPad)
                if (!lastLabelY.isNaN() && abs(lastLabelY - y) < minLabelGapPx) return@forEachIndexed
                lastLabelY = y
                drawLine(
                    color = if (g == 0) axisColor else gridColor,
                    start = Offset(leftPad, y),
                    end = Offset(size.width - rightPad, y),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = if (g == 0) null else PathEffect.dashPathEffect(floatArrayOf(4f, 7f)),
                )
                val t = axisFmt(v)
                val ml = textMeasurer.measure(t, axisStyle)
                drawText(textMeasurer, t, topLeft = Offset((leftPad - ml.size.width - 5.dp.toPx()).coerceAtLeast(0f), y - ml.size.height / 2f), style = axisStyle)
            }

            val baselineY = if (lo <= 0f && hi >= 0f) yAt(0f) else size.height - bottomPad
            val linePath = Path()
            val fillPath = Path()
            val p = progress.value
            val revealW = leftPad + plotW * p
            val clipPath = Path().apply { addRect(Rect(0f, 0f, revealW, size.height)) }

            points.forEachIndexed { i, pt ->
                val x = xAt(i)
                val y = yAt(pt.netCents.toFloat() / 100f)
                if (i == 0) {
                    linePath.moveTo(x, y)
                    fillPath.moveTo(x, baselineY)
                    fillPath.lineTo(x, y)
                } else {
                    linePath.lineTo(x, y)
                    fillPath.lineTo(x, y)
                }
            }
            fillPath.lineTo(xAt(points.lastIndex), baselineY)
            fillPath.close()

            withTransform({ clipPath(clipPath) }) {
                drawPath(
                    path = fillPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(accentColor.copy(alpha = 0.20f), Color.Transparent),
                        startY = topPad,
                        endY = size.height - bottomPad,
                    ),
                )
                drawPath(
                    path = linePath,
                    brush = Brush.horizontalGradient(listOf(accentColor.copy(alpha = 0.8f), accentColor)),
                    style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
            }

            points.forEachIndexed { i, pt ->
                val threshold = i.toFloat() / max(1, points.lastIndex).toFloat()
                val dotCol = when (metricMode) {
                    1 -> negColor
                    2 -> posColor
                    else -> if (pt.netCents >= 0) posColor else negColor
                }
                if (p >= threshold - 0.02f) {
                    val x = xAt(i)
                    val y = yAt(pt.netCents.toFloat() / 100f)
                    drawCircle(color = dotBgColor, radius = 3.2.dp.toPx(), center = Offset(x, y))
                    drawCircle(color = dotCol, radius = 2.1.dp.toPx(), center = Offset(x, y))
                }
                val isSel = selectedIndex == i
                if (isSel || i % 2 == 1 || points.size <= 6) {
                    val t = pt.label.ifBlank { "${i + 1}月" }
                    val st = if (isSel) labelStyle.copy(color = dotCol, fontSize = 11.sp, fontWeight = FontWeight.Normal) else labelStyle
                    val ml = textMeasurer.measure(t, st)
                    val txX = (xAt(i) - ml.size.width / 2f).coerceIn(0f, size.width - ml.size.width)
                    drawText(textMeasurer, t, topLeft = Offset(txX, size.height - bottomPad + 7.dp.toPx()), style = st)
                }
            }

            val sel = selectedIndex?.takeIf { it in points.indices }
            if (sel != null && selAlpha.value > 0.01f) {
                val gx = xAt(sel)
                val gy = yAt(points[sel].netCents.toFloat() / 100f)
                val pt = points[sel]
                val dotCol = when (metricMode) {
                    1 -> negColor
                    2 -> posColor
                    else -> if (pt.netCents >= 0) posColor else negColor
                }
                val sa = selAlpha.value.coerceIn(0f, 1f)
                val dp = dotPop.value.coerceAtLeast(0.05f)

                drawLine(
                    color = dotCol.copy(alpha = 0.38f * sa),
                    start = Offset(gx, topPad),
                    end = Offset(gx, size.height - bottomPad),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 6f)),
                )
                drawCircle(color = dotCol.copy(alpha = 0.16f * sa * dp), radius = (10.dp.toPx() * dp).coerceAtLeast(0f), center = Offset(gx, gy))
                drawCircle(color = dotBgColor, radius = (2.4.dp.toPx() + 4.2.dp.toPx() * dp).coerceAtLeast(0.5f), center = Offset(gx, gy))
                drawCircle(color = dotCol, radius = (2.4.dp.toPx() + 2.8.dp.toPx() * dp).coerceAtLeast(0.3f), center = Offset(gx, gy))

                val body = fmtMoney(abs(pt.netCents))
                val signed = when (metricMode) {
                    1 -> "-$body"
                    2 -> "+$body"
                    else -> (if (pt.netCents >= 0) "+" else "-") + body
                }
                val txt = "${pt.label}  $signed"
                val bStyle = TextStyle(color = textPrimary, fontSize = 14.sp, fontFamily = SerifNumber)
                val tl = textMeasurer.measure(txt, bStyle)
                val padH = 10.dp.toPx()
                val padV = 5.dp.toPx()
                val bw = tl.size.width + padH * 2
                val bh = tl.size.height + padV * 2
                val bx = (gx - bw / 2f).coerceIn(2.dp.toPx(), (size.width - bw - 2.dp.toPx()).coerceAtLeast(2.dp.toPx()))
                val aboveY = gy - 12.dp.toPx() - bh
                val by = if (aboveY >= 2.dp.toPx()) aboveY else (gy + 12.dp.toPx()).coerceAtMost(size.height - bottomPad - bh)

                drawRoundRect(color = bubbleBg.copy(alpha = bubbleBg.alpha * sa), topLeft = Offset(bx, by), size = Size(bw, bh), cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx()))
                drawRoundRect(color = dotCol.copy(alpha = 0.5f * sa), topLeft = Offset(bx, by), size = Size(bw, bh), cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx()), style = Stroke(width = 1.dp.toPx()))
                drawText(textMeasurer, txt, topLeft = Offset(bx + padH, by + padV - 1.dp.toPx()), style = bStyle.copy(color = textPrimary.copy(alpha = sa)))
            }
        }
    }
}

private fun niceTicks(lo: Float, hi: Float, count: Int): Pair<List<Float>, (Float) -> String> {
    val rawStep = ((hi - lo).coerceAtLeast(1f)) / count
    val mag = Math.pow(10.0, kotlin.math.floor(kotlin.math.ln(rawStep.toDouble()) / kotlin.math.ln(10.0))).toFloat()
    val norm = rawStep / mag
    val mult = when {
        norm <= 1f -> 1f
        norm <= 2f -> 2f
        norm <= 2.5f -> 2.5f
        norm <= 5f -> 5f
        else -> 10f
    }
    val step = mult * mag
    val niceLo = kotlin.math.floor(lo / step) * step
    val niceHi = kotlin.math.ceil(hi / step) * step
    val ticks = mutableListOf<Float>()
    var v = niceLo
    var guard = 0
    while (v <= niceHi + step * 0.01f && guard < 12) {
        ticks.add(if (abs(v) < step * 1e-4f) 0f else v)
        v += step
        guard++
    }
    val useWan = niceHi >= 20000f || niceLo <= -20000f
    val useK = !useWan && (niceHi >= 1000f || niceLo <= -1000f)
    fun trim1(x: Float, div: Float): String = "%.2f".format(x / div).trimEnd('0').trimEnd('.')
    val fmt: (Float) -> String = when {
        useWan -> { x -> if (abs(x) < 1f) "0" else "${trim1(x, 10000f)}万" }
        useK -> { x -> if (abs(x) < 1f) "0" else "${trim1(x, 1000f)}k" }
        else -> { x -> "${x.roundToInt()}" }
    }
    return Pair(ticks, fmt)
}
