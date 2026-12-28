package com.hongsang.ledger.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class BalanceCheckerTest {

    private val zone: ZoneId = ZoneId.of("Asia/Shanghai")

    private fun ts(mo: Int, d: Int, h: Int, mi: Int): Long =
        ZonedDateTime.of(2026, mo, d, h, mi, 0, 0, zone).toInstant().toEpochMilli()

    private val receivedAt = ts(12, 26, 20, 54)

    // 截图里 8 条完整流水（按时间升序），余额首尾相接
    private val bodies = listOf(
        "尾号1234卡12月25日16:31支出(消费支付宝-豫皖鲜果店)3.60元，余额1,024.55元。【工商银行】",
        "尾号1234卡12月25日16:35支出(消费支付宝-好想来零食乐园)3.04元，余额1,021.51元。【工商银行】",
        "尾号1234卡12月25日18:36支出(转账财付通-扫二维码付款)15元，余额1,006.51元。【工商银行】",
        "尾号1234卡12月25日19:12支出(消费支付宝-赵一鸣)1.89元，余额1,004.62元。【工商银行】",
        "尾号1234卡12月25日20:50支出(消费财付通-陕西智美电子科技有限公司)4元，余额1,000.62元。【工商银行】",
        "尾号1234卡12月26日15:28支出(消费支付宝-张伟明)12.50元，余额988.12元。【工商银行】",
        "尾号1234卡12月26日17:29支出(消费支付宝-上海拉扎斯信息科技有限公司)23.80元，余额964.32元。【工商银行】",
        "尾号1234卡12月26日18:32支出(消费财付通-长大一九五一4号便利店)2.50元，余额961.82元。【工商银行】",
    )

    private fun pointsOf(bodies: List<String>): List<BalancePoint> =
        bodies.map { body ->
            val tx = SmsParser.parse(body, receivedAt, zone)!!
            BalancePoint(
                key = tx.fingerprint,
                occurredAt = tx.occurredAt,
                direction = tx.direction,
                amountCents = tx.amountCents,
                balanceAfterCents = tx.balanceAfterCents,
            )
        }

    @Test
    fun noGaps_whenAllRealSamplesInOrder() {
        val gaps = BalanceChecker.check(pointsOf(bodies))
        assertTrue("8 条真实流水应首尾相接: $gaps", gaps.isEmpty())
    }

    @Test
    fun noGaps_whenInputNotSorted() {
        val gaps = BalanceChecker.check(pointsOf(bodies).reversed())
        assertTrue(gaps.isEmpty())
    }

    @Test
    fun detectsGap_whenMiddleExpenseMissing() {
        // 去掉 18:36 的 15 元那笔
        val missing = bodies.filterNot { it.contains("18:36") }
        val gaps = BalanceChecker.check(pointsOf(missing))
        assertEquals(1, gaps.size)
        val gap = gaps.single()
        // 16:35 余额 1021.51 - 1.89 = 1019.62，而 19:12 短信显示 1004.62，差 15 元
        assertEquals(101962L, gap.expectedBalanceCents)
        assertEquals(100462L, gap.actualBalanceCents)
        assertEquals(-1500L, gap.diffCents)
        assertTrue(gap.description.contains("15.00"))
        assertEquals(ts(12, 25, 19, 12), gap.occurredAt)
    }

    @Test
    fun incomeAddsToBalance() {
        val points = listOf(
            BalancePoint("a", 1_000, Direction.EXPENSE, 5_000, 100_000),
            BalancePoint("b", 2_000, Direction.INCOME, 20_000, 120_000),
            BalancePoint("c", 3_000, Direction.EXPENSE, 500, 119_500),
        )
        assertTrue(BalanceChecker.check(points).isEmpty())
    }

    @Test
    fun fewerThanTwoPoints_noGaps() {
        assertTrue(BalanceChecker.check(emptyList()).isEmpty())
        assertTrue(
            BalanceChecker.check(
                listOf(BalancePoint("a", 1_000, Direction.EXPENSE, 100, 900))
            ).isEmpty()
        )
    }
}
