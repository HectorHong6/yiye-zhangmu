package com.hongsang.ledger.sms

import android.content.Context
import android.net.Uri
import com.hongsang.ledger.core.RawSms
import com.hongsang.ledger.core.SmsSender

/**
 * 从系统短信收件箱读取 95588 的历史短信，用于首次启动时补录历史流水。
 * 调用方需要已获得 READ_SMS 权限；没有权限或查询失败时返回空列表。
 */
object SmsInboxReader {

    private val INBOX_URI: Uri = Uri.parse("content://sms/inbox")
    private const val ICBC_LIKE = "%95588%"

    /**
     * @param fromMillis 只取接收时间 >= 该值的短信；默认不设下限
     * @param toMillis 只取接收时间 <= 该值的短信；默认不设上限
     */
    fun readIcbcInbox(
        context: Context,
        fromMillis: Long = Long.MIN_VALUE,
        toMillis: Long = Long.MAX_VALUE,
    ): List<RawSms> {
        val result = mutableListOf<RawSms>()
        val cursor = try {
            context.contentResolver.query(
                INBOX_URI,
                arrayOf("address", "body", "date"),
                "address LIKE ? AND date >= ? AND date <= ?",
                arrayOf(ICBC_LIKE, fromMillis.toString(), toMillis.toString()),
                "date ASC",
            )
        } catch (_: SecurityException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        } ?: return emptyList()

        cursor.use { c ->
            val idxAddress = c.getColumnIndex("address")
            val idxBody = c.getColumnIndex("body")
            val idxDate = c.getColumnIndex("date")
            if (idxAddress < 0 || idxBody < 0 || idxDate < 0) return emptyList()
            while (c.moveToNext()) {
                val address = c.getString(idxAddress) ?: continue
                val body = c.getString(idxBody) ?: continue
                val date = c.getLong(idxDate)
                if (SmsSender.isIcbc(address)) {
                    result += RawSms(address = address, body = body, receivedAt = date)
                }
            }
        }
        return result
    }
}
