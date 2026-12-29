package com.hongsang.ledger.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.collectLatest
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hongsang.ledger.core.Flow
import com.hongsang.ledger.data.TransactionEntity
import com.hongsang.ledger.ui.components.BillItemCard
import com.hongsang.ledger.ui.components.DonutChart
import com.hongsang.ledger.ui.components.liquidGlass
import com.hongsang.ledger.ui.components.liquidGlassClickable
import com.hongsang.ledger.ui.components.pressBounceClickable
import com.hongsang.ledger.ui.components.Slice
import com.hongsang.ledger.ui.components.fmtMoney
import com.hongsang.ledger.ui.components.incomeKindOf
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.TextStyle
import com.hongsang.ledger.ui.theme.ChineseLight
import com.hongsang.ledger.ui.theme.GlassColors
import com.hongsang.ledger.ui.theme.IncomeColors
import com.hongsang.ledger.ui.theme.SerifNumber
import com.hongsang.ledger.ui.theme.YuanSymbol
import com.hongsang.ledger.ui.theme.colorForCategory
import java.time.LocalDate
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

enum class HomeTab(val label: String, val sub: String) {
    EXPENSE("支出", "本月合计"),
    INCOME("收入", "本月合计"),
    NET("净增减", "本月净变动"),
}

@Composable
fun LedgerHomeScreen(
    tabIndex: Int,
    onTabIndexChange: (Int) -> Unit,
    monthStart: LocalDate,
    canGoNextMonth: Boolean,
    onPrevMonth: () -> Unit,
    onNextMonth: () -> Unit,
    allMonthTx: List<TransactionEntity>,
    onOpenStats: (Offset) -> Unit,
    onOpenSettings: (Offset) -> Unit,
    settingsOpenProgress: () -> Float,
    onTxClick: (TransactionEntity, Rect) -> Unit,
    interactionEnabled: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val pagerState = rememberPagerState(initialPage = tabIndex) { 3 }
    var tabSwitchJob by remember { mutableStateOf<Job?>(null) }

    var settingsCenter by remember { mutableStateOf(Offset(56f, 110f)) }
    var statsCenter by remember { mutableStateOf(Offset(1100f, 110f)) }

    // 手指拖动/松手停靠后（settledPage 变化）同步底部栏状态
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }.collectLatest { page ->
            if (page != tabIndex) onTabIndexChange(page)
        }
    }

    Box(modifier = modifier.fillMaxSize()) {

        val horizontalThresholdPx = with(density) { 120.dp.toPx() }
        Column(
            modifier = Modifier
                .fillMaxSize()
                
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            Spacer(Modifier.height(10.dp))

            // 顶栏：设置 + 月份切换 + 账单
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 22.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .onGloballyPositioned { coords ->
                            val p = coords.positionInWindow()
                            settingsCenter = Offset(p.x + coords.size.width / 2f, p.y + coords.size.height / 2f)
                        }
                        .liquidGlassClickable(
                            shape = CircleShape,
                            enabled = interactionEnabled,
                            onClick = { onOpenSettings(settingsCenter) },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Default.Settings, contentDescription = "设置", tint = GlassColors.TextPrimary, modifier = Modifier.size(19.dp))
                }

                Spacer(Modifier.weight(1f))

                Row(
                    modifier = Modifier
                        .liquidGlass(RoundedCornerShape(20.dp))
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Default.KeyboardArrowLeft,
                        contentDescription = "上个月",
                        tint = GlassColors.TextPrimary,
                        modifier = Modifier
                            .size(24.dp)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                enabled = interactionEnabled,
                                onClick = onPrevMonth,
                            ),
                    )
                    Text(
                        text = "${monthStart.year}年${monthStart.monthValue}月",
                        color = GlassColors.TextPrimary,
                        fontFamily = ChineseLight,
                        fontWeight = FontWeight.Light,
                        fontSize = 14.sp,
                        modifier = Modifier.padding(horizontal = 10.dp),
                    )
                    Icon(
                        Icons.Default.KeyboardArrowRight,
                        contentDescription = "下个月",
                        tint = if (canGoNextMonth) GlassColors.TextPrimary else GlassColors.TextMuted,
                        modifier = Modifier
                            .size(24.dp)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                enabled = canGoNextMonth && interactionEnabled,
                                onClick = onNextMonth,
                            ),
                    )
                }

                Spacer(Modifier.weight(1f))

                Box(
                    modifier = Modifier
                        .height(40.dp)
                        .onGloballyPositioned { coords ->
                            val p = coords.positionInWindow()
                            statsCenter = Offset(p.x + coords.size.width / 2f, p.y + coords.size.height / 2f)
                        }
                        .liquidGlassClickable(
                            shape = RoundedCornerShape(20.dp),
                            enabled = interactionEnabled,
                            onClick = { onOpenStats(statsCenter) },
                        )
                        .padding(horizontal = 20.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("账单", color = GlassColors.TextPrimary, fontFamily = ChineseLight, fontWeight = FontWeight.Light, fontSize = 14.sp, letterSpacing = 2.sp)
                }
            }

            Spacer(Modifier.height(8.dp))

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .pointerInput(tabIndex, horizontalThresholdPx, interactionEnabled) {
                        awaitPointerEventScope {
                            var tracking = false
                            var sum = 0f
                            var lastX = 0f
                            while (true) {
                                val event = awaitPointerEvent(pass = androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                                for (c in event.changes) {
                                    if (c.pressed && !c.previousPressed) {
                                        tracking = true
                                        sum = 0f
                                        lastX = c.position.x
                                    }
                                }
                                val pressedChanges = event.changes.filter { it.pressed }
                                if (pressedChanges.isNotEmpty() && tracking) {
                                    val c = pressedChanges.first()
                                    val dx = c.position.x - lastX
                                    lastX = c.position.x
                                    if (interactionEnabled && tabIndex == 0 && sum < horizontalThresholdPx * 2) {
                                        if (dx > 0f) sum += dx
                                        else if (dx < -3f) sum = 0f
                                        if (sum >= horizontalThresholdPx) {
                                            sum = horizontalThresholdPx * 2
                                            onOpenSettings(settingsCenter)
                                        }
                                    }
                                }
                                if (event.changes.none { it.pressed }) tracking = false
                            }
                        }
                    },
            ) {
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxSize(),
                    userScrollEnabled = interactionEnabled,
                    beyondViewportPageCount = 1,
                ) { page ->
                    HomeTabPage(
                        tab = HomeTab.entries[page],
                        monthTx = allMonthTx,
                        onTxClick = onTxClick,
                    )
                }
            }

            // 底部选择状态栏：带滑动的玻璃胶囊 + 圆环指示动画
            BottomTabIndicator(
                positionFraction = pagerState.currentPage + pagerState.currentPageOffsetFraction,
                onSelect = { index ->
                    onTabIndexChange(index)
                    // 连点：取消旧动画后从当前位置继续滑向新页；取消异常不能 catch 后 scrollToPage（会瞬移）
                    tabSwitchJob?.cancel()
                    tabSwitchJob = scope.launch {
                        try {
                            pagerState.animateScrollToPage(index, animationSpec = tween(480, easing = FastOutSlowInEasing))
                        } catch (_: CancellationException) {
                            // 被下一次点击或手动拖动取消：停在当前位置即可，下一次动画会接管
                        } catch (_: Exception) {
                            pagerState.scrollToPage(index)
                        }
                    }
                },
            )
        }
    }
}

@Composable
private fun BottomTabIndicator(positionFraction: Float, onSelect: (Int) -> Unit) {
    val labels = listOf("支出", "收入", "净增减")
    val accents = listOf(Color(0xFFE8876E), Color(0xFF7EC9AC), Color(0xFF9CB8F2))
    var containerW by remember { mutableStateOf(0f) }
    val density = LocalDensity.current
    val slotWidthPx = if (containerW > 0) containerW / 3f else 0f

    Box(
        modifier = Modifier
            .padding(horizontal = 22.dp)
            .padding(bottom = 12.dp, top = 4.dp)
            .fillMaxWidth()
            .height(60.dp)
            .liquidGlass(RoundedCornerShape(30.dp))
            .onSizeChanged { containerW = it.width.toFloat() },
    ) {
        if (slotWidthPx > 0f) {
            val offsetPx = positionFraction.coerceIn(0f, 2f) * slotWidthPx
            val interpolatedColor = lerpTabColor(accents, positionFraction.coerceIn(0f, 2f))

            Box(
                modifier = Modifier
                    .offset { IntOffset(offsetPx.roundToInt(), 0) }
                    .width(with(density) { slotWidthPx.toDp() })
                    .fillMaxSize()
                    .padding(horizontal = 4.dp, vertical = 6.dp)
                    .liquidGlass(
                        shape = RoundedCornerShape(26.dp),
                        tint = interpolatedColor,
                        tintStrength = 0.20f,
                    ),
            )
        }
        Row(modifier = Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            labels.forEachIndexed { index, label ->
                val dist = abs(positionFraction - index).coerceIn(0f, 1f)
                val selectedAlpha = 1f - dist
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize()
                        .pressBounceClickable(pressedScale = 0.86f) { onSelect(index) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        label,
                        color = GlassColors.TextPrimary.copy(alpha = 0.48f + 0.52f * selectedAlpha),
                        fontFamily = ChineseLight,
                        fontWeight = if (dist < 0.4f) FontWeight.Normal else FontWeight.Light,
                        fontSize = 15.sp,
                        letterSpacing = 1.sp,
                    )
                }
            }
        }
    }
}

private fun lerpTabColor(colors: List<Color>, pos: Float): Color {
    val i = pos.toInt().coerceIn(0, colors.size - 1)
    val j = (i + 1).coerceAtMost(colors.size - 1)
    val f = pos - i
    return androidx.compose.ui.graphics.lerp(colors[i], colors[j], f)
}

@Composable
private fun HomeTabPage(
    tab: HomeTab,
    monthTx: List<TransactionEntity>,
    onTxClick: (TransactionEntity, Rect) -> Unit,
) {
    val expenseTx = monthTx.filter {
        it.direction == "EXPENSE" && it.flow == Flow.SPENDING.name && (it.amountCents - it.refundedCents) > 0
    }
    val incomeTx = monthTx.filter { it.direction == "INCOME" }
    val transferTx = monthTx.filter { it.direction == "EXPENSE" && it.flow == Flow.TRANSFER.name }

    val spendingCents = expenseTx.sumOf { it.amountCents - it.refundedCents }
    val incomeCents = incomeTx.sumOf { it.amountCents }
    val transferCents = transferTx.sumOf { it.amountCents }
    val netCents = incomeCents - spendingCents - transferCents

    val rawAmount = when (tab) {
        HomeTab.EXPENSE -> spendingCents
        HomeTab.INCOME -> incomeCents
        HomeTab.NET -> netCents
    }
    val slices: List<Slice> = when (tab) {
        HomeTab.EXPENSE -> expenseTx.groupBy { it.category }
            .map { (k, v) -> k to v.sumOf { it.amountCents - it.refundedCents } }
            .filter { it.second > 0 }
            .sortedByDescending { it.second }
            .mapIndexed { i, (c, s) -> Slice(c, s, colorForCategory(c, i)) }
        HomeTab.INCOME -> incomeTx.groupBy { incomeKindOf(it) }
            .map { (k, v) -> k to v.sumOf { it.amountCents } }
            .filter { it.second > 0 }
            .sortedByDescending { it.second }
            .mapIndexed { i, (k, s) -> Slice(k, s, IncomeColors[i % IncomeColors.size]) }
        HomeTab.NET -> buildList {
            if (incomeCents > 0) add(Slice("收入", incomeCents, GlassColors.Positive))
            if (spendingCents > 0) add(Slice("消费", spendingCents, Color(0xFFE8876E)))
            if (transferCents > 0) add(Slice("资金划转", transferCents, Color(0xFF7BB8D8)))
        }
    }

    val cards: List<TransactionEntity> = when (tab) {
        HomeTab.EXPENSE -> expenseTx.sortedByDescending { it.occurredAt }
        HomeTab.INCOME -> incomeTx.sortedByDescending { it.occurredAt }
        HomeTab.NET -> (expenseTx + incomeTx + transferTx).sortedByDescending { it.occurredAt }
    }

    val legendTitle = when (tab) {
        HomeTab.EXPENSE -> "花费种类"
        HomeTab.INCOME -> "收入种类"
        HomeTab.NET -> "收支构成"
    }

    val listState = rememberLazyListState()

    // 收起进度：滚过 0..180dp 时，大数字与顶栏数字交接（0=完全展开，1=完全收进顶栏）
    var heroHeightPx by remember { mutableIntStateOf(0) }
    var headerHeightPx by remember { mutableIntStateOf(0) }
    val collapseRangePx = with(LocalDensity.current) { 88.dp.toPx() }
    // 大数字 item 自身高度约 118dp；当其底部滚到吸顶栏下缘（92dp）处，吸顶栏数字开始接手
    val rawOffset = if (listState.firstVisibleItemIndex == 0) listState.firstVisibleItemScrollOffset.toFloat() else collapseRangePx * 3f
    val collapseProgress = (rawOffset / collapseRangePx).coerceIn(0f, 1f)

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // 顶部大数字 + 圆环作为一个整体 hero，随下拉一起向上收起
            item(key = "hero-block") {
                Column(modifier = Modifier.fillMaxWidth().onSizeChanged { heroHeightPx = it.height }) {
                    Column(modifier = Modifier.padding(horizontal = 24.dp)) {
                        Text(
                            text = "${tab.label} · ${tab.sub}",
                            color = GlassColors.TextSecondary,
                            fontFamily = ChineseLight,
                            fontWeight = FontWeight.Light,
                            fontSize = 12.sp,
                            letterSpacing = 2.sp,
                        )
                        Spacer(Modifier.height(2.dp))
                        BigAmountRow(rawAmount = rawAmount, isNet = tab == HomeTab.NET, big = true)
                    }
                    Spacer(Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        DonutChart(
                            slices = slices,
                            size = 196.dp,
                            strokeWidth = 17.dp,
                            centerLabel = when (tab) {
                                HomeTab.EXPENSE -> "支出"
                                HomeTab.INCOME -> "收入"
                                HomeTab.NET -> "净增减"
                            },
                            centerValue = "${slices.size}类",
                            centerFontSize = 24.sp,
                            replayKey = tab,
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                legendTitle,
                                color = GlassColors.TextSecondary,
                                fontFamily = ChineseLight,
                                fontWeight = FontWeight.Light,
                                fontSize = 12.sp,
                                letterSpacing = 2.sp,
                                modifier = Modifier.padding(bottom = 2.dp),
                            )
                            if (slices.isEmpty()) {
                                Text("本月暂无记录", color = GlassColors.TextMuted, fontFamily = ChineseLight, fontWeight = FontWeight.Light, fontSize = 12.sp)
                            } else {
                                val totalRef = slices.sumOf { it.valueCents }.coerceAtLeast(1L)
                                slices.take(5).forEach { slice ->
                                    val pct = slice.valueCents * 100.0 / totalRef
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(Modifier.size(7.dp).clip(CircleShape).background(slice.color))
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            slice.label,
                                            color = GlassColors.TextPrimary,
                                            fontFamily = ChineseLight,
                                            fontWeight = FontWeight.Light,
                                            fontSize = 11.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f),
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            "${pct.roundToInt()}%",
                                            color = slice.color,
                                            fontFamily = SerifNumber,
                                            fontSize = 15.sp,
                                        )
                                    }
                                }
                                if (slices.size > 5) {
                                    Text("等 ${slices.size} 类", color = GlassColors.TextMuted, fontFamily = ChineseLight, fontSize = 10.sp)
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                }
            }

            item(key = "list-header") {
                Row(
                    modifier = Modifier.fillMaxWidth().onSizeChanged { headerHeightPx = it.height }.padding(horizontal = 24.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        when (tab) {
                            HomeTab.EXPENSE -> "每一笔支出"
                            HomeTab.INCOME -> "每一笔收入"
                            HomeTab.NET -> "每一笔明细"
                        },
                        color = GlassColors.TextSecondary,
                        fontFamily = ChineseLight,
                        fontWeight = FontWeight.Light,
                        fontSize = 13.sp,
                        letterSpacing = 2.sp,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("${cards.size}", color = GlassColors.TextMuted, fontFamily = SerifNumber, fontSize = 18.sp)
                }
            }

            if (cards.isEmpty()) {
                item(key = "empty") {
                    Text(
                        "这个月份还没有账单记录，可从支出页左边缘右滑导入短信。",
                        color = GlassColors.TextSecondary,
                        fontFamily = ChineseLight,
                        fontWeight = FontWeight.Light,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
                    )
                }
            } else {
                items(cards, key = { it.fingerprint }) { tx ->
                    var cardRect by remember { mutableStateOf(Rect.Zero) }
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 22.dp)
                            .onGloballyPositioned { coords -> cardRect = coords.boundsInWindow() },
                    ) {
                        BillItemCard(tx = tx, onClick = { onTxClick(tx, cardRect) })
                    }
                }
            }

            item(key = "bottom-spacer") { Spacer(Modifier.height(14.dp)) }
        }

        // 像素马赛克吸顶区：纯黑窄条，数字脚下干净留黑，马赛克只在右侧与下缘隐约流动
        if (collapseProgress > 0.15f) {
            val barAlpha = ((collapseProgress - 0.15f) / 0.85f).coerceIn(0f, 1f)
            val barHeight = 88.dp
            val cardSurface = GlassColors.CardTop
            val textMuted = GlassColors.TextSecondary
            val bgColor = GlassColors.BgTop
            val isDarkTheme = GlassColors.isDark
            val numberWidthDp = remember(rawAmount, tab, barHeight) {
                val absStr = fmtMoney(kotlin.math.abs(rawAmount))
                val extra = if (tab == HomeTab.NET && rawAmount != 0L) 26f else 0f
                val fs = if (absStr.length > 8) 26f else 32f
                (extra + absStr.length * fs * 0.50f + 32f).dp
            }
            val numberEndPx = with(androidx.compose.ui.platform.LocalDensity.current) { numberWidthDp.toPx() }
            val mosaicStartPx = numberEndPx + with(androidx.compose.ui.platform.LocalDensity.current) { 4.dp.toPx() }
            val positiveColor = GlassColors.Positive
            val accentColors = cards.map { tx ->
                when {
                    tx.direction == "INCOME" -> if (tx.flow == "REFUND") Color(0xFF7BB8D8) else positiveColor
                    tx.flow == "TRANSFER" -> Color(0xFF9BB8F2)
                    else -> colorForCategory(tx.category)
                }
            }

            Box(modifier = Modifier.fillMaxWidth().height(barHeight)) {
                // 1. 纯黑底 + 滚过卡片的像素马赛克（非卡片区不画灰色杂带）
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .drawBehind {
                            drawRect(color = bgColor.copy(alpha = barAlpha))
                            val w = size.width
                            val h = size.height
                            val cols = 44
                            val rows = 7
                            val cw = w / cols
                            val ch = h / rows
                            val marginPx = 22.dp.toPx()
                            val dotStart = marginPx + 6.dp.toPx()
                            val dotEnd = marginPx + 14.dp.toPx()

                            for (info in listState.layoutInfo.visibleItemsInfo) {
                                if (info.index < 2) continue
                                val txIdx = info.index - 2
                                val accent = accentColors.getOrNull(txIdx) ?: textMuted
                                val itemH = info.size.toFloat()
                                val itemTop = info.offset.toFloat()

                                for (r in 0 until rows) {
                                    val cellCenterY = (r + 0.5f) * ch
                                    val localY = cellCenterY - itemTop
                                    if (localY < 0f || localY >= itemH) continue
                                    val tRow = (r.toFloat() / (rows - 1)).coerceIn(0f, 1f)
                                    val blendToBg = tRow * tRow * 0.65f

                                    // 梯形斜边 + 每行随机错位的碎像素边界：只待在数字右侧，但左缘参差不整齐
                                    // 每行相对数字右缘错开 0~8 格，整体微微外凸成松散梯形，且不会被数字宽度抹平
                                    val rowOffsetCells = listOf(3, 2, 1, 0, 1, 2, 3)[r]
                                    val rowJitterCells = ((((r * 131 + info.index * 47) * 2654435761L) and 0x7fffffffL) % 5L).toInt() - 2
                                    val rowLeftPx = mosaicStartPx + (rowOffsetCells + rowJitterCells) * cw

                                    for (c in 0 until cols) {
                                        val x = c * cw
                                        if (x < rowLeftPx || x < mosaicStartPx) continue
                                        val distCells = ((x - rowLeftPx) / cw).coerceAtLeast(0f)

                                        val seed = ((c * 73856093) xor (r * 19349663) xor (info.index * 83492791)) and 0x7fffffff
                                        val erodeNoise = (((seed xor 0x5bd1e995) and 0x7fffffff) % 1000) / 1000f
                                        // 靠近左边缘的格子按距离概率随机掉落，形成像素颗粒状的消散过渡
                                        if (distCells < 5f && erodeNoise > (distCells + 1.2f) / 5.5f) continue
                                        val edgeFade = (0.62f + 0.38f * (distCells / 5f).coerceIn(0f, 1f))

                                        val noise = (seed % 1000) / 1000f
                                        var col: Color? = null
                                        var mix = 1f

                                        val inCardX = x >= marginPx && x <= (w - marginPx)
                                        val inCardY = localY >= 4.dp.toPx() && localY <= itemH - 4.dp.toPx()
                                        if (inCardX && inCardY) {
                                            col = if (isDarkTheme) cardSurface else Color(0xFFD8D8D8)
                                            // 明度微差让瓷砖颗粒可辨；白色主题用浅灰瓷砖避免发黄
                                            mix = if (isDarkTheme) 1.3f + noise * 1.5f else 0.92f + noise * 0.30f
                                        }
                                        if (x >= dotStart && x <= dotEnd && localY in (itemH * 0.2f)..(itemH * 0.8f)) {
                                            col = accent
                                            mix = 0.50f
                                        }
                                        // 右侧金额笔画化作稀疏像素点
                                        val amountZone = x > w - marginPx - 96.dp.toPx() && x < w - marginPx - 8.dp.toPx() &&
                                            localY in (itemH * 0.30f)..(itemH * 0.72f)
                                        if (amountZone && noise > 0.72f) {
                                            col = accent
                                            mix = 0.55f
                                        }

                                        // 最上排与最下排都做随机掉落，上下缘也不齐整
                                        if (r == 0 && noise < 0.22f) col = null
                                        if (r == rows - 1 && noise < 0.26f) col = null

                                        val srcA = if (col != null) (mix * col.alpha).coerceIn(0f, 0.85f) else 0f
                                        val cR = if (col != null) col.red * srcA + bgColor.red * (1f - srcA) else bgColor.red
                                        val cG = if (col != null) col.green * srcA + bgColor.green * (1f - srcA) else bgColor.green
                                        val cB = if (col != null) col.blue * srcA + bgColor.blue * (1f - srcA) else bgColor.blue

                                        val finalCol = Color(
                                            cR * (1f - blendToBg) + bgColor.red * blendToBg,
                                            cG * (1f - blendToBg) + bgColor.green * blendToBg,
                                            cB * (1f - blendToBg) + bgColor.blue * blendToBg,
                                            barAlpha * edgeFade,
                                        )
                                        drawRect(
                                            color = finalCol,
                                            topLeft = Offset(x + 0.8f, r * ch + 0.8f),
                                            size = Size(cw - 1.6f, ch - 1.6f),
                                        )
                                    }
                                }
                            }
                        },
                )



                // 3. 收起来的小号标题与数字
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp),
                ) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "${tab.label} · ${tab.sub}",
                        color = GlassColors.TextSecondary,
                        fontFamily = ChineseLight,
                        fontWeight = FontWeight.Light,
                        fontSize = 10.sp,
                        letterSpacing = 2.sp,
                        modifier = Modifier.alphaOnly(barAlpha),
                    )
                    Spacer(Modifier.height(1.dp))
                    BigAmountRow(rawAmount = rawAmount, isNet = tab == HomeTab.NET, big = false, alpha = barAlpha)
                }
            }
        }
    }
}

private fun Modifier.alphaOnly(alphaValue: Float): Modifier = this.alpha(alphaValue)


@Composable
private fun BigAmountRow(rawAmount: Long, isNet: Boolean, big: Boolean, alpha: Float = 1f, translateY: Float = 0f) {
    val numberColor = when {
        isNet -> if (rawAmount >= 0) GlassColors.Positive else GlassColors.Negative
        else -> GlassColors.TextPrimary
    }
    val absStr = fmtMoney(abs(rawAmount))
    val fontSize = if (big) (if (absStr.length > 8) 44.sp else 56.sp) else (if (absStr.length > 8) 26.sp else 32.sp)
    Row(
        verticalAlignment = Alignment.Bottom,
        modifier = Modifier.offset { IntOffset(0, translateY.roundToInt()) }.alphaOnly(alpha),
    ) {
        if (isNet && rawAmount != 0L) {
            Text(
                text = if (rawAmount > 0) "+" else "−",
                color = numberColor,
                fontFamily = SerifNumber,
                fontWeight = FontWeight.Bold,
                fontSize = if (big) 36.sp else 22.sp,
                modifier = Modifier.padding(bottom = if (big) 6.dp else 3.dp),
            )
            Spacer(Modifier.width(2.dp))
        }
        Text(
            text = absStr,
            color = numberColor,
            fontFamily = SerifNumber,
            fontWeight = FontWeight.Bold,
            fontSize = fontSize,
            letterSpacing = (-0.8).sp,
            lineHeight = fontSize,
            maxLines = 1,
        )
        Spacer(Modifier.width(if (big) 8.dp else 5.dp))
        Text(
            text = "¥",
            color = numberColor,
            fontFamily = YuanSymbol,
            fontWeight = FontWeight.Bold,
            fontSize = if (big) 30.sp else 18.sp,
            modifier = Modifier.padding(bottom = if (big) 3.dp else 1.dp),
        )
    }
}
