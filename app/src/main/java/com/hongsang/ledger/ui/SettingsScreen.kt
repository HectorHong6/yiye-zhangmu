package com.hongsang.ledger.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hongsang.ledger.ui.components.liquidGlass
import com.hongsang.ledger.ui.components.liquidGlassClickable
import com.hongsang.ledger.ui.components.pressBounceClickable
import com.hongsang.ledger.ui.theme.ChineseLight
import com.hongsang.ledger.ui.theme.GlassColors
import com.hongsang.ledger.ui.theme.SerifNumber

data class ImportStats(
    val total: Int,
    val inserted: Int,
    val duplicate: Int,
    val ignored: Int,
)

@Composable
fun SettingsScreen(
    hasPermission: Boolean,
    totalCount: Int,
    latestBalanceCents: Long?,
    busy: Boolean,
    importProgressText: String,
    lastResult: ImportStats?,
    selectedRange: Int,
    onSelectRange: (Int) -> Unit,
    onClose: () -> Unit,
    onRequestPermission: () -> Unit,
    onImport: () -> Unit,
    isDarkTheme: Boolean,
    onToggleTheme: (Boolean) -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(GlassColors.BgTop, GlassColors.BgBottom))),
    ) {
        Column(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
            Spacer(Modifier.height(14.dp))
            Box(modifier = Modifier.padding(horizontal = 24.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .liquidGlassClickable(CircleShape, onClick = onClose),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Default.Close, contentDescription = "关闭", tint = GlassColors.TextPrimary, modifier = Modifier.size(19.dp))
                }
                Spacer(Modifier.width(14.dp))
                Column {
                    Text(
                        "账本与数据",
                        color = GlassColors.TextPrimary,
                        fontFamily = ChineseLight,
                        fontWeight = FontWeight.Light,
                        fontSize = 21.sp,
                        letterSpacing = 2.sp,
                    )
                    Text("Ledger & Data", color = GlassColors.TextMuted, fontFamily = SerifNumber, fontSize = 16.sp)
                }
            }

            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp),
            ) {
            Spacer(Modifier.height(20.dp))
            Spacer(Modifier.height(28.dp))

            // 资产概览卡
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(28.dp))
                    .background(Brush.verticalGradient(listOf(GlassColors.CardTop, GlassColors.CardBottom)))
                    .padding(24.dp),
            ) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(if (hasPermission) GlassColors.Positive else GlassColors.Negative),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            if (hasPermission) "工行短信已授权 · 实时监听中" else "未授权读取短信",
                            color = if (hasPermission) GlassColors.Positive else GlassColors.Negative,
                            fontFamily = ChineseLight,
                            fontWeight = FontWeight.Light,
                            fontSize = 12.sp,
                        )
                    }
                    Spacer(Modifier.height(18.dp))
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text("$totalCount", color = GlassColors.TextPrimary, fontFamily = SerifNumber, fontSize = 64.sp)
                        Spacer(Modifier.width(10.dp))
                        Text(
                            "笔账单已入库",
                            color = GlassColors.TextSecondary,
                            fontFamily = ChineseLight,
                            fontWeight = FontWeight.Light,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(bottom = 12.dp),
                        )
                    }
                    if (latestBalanceCents != null) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "最新卡片余额",
                            color = GlassColors.TextMuted,
                            fontFamily = ChineseLight,
                            fontWeight = FontWeight.Light,
                            fontSize = 11.sp,
                        )
                        Text("¥ ${"%.2f".format(latestBalanceCents / 100.0)}", color = GlassColors.TextSecondary, fontFamily = SerifNumber, fontSize = 26.sp)
                    }
                    if (!hasPermission) {
                        Spacer(Modifier.height(18.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .background(Color(0xFF6E8EF7))
                                .clickable(onClick = onRequestPermission)
                                .padding(vertical = 13.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("授权读取短信", color = Color.White, fontFamily = ChineseLight, fontSize = 14.sp)
                        }
                    }
                }
            }

            Spacer(Modifier.height(30.dp))

            Text(
                "重新获取之前的信息",
                color = GlassColors.TextPrimary,
                fontFamily = ChineseLight,
                fontWeight = FontWeight.Light,
                fontSize = 17.sp,
                letterSpacing = 1.sp,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "只扫描 95588 发来的短信，指纹自动去重，重复导入不会多出账单。",
                color = GlassColors.TextSecondary,
                fontFamily = ChineseLight,
                fontWeight = FontWeight.Light,
                fontSize = 12.sp,
            )
            Spacer(Modifier.height(18.dp))

            val ranges = listOf(
                listOf(30, "30", "近 30 天", "适合补一下这阵子漏掉的动账"),
                listOf(365, "365", "近一年", "覆盖大部分日常开销复盘"),
                listOf(0, "All", "全部历史", "把短信收件箱里所有工行记录补齐"),
            )

            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                ranges.forEach { item ->
                val days = item[0] as Int
                val num = item[1] as String
                val title = item[2] as String
                val desc = item[3] as String
                    val selected = selectedRange == days
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .liquidGlass(
                                shape = RoundedCornerShape(22.dp),
                                tint = if (selected) GlassColors.AccentBlue else Color.Unspecified,
                                tintStrength = if (selected) 0.14f else 0f,
                            )
                            .pressBounceClickable(pressedScale = 0.93f, enabled = !busy) { onSelectRange(days) }
                            .padding(horizontal = 20.dp, vertical = 18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            num,
                            color = if (selected) GlassColors.AccentBlue else GlassColors.TextPrimary,
                            fontFamily = SerifNumber,
                            fontSize = 38.sp,
                            modifier = Modifier.width(78.dp),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(title, color = GlassColors.TextPrimary, fontFamily = ChineseLight, fontWeight = FontWeight.Light, fontSize = 15.sp)
                            Spacer(Modifier.height(4.dp))
                            Text(desc, color = GlassColors.TextSecondary, fontFamily = ChineseLight, fontWeight = FontWeight.Light, fontSize = 11.sp)
                        }
                    }
                }
            }

            Spacer(Modifier.height(22.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .liquidGlassClickable(
                        shape = RoundedCornerShape(24.dp),
                        enabled = !busy,
                        tint = GlassColors.AccentBlue,
                        tintStrength = 0.10f,
                        onClick = onImport,
                    )
                    .padding(vertical = 17.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    if (busy) importProgressText.ifBlank { "正在同步…" } else "开始获取",
                    color = GlassColors.TextPrimary,
                    fontFamily = ChineseLight,
                    fontWeight = FontWeight.Normal,
                    fontSize = 15.sp,
                    letterSpacing = 3.sp,
                )
            }

            if (lastResult != null) {
                Spacer(Modifier.height(20.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(24.dp))
                        .background(GlassColors.CardTop)
                        .padding(20.dp),
                ) {
                    Text("上次同步结果", color = GlassColors.TextSecondary, fontFamily = ChineseLight, fontWeight = FontWeight.Light, fontSize = 12.sp)
                    Spacer(Modifier.height(14.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        ResultStat("扫描短信", lastResult.total, GlassColors.TextPrimary)
                        ResultStat("新增入账", lastResult.inserted, GlassColors.Positive)
                        ResultStat("重复跳过", lastResult.duplicate, GlassColors.TextSecondary)
                        ResultStat("无关短信", lastResult.ignored, GlassColors.TextMuted)
                    }
                }
            }


            Spacer(Modifier.height(30.dp))

            Text(
                "外观主题",
                color = GlassColors.TextPrimary,
                fontFamily = ChineseLight,
                fontWeight = FontWeight.Light,
                fontSize = 17.sp,
                letterSpacing = 1.sp,
            )
            Spacer(Modifier.height(14.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(GlassColors.ChipBg)
                    .padding(4.dp),
            ) {
                ThemeOptionCard("墨黑", Color(0xFF000000), Color(0xFFF4F1EA), selected = isDarkTheme, modifier = Modifier.weight(1f)) { onToggleTheme(true) }
                Spacer(Modifier.width(8.dp))
                ThemeOptionCard("纸白", Color(0xFFFFFFFF), Color(0xFF1D1B18), selected = !isDarkTheme, modifier = Modifier.weight(1f)) { onToggleTheme(false) }
            }

            Spacer(Modifier.height(40.dp))
            }
        }
    }
}

@Composable
private fun ThemeOptionCard(label: String, bg: Color, fg: Color, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(vertical = 18.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = fg, fontFamily = ChineseLight, fontWeight = if (selected) FontWeight.Normal else FontWeight.Light, fontSize = 15.sp)
    }
}

@Composable
private fun ResultStat(label: String, value: Int, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text("$value", color = color, fontFamily = SerifNumber, fontSize = 30.sp)
        Spacer(Modifier.height(2.dp))
        Text(label, color = GlassColors.TextMuted, fontFamily = ChineseLight, fontWeight = FontWeight.Light, fontSize = 10.sp)
    }
}
