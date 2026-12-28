package com.hongsang.ledger.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

/** 手机收件箱里另外 116 条异形工行短信的解析测试（手机银行/网银/营业网点前缀、嵌套括号、对方户名等）。 */
class SmsParserExtendedTest {

    private val zone: ZoneId = ZoneId.of("Asia/Shanghai")

    private fun ts(y: Int, mo: Int, d: Int, h: Int, mi: Int): Long =
        ZonedDateTime.of(y, mo, d, h, mi, 0, 0, zone).toInstant().toEpochMilli()

    private val receivedAt = ts(2026, 12, 26, 20, 54)

    @Test
    fun phoneBankIncomeNetTransfer_usesCounterpartyAsMerchant() {
        val body = "尾号1234卡2月26日10:27手机银行收入(网转)700元，余额729.45元，对方户名：林小雨，对方账户尾号：5678。【工商银行】"
        val tx = SmsParser.parse(body, receivedAt, zone)
        assertNotNull(tx)
        tx!!
        assertEquals(Direction.INCOME, tx.direction)
        assertEquals("网转", tx.txType)
        assertNull(tx.channel)
        assertEquals("林小雨", tx.merchant)
        assertEquals(70000L, tx.amountCents)
        assertEquals(72945L, tx.balanceAfterCents)
        assertEquals(ts(2026, 2, 26, 10, 27), tx.occurredAt)
    }

    @Test
    fun branchDepositIncome() {
        val body = "尾号1234卡2月27日14:18营业网点收入(卡存)3,700元，余额4,211.45元。您的存款受到《存款保险条例》保护。"
        val tx = SmsParser.parse(body, receivedAt, zone)
        assertNotNull(tx)
        tx!!
        assertEquals(Direction.INCOME, tx.direction)
        assertEquals("卡存", tx.txType)
        assertEquals("卡存", tx.merchant)
        assertNull(tx.channel)
        assertEquals(370000L, tx.amountCents)
        assertEquals(421145L, tx.balanceAfterCents)
    }

    @Test
    fun phoneBankExpenseInterbankRemittance() {
        val body = "尾号1234卡4月8日11:27手机银行支出(跨行汇款)6,938.71元，余额4,985.02元，对方户名：周明远，对方账户尾号：5679。【工商银行】"
        val tx = SmsParser.parse(body, receivedAt, zone)
        assertNotNull(tx)
        tx!!
        assertEquals(Direction.EXPENSE, tx.direction)
        assertEquals("跨行汇款", tx.txType)
        assertNull(tx.channel)
        assertEquals("周明远", tx.merchant)
        assertEquals(693871L, tx.amountCents)
        assertEquals(498502L, tx.balanceAfterCents)
        assertEquals(ts(2026, 4, 8, 11, 27), tx.occurredAt)
    }

    @Test
    fun icbcPrefixedSecuritiesTransferAndFee() {
        val sec = SmsParser.parse(
            "尾号1234卡9月15日10:00工商银行支出(银证转账)2,500元，余额1,000元。【工商银行】",
            receivedAt, zone,
        )
        assertNotNull(sec)
        assertEquals("银证转账", sec!!.txType)
        assertEquals("银证转账", sec.merchant)
        assertNull(sec.channel)
        assertEquals(250000L, sec.amountCents)
        assertEquals(100000L, sec.balanceAfterCents)

        val fee = SmsParser.parse(
            "尾号1234卡6月24日10:00工商银行支出(信使展期服务费)30元，余额100元。【工商银行】",
            receivedAt, zone,
        )
        assertNotNull(fee)
        assertEquals("信使展期服务费", fee!!.txType)
        assertEquals(3000L, fee.amountCents)
    }

    @Test
    fun nestedParenthesesInMerchant() {
        val tx = SmsParser.parse(
            "尾号1234卡3月7日13:26支出(消费美团支付-花间密码(华远海蓝城店))57元，余额4,870.05元。【工商银行】",
            receivedAt, zone,
        )
        assertNotNull(tx)
        tx!!
        assertEquals("消费", tx.txType)
        assertEquals("美团支付", tx.channel)
        assertEquals("花间密码(华远海蓝城店)", tx.merchant)
        assertEquals(5700L, tx.amountCents)
        assertEquals(487005L, tx.balanceAfterCents)
        assertEquals(ts(2026, 3, 7, 13, 26), tx.occurredAt)
    }

    @Test
    fun truncatedMerchantWithUnbalancedFullWidthParen() {
        val tx = SmsParser.parse(
            "尾号1234卡3月8日11:34支出(消费美团支付-霸碗盖码饭（西安长安大学渭)19.79元，余额4,841.30元。【工商银行】",
            receivedAt, zone,
        )
        assertNotNull(tx)
        tx!!
        assertEquals("霸碗盖码饭（西安长安大学渭", tx.merchant)
        assertEquals("美团支付", tx.channel)
        assertEquals(1979L, tx.amountCents)
    }

    @Test
    fun truncatedMerchantEndingWithEllipsisAndFullWidthParen() {
        val tx = SmsParser.parse(
            "尾号1234卡3月4日10:00支出(消费支付宝-艺龙网信息技术（北京）有限…）137元，余额1,000元。【工商银行】",
            receivedAt, zone,
        )
        assertNotNull(tx)
        tx!!
        assertEquals("艺龙网信息技术（北京）有限…", tx.merchant)
        assertEquals("支付宝", tx.channel)
        assertEquals(13700L, tx.amountCents)
    }

    @Test
    fun onlineBankChannelIsRecognized() {
        val tx = SmsParser.parse(
            "尾号1234卡3月6日15:49支出(消费网银在线-iKF京东自营旗舰店)279元，余额4,955.55元。【工商银行】",
            receivedAt, zone,
        )
        assertNotNull(tx)
        tx!!
        assertEquals("消费", tx.txType)
        assertEquals("网银在线", tx.channel)
        assertEquals("iKF京东自营旗舰店", tx.merchant)
        assertEquals(27900L, tx.amountCents)
        assertEquals(495555L, tx.balanceAfterCents)
    }

    @Test
    fun wealthManagementAndRefundTypes() {
        val wealth = SmsParser.parse(
            "尾号1234卡6月30日10:00支出(理财支付宝-蚂蚁（杭州）基金销售有限公司)996.86元，余额1,000元。【工商银行】",
            receivedAt, zone,
        )
        assertNotNull(wealth)
        assertEquals("理财", wealth!!.txType)
        assertEquals("支付宝", wealth.channel)
        assertEquals("蚂蚁（杭州）基金销售有限公司", wealth.merchant)
        assertEquals(99686L, wealth.amountCents)

        val refund = SmsParser.parse(
            "尾号1234卡2月20日18:00收入(退款支付宝-上海蒜芽信息科技有限公司)75元，余额688.36元。【工商银行】",
            receivedAt, zone,
        )
        assertNotNull(refund)
        assertEquals(Direction.INCOME, refund!!.direction)
        assertEquals("退款", refund.txType)
        assertEquals("支付宝", refund.channel)
        assertEquals("上海蒜芽信息科技有限公司", refund.merchant)
        assertEquals(7500L, refund.amountCents)
    }

    @Test
    fun nonTransactionalIcbcMessagesAreIgnored() {
        // 到账通知（与手机银行收入短信重复）
        assertNull(
            SmsParser.parse(
                "林小雨已于3月9日21:55向周明远尾号为1234的工行账户汇入1,500元，请您登录手机银行查询核实资金到账情况。【工商银行】",
                receivedAt, zone,
            )
        )
        // 信用卡（尾号 5680）不在本账本范围内
        assertNull(
            SmsParser.parse(
                "您尾号5680信用卡3月17日21:11手机银行收入(网转)1,000元，对方户名：林小雨，对方账户尾号：5678。【工商银行】",
                receivedAt, zone,
            )
        )
        // 安全提醒 / 营销短信
        assertNull(
            SmsParser.parse(
                "【安全提醒】尊敬的*熙城，您于02月25日13:44使用PLQ110设备登录我行手机银行，登录编号W4637D07。如非本人操作，请尽快将本短信转发至95588强制退出并解除绑定。【工商银行】",
                receivedAt, zone,
            )
        )
        assertNull(
            SmsParser.parse(
                "尊敬的客户，今天是您的生日，感谢您一直以来的支持与信赖，祝您生日快乐，幸福长久！【工商银行】",
                receivedAt, zone,
            )
        )
    }
}
