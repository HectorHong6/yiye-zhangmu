package com.hongsang.ledger.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hongsang.ledger.core.Flow
import com.hongsang.ledger.data.TransactionEntity
import com.hongsang.ledger.ui.theme.ChineseLight
import com.hongsang.ledger.ui.theme.GlassColors
import com.hongsang.ledger.ui.theme.SerifNumber
import com.hongsang.ledger.ui.theme.colorForCategory
import java.text.DecimalFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val moneyFormat = DecimalFormat("#,##0.00")
private val timeFmt = DateTimeFormatter.ofPattern("MM-dd HH:mm").withZone(ZoneId.systemDefault())
private val dayHeaderFmt = DateTimeFormatter.ofPattern("M月d日").withZone(ZoneId.systemDefault())
private val dayOfWeekFmt = DateTimeFormatter.ofPattern("EEE", java.util.Locale.CHINESE).withZone(ZoneId.systemDefault())

fun fmtMoney(cents: Long): String {
    val abs = kotlin.math.abs(cents)
    return moneyFormat.format(abs / 100.0 + (abs % 100) / 100.0)
}

fun fmtNet(cents: Long): String = (if (cents >= 0) "+" else "-") + fmtMoney(cents)

fun incomeKindOf(tx: TransactionEntity): String = when {
    tx.flow == "REFUND" || tx.txType == "退款" -> "退款回款"
    tx.txType.contains("工资") || tx.txType.contains("代发") -> "工资代发"
    tx.txType.contains("卡存") -> "现金存入"
    tx.txType.contains("网转") -> "网银转账"
    tx.channel != null -> tx.channel
    else -> tx.txType.ifBlank { "其他收入" }
}

/**
 * 每笔账单的小框（无重边框的轻薄卡片）：
 * 左边花钱/赚钱的信息，右边细长衬线的 -/+ 金额。
 */
@Composable
fun BillItemCard(
    tx: TransactionEntity,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isIncome = tx.direction == "INCOME"
    val accent: Color = when {
        isIncome -> if (tx.flow == "REFUND") Color(0xFF7BB8D8) else GlassColors.Positive
        tx.flow == Flow.TRANSFER.name -> Color(0xFF9BB8F2)
        else -> colorForCategory(tx.category)
    }

    val netExpense = (tx.amountCents - tx.refundedCents).coerceAtLeast(0)
    val displayAmount = when {
        isIncome -> "+${fmtMoney(tx.amountCents)}"
        tx.refundedCents > 0 -> "-${fmtMoney(netExpense)}"
        else -> "-${fmtMoney(tx.amountCents)}"
    }
    val amountColor = if (isIncome) GlassColors.Positive else GlassColors.TextPrimary

    val shape = RoundedCornerShape(20.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Brush.verticalGradient(listOf(GlassColors.CardTop, GlassColors.CardBottom)))
            .then(if (!GlassColors.isDark) Modifier.border(width = 1.dp, color = Color(0x1A000000), shape = shape) else Modifier)
            .pressBounceClickable(pressedScale = 0.92f, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(androidx.compose.foundation.shape.CircleShape)
                .background(accent.copy(alpha = 0.85f)),
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = tx.merchant.ifBlank { tx.txType },
                color = GlassColors.TextPrimary,
                fontFamily = ChineseLight,
                fontWeight = FontWeight.Light,
                fontSize = 15.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = buildString {
                    append(timeFmt.format(Instant.ofEpochMilli(tx.occurredAt)))
                    append("  ·  ")
                    append(tagText(tx))
                },
                color = GlassColors.TextSecondary,
                fontFamily = ChineseLight,
                fontWeight = FontWeight.Light,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            text = displayAmount,
            color = amountColor,
            fontFamily = SerifNumber,
            fontWeight = FontWeight.Normal,
            fontSize = 24.sp,
        )
    }
}

private fun tagText(tx: TransactionEntity): String {
    val base = when {
        tx.flow == "REFUND" -> "退款回款"
        tx.flow == Flow.TRANSFER.name -> "资金划转"
        tx.flow == Flow.SPENDING.name && tx.direction == "EXPENSE" -> tx.category
        tx.txType.isNotBlank() -> tx.txType
        else -> "收入"
    }
    return if (tx.channel != null && !base.contains(tx.channel)) "$base · ${tx.channel}" else base
}
