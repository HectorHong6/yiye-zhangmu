package com.hongsang.ledger.data

/** 按月/年账单里的类别小计。 */
data class CategoryTotal(
    val category: String,
    val totalCents: Long,
    val txCount: Int,
)

/** 一个自然月的账单。spendingCents 只算消费支出（不含跨行汇款/银证转账/理财等资金划转）。 */
data class MonthlySummary(
    val year: Int,
    val month: Int,
    /** 形如 2026-12，界面按月选择时用。 */
    val key: String,
    val startMillis: Long,
    val endMillisExclusive: Long,
    val spendingCents: Long,
    val transferCents: Long,
    val incomeCents: Long,
    val txCount: Int,
    val byCategory: List<CategoryTotal>,
)

/** 一个自然年的账单。complete=true 表示往年（完整 12 个月），false 表示当年（截至今天）。 */
data class YearlySummary(
    val year: Int,
    val complete: Boolean,
    val spendingCents: Long,
    val transferCents: Long,
    val incomeCents: Long,
    val txCount: Int,
    val byCategory: List<CategoryTotal>,
    val months: List<MonthlySummary>,
)

/** 还落在“其他”里、等着用户点一下归类的商户。 */
data class PendingMerchant(
    val merchant: String,
    val txCount: Int,
    val totalCents: Long,
)

/** 待归类商户 + 按交易规律猜出的建议类别（suggestedCategory 为 null 表示没把握）。 */
data class PendingMerchantSuggestion(
    val merchant: String,
    val txCount: Int,
    val totalCents: Long,
    val suggestedCategory: String?,
)
