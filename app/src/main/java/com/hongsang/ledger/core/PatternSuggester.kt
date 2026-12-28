package com.hongsang.ledger.core

import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId

/** 一笔交易的规律样本：发生时间 + 金额（分）。 */
data class PatternSample(val occurredAt: Long, val amountCents: Long)

/**
 * 对“待归类”的商户按交易规律猜一个类别。只是建议，用户确认后才写入规则。
 *  - 固定周期同金额：≥3 笔、金额完全相同、每月同一天（允许 ±3 天漂移）、跨至少 3 个月 -> 生活服务（疑似会员订阅）
 *  - 通勤：≥4 笔、金额完全相同且 ≤20 元、≥70% 在工作日、≥70% 在早晚通勤时段 -> 出行
 *  - 饭点小额：≤80 元的小额交易 ≥3 笔且 ≥60% 落在饭点（6–14 点、17–21 点）-> 餐饮
 *  - 2–3 个纯汉字的人名（转账/红包对象）不猜，返回 null
 */
object PatternSuggester {

    private val MEAL_HOURS = setOf(6, 7, 8, 9, 10, 11, 12, 13, 14, 17, 18, 19, 20, 21)
    private val COMMUTE_HOURS = setOf(6, 7, 8, 9, 17, 18, 19, 20)
    private const val SMALL_AMOUNT_LIMIT_CENTS = 8000L
    private const val COMMUTE_AMOUNT_LIMIT_CENTS = 2000L
    private const val MIN_SAMPLES = 3
    private const val MIN_COMMUTE_SAMPLES = 4
    private const val SUBSCRIPTION_DAY_DRIFT = 3

    fun suggest(
        samples: List<PatternSample>,
        zone: ZoneId = ZoneId.systemDefault(),
        merchant: String? = null,
    ): String? {
        if (merchant != null && isLikelyPersonName(merchant)) return null
        if (samples.size < MIN_SAMPLES) return null
        val times = samples.map { Instant.ofEpochMilli(it.occurredAt).atZone(zone) }
        val amounts = samples.map { it.amountCents }

        // 1) 每月同一金额、日期漂移不超过 ±3 天、跨至少 3 个月 -> 疑似订阅
        if (amounts.distinct().size == 1) {
            val days = times.map { it.dayOfMonth }
            val distinctMonths = times.map { it.year * 12 + it.monthValue }.distinct().size
            if (distinctMonths >= MIN_SAMPLES && days.max() - days.min() <= SUBSCRIPTION_DAY_DRIFT) {
                return Categories.LIFE
            }
        }

        // 2) 工作日早晚通勤、固定小额 -> 出行
        if (samples.size >= MIN_COMMUTE_SAMPLES &&
            amounts.distinct().size == 1 &&
            amounts.first() <= COMMUTE_AMOUNT_LIMIT_CENTS
        ) {
            val commuteCount = times.count { it.hour in COMMUTE_HOURS }
            val workdayCount = times.count { it.dayOfWeek != DayOfWeek.SATURDAY && it.dayOfWeek != DayOfWeek.SUNDAY }
            if (commuteCount * 10 >= samples.size * 7 && workdayCount * 10 >= samples.size * 7) {
                return Categories.TRANSPORT
            }
        }

        // 3) 饭点小额 -> 餐饮
        val smallIndices = samples.indices.filter { samples[it].amountCents <= SMALL_AMOUNT_LIMIT_CENTS }
        if (smallIndices.size >= MIN_SAMPLES) {
            val mealCount = smallIndices.count { times[it].hour in MEAL_HOURS }
            if (mealCount * 10 >= smallIndices.size * 6) return Categories.DINING
        }
        return null
    }

    /** 去掉括号分店后缀后是 2–3 个纯汉字（如 "苏晓晓"、"奋斗"），按个人姓名处理。 */
    fun isLikelyPersonName(merchant: String): Boolean {
        val name = Categorizer.brandKey(merchant)
        if (name.length !in 2..3) return false
        return name.all { it in '\u4e00'..'\u9fff' }
    }
}
