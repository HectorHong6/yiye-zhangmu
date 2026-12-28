package com.hongsang.ledger.core

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** 半开时间区间 [startMillis, endMillisExclusive)。 */
data class TimeWindow(val startMillis: Long, val endMillisExclusive: Long)

/**
 * 月度 / 年度账单的时间边界计算。纯函数，时区与当前时间都由调用方传入，便于测试。
 * 当前日期由调用方用 System.currentTimeMillis() 提供，界面/仓库层不需要用户手动选。
 */
object TimeRanges {

    fun month(year: Int, month: Int, zone: ZoneId): TimeWindow {
        val firstDay = LocalDate.of(year, month, 1)
        val start = firstDay.atStartOfDay(zone).toInstant().toEpochMilli()
        val end = firstDay.plusMonths(1).atStartOfDay(zone).toInstant().toEpochMilli()
        return TimeWindow(start, end)
    }

    fun year(year: Int, zone: ZoneId): TimeWindow {
        val start = LocalDate.of(year, 1, 1).atStartOfDay(zone).toInstant().toEpochMilli()
        val end = LocalDate.of(year + 1, 1, 1).atStartOfDay(zone).toInstant().toEpochMilli()
        return TimeWindow(start, end)
    }

    fun currentMonth(nowMillis: Long, zone: ZoneId): TimeWindow {
        val today = dateOf(nowMillis, zone)
        return month(today.year, today.monthValue, zone)
    }

    fun currentYear(nowMillis: Long, zone: ZoneId): TimeWindow = year(yearOf(nowMillis, zone), zone)

    fun yearOf(millis: Long, zone: ZoneId): Int = dateOf(millis, zone).year

    fun monthOf(millis: Long, zone: ZoneId): Int = dateOf(millis, zone).monthValue

    /**
     * 某一年该展示哪些月份：往年 1..12（完整年账单），当年只到当前月份（滚动汇总），未来年份为空。
     */
    fun monthsToShow(year: Int, nowMillis: Long, zone: ZoneId): List<Int> {
        val today = dateOf(nowMillis, zone)
        return when {
            year < today.year -> (1..12).toList()
            year == today.year -> (1..today.monthValue).toList()
            else -> emptyList()
        }
    }

    private fun dateOf(millis: Long, zone: ZoneId): LocalDate =
        Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()
}
