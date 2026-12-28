package com.hongsang.ledger.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class SmsParserTest {

    private val zone: ZoneId = ZoneId.of("Asia/Shanghai")

    private fun ts(y: Int, mo: Int, d: Int, h: Int, mi: Int): Long =
        ZonedDateTime.of(y, mo, d, h, mi, 0, 0, zone).toInstant().toEpochMilli()

    // 短信收到的时间统一用 2026-12-26 20:54（截图时刻）
    private val receivedAt = ts(2026, 12, 26, 20, 54)

    // 用户提供的 6 条 + 截图里的 2 条
    private val expenseSamples = listOf(
        // body, 月, 日, 时, 分, 金额(分), 余额(分), 业务类型, 渠道, 商户
        Sample("尾号1234卡12月26日18:32支出(消费财付通-长大一九五一4号便利店)2.50元，余额961.82元。【工商银行】", 12, 26, 18, 32, 250, 96182, "消费", "财付通", "长大一九五一4号便利店"),
        Sample("尾号1234卡12月26日17:29支出(消费支付宝-上海拉扎斯信息科技有限公司)23.80元，余额964.32元。【工商银行】", 12, 26, 17, 29, 2380, 96432, "消费", "支付宝", "上海拉扎斯信息科技有限公司"),
        Sample("尾号1234卡12月26日15:28支出(消费支付宝-张伟明)12.50元，余额988.12元。【工商银行】", 12, 26, 15, 28, 1250, 98812, "消费", "支付宝", "张伟明"),
        Sample("尾号1234卡12月25日20:50支出(消费财付通-陕西智美电子科技有限公司)4元，余额1,000.62元。【工商银行】", 12, 25, 20, 50, 400, 100062, "消费", "财付通", "陕西智美电子科技有限公司"),
        Sample("尾号1234卡12月25日19:12支出(消费支付宝-赵一鸣)1.89元，余额1,004.62元。【工商银行】", 12, 25, 19, 12, 189, 100462, "消费", "支付宝", "赵一鸣"),
        Sample("尾号1234卡12月25日16:35支出(消费支付宝-好想来零食乐园)3.04元，余额1,021.51元。【工商银行】", 12, 25, 16, 35, 304, 102151, "消费", "支付宝", "好想来零食乐园"),
        Sample("尾号1234卡12月25日18:36支出(转账财付通-扫二维码付款)15元，余额1,006.51元。【工商银行】", 12, 25, 18, 36, 1500, 100651, "转账", "财付通", "扫二维码付款"),
        Sample("尾号1234卡12月25日16:31支出(消费支付宝-豫皖鲜果店)3.60元，余额1,024.55元。【工商银行】", 12, 25, 16, 31, 360, 102455, "消费", "支付宝", "豫皖鲜果店"),
    )

    private data class Sample(
        val body: String,
        val month: Int,
        val day: Int,
        val hour: Int,
        val minute: Int,
        val amountCents: Long,
        val balanceCents: Long,
        val txType: String,
        val channel: String,
        val merchant: String,
    )

    @Test
    fun parse_allRealSamples() {
        for (s in expenseSamples) {
            val tx = SmsParser.parse(s.body, receivedAt, zone)
            assertNotNull("应能解析: ${s.body}", tx)
            tx!!
            assertEquals("卡尾号", "1234", tx.cardTail)
            assertEquals("时间: ${s.body}", ts(2026, s.month, s.day, s.hour, s.minute), tx.occurredAt)
            assertEquals("方向: ${s.body}", Direction.EXPENSE, tx.direction)
            assertEquals("类型: ${s.body}", s.txType, tx.txType)
            assertEquals("渠道: ${s.body}", s.channel, tx.channel)
            assertEquals("商户: ${s.body}", s.merchant, tx.merchant)
            assertEquals("金额: ${s.body}", s.amountCents, tx.amountCents)
            assertEquals("余额: ${s.body}", s.balanceCents, tx.balanceAfterCents)
            assertEquals("原文", s.body, tx.rawSms)
            assertEquals("接收时间", receivedAt, tx.smsReceivedAt)
        }
    }

    @Test
    fun parse_yearIsTakenFromReceivedTime() {
        val body = "尾号1234卡12月26日18:32支出(消费财付通-长大一九五一4号便利店)2.50元，余额961.82元。【工商银行】"
        val tx = SmsParser.parse(body, ts(2026, 12, 26, 20, 54), zone)!!
        assertEquals(ts(2026, 12, 26, 18, 32), tx.occurredAt)
    }

    @Test
    fun parse_crossYearSmsGetsPreviousYear() {
        // 1 月 1 日凌晨收到 12 月 31 日深夜的短信 -> 年份回退到 2026
        val body = "尾号1234卡12月31日23:59支出(消费支付宝-夜宵店)20元，余额500元。【工商银行】"
        val tx = SmsParser.parse(body, ts(2027, 1, 1, 0, 5), zone)!!
        assertEquals(ts(2026, 12, 31, 23, 59), tx.occurredAt)
    }

    @Test
    fun parse_toleratesSpacesAndFullWidthParens() {
        val body = "尾号1234卡12月25日16:35支出（消费支付宝-好想来零食乐园）3.04元， 余额 1,021.51元。 【工商银行】"
        val tx = SmsParser.parse(body, receivedAt, zone)
        assertNotNull(tx)
        assertEquals(304L, tx!!.amountCents)
        assertEquals(102151L, tx.balanceAfterCents)
        assertEquals("好想来零食乐园", tx.merchant)
    }

    @Test
    fun parse_incomeDirection() {
        val body = "尾号1234卡12月20日09:15收入(转账支付宝-张三)100元，余额1,100元。【工商银行】"
        val tx = SmsParser.parse(body, receivedAt, zone)
        assertNotNull(tx)
        assertEquals(Direction.INCOME, tx!!.direction)
        assertEquals(10000L, tx.amountCents)
        assertEquals(110000L, tx.balanceAfterCents)
        assertEquals("支付宝", tx.channel)
        assertEquals("张三", tx.merchant)
    }

    @Test
    fun parse_rejectsUnrelatedText() {
        assertNull(SmsParser.parse("", receivedAt, zone))
        assertNull(SmsParser.parse("您的验证码是 123456，5 分钟内有效。", receivedAt, zone))
        assertNull(SmsParser.parse("尾号1234卡12月26日18:32支出(消费财付通-便利店)元，余额961.82元。", receivedAt, zone))
        assertNull(SmsParser.parse("尾号1234卡13月40日18:32支出(消费支付宝-店)1元，余额1元。", receivedAt, zone))
        assertNull(SmsParser.parse("尾号1234卡12月26日18:32其他(消费支付宝-店)1元，余额1元。", receivedAt, zone))
    }

    @Test
    fun parseInner_splitsTypeChannelMerchant() {
        assertEquals(Triple("消费", "财付通", "长大一九五一4号便利店"), SmsParser.parseInner("消费财付通-长大一九五一4号便利店"))
        assertEquals(Triple("转账", "财付通", "扫二维码付款"), SmsParser.parseInner("转账财付通-扫二维码付款"))
        assertEquals(Triple("消费", "支付宝", "豫皖鲜果店"), SmsParser.parseInner("消费支付宝-豫皖鲜果店"))
        assertEquals(Triple("消费", null, "消费"), SmsParser.parseInner("消费"))
        assertEquals(Triple("消费", null, "某商户"), SmsParser.parseInner("消费-某商户"))
    }

    @Test
    fun parseYuanToCents_handlesThousandsAndDecimals() {
        assertEquals(100062L, SmsParser.parseYuanToCents("1,000.62"))
        assertEquals(400L, SmsParser.parseYuanToCents("4"))
        assertEquals(250L, SmsParser.parseYuanToCents("2.50"))
        assertEquals(1L, SmsParser.parseYuanToCents("0.01"))
        assertEquals(1_234_567L, SmsParser.parseYuanToCents("12345.67"))
        assertNull(SmsParser.parseYuanToCents("12.345"))
        assertNull(SmsParser.parseYuanToCents("abc"))
        assertNull(SmsParser.parseYuanToCents("-1"))
        assertNull(SmsParser.parseYuanToCents(""))
    }

    @Test
    fun smsSender_onlyAcceptsIcbcNumbers() {
        assertTrue(SmsSender.isIcbc("95588"))
        assertTrue(SmsSender.isIcbc("+8695588"))
        assertTrue(SmsSender.isIcbc("1069095588"))
        assertTrue(SmsSender.isIcbc("1065795588"))
        assertTrue(SmsSender.isIcbc(" 95588 "))
        assertTrue(!SmsSender.isIcbc("10086"))
        assertTrue(!SmsSender.isIcbc("9558"))
        assertTrue(!SmsSender.isIcbc("955880"))
        assertTrue(!SmsSender.isIcbc(""))
        assertTrue(!SmsSender.isIcbc(null))
    }

    @Test
    fun fingerprint_sameTransactionSameFingerprintDespiteReceivedAtAndSpacing() {
        val a = SmsParser.parse(
            "尾号1234卡12月26日18:32支出(消费财付通-长大一九五一4号便利店)2.50元，余额961.82元。【工商银行】",
            receivedAt, zone,
        )!!
        val b = SmsParser.parse(
            "尾号1234卡12月26日18:32支出(消费财付通-长大一九五一4号便利店)2.50元， 余额961.82元。【工商银行】",
            receivedAt + 60_000, zone,
        )!!
        assertEquals(a.fingerprint, b.fingerprint)

        val c = SmsParser.parse(
            "尾号1234卡12月26日18:32支出(消费财付通-长大一九五一4号便利店)2.60元，余额961.72元。【工商银行】",
            receivedAt, zone,
        )!!
        assertTrue(a.fingerprint != c.fingerprint)
        assertEquals(64, a.fingerprint.length)
    }

    @Test
    fun formatCents_formatsTwoDecimals() {
        assertEquals("961.82", formatCents(96182))
        assertEquals("0.05", formatCents(5))
        assertEquals("-15.00", formatCents(-1500))
    }
}
