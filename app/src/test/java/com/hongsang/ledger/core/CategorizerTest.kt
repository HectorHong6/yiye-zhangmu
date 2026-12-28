package com.hongsang.ledger.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CategorizerTest {

    private fun cat(merchant: String, txType: String = "消费", learned: Map<String, String> = emptyMap()): CategoryDecision =
        Categorizer.categorize(merchant, txType, learned)

    @Test
    fun builtinDictionary_mapsRealMerchantsToSixCategories() {
        val cases = listOf(
            "长大一九五一4号便利店" to Categories.DINING,
            "上海拉扎斯信息科技有限公司" to Categories.DINING,
            "北京三快在线科技有限公司" to Categories.DINING,
            "美团月付还款" to Categories.DINING,
            "抖音月付还款" to Categories.SHOPPING,
            "滴滴出行" to Categories.TRANSPORT,
            "西安市轨道交通集团有限公司" to Categories.TRANSPORT,
            "上海蒜芽信息科技有限公司" to Categories.TRANSPORT,
            "iKF京东自营旗舰店" to Categories.SHOPPING,
            "上海格物致品网络科技有限公司" to Categories.SHOPPING,
            "西安市红会医院" to Categories.LIFE,
            "花间密码(华远海蓝城店)" to Categories.LIFE,
            "美楷商旅美国电话卡专营店" to Categories.LIFE,
            "微信转账" to Categories.STUDY_ABROAD,
            "林小雨" to Categories.STUDY_ABROAD,
            "扫二维码付款" to Categories.OTHER,
            "跨行汇款" to Categories.OTHER,
        )
        for ((merchant, expected) in cases) {
            val d = cat(merchant)
            assertEquals("商户 $merchant", expected, d.category)
            assertEquals("商户 $merchant 来源", CategorySource.BUILTIN, d.source)
        }
    }

    @Test
    fun truncatedMerchantMatchesByLongestPrefix() {
        // 短信截断成半截商户名，仍能靠前缀匹配到字典
        assertEquals(Categories.DINING, cat("上海拉扎斯信息科技有限").category)
        assertEquals(Categories.TRANSPORT, cat("艺龙网信息技术（北京）有限…").category)
        assertEquals(Categories.TRANSPORT, cat("艺龙网信息技术（北京）有限公").category)
        assertEquals(Categories.LIFE, cat("西安交通大学医学院第二附属医").category)
        assertEquals(Categories.LIFE, cat("西安交通大学医学院第二附属…").category)
    }

    @Test
    fun keywordRulesCatchUnseenMerchants() {
        val cases = listOf(
            "兰州牛肉面馆" to Categories.DINING,
            "某某便利店" to Categories.DINING,
            "XX大药房" to Categories.LIFE,
            "某地某酒店" to Categories.TRANSPORT,
            "某某数码旗舰店" to Categories.SHOPPING,
            "某某出行科技" to Categories.TRANSPORT,
            "某某区人民医院" to Categories.LIFE,
            "某某网络网咖" to Categories.LIFE,
        )
        for ((merchant, expected) in cases) {
            val d = cat(merchant)
            assertEquals("商户 $merchant", expected, d.category)
            assertEquals("商户 $merchant 来源", CategorySource.KEYWORD, d.source)
        }
    }

    @Test
    fun unknownMerchantFallsBackToOther() {
        val d = cat("未知科技有限公司")
        assertEquals(Categories.OTHER, d.category)
        assertEquals(CategorySource.DEFAULT, d.source)
    }

    @Test
    fun learnedRuleOverridesBuiltinAndKeyword() {
        val learned = mapOf("扫二维码付款" to Categories.DINING)
        val d = cat("扫二维码付款", txType = "转账", learned = learned)
        assertEquals(Categories.DINING, d.category)
        assertEquals(CategorySource.LEARNED, d.source)

        val learned2 = mapOf("未知科技有限公司" to Categories.SHOPPING)
        val d2 = cat("未知科技有限公司", learned = learned2)
        assertEquals(Categories.SHOPPING, d2.category)
        assertEquals(CategorySource.LEARNED, d2.source)
    }

    @Test
    fun txTypeFallback() {
        val fee = cat("某费用", txType = "缴费")
        assertEquals(Categories.LIFE, fee.category)
        assertEquals(CategorySource.TXTYPE, fee.source)

        val remit = cat("某转账", txType = "跨行汇款")
        assertEquals(Categories.OTHER, remit.category)
        assertEquals(CategorySource.TXTYPE, remit.source)
    }

    @Test
    fun detectFlow_separatesTransfersFromSpending() {
        assertEquals(Flow.TRANSFER, Categorizer.detectFlow("跨行汇款"))
        assertEquals(Flow.TRANSFER, Categorizer.detectFlow("银证转账"))
        assertEquals(Flow.TRANSFER, Categorizer.detectFlow("理财"))
        assertEquals(Flow.TRANSFER, Categorizer.detectFlow("金融付款"))
        assertEquals(Flow.REFUND, Categorizer.detectFlow("退款"))
        assertEquals(Flow.SPENDING, Categorizer.detectFlow("消费"))
        assertEquals(Flow.SPENDING, Categorizer.detectFlow("转账"))
        assertEquals(Flow.SPENDING, Categorizer.detectFlow("还款"))
        assertEquals(Flow.SPENDING, Categorizer.detectFlow("缴费"))
        assertEquals(Flow.SPENDING, Categorizer.detectFlow("充值"))
    }

    @Test
    fun canonicalMerchantMergesTruncatedDictionaryNames() {
        assertEquals(
            "宝鸡吉利汽车后勤服务有限公司",
            Categorizer.canonicalMerchant("宝鸡吉利汽车后勤服务有限公…"),
        )
        assertEquals(
            "宝鸡吉利汽车后勤服务有限公司",
            Categorizer.canonicalMerchant("宝鸡吉利汽车后勤服务有限公司"),
        )
        assertEquals(
            "上海拉扎斯信息科技有限公司",
            Categorizer.canonicalMerchant("上海拉扎斯信息科技有限"),
        )
        assertEquals(
            "南疆的风蜜饯果干京东自营旗",
            Categorizer.canonicalMerchant("南疆的风蜜饯果干京东自营…"),
        )
        // 品牌名不能被并进更长的“品牌+分店”条目里；短品牌名也不能被并进长条目
        assertEquals("宋益驴蹄子面", Categorizer.canonicalMerchant("宋益驴蹄子面"))
        assertEquals("美团", Categorizer.canonicalMerchant("美团"))
        assertEquals("抖音月付", Categorizer.canonicalMerchant("抖音月付"))
        // 字典里没有的商户原样返回
        assertEquals("未知科技有限公司", Categorizer.canonicalMerchant("未知科技有限公司"))
    }

    @Test
    fun brandAliasMatchesNewBranchOfKnownMerchant() {
        // 词典里只有 九街于记（大明宫万达店），新分店靠品牌别名命中
        val d = cat("九街于记（大融城店）")
        assertEquals(Categories.DINING, d.category)
        assertEquals(CategorySource.BUILTIN, d.source)

        val d2 = cat("花间密码（曲江店）")
        assertEquals(Categories.LIFE, d2.category)
        assertEquals(CategorySource.BUILTIN, d2.source)

        // 用户学过的带分店规则，也按品牌名套到其他分店
        val learned = mapOf("九街于记" to Categories.DINING)
        val d3 = cat("九街于记（新店）", learned = learned)
        assertEquals(Categories.DINING, d3.category)
        assertEquals(CategorySource.LEARNED, d3.source)
        assertEquals("九街于记", Categorizer.brandKey("九街于记（新店）"))
    }

    @Test
    fun earlyRulesBeatGenericShoppingKeywords() {
        val cases = listOf(
            "某某药房旗舰店" to Categories.LIFE,
            "某某美国电话卡专营店" to Categories.LIFE,
            "某某旅行用品旗舰店" to Categories.SHOPPING,
        )
        for ((merchant, expected) in cases) {
            val d = cat(merchant)
            assertEquals("商户 $merchant", expected, d.category)
            assertEquals("商户 $merchant 来源", CategorySource.KEYWORD, d.source)
        }
    }

    @Test
    fun newKeywordRulesAndDictionaryEntry() {
        val cases = listOf(
            "北京度友科技有限公司" to Categories.LIFE,
            "某地肉夹馍" to Categories.DINING,
            "某成人用品店" to Categories.SHOPPING,
        )
        for ((merchant, expected) in cases) {
            val d = cat(merchant)
            assertEquals("商户 $merchant", expected, d.category)
        }
        assertEquals(CategorySource.BUILTIN, cat("北京度友科技有限公司").source)
        assertEquals(CategorySource.KEYWORD, cat("某地肉夹馍").source)
        assertEquals(CategorySource.KEYWORD, cat("某成人用品店").source)
    }

    @Test
    fun genericTransportLifeShoppingAndBrands() {
        val keywordCases = listOf(
            "某某网约车" to Categories.TRANSPORT,
            "某某停车场" to Categories.TRANSPORT,
            "某某加油站" to Categories.TRANSPORT,
            "某某快捷旅馆" to Categories.TRANSPORT,
            "某某景区" to Categories.TRANSPORT,
            "某某服装店" to Categories.SHOPPING,
            "某某化妆品店" to Categories.SHOPPING,
            "某某母婴店" to Categories.SHOPPING,
            "某某书店" to Categories.SHOPPING,
            "某某购物中心" to Categories.SHOPPING,
            "某某干洗店" to Categories.LIFE,
            "某某家政服务" to Categories.LIFE,
            "某某美甲店" to Categories.LIFE,
            "某某儿童摄影" to Categories.LIFE,
            "某某宠物店" to Categories.LIFE,
            "某某菜鸟驿站" to Categories.LIFE,
        )
        for ((merchant, expected) in keywordCases) {
            val d = cat(merchant)
            assertEquals("商户 $merchant", expected, d.category)
            assertEquals("商户 $merchant 来源", CategorySource.KEYWORD, d.source)
        }
        val chainCases = listOf(
            "T3出行（小寨店）" to Categories.TRANSPORT,
            "全季酒店(小寨店)" to Categories.TRANSPORT,
            "中国石化（XX加油站）" to Categories.TRANSPORT,
            "飞猪旅行（XX）" to Categories.TRANSPORT,
            "顺丰速运（XX）" to Categories.LIFE,
            "京东快递（XX站）" to Categories.LIFE,
            "海马体照相馆（XX店）" to Categories.LIFE,
            "万达影城(XX店)" to Categories.LIFE,
            "同仁堂（XX店）" to Categories.LIFE,
            "优衣库（XX店）" to Categories.SHOPPING,
            "名创优品(XX店)" to Categories.SHOPPING,
            "小米之家（XX店）" to Categories.SHOPPING,
            "宜家(XX店)" to Categories.SHOPPING,
        )
        for ((merchant, expected) in chainCases) {
            val d = cat(merchant)
            assertEquals("商户 $merchant", expected, d.category)
            assertEquals("商户 $merchant 来源", CategorySource.BUILTIN, d.source)
        }
    }

    @Test
    fun genericDiningFoodAndChainBrands() {
        val keywordCases = listOf(
            "西安某胡辣汤店", "老街烧饼铺", "张记牛肉面", "某地凉皮",
            "某粥铺", "某酸菜鱼", "某黄焖鸡", "某食堂", "某披萨店", "某早餐店",
        )
        for (merchant in keywordCases) {
            val d = cat(merchant)
            assertEquals("商户 $merchant", Categories.DINING, d.category)
            assertEquals("商户 $merchant 来源", CategorySource.KEYWORD, d.source)
        }
        val chainCases = listOf(
            "肯德基（小寨店）", "星巴克(赛格店)", "海底捞火锅（大悦城店）",
            "喜茶（赛格店）", "正新鸡排（XX店）", "古茗（长安大学店）",
        )
        for (merchant in chainCases) {
            val d = cat(merchant)
            assertEquals("商户 $merchant", Categories.DINING, d.category)
            assertEquals("商户 $merchant 来源", CategorySource.BUILTIN, d.source)
        }
    }

    @Test
    fun builtinDictionaryLoadsAndOnlyContainsSixCategories() {
        val dict = BuiltinDictionary.merchants
        assertTrue("字典应有 200 条以上商户词条，实际 ${dict.size}", dict.size >= 200)
        val bad = dict.filterValues { it !in Categories.ALL }
        assertTrue("字典出现非法类别: $bad", bad.isEmpty())
        for (c in Categories.ALL) {
            assertTrue("字典应覆盖类别 $c", dict.containsValue(c))
        }
    }
}
