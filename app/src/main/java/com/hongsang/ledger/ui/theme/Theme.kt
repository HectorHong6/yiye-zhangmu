package com.hongsang.ledger.ui.theme

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hongsang.ledger.R

val LocalIsDarkTheme = staticCompositionLocalOf { true }

val GlassColors: GlassPalette
    @Composable get() = if (LocalIsDarkTheme.current) DarkPalette else LightPalette

class GlassPalette(
    val isDark: Boolean,
    val BgTop: Color,
    val BgBottom: Color,
    val StickyBg: Color,
    val TextPrimary: Color,
    val TextSecondary: Color,
    val TextMuted: Color,
    val Positive: Color,
    val Negative: Color,
    val Neutral: Color,
    val CardTop: Color,
    val CardBottom: Color,
    val CardSelectedTop: Color,
    val CardSelectedBottom: Color,
    val TrackColor: Color,
    val AxisColor: Color,
    val GridColor: Color,
    val DialogBg: Color,
    val ChipBg: Color,
    val AccentBlue: Color,
    val AccentPurple: Color,
)

private val DarkPalette = GlassPalette(
    isDark = true,
    BgTop = Color(0xFF000000),
    BgBottom = Color(0xFF000000),
    StickyBg = Color(0xFF000000),
    TextPrimary = Color(0xFFF4F1EA),
    TextSecondary = Color(0x9ED6D5E2),
    TextMuted = Color(0x61D6D5E2),
    Positive = Color(0xFF8CD6B5),
    Negative = Color(0xFFE88E84),
    Neutral = Color(0xFFF4F1EA),
    CardTop = Color(0x14FFFFFF),
    CardBottom = Color(0x09FFFFFF),
    CardSelectedTop = Color(0x2B7E9BF5),
    CardSelectedBottom = Color(0x1A9C7BF5),
    TrackColor = Color(0x12FFFFFF),
    AxisColor = Color(0x33FFFFFF),
    GridColor = Color(0x14FFFFFF),
    DialogBg = Color(0xFF121212),
    ChipBg = Color(0x1AFFFFFF),
    AccentBlue = Color(0xFFB8CBFF),
    AccentPurple = Color(0xFFB295E3),
)

private val LightPalette = GlassPalette(
    isDark = false,
    BgTop = Color(0xFFFFFFFF),
    BgBottom = Color(0xFFFFFFFF),
    StickyBg = Color(0xFFFFFFFF),
    TextPrimary = Color(0xFF1D1B18),
    TextSecondary = Color(0xA62B2823),
    TextMuted = Color(0x662B2823),
    Positive = Color(0xFF2D8A63),
    Negative = Color(0xFFC45247),
    Neutral = Color(0xFF1D1B18),
    CardTop = Color(0xFFFFFFFF),
    CardBottom = Color(0xFFFFFFFF),
    CardSelectedTop = Color(0x266B86E8),
    CardSelectedBottom = Color(0x1A8C6BD8),
    TrackColor = Color(0x17000000),
    AxisColor = Color(0x33000000),
    GridColor = Color(0x1A000000),
    DialogBg = Color(0xFFFFFFFF),
    ChipBg = Color(0x14000000),
    AccentBlue = Color(0xFF3E63DD),
    AccentPurple = Color(0xFF7B56C6),
)

val CategoryPalette = mapOf(
    "餐饮" to Color(0xFFF05E44),
    "出行" to Color(0xFF2B9CF0),
    "购物" to Color(0xFFA664F5),
    "生活服务" to Color(0xFFF0B429),
    "留学·生活费" to Color(0xFF22C493),
    "其他" to Color(0xFF7C90C2),
)

val SliceFallbackColors = listOf(
    Color(0xFFF05E44), Color(0xFF2B9CF0), Color(0xFFA664F5),
    Color(0xFFF0B429), Color(0xFF22C493), Color(0xFF7C90C2),
)

fun colorForCategory(name: String, index: Int = 0): Color =
    CategoryPalette[name] ?: SliceFallbackColors[index % SliceFallbackColors.size]

val IncomeColors = listOf(
    Color(0xFF22C493), Color(0xFF2B9CF0), Color(0xFFA664F5),
    Color(0xFFF0B429), Color(0xFFF05E44), Color(0xFF7C90C2),
)

val SerifNumber = FontFamily(
    Font(R.font.inter_tight_bold, FontWeight.Bold),
)

/** 人民币符号用系统无衬线，字形端正 */
val SlenderNumber = FontFamily(
    Font(R.font.instrument_serif, FontWeight.Normal),
)

val YuanSymbol = FontFamily(Font(R.font.inter_tight_bold, FontWeight.Bold))

val ChineseLight = FontFamily.SansSerif

private val DarkScheme = darkColorScheme(
    primary = Color(0xFF9CB8F2),
    secondary = Color(0xFFB295E3),
    background = Color(0xFF000000),
    surface = Color(0xFF121212),
    onBackground = Color(0xFFF4F1EA),
    onSurface = Color(0xFFF4F1EA),
    onSurfaceVariant = Color(0x9ED6D5E2),
)

private val LightScheme = lightColorScheme(
    primary = Color(0xFF3E63DD),
    secondary = Color(0xFF7B56C6),
    background = Color(0xFFF6F3EC),
    surface = Color(0xFFF7F4EE),
    onBackground = Color(0xFF1D1B18),
    onSurface = Color(0xFF1D1B18),
    onSurfaceVariant = Color(0x8C2B2823),
)

@Composable
fun LedgerGlassTheme(isDark: Boolean, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalIsDarkTheme provides isDark) {
        MaterialTheme(
            colorScheme = if (isDark) DarkScheme else LightScheme,
            typography = Typography(),
            content = content,
        )
    }
}

@Composable
fun AuroraBackground(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val p = GlassColors
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(if (p.isDark) Color(0xFF000000) else Color(0xFFFFFFFF)),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            return@Canvas
            val a1 = 0.14f
            val a2 = 0.12f
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFF6E8EF7).copy(alpha = a1), Color.Transparent),
                    center = Offset(w * 0.12f, h * 0.14f),
                    radius = w * 1.0f,
                ),
            )
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFFB295E3).copy(alpha = a2), Color.Transparent),
                    center = Offset(w * 0.92f, h * 0.45f),
                    radius = w * 1.0f,
                ),
            )
        }
        content()
    }
}

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 24.dp,
    contentPadding: Dp = 18.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val p = GlassColors
    val shape = RoundedCornerShape(cornerRadius)
    var base = modifier
        .clip(shape)
        .background(Brush.verticalGradient(listOf(p.CardTop, p.CardBottom)))
        .border(width = 1.dp, color = if (p.isDark) Color(0x1AFFFFFF) else Color(0x1A000000), shape = shape)
    if (onClick != null) {
        val interactionSource = remember { MutableInteractionSource() }
        base = base.clickable(interactionSource = interactionSource, indication = null, onClick = onClick)
    }
    Box(modifier = base.padding(contentPadding), content = content)
}
