package com.hongsang.ledger.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hongsang.ledger.data.TransactionEntity
import com.hongsang.ledger.ui.components.fmtMoney
import com.hongsang.ledger.ui.components.liquidGlass
import com.hongsang.ledger.ui.components.liquidGlassClickable
import com.hongsang.ledger.ui.theme.ChineseLight
import com.hongsang.ledger.ui.theme.GlassColors
import com.hongsang.ledger.ui.theme.SerifNumber
import com.hongsang.ledger.ui.theme.YuanSymbol
import com.hongsang.ledger.ui.theme.colorForCategory
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

private val detailDateFmt = DateTimeFormatter.ofPattern("yyyy年M月d日  HH:mm").withZone(ZoneId.systemDefault())

@Composable
fun TxDetailOverlay(
    tx: TransactionEntity,
    originRect: Rect,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val progress = remember { Animatable(0f) }
    var smsExpanded by remember { mutableStateOf(false) }

    val close: () -> Unit = {
        scope.launch {
            progress.animateTo(0f, tween(durationMillis = 260, easing = CubicBezierEasing(0.3f, 0f, 0.2f, 1f)))
            onDismiss()
        }
    }

    LaunchedEffect(Unit) {
        progress.animateTo(1f, tween(durationMillis = 430, easing = CubicBezierEasing(0.2f, 0.85f, 0.25f, 1f)))
    }

    BackHandler(onBack = close)

    val isIncome = tx.direction == "INCOME"
    val accent: Color = when {
        isIncome -> if (tx.flow == "REFUND") Color(0xFF7BB8D8) else GlassColors.Positive
        tx.flow == "TRANSFER" -> Color(0xFF9BB8F2)
        else -> colorForCategory(tx.category)
    }
    val amountColor = if (isIncome) GlassColors.Positive else GlassColors.TextPrimary
    val netExpense = (tx.amountCents - tx.refundedCents).coerceAtLeast(0)
    val displayAmount = when {
        isIncome -> "+${fmtMoney(tx.amountCents)}"
        tx.refundedCents > 0 -> "-${fmtMoney(netExpense)}"
        else -> "-${fmtMoney(tx.amountCents)}"
    }
    val flowLabel = when (tx.flow) {
        "REFUND" -> "退款回款"
        "TRANSFER" -> "资金划转"
        else -> if (isIncome) "日常收入" else "日常消费"
    }
    val categorySourceLabel = when (tx.categorySource) {
        "LEARNED" -> "商户规则学习"
        "MANUAL" -> "手动指定"
        else -> "自动分类"
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val screenW = with(density) { maxWidth.toPx() }
        val screenH = with(density) { maxHeight.toPx() }
        val targetW = screenW - with(density) { 40.dp.toPx() }
        val maxTargetH = screenH - with(density) { 136.dp.toPx() }
        val targetH = minOf(maxTargetH, with(density) { 590.dp.toPx() })
        val targetLeft = (screenW - targetW) / 2f
        val targetTop = (screenH - targetH) * 0.44f
        val targetWdp = with(density) { targetW.toDp() }
        val targetHdp = with(density) { targetH.toDp() }

        val p = progress.value
        val contentAlpha = ((p - 0.42f) / 0.58f).coerceIn(0f, 1f)
        val curLeft = originRect.left + (targetLeft - originRect.left) * p
        val curTop = originRect.top + (targetTop - originRect.top) * p
        val curW = (originRect.width + (targetW - originRect.width) * p).coerceAtLeast(1f)
        val curH = (originRect.height + (targetH - originRect.height) * p).coerceAtLeast(1f)
        val corner = 20.dp + (10.dp * p)
        val shape = RoundedCornerShape(corner)
        val cardBg = GlassColors.DialogBg
        val textPrimary = GlassColors.TextPrimary
        val textSecondary = GlassColors.TextSecondary
        val textMuted = GlassColors.TextMuted

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.62f * p))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = close,
                ),
        )

        Box(
            modifier = Modifier
                .offset { IntOffset(curLeft.roundToInt(), curTop.roundToInt()) }
                .requiredSize(with(density) { curW.toDp() }, with(density) { curH.toDp() })
                .clip(shape)
                .background(cardBg)
                .border(width = 1.dp, color = Color.White.copy(alpha = (if (GlassColors.isDark) 0.14f else 0.8f) * p), shape = shape),
        ) {
            // 固定目标尺寸的内部内容：展开时直接淡入，不随宽度变化反复重排
            Column(
                modifier = Modifier
                    .requiredSize(targetWdp, targetHdp)
                    .background(
                        Brush.linearGradient(
                            colors = listOf(accent.copy(alpha = 0.13f * p), Color.Transparent, cardBg),
                            start = Offset(0f, 0f),
                            end = Offset(targetW * 0.85f, targetH * 0.6f),
                        ),
                    )
                    .alpha(contentAlpha)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 26.dp, vertical = 22.dp),
            ) {
                // 顶部：分类标签 + 关闭键
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Box(
                        modifier = Modifier
                            .liquidGlass(RoundedCornerShape(14.dp), tint = accent, tintStrength = 0.16f)
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(6.dp).clip(CircleShape).background(accent))
                            Spacer(Modifier.width(6.dp))
                            Text(flowLabel, color = accent, fontFamily = ChineseLight, fontWeight = FontWeight.Light, fontSize = 11.sp)
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .liquidGlassClickable(CircleShape, onClick = close),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "关闭", tint = textSecondary, modifier = Modifier.size(16.dp))
                    }
                }

                Spacer(Modifier.height(24.dp))

                Text(
                    text = tx.merchant.ifBlank { tx.txType },
                    color = textSecondary,
                    fontFamily = ChineseLight,
                    fontWeight = FontWeight.Light,
                    fontSize = 15.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(8.dp))

                // 大金额主视觉
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = displayAmount,
                        color = amountColor,
                        fontFamily = SerifNumber,
                        fontSize = if (displayAmount.length > 9) 38.sp else 46.sp,
                        letterSpacing = (-0.5).sp,
                        lineHeight = 52.sp,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "¥",
                        color = amountColor.copy(alpha = 0.75f),
                        fontFamily = YuanSymbol,
                        fontWeight = FontWeight.Light,
                        fontSize = 24.sp,
                        modifier = Modifier.padding(bottom = 8.dp),
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = detailDateFmt.format(Instant.ofEpochMilli(tx.occurredAt)) + "  ·  " + (tx.channel ?: tx.txType),
                    color = textMuted,
                    fontFamily = ChineseLight,
                    fontWeight = FontWeight.Light,
                    fontSize = 12.sp,
                )

                if (tx.refundedCents > 0) {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "原消费 ${fmtMoney(tx.amountCents)}  ·  已退款冲减 ${fmtMoney(tx.refundedCents)}（不计入支出统计）",
                        color = accent,
                        fontFamily = ChineseLight,
                        fontWeight = FontWeight.Light,
                        fontSize = 11.sp,
                    )
                }

                Spacer(Modifier.height(24.dp))

                // 账户与余额信息块
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .liquidGlass(RoundedCornerShape(20.dp))
                        .padding(horizontal = 18.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("交易后余额", color = textMuted, fontFamily = ChineseLight, fontWeight = FontWeight.Light, fontSize = 11.sp)
                        Spacer(Modifier.height(4.dp))
                        Text("¥ ${fmtMoney(tx.balanceAfterCents)}", color = textPrimary, fontFamily = SerifNumber, fontSize = 26.sp)
                    }
                    Box(Modifier.width(1.dp).height(36.dp).background(Color.White.copy(alpha = 0.10f)))
                    Spacer(Modifier.width(18.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("付款/收款账户", color = textMuted, fontFamily = ChineseLight, fontWeight = FontWeight.Light, fontSize = 11.sp)
                        Spacer(Modifier.height(4.dp))
                        Text("工行卡  ${tx.cardTail}", color = textPrimary, fontFamily = ChineseLight, fontWeight = FontWeight.Light, fontSize = 16.sp)
                    }
                }

                Spacer(Modifier.height(20.dp))

                DetailRow("所属分类", "${tx.category} · $categorySourceLabel", accent)
                DetailRow("交易类型", tx.txType.ifBlank { "—" }, textPrimary)
                DetailRow("资金口径", flowLabel, textPrimary)

                Spacer(Modifier.height(14.dp))

                // 原始短信折叠卡
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .liquidGlass(RoundedCornerShape(18.dp))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { smsExpanded = !smsExpanded },
                        )
                        .padding(horizontal = 16.dp, vertical = 13.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Text("原始短信", color = textSecondary, fontFamily = ChineseLight, fontWeight = FontWeight.Light, fontSize = 12.sp)
                        Spacer(Modifier.weight(1f))
                        Text(if (smsExpanded) "收起" else "展开", color = textMuted, fontFamily = ChineseLight, fontWeight = FontWeight.Light, fontSize = 11.sp)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = tx.rawSms,
                        color = textMuted,
                        fontFamily = ChineseLight,
                        fontWeight = FontWeight.Light,
                        fontSize = 11.sp,
                        lineHeight = 17.sp,
                        maxLines = if (smsExpanded) 20 else 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

            }
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String, valueColor: Color) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = GlassColors.TextMuted, fontFamily = ChineseLight, fontWeight = FontWeight.Light, fontSize = 12.sp)
        Spacer(Modifier.width(16.dp))
        Text(
            value,
            color = valueColor,
            fontFamily = ChineseLight,
            fontWeight = FontWeight.Light,
            fontSize = 13.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
            textAlign = androidx.compose.ui.text.style.TextAlign.End,
        )
    }
}
