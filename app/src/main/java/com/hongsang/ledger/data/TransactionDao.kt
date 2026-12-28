package com.hongsang.ledger.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

/** 按渠道汇总的支出。channel 为 null 表示渠道未识别。 */
data class ChannelTotal(
    val channel: String?,
    val totalCents: Long,
    val txCount: Int,
)

/** 按商户汇总的支出。 */
data class MerchantTotal(
    val merchant: String,
    val totalCents: Long,
    val txCount: Int,
)

@Dao
interface TransactionDao {

    /** 指纹冲突时静默忽略，返回 -1 表示已存在。 */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(tx: TransactionEntity): Long

    @Query("SELECT * FROM transactions ORDER BY occurred_at ASC, id ASC")
    suspend fun getAllAsc(): List<TransactionEntity>

    @Query(
        "SELECT * FROM transactions WHERE occurred_at >= :fromMillis AND occurred_at < :toMillis " +
            "ORDER BY occurred_at DESC, id DESC"
    )
    suspend fun getBetween(fromMillis: Long, toMillis: Long): List<TransactionEntity>

    @Query("SELECT * FROM transactions ORDER BY occurred_at DESC, id DESC LIMIT :limit OFFSET :offset")
    suspend fun getPageDesc(limit: Int, offset: Int): List<TransactionEntity>

    @Query("SELECT COUNT(*) FROM transactions")
    suspend fun count(): Int

    /** 最新一条短信的接收时间，用于只补读这之后的新短信；空库返回 null。 */
    @Query("SELECT MAX(sms_received_at) FROM transactions")
    suspend fun latestSmsReceivedAt(): Long?

    @Query("SELECT COUNT(*) FROM transactions WHERE occurred_at >= :fromMillis AND occurred_at < :toMillis")
    suspend fun countBetween(fromMillis: Long, toMillis: Long): Int

    @Query("SELECT * FROM transactions WHERE fingerprint = :fingerprint LIMIT 1")
    suspend fun findByFingerprint(fingerprint: String): TransactionEntity?

    /** 消费支出合计（不含资金划转；已退款的部分扣掉，全额退款的整笔剔除）。 */
    @Query(
        "SELECT COALESCE(SUM(amount_cents - refunded_cents), 0) FROM transactions " +
            "WHERE direction = 'EXPENSE' AND flow = 'SPENDING' AND amount_cents > refunded_cents " +
            "AND occurred_at >= :fromMillis AND occurred_at < :toMillis"
    )
    suspend fun totalExpenseCents(fromMillis: Long, toMillis: Long): Long

    /** 资金划转合计（跨行汇款、银证转账、理财等）。 */
    @Query(
        "SELECT COALESCE(SUM(amount_cents), 0) FROM transactions " +
            "WHERE direction = 'EXPENSE' AND flow = 'TRANSFER' " +
            "AND occurred_at >= :fromMillis AND occurred_at < :toMillis"
    )
    suspend fun totalTransferCents(fromMillis: Long, toMillis: Long): Long

    /** 收入合计；退款（flow = 'REFUND'）不算收入，不进这里。 */
    @Query(
        "SELECT COALESCE(SUM(amount_cents), 0) FROM transactions " +
            "WHERE direction = 'INCOME' AND flow != 'REFUND' " +
            "AND occurred_at >= :fromMillis AND occurred_at < :toMillis"
    )
    suspend fun totalIncomeCents(fromMillis: Long, toMillis: Long): Long

    @Query(
        "SELECT category AS category, SUM(amount_cents - refunded_cents) AS totalCents, COUNT(*) AS txCount " +
            "FROM transactions WHERE direction = 'EXPENSE' AND flow = 'SPENDING' " +
            "AND amount_cents > refunded_cents " +
            "AND occurred_at >= :fromMillis AND occurred_at < :toMillis " +
            "GROUP BY category ORDER BY totalCents DESC"
    )
    suspend fun expenseByCategory(fromMillis: Long, toMillis: Long): List<CategoryTotal>

    @Query(
        "SELECT channel AS channel, SUM(amount_cents - refunded_cents) AS totalCents, COUNT(*) AS txCount " +
            "FROM transactions WHERE direction = 'EXPENSE' AND flow = 'SPENDING' " +
            "AND amount_cents > refunded_cents " +
            "AND occurred_at >= :fromMillis AND occurred_at < :toMillis " +
            "GROUP BY channel ORDER BY totalCents DESC"
    )
    suspend fun expenseByChannel(fromMillis: Long, toMillis: Long): List<ChannelTotal>

    @Query(
        "SELECT merchant AS merchant, SUM(amount_cents - refunded_cents) AS totalCents, COUNT(*) AS txCount " +
            "FROM transactions WHERE direction = 'EXPENSE' AND flow = 'SPENDING' " +
            "AND amount_cents > refunded_cents " +
            "AND occurred_at >= :fromMillis AND occurred_at < :toMillis " +
            "GROUP BY merchant ORDER BY totalCents DESC"
    )
    suspend fun expenseByMerchant(fromMillis: Long, toMillis: Long): List<MerchantTotal>

    /** 仍归在“其他”里的消费商户，供界面列出“待归类”让用户点选。 */
    @Query(
        "SELECT merchant AS merchant, COUNT(*) AS txCount, SUM(amount_cents - refunded_cents) AS totalCents " +
            "FROM transactions WHERE direction = 'EXPENSE' AND flow = 'SPENDING' AND category = '其他' " +
            "AND amount_cents > refunded_cents " +
            "AND occurred_at >= :fromMillis AND occurred_at < :toMillis " +
            "GROUP BY merchant ORDER BY totalCents DESC"
    )
    suspend fun pendingMerchants(fromMillis: Long, toMillis: Long): List<PendingMerchant>

    /** 把某商户的所有历史记录改到新类别，返回更新笔数。 */
    @Query("UPDATE transactions SET category = :category, category_source = :source WHERE merchant = :merchant")
    suspend fun updateCategoryByMerchant(merchant: String, category: String, source: String): Int

    /** 按指纹更新单笔的分类与流向，返回更新笔数。 */
    @Query(
        "UPDATE transactions SET category = :category, category_source = :source, flow = :flow " +
            "WHERE fingerprint = :fingerprint"
    )
    suspend fun updateClassification(fingerprint: String, category: String, source: String, flow: String): Int

    /** 把截断的商户名统一成字典规范名。 */
    @Query("UPDATE transactions SET merchant = :merchant WHERE fingerprint = :fingerprint")
    suspend fun updateMerchant(fingerprint: String, merchant: String): Int

    // ---------- 退款匹配维护 ----------

    /** 清空所有支出上的退款冲减金额。 */
    @Query("UPDATE transactions SET refunded_cents = 0 WHERE refunded_cents != 0")
    suspend fun resetAllRefundedCents()

    /** 所有退款行恢复为未匹配：flow=REFUND、refund_of 为空。 */
    @Query("UPDATE transactions SET flow = 'REFUND', refund_of = NULL WHERE direction = 'INCOME' AND tx_type = '退款'")
    suspend fun resetRefundRows()

    @Query("UPDATE transactions SET refunded_cents = :cents WHERE fingerprint = :fingerprint")
    suspend fun setRefundedCents(fingerprint: String, cents: Long)

    @Query("UPDATE transactions SET refund_of = :expenseFingerprint WHERE fingerprint = :refundFingerprint")
    suspend fun setRefundLink(refundFingerprint: String, expenseFingerprint: String)
}
