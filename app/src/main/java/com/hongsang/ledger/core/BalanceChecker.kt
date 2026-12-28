package com.hongsang.ledger.core

/** 余额对账用的最小信息：一笔动账的方向、金额和交易后余额。 */
data class BalancePoint(
    val key: String,
    val occurredAt: Long,
    val direction: Direction,
    val amountCents: Long,
    val balanceAfterCents: Long,
)

/**
 * 两笔相邻交易之间的余额缺口。
 * diffCents = 实际余额 − 按上一笔推算的余额；非 0 表示中间有未入账的动账。
 */
data class BalanceGap(
    val fromKey: String?,
    val toKey: String,
    val occurredAt: Long,
    val expectedBalanceCents: Long,
    val actualBalanceCents: Long,
    val diffCents: Long,
    val description: String,
)

/**
 * 余额连续性校验：上一笔余额 ± 本笔金额 == 本笔余额。
 * 输入不要求有序；同一分钟内的多笔按传入顺序（稳定排序）处理。
 */
object BalanceChecker {

    fun check(points: List<BalancePoint>): List<BalanceGap> {
        if (points.size < 2) return emptyList()
        val sorted = points.sortedBy { it.occurredAt } // stable sort，保留同时间戳的原有顺序
        val gaps = mutableListOf<BalanceGap>()
        var prev: BalancePoint? = null
        for (cur in sorted) {
            val last = prev
            if (last != null) {
                val expected = last.balanceAfterCents +
                    (if (cur.direction == Direction.EXPENSE) -cur.amountCents else cur.amountCents)
                if (expected != cur.balanceAfterCents) {
                    val diff = cur.balanceAfterCents - expected
                    gaps += BalanceGap(
                        fromKey = last.key,
                        toKey = cur.key,
                        occurredAt = cur.occurredAt,
                        expectedBalanceCents = expected,
                        actualBalanceCents = cur.balanceAfterCents,
                        diffCents = diff,
                        description = "余额不连续：按上一笔推算应为 ${formatCents(expected)} 元，" +
                            "短信显示 ${formatCents(cur.balanceAfterCents)} 元，中间有 " +
                            "${formatCents(kotlin.math.abs(diff))} 元的动账未入账",
                    )
                }
            }
            prev = cur
        }
        return gaps
    }
}
