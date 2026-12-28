package com.hongsang.ledger.core

/**
 * 退款匹配：把每条退款短信挂到之前那笔被退的支出上（退款不算收入，也不单独算支出）。
 *
 * 规则（按时间顺序处理退款，每条退款只配一笔支出，每笔支出可被多笔退款累计冲减到全额）：
 *  1. 同卡、发生在退款之前、同商户（归一化或同品牌）+ 同渠道 + 同金额
 *  2. 同商户 + 同渠道 + 部分退款：退款金额 ≤ 支出剩余可退金额，且支出在退款前 7 天内
 *  3. 同卡、发生在退款之前 + 同渠道 + 同金额（退款短信里的商户常是"抖音生活服务/所见所得"这类渠道名）
 * 同商户的部分退款优先于“同渠道同金额”，避免把小额退款配到无关的同额消费上。
 * 同一档有多笔候选时取时间上最接近退款的那笔；同一分钟内的支出必须排在退款之前（按 order）。
 */
object RefundMatcher {

    private const val PARTIAL_WINDOW_MS = 7L * 24 * 3600 * 1000

    data class RefundTxn(
        val fingerprint: String,
        val cardTail: String,
        val occurredAt: Long,
        val channel: String?,
        val merchant: String,
        val amountCents: Long,
        /** 同一分钟内的先后顺序：数据库自增 id 或输入列表下标。 */
        val order: Long,
    )

    data class Match(
        val refundFingerprint: String,
        val expenseFingerprint: String,
        val amountCents: Long,
    )

    data class Result(
        val matches: List<Match>,
        /** 每笔支出累计被退掉的金额（分）。 */
        val refundedByExpense: Map<String, Long>,
    )

    fun match(expenses: List<RefundTxn>, refunds: List<RefundTxn>): Result {
        val remaining = expenses.associate { it.fingerprint to it.amountCents }.toMutableMap()
        val refunded = LinkedHashMap<String, Long>()
        val matches = ArrayList<Match>()

        val orderedRefunds = refunds.sortedWith(compareBy<RefundTxn> { it.occurredAt }.thenBy { it.order })
        for (refund in orderedRefunds) {
            if (refund.amountCents <= 0) continue
            val candidates = expenses.filter { e ->
                e.cardTail == refund.cardTail &&
                    (e.occurredAt < refund.occurredAt ||
                        (e.occurredAt == refund.occurredAt && e.order < refund.order)) &&
                    (remaining[e.fingerprint] ?: 0L) > 0
            }
            val pick = pickExactSameMerchant(candidates, refund, remaining)
                ?: pickPartialSameMerchant(candidates, refund, remaining)
                ?: pickExactSameChannel(candidates, refund, remaining)
                ?: continue
            remaining[pick.fingerprint] = remaining.getValue(pick.fingerprint) - refund.amountCents
            refunded[pick.fingerprint] = (refunded[pick.fingerprint] ?: 0L) + refund.amountCents
            matches.add(Match(refund.fingerprint, pick.fingerprint, refund.amountCents))
        }
        return Result(matches, refunded)
    }

    /** 第一档：同商户 + 同渠道 + 同金额（整笔未退过），取最近一笔。 */
    private fun pickExactSameMerchant(
        candidates: List<RefundTxn>,
        refund: RefundTxn,
        remaining: Map<String, Long>,
    ): RefundTxn? = candidates
        .filter {
            it.channel == refund.channel &&
                it.amountCents == refund.amountCents &&
                remaining.getValue(it.fingerprint) == it.amountCents &&
                sameMerchant(it.merchant, refund.merchant)
        }
        .latestBefore(refund)

    /** 第二档：同商户 + 同渠道的部分退款（退款 ≤ 剩余可退金额，支出在退款前 7 天内），取最近一笔。 */
    private fun pickPartialSameMerchant(
        candidates: List<RefundTxn>,
        refund: RefundTxn,
        remaining: Map<String, Long>,
    ): RefundTxn? = candidates
        .filter {
            it.channel == refund.channel &&
                sameMerchant(it.merchant, refund.merchant) &&
                refund.occurredAt - it.occurredAt <= PARTIAL_WINDOW_MS &&
                refund.amountCents <= remaining.getValue(it.fingerprint)
        }
        .latestBefore(refund)

    /** 第三档：同渠道 + 同金额（整笔未退过；退款商户是渠道名时用），取最近一笔。 */
    private fun pickExactSameChannel(
        candidates: List<RefundTxn>,
        refund: RefundTxn,
        remaining: Map<String, Long>,
    ): RefundTxn? = candidates
        .filter {
            it.channel == refund.channel &&
                it.amountCents == refund.amountCents &&
                remaining.getValue(it.fingerprint) == it.amountCents
        }
        .latestBefore(refund)

    private fun List<RefundTxn>.latestBefore(refund: RefundTxn): RefundTxn? =
        maxWithOrNull(compareBy<RefundTxn> { it.occurredAt }.thenBy { it.order })

    private fun sameMerchant(a: String, b: String): Boolean {
        val na = Categorizer.normalize(a)
        val nb = Categorizer.normalize(b)
        if (na == nb) return true
        val ba = Categorizer.brandKey(a)
        val bb = Categorizer.brandKey(b)
        return ba.length >= 2 && ba == bb && na != nb
    }
}
