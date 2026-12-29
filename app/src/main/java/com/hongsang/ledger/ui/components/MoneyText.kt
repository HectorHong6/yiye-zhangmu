package com.hongsang.ledger.ui.components

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.hongsang.ledger.ui.theme.SerifNumber

/** 小数点后数字的缩放比例（与参考图一致，约 64%） */
const val DEFAULT_DECIMAL_SCALE = 0.64f

/**
 * 把 "3,817.40" / "+22,000.00" / "-21,520.76" 转成整数部分大、小数部分小的 AnnotatedString，
 * 小数点和小数位共用同一基线。若字符串不含小数点，则原样返回。
 */
fun moneyAnnotated(
    text: String,
    fontSize: TextUnit,
    decimalScale: Float = DEFAULT_DECIMAL_SCALE,
): AnnotatedString {
    val dot = text.lastIndexOf('.')
    if (dot < 0 || dot >= text.length - 1 || !text.substring(dot + 1).all { it.isDigit() }) {
        return AnnotatedString(text)
    }
    return buildAnnotatedString {
        append(text.substring(0, dot))
        withStyle(SpanStyle(fontSize = fontSize * decimalScale)) {
            append(text.substring(dot))
        }
    }
}

@Composable
fun MoneyText(
    text: String,
    color: Color,
    fontSize: TextUnit,
    modifier: Modifier = Modifier,
    fontWeight: FontWeight = FontWeight.Normal,
    letterSpacing: TextUnit = (-0.2).sp,
    decimalScale: Float = DEFAULT_DECIMAL_SCALE,
) {
    Text(
        text = moneyAnnotated(text, fontSize, decimalScale),
        color = color,
        fontFamily = SerifNumber,
        fontWeight = fontWeight,
        fontSize = fontSize,
        letterSpacing = letterSpacing,
        lineHeight = fontSize,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Clip,
        modifier = modifier,
        style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
    )
}
