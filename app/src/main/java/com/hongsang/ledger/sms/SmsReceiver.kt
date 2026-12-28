package com.hongsang.ledger.sms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import android.util.Log
import com.hongsang.ledger.LedgerApp
import com.hongsang.ledger.data.IngestResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * 接收新到短信广播：只处理 95588 发来的，解析后写入数据库。
 * 长短信会被系统拆成多条 SmsMessage，同一发件人同一时间戳的分片拼回一条再解析。
 */
class SmsReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent)
            ?.filterNotNull()
            ?.takeIf { it.isNotEmpty() }
            ?: return

        val first = messages.first()
        Log.i(
            TAG,
            "onReceive parts=${messages.size} from=${first.originatingAddress} at=${first.timestampMillis}",
        )

        val app = context.applicationContext as? LedgerApp
        if (app == null) {
            Log.w(TAG, "applicationContext is not LedgerApp, skip")
            return
        }
        val repository = app.repository

        val grouped = messages.groupBy { it.originatingAddress.orEmpty() to it.timestampMillis }
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                for ((key, parts) in grouped) {
                    val (address, receivedAt) = key
                    val body = parts.joinToString("") { it.messageBody.orEmpty() }
                    when (val result = repository.ingestSms(address, body, receivedAt)) {
                        is IngestResult.Inserted -> {
                            Log.i(TAG, "ingest inserted from=$address at=$receivedAt id=${result.id}")
                            app.notifyDataChanged()
                        }
                        is IngestResult.Duplicate -> Log.i(TAG, "ingest duplicate from=$address at=$receivedAt")
                        is IngestResult.Ignored -> Log.i(TAG, "ingest ignored from=$address reason=${result.reason}")
                    }
                }
            } catch (t: Throwable) {
                Log.e(TAG, "ingest failed", t)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val TAG = "LedgerSms"
    }
}
