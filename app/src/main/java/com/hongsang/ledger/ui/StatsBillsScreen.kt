package com.hongsang.ledger.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hongsang.ledger.LedgerApp
import com.hongsang.ledger.core.TimeRanges
import com.hongsang.ledger.data.CategoryTotal
import com.hongsang.ledger.data.MonthlySummary
import com.hongsang.ledger.ui.components.DonutChart
import com.hongsang.ledger.ui.components.MoneyText
import com.hongsang.ledger.ui.components.NetLineChart
import com.hongsang.ledger.ui.components.NetPoint
import com.hongsang.ledger.ui.components.Slice
import com.hongsang.ledger.ui.components.fmtMoney
import com.hongsang.ledger.ui.components.fmtNet
import com.hongsang.ledger.ui.components.liquidGlass
import com.hongsang.ledger.ui.components.liquidGlassClickable
import com.hongsang.ledger.ui.components.pressBounceClickable
import com.hongsang.ledger.ui.theme.ChineseLight
import com.hongsang.ledger.ui.theme.GlassColors
import com.hongsang.ledger.ui.theme.SerifNumber
import com.hongsang.ledger.ui.theme.colorForCategory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId

data class BillPeriodItem(
    val key: String,
    val title: String,
    val shortTitle: String,
    val startMillis: Long,
    val endMillisExclusive: Long,
    val spendingCents: Long,
    val incomeCents: Long,
    val byCategory: List<CategoryTotal>,
    val outflowExtraCents: Long = 0L,
) {
    val netCents: Long get() = incomeCents - spendingCents - outflowExtraCents
}

data class TopMerchantItem(
    val merchant: String,
    val category: String,
    val totalCents: Long,
)

@Composable
fun StatsBillsScreen(
    initialTab: Int,
    months: List<MonthlySummary>,
    years: List<Int>,
    selectedYear: Int,
    onYearChange: (Int) -> Unit,
    onBack: () -> Unit,
    dataVersion: Int = 0,
) {
    val context = LocalContext.current
    val app = remember { context.applicationContext as LedgerApp }
    val zone = remember { ZoneId.systemDefault() }
    val scope = rememberCoroutineScope()

    val today = LocalDate.now()
    val pagerState = rememberPagerState(initialPage = initialTab.coerceIn(0, 1)) { 2 }
    var tabSwitchJob by remember { mutableStateOf<Job?>(null) }
    var tab by remember { mutableStateOf(initialTab.coerceIn(0, 1)) }
    val monthlyListState = rememberLazyListState()
    val yearlyListState = rememberLazyListState()

    // 手指左右滑动停靠后同步顶部分段按钮高亮
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }.collectLatest { page ->
            tab = page
            monthlyListState.scrollToItem(0)
            yearlyListState.scrollToItem(0)
        }
    }

    // 月度账单只收「已过完的自然月」：今年到上个月为止，往年到 12 月
    val completedMonths: (Int) -> List<MonthlySummary> = { y ->
        months.filter { m ->
            m.year == y && (m.year < today.year || (m.year == today.year && m.month < today.monthValue))
        }.sortedByDescending { it.month }
    }

    val itemsByTab: List<List<BillPeriodItem>> = listOf(
        completedMonths(selectedYear).map { m ->
            BillPeriodItem(
                key = m.key,
                title = "${m.year}年${m.month}月",
                shortTitle = "${m.month}月",
                startMillis = m.startMillis,
                endMillisExclusive = m.endMillisExclusive,
                spendingCents = m.spendingCents,
                incomeCents = m.incomeCents,
                byCategory = m.byCategory,
                outflowExtraCents = m.transferCents,
            )
        },
        years.filter { it <= today.year }.sortedDescending().map { y ->
            val list = completedMonths(y)
            val start = TimeRanges.month(y, 1, zone).startMillis
            val end = TimeRanges.month(y, 12, zone).endMillisExclusive
            BillPeriodItem(
                key = "year-$y",
                title = "${y}年",
                shortTitle = "${y}年",
                startMillis = start,
                endMillisExclusive = end,
                spendingCents = list.sumOf { it.spendingCents },
                incomeCents = list.sumOf { it.incomeCents },
                byCategory = mergeCategories(list.flatMap { it.byCategory }),
                outflowExtraCents = list.sumOf { it.transferCents },
            )
        },
    )

    // 折线图同样只画已过完的月份（横轴点数与标签一起减少）
    val lastCompletedMonth = if (selectedYear < today.year) 12 else (today.monthValue - 1).coerceAtLeast(1)
    val yearMonths = (1..lastCompletedMonth).map { mNum ->
        months.firstOrNull { it.year == selectedYear && it.month == mNum }
    }

    val selectTab: (Int) -> Unit = { target ->
        tab = target
        tabSwitchJob?.cancel()
        tabSwitchJob = scope.launch {
            try {
                pagerState.animateScrollToPage(target, animationSpec = tween(420))
            } catch (_: CancellationException) {
            } catch (_: Exception) {
                pagerState.scrollToPage(target)
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding(),
    ) {
        Spacer(Modifier.height(8.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
        ) {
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
                SegmentChip("月度账单", selected = tab == 0) { selectTab(0) }
                SegmentChip("年度账单", selected = tab == 1) { selectTab(1) }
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
                    tint = if (selectedYear < today.year) GlassColors.TextSecondary else GlassColors.TextMuted,
                    modifier = Modifier
                        .size(24.dp)
                        .clickable(enabled = selectedYear < today.year) { onYearChange(selectedYear + 1) },
                )
            }
        }

        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxWidth().weight(1f),
            beyondViewportPageCount = 1,
        ) { page ->
            BillPeriodList(
                tab = page,
                items = itemsByTab[page],
                listState = if (page == 0) monthlyListState else yearlyListState,
                months = months,
                yearMonths = if (page == 0) yearMonths else emptyList(),
                selectedYear = selectedYear,
                dataVersion = dataVersion,
                queryTopMerchants = { startMs, endMs ->
                    withContext(Dispatchers.IO) {
                        val top = app.repository.expenseByMerchant(startMs, endMs).take(3)
                        if (top.isEmpty()) emptyList()
                        else {
                            val txs = app.repository.between(startMs, endMs)
                            val catByMerchant = txs.filter {
                                it.direction == "EXPENSE" && it.flow == "SPENDING" &&
                                    it.amountCents > it.refundedCents
                            }.groupBy({ it.merchant }, { it.category to (it.amountCents - it.refundedCents) })
                            top.map { m ->
                                val bestCat = catByMerchant[m.merchant].orEmpty()
                                    .groupBy({ it.first }, { it.second })
                                    .maxByOrNull { e -> e.value.sum() }?.key ?: "其他"
                                TopMerchantItem(merchant = m.merchant, category = bestCat, totalCents = m.totalCents)
                            }
                        }
                    }
                },
            )
        }
    }
}

@Composable
private fun BillPeriodList(
    tab: Int,
    items: List<BillPeriodItem>,
    listState: LazyListState,
    months: List<MonthlySummary>,
    yearMonths: List<MonthlySummary?>,
    selectedYear: Int,
    dataVersion: Int,
    queryTopMerchants: suspend (Long, Long) -> List<TopMerchantItem>,
) {
    var expandKey by remember { mutableStateOf<String?>(null) }
    var metricMode by remember { mutableStateOf(0) }
    val topCache = remember { mutableMapOf<String, List<TopMerchantItem>>() }
    LaunchedEffect(dataVersion) { topCache.clear() }
    val chartKey = "$tab-$selectedYear-${months.size}"

    val linePoints = when (metricMode) {
        1 -> yearMonths.mapIndexed { i, m -> NetPoint("${i + 1}月", m?.spendingCents ?: 0L) }
        2 -> yearMonths.mapIndexed { i, m -> NetPoint("${i + 1}月", m?.incomeCents ?: 0L) }
        else -> yearMonths.mapIndexed { i, m -> NetPoint("${i + 1}月", m?.let { it.incomeCents - it.spendingCents - it.transferCents } ?: 0L) }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 20.dp),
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
                // 弹簧会冲过目标（最高约 1.015），越界值不能直接拿去算留白：先夹回 0..1
                val collapse = collapseAnim.coerceIn(0f, 1f)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(236.dp)
                        .clipToBounds(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .alpha(1f - (collapse * 1.35f).coerceIn(0f, 1f))
                            .graphicsLayer {
                                translationY = -collapse * 150.dp.toPx()
                                val sc = 1f - collapse * 0.12f
                                scaleX = sc
                                scaleY = sc
                            }
                            .padding(top = (16f * (1f - collapse)).dp),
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
                Text("这一年还没有已过完月份的账单", color = GlassColors.TextSecondary, fontSize = 14.sp)
            }
        }

        items(items, key = { it.key }) { item ->
            val expanded = expandKey == item.key
            var topMerchants by remember(item.key, dataVersion) { mutableStateOf(topCache[item.key]) }
            LaunchedEffect(expanded, item.key, dataVersion) {
                if (expanded && topMerchants == null) {
                    val res = queryTopMerchants(item.startMillis, item.endMillisExclusive)
                    topCache[item.key] = res
                    topMerchants = res
                }
            }
            BillSummaryCard(
                item = item,
                expanded = expanded,
                replayKey = expanded,
                topMerchants = if (expanded) topMerchants else null,
                onToggle = { expandKey = if (expanded) null else item.key },
            )
        }

        item { Spacer(Modifier.height(40.dp)) }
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
    topMerchants: List<TopMerchantItem>?,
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
            .padding(horizontal = 16.dp, vertical = 22.dp),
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
            // 展开态：圆环最上方居中 -> 花费分类展示 -> 三个指标均分一排 -> 花费前三商家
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
                val centerVal = fmtNet(item.netCents)
                val centerSp = when {
                    centerVal.length <= 7 -> 29f
                    centerVal.length <= 9 -> 26f
                    centerVal.length == 10 -> 23f
                    else -> 20f
                }.sp
                DonutChart(
                    slices = categorySlices(item.byCategory),
                    size = 204.dp,
                    strokeWidth = 17.dp,
                    centerLabel = "净增减",
                    centerValue = centerVal,
                    centerFontSize = centerSp,
                    replayKey = replayKey,
                )
                Spacer(Modifier.height(20.dp))
                CategoryLegendList(item.byCategory)
                Spacer(Modifier.height(22.dp))
                val expVal = "-${fmtMoney(item.spendingCents)}"
                val incVal = "+${fmtMoney(item.incomeCents)}"
                val netVal = fmtNet(item.netCents)
                // 三项统一同一个字号，按最长的一串自动降档，保证一样大、单行不截断
                androidx.compose.foundation.layout.BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val colGap = 8.dp
                    val colW = (maxWidth - colGap * 2) / 3
                    val textMeasurer = androidx.compose.ui.text.rememberTextMeasurer()
                    val density = androidx.compose.ui.platform.LocalDensity.current
                    val metricSp = remember(expVal, incVal, netVal, colW, density.density) {
                        val availPx = with(density) { colW.toPx() }
                        val candidates = listOf(22f, 20.5f, 19f, 17.5f, 16f, 14.5f, 13f)
                        val chosen = candidates.firstOrNull { cand ->
                            val sz = cand.sp
                            listOf(expVal, incVal, netVal).all { v ->
                                textMeasurer.measure(
                                    text = com.hongsang.ledger.ui.components.moneyAnnotated(v, sz),
                                    style = androidx.compose.ui.text.TextStyle(
                                        fontFamily = SerifNumber,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = sz,
                                        letterSpacing = (-0.3).sp,
                                    ),
                                ).size.width <= availPx
                            }
                        }
                        (chosen ?: 13f).sp
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(colGap)) {
                        BigMetricCol("支出", expVal, GlassColors.Negative, Modifier.weight(1f), metricSp)
                        BigMetricCol("收入", incVal, GlassColors.Positive, Modifier.weight(1f), metricSp)
                        BigMetricCol(
                            "净增减",
                            netVal,
                            if (item.netCents >= 0) GlassColors.Positive else GlassColors.Negative,
                            Modifier.weight(1f),
                            metricSp,
                        )
                    }
                }
                Spacer(Modifier.height(20.dp))
                TopMerchantSection(
                    periodLabel = if (item.shortTitle.endsWith("年")) "本年花费前三" else "当月花费前三",
                    merchants = topMerchants,
                )
            }
        }
    }
}

@Composable
private fun TopMerchantSection(periodLabel: String, merchants: List<TopMerchantItem>?) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            periodLabel,
            color = GlassColors.TextSecondary,
            fontFamily = ChineseLight,
            fontWeight = FontWeight.Light,
            fontSize = 13.sp,
            letterSpacing = 1.sp,
        )
        Spacer(Modifier.height(10.dp))
        when {
            merchants == null -> {
                Text("正在统计…", color = GlassColors.TextMuted, fontFamily = ChineseLight, fontWeight = FontWeight.Light, fontSize = 12.sp)
            }
            merchants.isEmpty() -> {
                Text("该周期暂无消费支出", color = GlassColors.TextMuted, fontFamily = ChineseLight, fontWeight = FontWeight.Light, fontSize = 12.sp)
            }
            else -> {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    merchants.forEachIndexed { idx, m ->
                        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "${idx + 1}",
                                color = GlassColors.TextSecondary,
                                fontFamily = SerifNumber,
                                fontSize = 15.sp,
                                modifier = Modifier.width(20.dp),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    m.merchant,
                                    color = GlassColors.TextPrimary,
                                    fontFamily = ChineseLight,
                                    fontWeight = FontWeight.Normal,
                                    fontSize = 13.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(Modifier.height(3.dp))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(colorForCategory(m.category)),
                                    )
                                    Spacer(Modifier.width(5.dp))
                                    Text(
                                        m.category,
                                        color = GlassColors.TextSecondary,
                                        fontFamily = ChineseLight,
                                        fontWeight = FontWeight.Light,
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                    )
                                }
                            }
                            Spacer(Modifier.width(8.dp))
                            MoneyText(
                                text = fmtMoney(m.totalCents),
                                color = GlassColors.Negative,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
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
        MoneyText(
            text = value,
            color = color,
            fontSize = 23.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = (-0.2).sp,
        )
    }
}

@Composable
private fun BigMetricCol(label: String, value: String, color: Color, modifier: Modifier = Modifier, valueSize: TextUnit = 19.5.sp) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            label,
            color = GlassColors.TextSecondary,
            fontFamily = ChineseLight,
            fontWeight = FontWeight.Light,
            fontSize = 14.sp,
            letterSpacing = 1.sp,
            maxLines = 1,
        )
        Spacer(Modifier.height(6.dp))
        MoneyText(
            text = value,
            color = color,
            fontSize = valueSize,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = (-0.3).sp,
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
                        MoneyText(
                            text = fmtMoney(c.totalCents),
                            color = GlassColors.TextPrimary,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(start = 6.dp),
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
