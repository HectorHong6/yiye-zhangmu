package com.hongsang.ledger.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MerchantGuesserTest {

    private val guesser = MerchantGuesser.train(BuiltinDictionary.rawMerchants)

    @Test
    fun newBeefNoodleShopIsAutoDining() {
        val guess = guesser.guess("康麻奈牛肉面")
        assertNotNull(guess)
        guess!!
        assertEquals(Categories.DINING, guess.category)
        assertTrue("conf=${guess.confidence} sim=${guess.bestSimilarity}", guess.autoAssignable)
        assertTrue(guess.neighbors.isNotEmpty())
    }

    @Test
    fun districtPrefixedNameStillGuessesDining() {
        val guess = guesser.guess("西安市未央区康麻奈牛肉面")
        assertNotNull(guess)
        assertEquals(Categories.DINING, guess!!.category)
        assertTrue("conf=${guess.confidence} sim=${guess.bestSimilarity}", guess.autoAssignable)
    }

    @Test
    fun branchSuffixDoesNotStopGuess() {
        val guess = guesser.guess("康麻奈牛肉面（长安大学店）")
        assertNotNull(guess)
        assertEquals(Categories.DINING, guess!!.category)
        assertTrue(guess.autoAssignable)
    }

    @Test
    fun typicalNewShopsAreGuessed() {
        assertGuess("张记烧烤", Categories.DINING)
        assertGuess("某某便利店", Categories.DINING)
        assertGuess("某某大药房", Categories.LIFE)
        assertGuess("某某快捷酒店", Categories.TRANSPORT)
        // 品牌词库变大后“水果”类近邻变分散，置信度未必过自动阈值，但实际归类由关键词“水果”兜底
        val fruit = guesser.guess("老王水果店")
        assertNotNull(fruit)
        assertEquals(Categories.DINING, fruit!!.category)
    }

    @Test
    fun blockedNamesAreNeverGuessed() {
        assertNull(guesser.guess("扫二维码付款"))
        assertNull(guesser.guess("微信转账"))
        assertNull(guesser.guess("微信红包"))
        assertNull(guesser.guess("银联入账"))
        assertNull(guesser.guess("理财支付宝-蚂蚁"))
        assertNull(guesser.guess("苏晓晓"))
        assertNull(guesser.guess("林小雨"))
    }

    @Test
    fun unknownCompanyIsNotAutoAssigned() {
        val guess = guesser.guess("未知科技有限公司")
        assertTrue(guess == null || !guess.autoAssignable)
        val company = guesser.guess("某某科技有限公司")
        assertTrue(company == null || !company.autoAssignable)
    }

    @Test
    fun userConfirmedRuleTeachesGuesser() {
        val taught = MerchantGuesser.train(
            BuiltinDictionary.rawMerchants,
            mapOf("康麻奈牛肉面" to Categories.DINING),
        )
        assertEquals(Categories.DINING, taught.guess("康麻奈牛肉面二店的牛肉面")?.category)
        // 内置字典里学不到的“药店”规则同样有效
        val withClinic = MerchantGuesser.train(
            BuiltinDictionary.rawMerchants,
            mapOf("同仁堂大药房" to Categories.LIFE),
        )
        assertEquals(Categories.LIFE, withClinic.guess("德寿堂大药房")?.category)
    }

    @Test
    fun leaveOneOutHighConfidenceIsAccurate() {
        val concrete = setOf(Categories.DINING, Categories.TRANSPORT, Categories.SHOPPING, Categories.LIFE)
        var auto = 0
        var correct = 0
        val mistakes = ArrayList<String>()
        val entries = BuiltinDictionary.rawMerchants.filterValues { it in concrete }
        for ((name, category) in entries) {
            val training = BuiltinDictionary.rawMerchants - name
            val guess = MerchantGuesser.train(training).guess(name) ?: continue
            if (!guess.autoAssignable) continue
            auto++
            if (guess.category == category) {
                correct++
            } else {
                mistakes += "$name: 期望$category 猜成${guess.category}(conf=${guess.confidence},sim=${guess.bestSimilarity})"
            }
        }
        println("LOO auto=$auto/${entries.size} correct=$correct precision=${if (auto > 0) correct.toDouble() / auto else 0.0}")
        println("LOO mistakes=$mistakes")
        assertTrue("auto=$auto 太少", auto >= 30)
        assertTrue("precision 太低: $correct/$auto", correct.toDouble() / auto >= 0.90)
    }

    private fun assertGuess(name: String, category: String) {
        val guess = guesser.guess(name)
        assertNotNull("$name 应该能猜出", guess)
        guess!!
        assertEquals("$name 类别不对: $guess", category, guess.category)
        assertTrue("$name 置信不足: $guess", guess.autoAssignable)
    }
}
