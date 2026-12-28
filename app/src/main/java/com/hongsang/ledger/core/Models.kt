package com.hongsang.ledger.core

import java.security.MessageDigest

/** 收支方向。 */
enum class Direction { EXPENSE, INCOME }

/** 一条来自短信收件箱的原始记录（历史导入用）。 */
data class RawSms(
    val address: String,
    val body: String,
    val receivedAt: Long,
)

/** 从 95588 短信解析出的一笔动账。金额单位均为分。 */
data class ParsedTransaction(
    val cardTail: String,
    val occurredAt: Long,
    val direction: Direction,
    /** 括号里的业务类型，如 消费 / 转账。 */
    val txType: String,
    /** 支付渠道，如 财付通 / 支付宝；无法识别时为 null。 */
    val channel: String?,
    val merchant: String,
    val amountCents: Long,
    val balanceAfterCents: Long,
    val rawSms: String,
    val smsReceivedAt: Long,
) {
    /**
     * 去重指纹：同一笔动账无论来自实时广播还是历史导入，指纹一致。
     * 不含短信正文与时间戳，避免同一笔的两个副本因空白、接收时间不同而漏去重。
     */
    val fingerprint: String
        get() = fingerprintOf(cardTail, occurredAt, direction, amountCents, balanceAfterCents)

    companion object {
        fun fingerprintOf(
            cardTail: String,
            occurredAt: Long,
            direction: Direction,
            amountCents: Long,
            balanceAfterCents: Long,
        ): String {
            val raw = "$cardTail|$occurredAt|${direction.name}|$amountCents|$balanceAfterCents"
            val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
            return digest.joinToString("") { "%02x".format(it) }
        }
    }
}

/** 将分格式化为不带千分位的两位小数字符串，如 96182 -> "961.82"。 */
fun formatCents(cents: Long): String {
    val sign = if (cents < 0) "-" else ""
    val abs = kotlin.math.abs(cents)
    return "$sign${abs / 100}.${(abs % 100).toString().padStart(2, '0')}"
}
