package com.hongsang.ledger.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.hongsang.ledger.LedgerApp
import com.hongsang.ledger.core.TimeRanges
import com.hongsang.ledger.data.MonthlySummary
import com.hongsang.ledger.data.TransactionEntity
import com.hongsang.ledger.sms.SmsInboxReader
import com.hongsang.ledger.ui.components.fmtMoney
import com.hongsang.ledger.ui.theme.AuroraBackground
import com.hongsang.ledger.ui.theme.ChineseLight
import com.hongsang.ledger.ui.theme.GlassColors
import com.hongsang.ledger.ui.theme.LedgerGlassTheme
import com.hongsang.ledger.ui.theme.SerifNumber
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        val startIsDark = isDarkSaved(this)
        setTheme(if (startIsDark) com.hongsang.ledger.R.style.Theme_LedgerSplash else com.hongsang.ledger.R.style.Theme_LedgerSplash_Light)
        super.onCreate(savedInstanceState)
        val bgHex = if (startIsDark) android.graphics.Color.BLACK else android.graphics.Color.WHITE
        window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(bgHex))
        window.decorView.setBackgroundColor(bgHex)
        setContent {
            var isDark by remember { mutableStateOf(startIsDark) }
            var splashVisible by remember { mutableStateOf(true) }
            LaunchedEffect(isDark, splashVisible) {
                window.statusBarColor = android.graphics.Color.TRANSPARENT
                window.navigationBarColor = android.graphics.Color.TRANSPARENT
                window.decorView.setBackgroundColor(if (isDark) android.graphics.Color.BLACK else android.graphics.Color.WHITE)
                val ctrl = androidx.core.view.WindowInsetsControllerCompat(window, window.decorView)
                ctrl.isAppearanceLightStatusBars = !isDark
                ctrl.isAppearanceLightNavigationBars = !isDark
            }
            androidx.compose.runtime.SideEffect {
                val ctrl = androidx.core.view.WindowInsetsControllerCompat(window, window.decorView)
                ctrl.isAppearanceLightStatusBars = !isDark
                ctrl.isAppearanceLightNavigationBars = !isDark
            }
            LedgerGlassTheme(isDark = isDark) {
                AuroraBackground {
                    LedgerAppRoot(isDark, onThemeChange = {
                        isDark = it
                        saveDark(this@MainActivity, it)
                    })
                }
            }
            if (splashVisible) {
                LaunchSplashScreen(isDark = isDark, onFinish = { splashVisible = false })
            }
        }
    }
}

@Composable
private fun LaunchSplashScreen(isDark: Boolean, onFinish: () -> Unit) {
    // 黄金比例 phi = 1.618：
    // 1. 组合视觉中心位于屏幕高度的 1/phi^2 = 0.382 处（上方留白 : 下方留白 = 1 : 1.618）
    // 2. Logo 高 96.dp，间距 96 / phi^2 = 36.dp（Logo : 间距 = phi^2）
    // 3. 文字宽 ~115.dp 与 Logo 宽 ~70.dp 之比接近 phi
    val alphaAnim = remember { Animatable(1f) }
    val iconScale = remember { Animatable(0.94f) }
    val bgColor = if (isDark) Color(0xFF000000) else Color(0xFFFFFFFF)
    val leafColor = if (isDark) Color(0xFFFFFFFF) else Color(0xFF111111)
    val fgColor = if (isDark) Color(0xFFFFFFFF) else Color(0xFF111111)

    LaunchedEffect(Unit) {
        launch {
            iconScale.animateTo(1f, spring(dampingRatio = 0.72f, stiffness = 420f))
        }
        kotlinx.coroutines.delay(1050)
        alphaAnim.animateTo(0f, tween(320, easing = CubicBezierEasing(0.3f, 0f, 0.2f, 1f)))
        onFinish()
    }

    androidx.compose.foundation.layout.BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(bgColor)
            .graphicsLayer { alpha = alphaAnim.value },
    ) {
        val logoH = 96.dp
        val logoW = 69.57.dp // 96 * (371 / 512) 紧边叶子宽高比
        val gapH = 36.dp
        val textLineH = 38.dp
        val groupH = logoH + gapH + textLineH
        val centerY = maxHeight * 0.382f

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .offset { IntOffset(0, (centerY - groupH / 2).roundToPx()) },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            androidx.compose.foundation.Image(
                painter = androidx.compose.ui.res.painterResource(id = com.hongsang.ledger.R.drawable.splash_logo_mark),
                contentDescription = null,
                colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(leafColor),
                modifier = Modifier
                    .width(logoW)
                    .height(logoH)
                    .graphicsLayer { scaleX = iconScale.value; scaleY = iconScale.value },
            )
            Spacer(Modifier.height(gapH))
            Text(
                text = "一叶账目",
                color = fgColor,
                fontFamily = ChineseLight,
                fontWeight = FontWeight.Normal,
                fontSize = 28.sp,
                lineHeight = textLineH.value.sp,
                letterSpacing = 4.sp,
                style = androidx.compose.ui.text.TextStyle(
                    platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false),
                ),
            )
        }
    }
}

private data class UiData(
    val monthTx: List<TransactionEntity>,
    val summaries: List<MonthlySummary>,
    val totalCount: Int,
    val latestBalanceCents: Long?,
)

@Composable
private fun LedgerAppRoot(isDark: Boolean, onThemeChange: (Boolean) -> Unit) {
    val context = LocalContext.current
    val app = remember { context.applicationContext as LedgerApp }
    val scope = rememberCoroutineScope()
    val zone = remember { ZoneId.systemDefault() }

    var tabIndex by remember { mutableIntStateOf(0) }
    var monthStart by remember { mutableStateOf(LocalDate.now().withDayOfMonth(1)) }
    var data by remember { mutableStateOf(UiData(emptyList(), emptyList(), 0, null)) }
    var dataVersion by remember { mutableIntStateOf(0) }
    var selectedTx by remember { mutableStateOf<TransactionEntity?>(null) }
    var selectedTxOrigin by remember { mutableStateOf(androidx.compose.ui.geometry.Rect.Zero) }

    // 设置页与账单页分别用 0..1 的圆形展开进度驱动（从按钮原点发射）
    val settingsProgress = remember { Animatable(0f) }
    val statsProgress = remember { Animatable(0f) }
    var settingsOrigin by remember { mutableStateOf(Offset.Zero) }
    var statsOrigin by remember { mutableStateOf(Offset.Zero) }

    var hasSmsPermission by remember { mutableStateOf(hasReadSms(context)) }
    var busy by remember { mutableStateOf(false) }
    var importText by remember { mutableStateOf("") }
    var selectedRange by remember { mutableIntStateOf(365) }
    var lastResult by remember { mutableStateOf<ImportStats?>(null) }

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { hasSmsPermission = hasReadSms(context) }

    val loadData: suspend () -> Unit = {
        val (monthTx, summaries, total, balance) = withContext(Dispatchers.IO) {
            val w = TimeRanges.month(monthStart.year, monthStart.monthValue, zone)
            val mTx = app.repository.between(w.startMillis, w.endMillisExclusive)
            val thisYear = LocalDate.now().year
            val s = (thisYear - 5..thisYear).flatMap { y ->
                (1..12).map { m -> app.repository.monthlySummary(y, m, zone) }
            }
            val c = app.repository.count()
            val all = app.repository.allAsc()
            val latest = all.maxByOrNull { it.occurredAt }?.balanceAfterCents
            Quadruple(mTx, s, c, latest)
        }
        data = UiData(monthTx, summaries, total, balance)
    }

    LaunchedEffect(monthStart, dataVersion) { loadData() }

    // 后端有变化（实时短信入账、打开 App 时增量补收）就重新读库，界面自动刷新
    LaunchedEffect(Unit) {
        app.dataChanges.collect { dataVersion++ }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasSmsPermission = hasReadSms(context)
                scope.launch { loadData() }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val openSettings: (Offset) -> Unit = { origin ->
        settingsOrigin = origin
        scope.launch {
            settingsProgress.snapTo(0f)
            settingsProgress.animateTo(1f, tween(520, easing = CubicBezierEasing(0.2f, 0.85f, 0.25f, 1f)))
        }
    }
    val closeSettings: () -> Unit = {
        scope.launch {
            settingsProgress.animateTo(0f, tween(380, easing = CubicBezierEasing(0.3f, 0f, 0.2f, 1f)))
        }
    }
    val openStats: (Offset) -> Unit = { origin ->
        statsOrigin = origin
        scope.launch {
            statsProgress.snapTo(0f)
            statsProgress.animateTo(1f, tween(560, easing = CubicBezierEasing(0.2f, 0.85f, 0.25f, 1f)))
        }
    }
    val closeStats: () -> Unit = {
        scope.launch {
            statsProgress.animateTo(0f, tween(400, easing = CubicBezierEasing(0.3f, 0f, 0.2f, 1f)))
        }
    }

    BackHandler(enabled = settingsProgress.value > 0.01f || statsProgress.value > 0.01f) {
        if (settingsProgress.value > 0.01f) closeSettings()
        if (statsProgress.value > 0.01f) closeStats()
    }

    val today = LocalDate.now()
    val canGoNextMonth = monthStart.year < today.year ||
        (monthStart.year == today.year && monthStart.monthValue < today.monthValue)

    // 底层：始终存在的主界面（切月/切 tab 不被切页打断）
    LedgerHomeScreen(
        tabIndex = tabIndex,
        onTabIndexChange = { tabIndex = it },
        monthStart = monthStart,
        canGoNextMonth = canGoNextMonth,
        onPrevMonth = { monthStart = monthStart.minusMonths(1) },
        onNextMonth = { if (canGoNextMonth) monthStart = monthStart.plusMonths(1) },
        allMonthTx = data.monthTx,
        onOpenStats = openStats,
        onOpenSettings = openSettings,
        settingsOpenProgress = { settingsProgress.value },
        onTxClick = { tx, rect -> selectedTx = tx; selectedTxOrigin = rect },
        interactionEnabled = statsProgress.value <= 0.001f && settingsProgress.value <= 0.001f,
    )

    // 顶层：账单页从「账单」按钮圆心朝全屏发射
    if (statsProgress.value > 0f) {
        val isStatsFull = statsProgress.value >= 0.999f
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(GlassColors.BgTop)
                .circularReveal(statsOrigin, statsProgress.value),
        ) {
            StatsBillsScreen(
                initialTab = 0,
                months = data.summaries,
                years = (today.year - 5..today.year).toList(),
                selectedYear = monthStart.year,
                onYearChange = { y -> monthStart = LocalDate.of(y, monthStart.monthValue.coerceIn(1, 12), 1) },
                onBack = closeStats,
                dataVersion = dataVersion,
            )
        }
    }

    // 顶层：设置页从「齿轮」圆心朝全屏放大展开
    if (settingsProgress.value > 0f) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(GlassColors.BgTop)
                .circularReveal(settingsOrigin, settingsProgress.value),
        ) {
            SettingsScreen(
                hasPermission = hasSmsPermission,
                totalCount = data.totalCount,
                latestBalanceCents = data.latestBalanceCents,
                busy = busy,
                importProgressText = importText,
                lastResult = lastResult,
                selectedRange = selectedRange,
                onSelectRange = { selectedRange = it },
                isDarkTheme = isDark,
                onToggleTheme = { target -> onThemeChange(target) },
                onClose = closeSettings,
                onRequestPermission = {
                    permLauncher.launch(arrayOf(Manifest.permission.READ_SMS, Manifest.permission.RECEIVE_SMS))
                },
                onImport = {
                    if (!hasSmsPermission) {
                        permLauncher.launch(arrayOf(Manifest.permission.READ_SMS, Manifest.permission.RECEIVE_SMS))
                        return@SettingsScreen
                    }
                    scope.launch {
                        busy = true
                        importText = "正在扫描 95588 短信…"
                        val res = withContext(Dispatchers.IO) {
                            try {
                                val now = System.currentTimeMillis()
                                val from = if (selectedRange <= 0) Long.MIN_VALUE else now - selectedRange * 24L * 3600_000L
                                val raw = SmsInboxReader.readIcbcInbox(context, from, Long.MAX_VALUE)
                                val s = app.repository.importMessages(raw)
                                app.repository.reclassifyAll()
                                ImportStats(s.total, s.inserted, s.duplicate, s.ignored)
                            } catch (_: Exception) {
                                ImportStats(0, 0, 0, 0)
                            }
                        }
                        lastResult = res
                        importText = "同步完成"
                        dataVersion++
                        busy = false
                    }
                },
            )
        }
    }

    selectedTx?.let { tx ->
        TxDetailOverlay(
            tx = tx,
            originRect = selectedTxOrigin,
            onDismiss = { selectedTx = null },
        )
    }
}

/** 以 origin 为圆心，把半径从 0 扩大到足以覆盖全屏的圆形裁切（超出屏幕外部分也铺满） */
private fun Modifier.circularReveal(origin: Offset, progress: Float): Modifier =
    this.drawWithContent {
        // 先在裁切区域内填充实底背景，再画子界面，避免底下主页透出来
        val maxR = max(
            max(hypot(origin.x, origin.y), hypot(size.width - origin.x, origin.y)),
            max(hypot(origin.x, size.height - origin.y), hypot(size.width - origin.x, size.height - origin.y)),
        )
        val radius = (maxR * progress).coerceAtLeast(1f)
        val path = Path().apply { addOval(androidx.compose.ui.geometry.Rect(origin, radius)) }
        clipPath(path, clipOp = ClipOp.Intersect) {
            this@drawWithContent.drawContent()
        }
    }

private data class Quadruple<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

private const val PREF_NAME = "ledger_ui_prefs"
private const val KEY_DARK = "is_dark"

private fun isDarkSaved(context: Context): Boolean =
    context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).getBoolean(KEY_DARK, true)

private fun saveDark(context: Context, dark: Boolean) {
    context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).edit().putBoolean(KEY_DARK, dark).apply()
}

private fun hasReadSms(context: Context): Boolean =
    LedgerApp.hasSmsPermissions(context)
