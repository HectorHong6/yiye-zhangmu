package com.hongsang.ledger.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hongsang.ledger.data.CategoryTotal
import com.hongsang.ledger.data.MonthlySummary
import com.hongsang.ledger.ui.components.DonutChart
import com.hongsang.ledger.ui.components.NetLineChart
import com.hongsang.ledger.ui.components.NetPoint
import com.hongsang.ledger.ui.components.Slice
import com.hongsang.ledger.ui.components.fmtMoney
import com.hongsang.ledger.ui.components.liquidGlass
import com.hongsang.ledger.ui.components.liquidGlassClickable
import com.hongsang.ledger.ui.components.pressBounceClickable
import com.hongsang.ledger.ui.components.fmtNet
import com.hongsang.ledger.ui.theme.ChineseLight
import com.hongsang.ledger.ui.theme.GlassColors
import com.hongsang.ledger.ui.theme.SerifNumber
import com.hongsang.ledger.ui.theme.colorForCategory
import java.time.LocalDate

data class BillPeriodItem(
    val key: String,
    val title: String,
    val shortTitle: String,
    val spendingCents: Long,
    val incomeCents: Long,
    val byCategory: List<CategoryTotal>,
    val outflowExtraCents: Long = 0L,
) {
    val netCents: Long get() = incomeCents - spendingCents - outflowExtraCents
}

@Composable
fun StatsBillsScreen(
    initialTab: Int,
    months: List<MonthlySummary>,
    years: List<Int>,
    selectedYear: Int,
    onYearChange: (Int) -> Unit,
    onBack: () -> Unit,
) {
    var tab by remember { mutableStateOf(initialTab) }
    var expandKey by remember { mutableStateOf<String?>(null) }
    var metricMode by remember { mutableStateOf(0) }
    val listState = rememberLazyListState()

    val chartKey = "$tab-$selectedYear-${months.size}"

    val items: List<BillPeriodItem> = if (tab == 0) {
        months.filter { it.year == selectedYear }.map { m ->
            BillPeriodItem(
                key = m.key,
                title = "${m.year}年${m.month}月",
                shortTitle = "${m.month}月",
                spendingCents = m.spendingCents,
                incomeCents = m.incomeCents,
                byCategory = m.byCategory,
                outflowExtraCents = m.transferCents,
            )
        }.asReversed()
    } else {
        years.sortedDescending().map { y ->
            val list = months.filter { it.year == y }
            BillPeriodItem(
                key = "year-$y",
                title = "${y}年",
                shortTitle = "${y}年",
                spendingCents = list.sumOf { it.spendingCents },
                incomeCents = list.sumOf { it.incomeCents },
                byCategory = mergeCategories(list.flatMap { it.byCategory }),
                outflowExtraCents = list.sumOf { it.transferCents },
            )
        }
    }

    val yearMonths = (1..12).map { mNum -> months.firstOrNull { it.year == selectedYear && it.month == mNum } }
    val linePoints = when (metricMode) {
        1 -> yearMonths.mapIndexed { i, m -> NetPoint("${i + 1}月", m?.spendingCents ?: 0L) }
        2 -> yearMonths.mapIndexed { i, m -> NetPoint("${i + 1}月", m?.incomeCents ?: 0L) }
        else -> yearMonths.mapIndexed { i, m -> NetPoint("${i + 1}月", m?.let { it.incomeCents - it.spendingCents - it.transferCents } ?: 0L) }
    }

    LaunchedEffect(tab, selectedYear) {
        listState.scrollToItem(0)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(horizontal = 20.dp),
    ) {
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .liquidGlassClickable(RoundedCornerShape(18.dp), onClick = onBack),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Default.ArrowBack, contentDescription = "返回", tint = GlassColors.TextPrimary, modifier = Modifier.width(18.dp))
            }
            Spacer(Modifier.width(12.dp))
            Row(
                modifier = Modifier
                    .liquidGlass(RoundedCornerShape(22.dp))
                    .padding(3.dp),
            ) {
                SegmentChip("月度账单", selected = tab == 0) { tab = 0; expandKey = null }
                SegmentChip("年度账单", selected = tab == 1) { tab = 1; expandKey = null }
            }
            Spacer(Modifier.weight(1f))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Default.KeyboardArrowLeft,
                    contentDescription = "上一年",
                    tint = GlassColors.TextSecondary,
                    modifier = Modifier
                        .size(24.dp)
                        .clickable { onYearChange(selectedYear - 1) },
                )
                Text(
                    "$selectedYear",
                    color = GlassColors.TextPrimary,
                    fontFamily = SerifNumber,
                    fontSize = 24.sp,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
                Icon(
                    Icons.Default.KeyboardArrowRight,
                    contentDescription = "下一年",
                    tint = if (selectedYear < LocalDate.now().year) GlassColors.TextSecondary else GlassColors.TextMuted,
                    modifier = Modifier
                        .size(24.dp)
                        .clickable(enabled = selectedYear < LocalDate.now().year) { onYearChange(selectedYear + 1) },
                )
            }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (tab == 0) {
                item(key = "net-chart") {
                    val density = LocalDensity.current
                    val collapseRangePx = with(density) { 210.dp.toPx() }
                    val collapseTarget by remember {
                        derivedStateOf {
                            if (listState.firstVisibleItemIndex > 0) 1f
                            else (listState.firstVisibleItemScrollOffset / collapseRangePx).coerceIn(0f, 1f)
                        }
                    }
                    val collapseAnim by animateFloatAsState(
                        targetValue = collapseTarget,
                        animationSpec = spring(dampingRatio = 0.80f, stiffness = 420f),
                        label = "chartCollapse",
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(236.dp)
                            .clipToBounds(),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .alpha(1f - (collapseAnim * 1.35f).coerceIn(0f, 1f))
                                .graphicsLayer {
                                    translationY = -collapseAnim * 150.dp.toPx()
                                    val sc = 1f - collapseAnim * 0.12f
                                    scaleX = sc
                                    scaleY = sc
                                }
                                .padding(top = (16f * (1f - collapseAnim)).dp),
                        ) {
                        NetLineChart(
                            points = linePoints,
                            progressKey = "$chartKey-$metricMode",
                            yearLabel = "$selectedYear",
                            metricMode = metricMode,
                            onMetricChange = { metricMode = it },
                        )
                        }
                    }
                }
            } else {
                item(key = "year-header") {
                    Spacer(Modifier.height(18.dp))
                    Text("年度账本", color = GlassColors.TextSecondary, fontFamily = ChineseLight, fontWeight = FontWeight.Light, fontSize = 13.sp, letterSpacing = 2.sp)
                }
            }

            if (items.isEmpty()) {
                item {
                    Text("这一年还没有账单数据", color = GlassColors.TextSecondary, fontSize = 14.sp)
                }
            }

            items(items, key = { it.key }) { item ->
                val expanded = expandKey == item.key
                BillSummaryCard(
                    item = item,
                    expanded = expanded,
                    replayKey = expanded,
                    onToggle = { expandKey = if (expanded) null else item.key },
                )
            }

            item { Spacer(Modifier.height(40.dp)) }
        }
    }
}

@Composable
private fun SegmentChip(text: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .then(
                if (selected) Modifier.liquidGlass(RoundedCornerShape(19.dp), tint = Color.White, tintStrength = 0.10f)
                else Modifier.clip(RoundedCornerShape(19.dp))
            )
            .pressBounceClickable(pressedScale = 0.83f, onClick = onClick)
            .padding(horizontal = 15.dp, vertical = 7.dp),
    ) {
        Text(
            text,
            color = if (selected) GlassColors.TextPrimary else GlassColors.TextSecondary,
            fontFamily = ChineseLight,
            fontWeight = if (selected) FontWeight.Normal else FontWeight.Light,
            fontSize = 13.sp,
        )
    }
}

@Composable
private fun BillSummaryCard(
    item: BillPeriodItem,
    expanded: Boolean,
    replayKey: Any?,
    onToggle: () -> Unit,
) {
    val shape = RoundedCornerShape(24.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Brush.verticalGradient(listOf(GlassColors.CardTop, GlassColors.CardBottom)))
            .then(if (!GlassColors.isDark) Modifier.border(width = 1.dp, color = Color(0x1A000000), shape = shape) else Modifier)
            .pressBounceClickable(pressedScale = 0.93f, onClick = onToggle)
            .animateContentSize(tween(360))
            .heightIn(min = 112.dp)
            .padding(horizontal = 20.dp, vertical = 20.dp),
    ) {
        if (!expanded) {
            // 收起态：至少占满整行宽度，左缩略细环 + 标题，右三行小字+数字
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    val slices = categorySlices(item.byCategory)
                    DonutChart(
                        slices = slices,
                        size = 60.dp,
                        strokeWidth = 9.dp,
                        centerLabel = "",
                        centerValue = "",
                        replayKey = null,
                        interactive = false,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        item.shortTitle,
                        color = GlassColors.TextSecondary,
                        fontFamily = ChineseLight,
                        fontWeight = FontWeight.Light,
                        fontSize = 11.sp,
                    )
                }
                Spacer(Modifier.width(28.dp))
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SmallStatRow("支出", "-${fmtMoney(item.spendingCents)}", GlassColors.Negative)
                    SmallStatRow("收入", "+${fmtMoney(item.incomeCents)}", GlassColors.Positive)
                    SmallStatRow(
                        "净增减",
                        fmtNet(item.netCents),
                        if (item.netCents >= 0) GlassColors.Positive else GlassColors.Negative,
                    )
                }
            }
        } else {
            // 展开态：圆环最上方居中 -> 花费分类展示 -> 三个指标均分一排（放大的标签在数字上方）
            Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    item.title,
                    color = GlassColors.TextSecondary,
                    fontFamily = ChineseLight,
                    fontWeight = FontWeight.Light,
                    fontSize = 13.sp,
                    letterSpacing = 2.sp,
                )
                Spacer(Modifier.height(14.dp))
                DonutChart(
                    slices = categorySlices(item.byCategory),
                    size = 218.dp,
                    strokeWidth = 17.dp,
                    centerLabel = "净增减",
                    centerValue = fmtNet(item.netCents),
                    centerFontSize = 32.sp,
                    replayKey = replayKey,
                )
                Spacer(Modifier.height(20.dp))
                CategoryLegendList(item.byCategory)
                Spacer(Modifier.height(22.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    BigMetricCol("支出", "-${fmtMoney(item.spendingCents)}", GlassColors.Negative, Modifier.weight(1f))
                    BigMetricCol("收入", "+${fmtMoney(item.incomeCents)}", GlassColors.Positive, Modifier.weight(1f))
                    BigMetricCol(
                        "净增减",
                        fmtNet(item.netCents),
                        if (item.netCents >= 0) GlassColors.Positive else GlassColors.Negative,
                        Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun SmallStatRow(label: String, value: String, color: Color) {
    Row(verticalAlignment = Alignment.Bottom) {
        Text(
            label,
            color = GlassColors.TextSecondary,
            fontFamily = ChineseLight,
            fontWeight = FontWeight.Light,
            fontSize = 11.sp,
            modifier = Modifier.width(44.dp),
        )
        Spacer(Modifier.width(28.dp))
        Text(
            value,
            color = color,
            fontFamily = SerifNumber,
            fontWeight = FontWeight.Normal,
            fontSize = 22.sp,
            letterSpacing = (-0.3).sp,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
private fun BigMetricCol(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            label,
            color = GlassColors.TextSecondary,
            fontFamily = ChineseLight,
            fontWeight = FontWeight.Light,
            fontSize = 14.sp,
            letterSpacing = 1.sp,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            value,
            color = color,
            fontFamily = SerifNumber,
            fontWeight = FontWeight.Normal,
            fontSize = if (value.length > 9) 18.sp else 22.sp,
            maxLines = 1,
        )
    }
}

@Composable
private fun CategoryLegendList(categories: List<CategoryTotal>) {
    val nonZero = categories.filter { it.totalCents > 0 }
    if (nonZero.isEmpty()) {
        Text("该周期暂无分类支出", color = GlassColors.TextMuted, fontSize = 12.sp)
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        nonZero.chunked(2).forEach { pair ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                pair.forEach { c ->
                    Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(7.dp).clip(RoundedCornerShape(4.dp)).background(colorForCategory(c.category)))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            c.category,
                            color = GlassColors.TextSecondary,
                            fontFamily = ChineseLight,
                            fontWeight = FontWeight.Light,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            fmtMoney(c.totalCents),
                            color = GlassColors.TextPrimary,
                            fontFamily = SerifNumber,
                            fontSize = 17.sp,
                        )
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

fun categorySlices(categories: List<CategoryTotal>): List<Slice> =
    categories.filter { it.totalCents > 0 }.mapIndexed { i, c ->
        Slice(c.category, c.totalCents, colorForCategory(c.category, i))
    }

private fun mergeCategories(list: List<CategoryTotal>): List<CategoryTotal> =
    list.groupBy { it.category }
        .map { (cat, items) -> CategoryTotal(cat, items.sumOf { it.totalCents }, items.sumOf { it.txCount }) }
        .sortedByDescending { it.totalCents }
