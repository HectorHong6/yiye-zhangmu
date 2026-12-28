package com.hongsang.ledger

import android.Manifest
import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import android.os.Bundle
import android.util.Log
import androidx.core.content.ContextCompat
import com.hongsang.ledger.data.AppDatabase
import com.hongsang.ledger.data.ImportSummary
import com.hongsang.ledger.data.TransactionRepository
import com.hongsang.ledger.sms.SmsInboxReader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class LedgerApp : Application() {
    val database: AppDatabase by lazy { AppDatabase.get(this) }
    val repository: TransactionRepository by lazy {
        TransactionRepository(database.transactionDao(), database.merchantRuleDao())
    }

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val dbWorkMutex = Mutex()

    // replay = 1：界面若在数据变化之后才开始收集，也能收到最近一次通知并刷新
    private val _dataChanges = MutableSharedFlow<Unit>(replay = 1, extraBufferCapacity = 4)

    /**
     * 后端数据有变化时发出（实时短信入账、增量补收）。界面收集它并重新 loadData 即可自动刷新，
     * 不用用户再去设置页点「开始获取」。
     */
    val dataChanges: SharedFlow<Unit> = _dataChanges.asSharedFlow()

    fun notifyDataChanged() {
        _dataChanges.tryEmit(Unit)
    }

    override fun onCreate() {
        super.onCreate()
        appScope.launch {
            // 启动时按最新字典/学习规则/猜词器回填一遍（旧库升级或规则变化后，非 MANUAL 记录自动更新）
            val changed = dbWorkMutex.withLock { runCatching { repository.reclassifyAll() }.getOrDefault(0) }
            if (changed > 0) notifyDataChanged()
            // 补收 App 没在前台时（或系统拦截广播时）漏掉的短信
            runCatching { syncRecentSmsInternal() }
        }
        // 每次回到前台也增量补收一次：ColorOS 等系统可能杀掉后台广播，这里兜底
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            override fun onActivityResumed(activity: Activity) {
                appScope.launch { runCatching { syncRecentSmsInternal() } }
            }

            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {}
            override fun onActivityStarted(activity: Activity) {}
            override fun onActivityPaused(activity: Activity) {}
            override fun onActivityStopped(activity: Activity) {}
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}
            override fun onActivityDestroyed(activity: Activity) {}
        })
    }

    /**
     * 只补读数据库最新短信之后的 95588 收件箱（往前多留 60 秒余量），去重后入账。
     * 数据库为空时不自动动作——首次全量导入仍由设置页「开始获取」触发。
     * @return 本次批量导入汇总；没权限/没有数据返回 null
     */
    suspend fun syncRecentSms(): ImportSummary? = syncRecentSmsInternal()

    private suspend fun syncRecentSmsInternal(): ImportSummary? = dbWorkMutex.withLock {
        if (!hasReadSmsPermission(this)) {
            Log.i(TAG, "syncRecentSms: skip, no READ_SMS permission")
            return@withLock null
        }
        val latest = repository.latestSmsReceivedAt()
        if (latest == null) {
            Log.i(TAG, "syncRecentSms: skip, database is empty")
            return@withLock null
        }
        val from = (latest - 60_000L).coerceAtLeast(0L)
        val raw = SmsInboxReader.readIcbcInbox(this, fromMillis = from, toMillis = Long.MAX_VALUE)
        Log.i(TAG, "syncRecentSms: latest=$latest from=$from raw=${raw.size}")
        if (raw.isEmpty()) return@withLock null
        val summary = repository.importMessages(raw)
        Log.i(
            TAG,
            "syncRecentSms: done inserted=${summary.inserted} duplicate=${summary.duplicate} ignored=${summary.ignored}",
        )
        if (summary.inserted > 0) notifyDataChanged()
        summary
    }

    companion object {
        private const val TAG = "LedgerSms"

        fun from(context: Context): LedgerApp =
            context.applicationContext as LedgerApp

        fun hasReadSmsPermission(context: Context): Boolean =
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS) ==
                PackageManager.PERMISSION_GRANTED

        /** 实时收短信要同时有 READ_SMS 和 RECEIVE_SMS；界面检查权限时用这个。 */
        fun hasSmsPermissions(context: Context): Boolean =
            hasReadSmsPermission(context) &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.RECEIVE_SMS) ==
                PackageManager.PERMISSION_GRANTED
    }
}
