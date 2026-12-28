package com.hongsang.ledger.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import com.hongsang.ledger.core.RefundMatcher.RefundTxn
import java.time.LocalDateTime
import java.time.ZoneId

class RefundMatcherTest {

    private val zone = ZoneId.of("Asia/Shanghai")

    private fun at(month: Int, day: Int, hour: Int, minute: Int): Long =
        LocalDateTime.of(2026, month, day, hour, minute).atZone(zone).toInstant().toEpochMilli()

    private fun expense(
        fp: String,
        amount: Long,
        time: Long,
        merchant: String,
        channel: String? = "财付通",
        card: String = "1234",
        order: Long = 0,
    ) = RefundTxn(fp, card, time, channel, merchant, amount, order)

    private fun refund(
        fp: String,
        amount: Long,
        time: Long,
        merchant: String,
        channel: String? = "财付通",
        card: String = "1234",
        order: Long = 100,
    ) = RefundTxn(fp, card, time, channel, merchant, amount, order)

    @Test
    fun exactMerchantSameChannelSameMinuteMatches() {
        val t = at(3, 4, 17, 47)
        val expenses = listOf(expense("e1", 13700, t, "上海蒜芽信息科技有限公司", "支付宝", order = 1))
        val refunds = listOf(refund("r1", 13700, t, "上海蒜芽信息科技有限公司", "支付宝", order = 2))
        val result = RefundMatcher.match(expenses, refunds)
        assertEquals(1, result.matches.size)
        assertEquals("e1", result.matches.first().expenseFingerprint)
        assertEquals(13700L, result.refundedByExpense["e1"])
    }

    @Test
    fun genericRefundMerchantMatchesByChannelAndAmount() {
        val expenseTime = at(5, 12, 11, 40)
        val refundTime = at(6, 27, 11, 19)
        val expenses = listOf(
            expense("e1", 39600, expenseTime, "微旅通信息技术（北京）有限", "抖音支付"),
        )
        val refunds = listOf(
            refund("r1", 39600, refundTime, "抖音生活服务/所见所得", "抖音支付"),
        )
        val result = RefundMatcher.match(expenses, refunds)
        assertEquals(1, result.matches.size)
        assertEquals("e1", result.matches.first().expenseFingerprint)
    }

    @Test
    fun partialRefundSameMerchantWithinWindowReducesExpense() {
        val t = at(11, 10, 14, 42)
        val expenses = listOf(expense("e1", 2000, t, "西安辛橙光年科技有限公司", order = 1))
        val refunds = listOf(refund("r1", 1800, t + 60_000, "西安辛橙光年科技有限公司", order = 2))
        val result = RefundMatcher.match(expenses, refunds)
        assertEquals(1, result.matches.size)
        assertEquals(1800L, result.refundedByExpense["e1"])
    }

    @Test
    fun partialRefundOutsideWindowDoesNotMatch() {
        val t = at(1, 1, 10, 0)
        val expenses = listOf(expense("e1", 2000, t, "西安辛橙光年科技有限公司"))
        val refunds = listOf(refund("r1", 1800, t + 8L * 24 * 3600 * 1000, "西安辛橙光年科技有限公司"))
        val result = RefundMatcher.match(expenses, refunds)
        assertTrue(result.matches.isEmpty())
        assertNull(result.refundedByExpense["e1"])
    }

    @Test
    fun multipleRefundsMatchDistinctExpensesClosestFirst() {
        val t1 = at(7, 2, 15, 56)
        val t2 = at(7, 11, 10, 20)
        val r1Time = at(7, 22, 0, 13)
        val r2Time = at(8, 2, 16, 48)
        val expenses = listOf(
            expense("e1", 39900, t1, "西安日欣酒店管理有限公司", "抖音支付"),
            expense("e2", 39900, t2, "西安圣庆晖乐商贸管理有限公", "抖音支付"),
        )
        val refunds = listOf(
            refund("r1", 39900, r1Time, "抖音生活服务/所见所得", "抖音支付", order = 200),
            refund("r2", 39900, r2Time, "抖音生活服务/所见所得", "抖音支付", order = 201),
        )
        val result = RefundMatcher.match(expenses, refunds)
        assertEquals(2, result.matches.size)
        assertEquals(setOf("e1", "e2"), result.matches.map { it.expenseFingerprint }.toSet())
        val r1 = result.matches.first { it.refundFingerprint == "r1" }
        assertEquals("e2", r1.expenseFingerprint)
    }

    @Test
    fun cumulativePartialRefundsCanClearExpense() {
        val t = at(1, 1, 10, 0)
        val expenses = listOf(expense("e1", 2000, t, "某便利店"))
        val refunds = listOf(
            refund("r1", 800, t + 60_000, "某便利店", order = 2),
            refund("r2", 1200, t + 120_000, "某便利店", order = 3),
        )
        val result = RefundMatcher.match(expenses, refunds)
        assertEquals(2, result.matches.size)
        assertEquals(2000L, result.refundedByExpense["e1"])
    }

    @Test
    fun differentChannelCardOrTimeOrderDoesNotMatch() {
        val t = at(1, 1, 10, 0)
        val expenses = listOf(expense("e1", 5000, t, "某商户", "财付通", "1234"))
        assertTrue(RefundMatcher.match(expenses, listOf(refund("r1", 5000, t + 60_000, "某商户", "支付宝"))).matches.isEmpty())
        assertTrue(RefundMatcher.match(expenses, listOf(refund("r2", 5000, t + 60_000, "某商户", "财付通", "9999"))).matches.isEmpty())
        // 退款发生在支出之前（且不是同一分钟之后的顺序）不匹配
        assertTrue(
            RefundMatcher.match(
                listOf(expense("e1", 5000, t, "某商户", order = 5)),
                listOf(refund("r3", 5000, t, "某商户", order = 4)),
            ).matches.isEmpty()
        )
    }

    @Test
    fun partialSameMerchantBeatsUnrelatedSameChannelAmount() {
        // 11-10 的 18 元退款应配给同商户 1 分钟前的 20 元支出，而不是 9 月无关的 18 元滴滴支出
        val ddTime = at(9, 11, 15, 46)
        val expenseTime = at(11, 10, 14, 42)
        val refundTime = at(11, 10, 14, 43)
        val expenses = listOf(
            expense("e_didi", 1800, ddTime, "滴滴出行", order = 10),
            expense("e_shop", 2000, expenseTime, "西安辛橙光年科技有限公司", order = 20),
        )
        val refunds = listOf(
            refund("r1", 1800, refundTime, "西安辛橙光年科技有限公司", order = 30),
        )
        val result = RefundMatcher.match(expenses, refunds)
        assertEquals(1, result.matches.size)
        assertEquals("e_shop", result.matches.first().expenseFingerprint)
        assertEquals(1800L, result.refundedByExpense["e_shop"])
        assertNull(result.refundedByExpense["e_didi"])
    }

    @Test
    fun brandBranchesCountAsSameMerchant() {
        val t = at(6, 1, 12, 0)
        val expenses = listOf(expense("e1", 5000, t, "九街于记（大明宫万达店）"))
        val refunds = listOf(refund("r1", 5000, t + 60_000, "九街于记（大融城店）"))
        val result = RefundMatcher.match(expenses, refunds)
        assertEquals(1, result.matches.size)
        assertEquals("e1", result.matches.first().expenseFingerprint)
    }
}
