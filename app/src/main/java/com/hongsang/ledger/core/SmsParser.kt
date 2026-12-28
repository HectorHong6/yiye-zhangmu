package com.hongsang.ledger.core

import java.math.BigDecimal
import java.math.RoundingMode
import java.time.DateTimeException
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

/** 发件人过滤：只认工商银行 95588（兼容 +8695588、1069095588、1065795588 等网关号）。 */
object SmsSender {
    const val ICBC_SERVICE_NUMBER = "95588"
    private const val ICBC_SUFFIX = "95588"

    fun isIcbc(address: String?): Boolean {
        val digits = address?.filter { it.isDigit() } ?: return false
        if (digits.length < ICBC_SUFFIX.length || digits.length > 14) return false
        return digits.endsWith(ICBC_SUFFIX)
    }
}

/**
 * 解析工行动账短信。已确认的格式（2026-12 从手机收件箱 843 条核实）：
 *
 *   尾号1234卡12月26日18:32支出(消费财付通-长大一九五一4号便利店)2.50元，余额961.82元。【工商银行】
 *   尾号1234卡12月25日18:36支出(转账财付通-扫二维码付款)15元，余额1,006.51元。【工商银行】
 *   尾号1234卡2月26日10:27手机银行收入(网转)700元，余额729.45元，对方户名：林小雨，对方账户尾号：5678。【工商银行】
 *   尾号1234卡4月8日11:27手机银行支出(跨行汇款)6,938.71元，余额4,985.02元，对方户名：周明远，对方账户尾号：5679。【工商银行】
 *   尾号1234卡2月27日14:18营业网点收入(卡存)3,700元，余额4,211.45元。您的存款受到《存款保险条例》保护。
 *   尾号1234卡3月7日13:26支出(消费美团支付-花间密码(华远海蓝城店))57元，余额4,870.05元。【工商银行】
 *
 * 字段：卡尾号、月日时分、可选前缀（手机银行/网上银行/营业网点/工商银行）、方向（支出/收入…）、
 * (业务类型[渠道]-商户)、金额、余额；转账类短信末尾还有 对方户名：xxx。
 * 短信里没有年份，用收到短信的时间推断；金额可能是整数，余额可能带千分位逗号；
 * 商户名可能含嵌套括号或被短信截断。
 */
object SmsParser {

    private val SMS_BODY = Regex(
        pattern = """^\s*尾号(\d{4})卡\s*(\d{1,2})月(\d{1,2})日\s*(\d{1,2})[:：](\d{2})\s*""" +
            """(?:(手机银行|网上银行|营业网点|工商银行)\s*)?""" +
            """(支出|收入|存入|转入|转出|代扣|退款)\s*""" +
            """[（(]\s*(.+?)\s*[)）]\s*([\d,]+(?:\.\d{1,2})?)\s*元\s*[，,]\s*余额\s*([\d,]+(?:\.\d{1,2})?)\s*元""",
        options = setOf(RegexOption.DOT_MATCHES_ALL),
    )

    /** 转账/汇款类短信里的 "对方户名：林小雨" */
    private val COUNTERPARTY = Regex("""对方户名[：:]\s*([^，。,；;\s]+)""")

    private val EXPENSE_WORDS = setOf("支出", "转出", "代扣")
    private val INCOME_WORDS = setOf("收入", "存入", "转入", "退款")

    /** 已知支付渠道，按长度降序匹配，避免短名抢先。 */
    private val CHANNELS = listOf(
        "财付通", "支付宝", "网银在线", "云闪付", "银联", "京东支付", "美团支付",
        "抖音支付", "翼支付", "和包支付", "拼多多支付",
    )

    /**
     * @param body 短信正文
     * @param smsReceivedAt 短信接收时间（毫秒时间戳），仅用于推断年份
     * @param zone 时区，默认系统时区
     * @return 解析成功返回交易；不是工行动账短信或格式不认识返回 null
     */
    fun parse(
        body: String,
        smsReceivedAt: Long,
        zone: ZoneId = ZoneId.systemDefault(),
    ): ParsedTransaction? {
        val m = SMS_BODY.find(body.trim()) ?: return null
        val cardTail = m.groupValues[1]
        val month = m.groupValues[2].toIntOrNull() ?: return null
        val day = m.groupValues[3].toIntOrNull() ?: return null
        val hour = m.groupValues[4].toIntOrNull() ?: return null
        val minute = m.groupValues[5].toIntOrNull() ?: return null
        val directionWord = m.groupValues[7]
        val inner = m.groupValues[8].trim()
        val amountCents = parseYuanToCents(m.groupValues[9]) ?: return null
        val balanceCents = parseYuanToCents(m.groupValues[10]) ?: return null

        val direction = when (directionWord) {
            in EXPENSE_WORDS -> Direction.EXPENSE
            in INCOME_WORDS -> Direction.INCOME
            else -> return null
        }

        val received = Instant.ofEpochMilli(smsReceivedAt).atZone(zone)
        val baseYear = received.year
        var dateTime = buildDateTime(baseYear, month, day, hour, minute) ?: return null
        // 短信几乎总是先于或紧贴收到时间到达；若落到未来超过 24 小时，说明是跨年短信（1 月收到 12 月的）。
        if (dateTime.isAfter(received.toLocalDateTime().plusHours(24))) {
            dateTime = buildDateTime(baseYear - 1, month, day, hour, minute) ?: return null
        }
        val occurredAt = dateTime.atZone(zone).toInstant().toEpochMilli()

        val (txType, channel, innerMerchant) = parseInner(inner)
        // 没有 "-商户" 的结构（如 跨行汇款/网转/卡存/银证转账）：有对方户名就用它当商户名
        val merchant = if (channel == null) {
            COUNTERPARTY.find(body)?.groupValues?.get(1)?.takeIf { it.isNotBlank() } ?: innerMerchant
        } else {
            innerMerchant
        }

        return ParsedTransaction(
            cardTail = cardTail,
            occurredAt = occurredAt,
            direction = direction,
            txType = txType,
            channel = channel,
            merchant = merchant,
            amountCents = amountCents,
            balanceAfterCents = balanceCents,
            rawSms = body,
            smsReceivedAt = smsReceivedAt,
        )
    }

    /** 拆分 "(消费财付通-长大一九五一4号便利店)" 的中间部分。 */
    internal fun parseInner(inner: String): Triple<String, String?, String> {
        val text = inner.trim()
        val sep = text.indexOfFirst { it == '-' || it == '－' }
        if (sep < 0) {
            return Triple(text, null, text)
        }
        val left = text.substring(0, sep).trim()
        val merchant = text.substring(sep + 1).trim()
        val channel = CHANNELS.filter { left.endsWith(it) }.maxByOrNull { it.length }
        val txType = if (channel != null) left.removeSuffix(channel).trim().ifEmpty { left } else left
        return Triple(txType.ifEmpty { text }, channel, merchant.ifEmpty { text })
    }

    /** "1,000.62" -> 100062；"4" -> 400。非法或超过两位小数返回 null。 */
    internal fun parseYuanToCents(text: String): Long? {
        val cleaned = text.replace(",", "").trim()
        if (cleaned.isEmpty()) return null
        return try {
            val yuan = BigDecimal(cleaned)
            if (yuan.signum() < 0) return null
            yuan.movePointRight(2).setScale(0, RoundingMode.UNNECESSARY).longValueExact()
        } catch (_: NumberFormatException) {
            null
        } catch (_: ArithmeticException) {
            null
        }
    }

    private fun buildDateTime(year: Int, month: Int, day: Int, hour: Int, minute: Int): LocalDateTime? =
        try {
            LocalDateTime.of(year, month, day, hour, minute)
        } catch (_: DateTimeException) {
            null
        }
}
