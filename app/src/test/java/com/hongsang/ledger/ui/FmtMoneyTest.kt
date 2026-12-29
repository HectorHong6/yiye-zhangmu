package com.hongsang.ledger.ui

import com.hongsang.ledger.ui.components.fmtMoney
import com.hongsang.ledger.ui.components.fmtNet
import org.junit.Assert.assertEquals
import org.junit.Test

/** 金额显示：分 -> 元。回归 2026-12-29 的「零头加了两遍」（23.60 显示成 24.20）。 */
class FmtMoneyTest {

    @Test
    fun centsAreNotAddedTwice() {
        assertEquals("23.60", fmtMoney(2360))
        assertEquals("4.60", fmtMoney(460))
        assertEquals("18.58", fmtMoney(1858))
    }

    @Test
    fun thousandsSeparator() {
        assertEquals("1,000.62", fmtMoney(100062))
        assertEquals("21,520.76", fmtMoney(2152076))
    }

    @Test
    fun wholeYuanAndZero() {
        assertEquals("881.00", fmtMoney(88100))
        assertEquals("0.00", fmtMoney(0))
    }

    @Test
    fun netCarriesSign() {
        assertEquals("-23.60", fmtNet(-2360))
        assertEquals("+15.00", fmtNet(1500))
    }
}
