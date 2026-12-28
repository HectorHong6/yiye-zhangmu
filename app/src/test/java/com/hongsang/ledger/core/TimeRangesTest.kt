package com.hongsang.ledger.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class TimeRangesTest {

    private val zone: ZoneId = ZoneId.of("Asia/Shanghai")

    private fun ts(y: Int, mo: Int, d: Int, h: Int, mi: Int): Long =
        ZonedDateTime.of(y, mo, d, h, mi, 0, 0, zone).toInstant().toEpochMilli()

    @Test
    fun monthWindow_coversFirstToNextMonthFirst() {
        val w = TimeRanges.month(2026, 12, zone)
        assertEquals(ts(2026, 12, 1, 0, 0), w.startMillis)
        assertEquals(ts(2027, 1, 1, 0, 0), w.endMillisExclusive)
    }

    @Test
    fun monthWindow_decemberRollsIntoNextYear() {
        val w = TimeRanges.month(2026, 12, zone)
        assertEquals(31L * 24 * 3600 * 1000, w.endMillisExclusive - w.startMillis)
    }

    @Test
    fun monthWindow_februaryLeapAndCommon() {
        val leap = TimeRanges.month(2028, 2, zone) // 2028 闰年
        val common = TimeRanges.month(2026, 2, zone)
        assertEquals(29L * 24 * 3600 * 1000, leap.endMillisExclusive - leap.startMillis)
        assertEquals(28L * 24 * 3600 * 1000, common.endMillisExclusive - common.startMillis)
    }

    @Test
    fun yearWindow_coversJan1ToNextJan1() {
        val w = TimeRanges.year(2026, zone)
        assertEquals(ts(2026, 1, 1, 0, 0), w.startMillis)
        assertEquals(ts(2027, 1, 1, 0, 0), w.endMillisExclusive)
    }

    @Test
    fun currentMonthAndYear_followSystemTime() {
        val now = ts(2026, 12, 26, 20, 54)
        assertEquals(2026, TimeRanges.yearOf(now, zone))
        assertEquals(12, TimeRanges.monthOf(now, zone))
        assertEquals(TimeRanges.month(2026, 12, zone), TimeRanges.currentMonth(now, zone))
        assertEquals(TimeRanges.year(2026, zone), TimeRanges.currentYear(now, zone))
    }

    @Test
    fun currentMonthAndYear_switchAutomaticallyAtNewYear() {
        val newYearEve = ts(2026, 12, 31, 23, 59)
        val newYear = ts(2027, 1, 1, 0, 1)
        assertEquals(TimeRanges.month(2026, 12, zone), TimeRanges.currentMonth(newYearEve, zone))
        assertEquals(TimeRanges.month(2027, 1, zone), TimeRanges.currentMonth(newYear, zone))
        assertEquals(TimeRanges.year(2026, zone), TimeRanges.currentYear(newYearEve, zone))
        assertEquals(TimeRanges.year(2027, zone), TimeRanges.currentYear(newYear, zone))
    }

    @Test
    fun monthsToShow_pastYearIsComplete_currentYearStopsAtNow() {
        val midJune = ts(2026, 6, 15, 12, 0)
        assertEquals((1..12).toList(), TimeRanges.monthsToShow(2025, midJune, zone))
        assertEquals((1..6).toList(), TimeRanges.monthsToShow(2026, midJune, zone))
        assertTrue(TimeRanges.monthsToShow(2027, midJune, zone).isEmpty())

        val dec = ts(2026, 12, 26, 20, 54)
        assertEquals((1..12).toList(), TimeRanges.monthsToShow(2026, dec, zone))
    }
}
