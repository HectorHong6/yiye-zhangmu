package com.hongsang.ledger.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class PatternSuggesterTest {

    private val zone = ZoneId.of("Asia/Shanghai")

    private fun sample(year: Int, month: Int, day: Int, hour: Int, minute: Int, cents: Long): PatternSample =
        PatternSample(
            LocalDateTime.of(year, month, day, hour, minute).atZone(zone).toInstant().toEpochMilli(),
            cents,
        )

    @Test
    fun monthlySubscriptionSameAmountSameDayAcrossMonthsIsLife() {
        val samples = listOf(
            sample(2026, 9, 15, 10, 0, 2500),
            sample(2026, 10, 15, 10, 0, 2500),
            sample(2026, 11, 15, 10, 0, 2500),
        )
        assertEquals(Categories.LIFE, PatternSuggester.suggest(samples, zone))
    }

    @Test
    fun sameAmountButDifferentDaysIsNotSubscription() {
        val samples = listOf(
            sample(2026, 9, 3, 15, 0, 2500),
            sample(2026, 10, 9, 15, 0, 2500),
            sample(2026, 11, 21, 15, 0, 2500),
        )
        assertNull(PatternSuggester.suggest(samples, zone))
    }

    @Test
    fun smallAmountsAtMealHoursSuggestDining() {
        val samples = listOf(
            sample(2026, 12, 1, 12, 5, 1500),
            sample(2026, 12, 3, 18, 30, 2200),
            sample(2026, 12, 5, 8, 10, 800),
            sample(2026, 12, 7, 13, 0, 1900),
            sample(2026, 12, 9, 3, 0, 1000),
        )
        assertEquals(Categories.DINING, PatternSuggester.suggest(samples, zone))
    }

    @Test
    fun smallAmountsOutsideMealHoursStayUnsure() {
        val samples = listOf(
            sample(2026, 12, 1, 15, 0, 1500),
            sample(2026, 12, 3, 16, 30, 2200),
            sample(2026, 12, 5, 22, 10, 800),
        )
        assertNull(PatternSuggester.suggest(samples, zone))
    }

    @Test
    fun tooFewSamplesStayUnsure() {
        val samples = listOf(
            sample(2026, 12, 1, 12, 0, 1500),
            sample(2026, 12, 2, 12, 0, 1500),
        )
        assertNull(PatternSuggester.suggest(samples, zone))
        assertNull(PatternSuggester.suggest(emptyList(), zone))
    }

    @Test
    fun largeAmountsAtMealHoursAreNotDining() {
        val samples = listOf(
            sample(2026, 12, 1, 12, 5, 30000),
            sample(2026, 12, 3, 18, 30, 45000),
            sample(2026, 12, 5, 12, 10, 50000),
        )
        assertNull(PatternSuggester.suggest(samples, zone))
    }

    @Test
    fun monthlySubscriptionWithSmallDayDriftIsLife() {
        val samples = listOf(
            sample(2026, 9, 14, 15, 0, 2500),
            sample(2026, 10, 15, 15, 0, 2500),
            sample(2026, 11, 13, 15, 0, 2500),
        )
        assertEquals(Categories.LIFE, PatternSuggester.suggest(samples, zone))
    }

    @Test
    fun weekdayCommuteFixedSmallAmountIsTransport() {
        // 2026-12-21 是周一，连续四个工作日早上同一金额
        val samples = listOf(
            sample(2026, 12, 21, 8, 0, 200),
            sample(2026, 12, 22, 8, 0, 200),
            sample(2026, 12, 23, 8, 0, 200),
            sample(2026, 12, 24, 8, 0, 200),
        )
        assertEquals(Categories.TRANSPORT, PatternSuggester.suggest(samples, zone))
    }

    @Test
    fun weekendOrVaryingAmountsAreNotCommute() {
        // 周末的固定小额不算通勤
        val weekend = listOf(
            sample(2026, 12, 19, 15, 0, 200),
            sample(2026, 12, 20, 15, 0, 200),
            sample(2026, 12, 26, 15, 0, 200),
            sample(2026, 12, 27, 15, 0, 200),
        )
        assertNull(PatternSuggester.suggest(weekend, zone))

        // 工作日但金额不固定，不算通勤（按饭点小额规则落到餐饮）
        val varying = listOf(
            sample(2026, 12, 21, 8, 0, 200),
            sample(2026, 12, 22, 8, 0, 300),
            sample(2026, 12, 23, 8, 0, 200),
            sample(2026, 12, 24, 8, 0, 200),
        )
        assertEquals(Categories.DINING, PatternSuggester.suggest(varying, zone))
    }

    @Test
    fun personNameMerchantGetsNoSuggestion() {
        val samples = listOf(
            sample(2026, 12, 1, 12, 5, 1500),
            sample(2026, 12, 3, 18, 30, 2200),
            sample(2026, 12, 5, 8, 10, 800),
            sample(2026, 12, 7, 13, 0, 1900),
        )
        assertEquals(Categories.DINING, PatternSuggester.suggest(samples, zone, "某某餐饮店"))
        assertNull(PatternSuggester.suggest(samples, zone, "苏晓晓"))
        assertNull(PatternSuggester.suggest(samples, zone, "奋斗"))
        assertTrue(PatternSuggester.isLikelyPersonName("苏晓晓"))
        assertTrue(!PatternSuggester.isLikelyPersonName("某某餐饮店"))
    }

    @Test
    fun brandKeyStripsBranchSuffix() {
        assertEquals("九街于记", Categorizer.brandKey("九街于记（大明宫万达店）"))
        assertEquals("花间密码", Categorizer.brandKey("花间密码(华远海蓝城店)"))
        assertEquals("扫二维码付款", Categorizer.brandKey("扫二维码付款"))
        assertEquals("A（x）", Categorizer.brandKey("A（x）"))
    }
}
