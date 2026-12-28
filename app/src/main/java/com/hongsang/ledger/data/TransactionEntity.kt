package com.hongsang.ledger.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.hongsang.ledger.core.BalancePoint
import com.hongsang.ledger.core.Categories
import com.hongsang.ledger.core.CategorySource
import com.hongsang.ledger.core.Direction
import com.hongsang.ledger.core.Flow
import com.hongsang.ledger.core.ParsedTransaction

@Entity(
    tableName = "transactions",
    indices = [
        Index(value = ["fingerprint"], unique = true),
        Index(value = ["occurred_at"]),
        Index(value = ["category"]),
    ],
)
data class TransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** 去重指纹，唯一索引；实时广播与历史导入撞上同一条时保留先到的。 */
    val fingerprint: String,
    @ColumnInfo(name = "card_tail") val cardTail: String,
    /** 交易发生时间，毫秒时间戳。 */
    @ColumnInfo(name = "occurred_at") val occurredAt: Long,
    /** Direction.name：EXPENSE / INCOME。 */
    val direction: String,
    @ColumnInfo(name = "tx_type") val txType: String,
    val channel: String?,
    val merchant: String,
    @ColumnInfo(name = "amount_cents") val amountCents: Long,
    @ColumnInfo(name = "balance_after_cents") val balanceAfterCents: Long,
    @ColumnInfo(name = "raw_sms") val rawSms: String,
    @ColumnInfo(name = "sms_received_at") val smsReceivedAt: Long,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    /** 用途大类，取值见 Categories.ALL。 */
    @ColumnInfo(name = "category", defaultValue = "'其他'") val category: String = Categories.OTHER,
    /** 分类来源，取值见 CategorySource。 */
    @ColumnInfo(name = "category_source", defaultValue = "'DEFAULT'")
    val categorySource: String = CategorySource.DEFAULT,
    /** Flow.name：SPENDING（消费支出）/ TRANSFER（自己账户划转、理财等）/ REFUND（消费退款）。 */
    @ColumnInfo(name = "flow", defaultValue = "'SPENDING'") val flow: String = Flow.SPENDING.name,
    /** 这笔支出已被退款冲减的金额（分）；等于 amountCents 表示全额退款，已从所有统计中剔除。 */
    @ColumnInfo(name = "refunded_cents", defaultValue = "0") val refundedCents: Long = 0,
    /** 仅退款行使用：被这笔退款冲减的原支出 fingerprint；未匹配上为 null。 */
    @ColumnInfo(name = "refund_of") val refundOf: String? = null,
)

/** 用户学过的商户分类规则：同一商户以后自动落到该类别。 */
@Entity(tableName = "merchant_rules")
data class MerchantRuleEntity(
    @PrimaryKey val merchant: String,
    val category: String,
    /** LEARNED（用户点选学会）、MODEL（猜词器自动判断）或 MANUAL。 */
    val source: String,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
)

fun ParsedTransaction.toEntity(
    smsReceivedAt: Long,
    createdAt: Long,
    category: String = Categories.OTHER,
    categorySource: String = CategorySource.DEFAULT,
    flow: String = Flow.SPENDING.name,
): TransactionEntity = TransactionEntity(
    fingerprint = fingerprint,
    cardTail = cardTail,
    occurredAt = occurredAt,
    direction = direction.name,
    txType = txType,
    channel = channel,
    merchant = merchant,
    amountCents = amountCents,
    balanceAfterCents = balanceAfterCents,
    rawSms = rawSms,
    smsReceivedAt = smsReceivedAt,
    createdAt = createdAt,
    category = category,
    categorySource = categorySource,
    flow = flow,
)

fun TransactionEntity.toDirection(): Direction =
    if (direction == Direction.INCOME.name) Direction.INCOME else Direction.EXPENSE

fun TransactionEntity.toBalancePoint(): BalancePoint = BalancePoint(
    key = fingerprint,
    occurredAt = occurredAt,
    direction = toDirection(),
    amountCents = amountCents,
    balanceAfterCents = balanceAfterCents,
)
