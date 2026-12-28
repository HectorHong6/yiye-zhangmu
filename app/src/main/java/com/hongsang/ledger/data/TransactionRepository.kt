package com.hongsang.ledger.data

import com.hongsang.ledger.core.BalanceChecker
import com.hongsang.ledger.core.BalanceGap
import com.hongsang.ledger.core.BuiltinDictionary
import com.hongsang.ledger.core.Categories
import com.hongsang.ledger.core.Categorizer
import com.hongsang.ledger.core.CategoryDecision
import com.hongsang.ledger.core.CategorySource
import com.hongsang.ledger.core.Flow
import com.hongsang.ledger.core.MerchantGuesser
import com.hongsang.ledger.core.ParsedTransaction
import com.hongsang.ledger.core.PatternSample
import com.hongsang.ledger.core.PatternSuggester
import com.hongsang.ledger.core.RawSms
import com.hongsang.ledger.core.RefundMatcher
import com.hongsang.ledger.core.SmsParser
import com.hongsang.ledger.core.SmsSender
import com.hongsang.ledger.core.TimeRanges
import java.time.Instant
import java.time.ZoneId

sealed interface IngestResult {
    /** 写入了新的一笔。 */
    data class Inserted(val id: Long, val transaction: ParsedTransaction) : IngestResult
    /** 同一笔已存在（实时广播与历史导入重复）。 */
    data class Duplicate(val fingerprint: String) : IngestResult
    /** 不是工行短信，或格式不认识。 */
    data class Ignored(val reason: String) : IngestResult
}

data class ImportSummary(
    val total: Int,
    val inserted: Int,
    val duplicate: Int,
    val ignored: Int,
)

/**
 * 记账数据仓库：短信 -> 解析 -> 去重入库（自动分类）-> 汇总查询 / 余额对账 / 月年账单。
 * 这是后端对外的唯一入口，界面层只跟它打交道。
 */
class TransactionRepository(
    private val dao: TransactionDao,
    private val ruleDao: MerchantRuleDao,
) {

    /** 一次批量/单笔处理期间的分类上下文：用户规则、MODEL 规则缓存、猜词器。 */
    private class ClassificationState(
        val learned: Map<String, String>,
        val modelRules: MutableMap<String, String>,
        val guesser: MerchantGuesser,
    )

    /** 用户规则（LEARNED/MANUAL），不含 MODEL 自动猜测，避免模型用自己的猜想去训练自己。 */
    private suspend fun userRules(): Map<String, String> {
        val rules = ruleDao.getAll().filter { it.source != CategorySource.MODEL }
        val result = LinkedHashMap<String, String>()
        for (rule in rules) {
            val key = Categorizer.normalize(rule.merchant)
            if (key.isNotEmpty()) result[key] = rule.category
        }
        for (rule in rules) {
            val brand = Categorizer.brandKey(rule.merchant)
            if (brand.length >= 2 && brand !in result) result[brand] = rule.category
        }
        return result
    }

    /** 已记住的模型规则，按品牌名归一化，保证同一品牌不同分店直接命中。 */
    private suspend fun modelRules(): MutableMap<String, String> {
        val result = LinkedHashMap<String, String>()
        for (rule in ruleDao.getAll()) {
            if (rule.source != CategorySource.MODEL) continue
            val brand = Categorizer.brandKey(rule.merchant)
            val key = Categorizer.normalize(rule.merchant)
            if (brand.length >= 2) result[brand] = rule.category
            if (key.isNotEmpty()) result[key] = rule.category
        }
        return result
    }

    private suspend fun classificationState(): ClassificationState {
        val learned = userRules()
        return ClassificationState(
            learned = learned,
            modelRules = modelRules(),
            guesser = MerchantGuesser.train(BuiltinDictionary.rawMerchants, learned),
        )
    }

    /**
     * 分类流水线：前面规则（用户、字典、关键词、业务类型）都没命中、落到“其他”时，
     * 再查 MODEL 规则，没有就交给 [MerchantGuesser]；高置信则写入 merchant_rules(source=MODEL)。
     */
    private suspend fun classify(
        merchant: String,
        txType: String,
        state: ClassificationState,
        now: Long,
        backfillExisting: Boolean,
    ): CategoryDecision {
        val decision = Categorizer.categorize(merchant, txType, state.learned)
        if (decision.category != Categories.OTHER || decision.source != CategorySource.DEFAULT) return decision

        val key = Categorizer.normalize(merchant)
        val brand = Categorizer.brandKey(merchant)
        val ruleKey = if (brand.length >= 2) brand else key
        state.modelRules[ruleKey]?.let { return CategoryDecision(it, CategorySource.MODEL) }
        if (ruleKey != key) {
            state.modelRules[key]?.let { return CategoryDecision(it, CategorySource.MODEL) }
        }

        val guess = state.guesser.guess(merchant) ?: return decision
        if (!guess.autoAssignable) return decision
        state.modelRules[ruleKey] = guess.category
        ruleDao.upsert(
            MerchantRuleEntity(
                merchant = ruleKey,
                category = guess.category,
                source = CategorySource.MODEL,
                updatedAt = now,
            ),
        )
        // 该商户之前可能已作为“其他”入过账，顺手一起改过来
        if (backfillExisting && key.isNotEmpty()) {
            dao.updateCategoryByMerchant(key, guess.category, CategorySource.MODEL)
        }
        return CategoryDecision(guess.category, CategorySource.MODEL)
    }

    /**
     * 接收一条短信并尝试入账（实时广播单条走这里，写完会重算退款匹配）。
     * @param sender 发件人号码；null 表示未知
     * @param receivedAt 短信接收时间（毫秒时间戳）
     */
    suspend fun ingestSms(
        sender: String?,
        body: String,
        receivedAt: Long,
        zone: ZoneId = ZoneId.systemDefault(),
        now: Long = System.currentTimeMillis(),
    ): IngestResult {
        val result = ingestInternal(sender, body, receivedAt, zone, now, classificationState())
        if (result is IngestResult.Inserted) rematchRefunds()
        return result
    }

    private suspend fun ingestInternal(
        sender: String?,
        body: String,
        receivedAt: Long,
        zone: ZoneId,
        now: Long,
        state: ClassificationState,
    ): IngestResult {
        if (!SmsSender.isIcbc(sender)) {
            return IngestResult.Ignored("非 95588 短信")
        }
        val parsed = SmsParser.parse(body, receivedAt, zone)
            ?: return IngestResult.Ignored("无法识别的工行短信格式")
        // 短信截断的商户名先归到字典里的规范全名，保证待归类/商户排行不拆成两条
        val merchant = Categorizer.canonicalMerchant(parsed.merchant)
        val decision = classify(merchant, parsed.txType, state, now, backfillExisting = true)
        val entity = parsed.copy(merchant = merchant).toEntity(
            smsReceivedAt = receivedAt,
            createdAt = now,
            category = decision.category,
            categorySource = decision.source,
            flow = Categorizer.detectFlow(parsed.txType).name,
        )
        val id = dao.insert(entity)
        return if (id == -1L) {
            IngestResult.Duplicate(parsed.fingerprint)
        } else {
            IngestResult.Inserted(id, parsed)
        }
    }

    /**
     * 批量导入历史短信（首次启动时从手机收件箱读取）。
     * 按接收时间升序处理，保证自增 id 与交易时间同序；重复与不认识的短信自动跳过。
     */
    suspend fun importMessages(
        messages: List<RawSms>,
        zone: ZoneId = ZoneId.systemDefault(),
        now: Long = System.currentTimeMillis(),
    ): ImportSummary {
        val state = classificationState()
        var inserted = 0
        var duplicate = 0
        var ignored = 0
        for (m in messages.sortedBy { it.receivedAt }) {
            when (ingestInternal(m.address, m.body, m.receivedAt, zone, now, state)) {
                is IngestResult.Inserted -> inserted++
                is IngestResult.Duplicate -> duplicate++
                is IngestResult.Ignored -> ignored++
            }
        }
        if (inserted > 0) rematchRefunds()
        return ImportSummary(
            total = messages.size,
            inserted = inserted,
            duplicate = duplicate,
            ignored = ignored,
        )
    }

    /**
     * 用户点选某商户的类别：写入“学会”规则，并把该商户所有历史记录改过去。
     * @return 被更新的记录笔数
     */
    suspend fun setMerchantCategory(
        merchant: String,
        category: String,
        source: String = CategorySource.LEARNED,
        now: Long = System.currentTimeMillis(),
    ): Int {
        require(category in Categories.ALL) { "未知类别: $category" }
        val key = merchant.trim()
        if (key.isEmpty()) return 0
        ruleDao.upsert(MerchantRuleEntity(merchant = key, category = category, source = source, updatedAt = now))
        return dao.updateCategoryByMerchant(key, category, source)
    }

    /**
     * 用当前规则重算所有非 MANUAL 记录的类别与流向、把截断商户名统一成规范名，并重算退款匹配
     * （字典更新、学新规则、旧库升级后调用）。
     * @return 实际发生变化的笔数（含商户名规范化）
     */
    suspend fun reclassifyAll(): Int {
        val state = classificationState()
        val now = System.currentTimeMillis()
        var changed = 0
        for (tx in dao.getAllAsc()) {
            val merchant = Categorizer.canonicalMerchant(tx.merchant)
            if (merchant != tx.merchant) {
                changed += dao.updateMerchant(tx.fingerprint, merchant)
            }
            if (tx.categorySource == CategorySource.MANUAL) continue
            val decision = classify(merchant, tx.txType, state, now, backfillExisting = false)
            val flow = Categorizer.detectFlow(tx.txType).name
            if (decision.category != tx.category || decision.source != tx.categorySource || flow != tx.flow) {
                changed += dao.updateClassification(tx.fingerprint, decision.category, decision.source, flow)
            }
        }
        rematchRefunds()
        return changed
    }

    /**
     * 重算退款匹配：清空旧的冲减与链接后，把每条退款按 [RefundMatcher] 规则挂到之前那笔支出上。
     * 幂等，导入结束、实时入账、启动回填时都会调用。
     * @return 匹配成功的退款笔数
     */
    suspend fun rematchRefunds(): Int {
        val all = dao.getAllAsc()
        val expenses = ArrayList<RefundMatcher.RefundTxn>()
        val refunds = ArrayList<RefundMatcher.RefundTxn>()
        all.forEachIndexed { index, tx ->
            val txn = RefundMatcher.RefundTxn(
                fingerprint = tx.fingerprint,
                cardTail = tx.cardTail,
                occurredAt = tx.occurredAt,
                channel = tx.channel,
                merchant = tx.merchant,
                amountCents = tx.amountCents,
                order = index.toLong(),
            )
            when {
                tx.direction == "EXPENSE" && tx.flow == Flow.SPENDING.name -> expenses.add(txn)
                tx.direction == "INCOME" && tx.txType == "退款" -> refunds.add(txn)
            }
        }
        if (refunds.isEmpty() && all.none { it.refundedCents != 0L || it.refundOf != null }) {
            return 0
        }
        val result = RefundMatcher.match(expenses, refunds)
        dao.resetAllRefundedCents()
        dao.resetRefundRows()
        for ((expenseFingerprint, cents) in result.refundedByExpense) {
            dao.setRefundedCents(expenseFingerprint, cents)
        }
        for (match in result.matches) {
            dao.setRefundLink(match.refundFingerprint, match.expenseFingerprint)
        }
        return result.matches.size
    }

    /** 仍归在“其他”里的消费商户，按金额从大到小，供“待归类”界面让用户点选。 */
    suspend fun pendingMerchants(fromMillis: Long, toMillis: Long): List<PendingMerchant> =
        dao.pendingMerchants(fromMillis, toMillis)

    /** 待归类商户 + 规律建议（固定周期同金额 -> 生活服务；饭点小额 -> 餐饮；没把握为 null）。 */
    suspend fun pendingMerchantSuggestions(
        fromMillis: Long,
        toMillis: Long,
        zone: ZoneId = ZoneId.systemDefault(),
    ): List<PendingMerchantSuggestion> {
        val pending = dao.pendingMerchants(fromMillis, toMillis)
        if (pending.isEmpty()) return emptyList()
        val samplesByMerchant = dao.getBetween(fromMillis, toMillis)
            .filter {
                it.direction == "EXPENSE" && it.flow == "SPENDING" &&
                    it.category == Categories.OTHER && it.amountCents > it.refundedCents
            }
            .groupBy({ it.merchant }, { PatternSample(it.occurredAt, it.amountCents - it.refundedCents) })
        val state = classificationState()
        return pending.map { p ->
            val pattern = PatternSuggester.suggest(samplesByMerchant[p.merchant].orEmpty(), zone, p.merchant)
            val model = if (pattern == null) {
                state.guesser.guess(p.merchant)?.takeIf { it.suggestible }?.category
            } else {
                null
            }
            PendingMerchantSuggestion(
                merchant = p.merchant,
                txCount = p.txCount,
                totalCents = p.totalCents,
                suggestedCategory = pattern ?: model,
            )
        }
    }

    // ---------- 查询 ----------

    /** 数据库里最新一条短信的接收时间；没数据返回 null（用于增量补收短信）。 */
    suspend fun latestSmsReceivedAt(): Long? = dao.latestSmsReceivedAt()

    suspend fun allAsc(): List<TransactionEntity> = dao.getAllAsc()

    suspend fun pageDesc(limit: Int, offset: Int): List<TransactionEntity> = dao.getPageDesc(limit, offset)

    /** [fromMillis, toMillis) 内的所有流水，按发生时间倒序。 */
    suspend fun between(fromMillis: Long, toMillis: Long): List<TransactionEntity> =
        dao.getBetween(fromMillis, toMillis)

    suspend fun count(): Int = dao.count()

    /** 消费支出合计（不含资金划转）。 */
    suspend fun totalExpenseCents(fromMillis: Long, toMillis: Long): Long =
        dao.totalExpenseCents(fromMillis, toMillis)

    suspend fun totalTransferCents(fromMillis: Long, toMillis: Long): Long =
        dao.totalTransferCents(fromMillis, toMillis)

    suspend fun totalIncomeCents(fromMillis: Long, toMillis: Long): Long =
        dao.totalIncomeCents(fromMillis, toMillis)

    suspend fun expenseByCategory(fromMillis: Long, toMillis: Long): List<CategoryTotal> =
        dao.expenseByCategory(fromMillis, toMillis)

    suspend fun expenseByChannel(fromMillis: Long, toMillis: Long): List<ChannelTotal> =
        dao.expenseByChannel(fromMillis, toMillis)

    suspend fun expenseByMerchant(fromMillis: Long, toMillis: Long): List<MerchantTotal> =
        dao.expenseByMerchant(fromMillis, toMillis)

    /** 全量余额连续性校验，返回所有缺口；空列表表示账本里相邻交易全部接得上。 */
    suspend fun checkBalance(): List<BalanceGap> =
        BalanceChecker.check(dao.getAllAsc().map { it.toBalancePoint() })

    // ---------- 月度 / 年度账单（当前日期由系统时钟决定） ----------

    /** 当前自然月的账单。 */
    suspend fun currentMonthSummary(
        zone: ZoneId = ZoneId.systemDefault(),
        nowMillis: Long = System.currentTimeMillis(),
    ): MonthlySummary {
        val today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
        return monthlySummary(today.year, today.monthValue, zone)
    }

    /** 指定自然月的账单（如 2026 年 12 月）。 */
    suspend fun monthlySummary(
        year: Int,
        month: Int,
        zone: ZoneId = ZoneId.systemDefault(),
    ): MonthlySummary {
        val window = TimeRanges.month(year, month, zone)
        val from = window.startMillis
        val to = window.endMillisExclusive
        val byCategory = dao.expenseByCategory(from, to)
        return MonthlySummary(
            year = year,
            month = month,
            key = "%04d-%02d".format(year, month),
            startMillis = from,
            endMillisExclusive = to,
            spendingCents = byCategory.sumOf { it.totalCents },
            transferCents = dao.totalTransferCents(from, to),
            incomeCents = dao.totalIncomeCents(from, to),
            txCount = dao.countBetween(from, to),
            byCategory = byCategory,
        )
    }

    /**
     * 指定自然年的账单：往年是完整 12 个月；当年是 1 月到当前月（complete=false）。
     */
    suspend fun yearlySummary(
        year: Int,
        zone: ZoneId = ZoneId.systemDefault(),
        nowMillis: Long = System.currentTimeMillis(),
    ): YearlySummary {
        val currentYear = Instant.ofEpochMilli(nowMillis).atZone(zone).year
        val monthNumbers = TimeRanges.monthsToShow(year, nowMillis, zone)
        val months = monthNumbers.map { monthlySummary(year, it, zone) }
        val window = TimeRanges.year(year, zone)
        val from = window.startMillis
        val to = window.endMillisExclusive
        val byCategory = if (months.isEmpty()) emptyList() else dao.expenseByCategory(from, to)
        return YearlySummary(
            year = year,
            complete = year < currentYear,
            spendingCents = months.sumOf { it.spendingCents },
            transferCents = dao.totalTransferCents(from, to),
            incomeCents = dao.totalIncomeCents(from, to),
            txCount = dao.countBetween(from, to),
            byCategory = byCategory,
            months = months,
        )
    }
}
