package com.hongsang.ledger.core

/**
 * 陌生商户的“猜类别”模型：不联网、不用大模型，靠店名本身的字眼判断。
 *
 * 做法：用内置字典 + 用户确认过的规则（不含 MODEL 猜测）作为样本，把店名去掉公司后缀、
 * 括号分店名后拆成单字和双字组，和每个已知商户算 Dice 相似度，取最像的 3 家投票。
 * 例："康麻奈牛肉面" 与 "雅安大肉面"、"永琴羊肉面羊杂碎馆" 共享「肉面」等字组 -> 餐饮。
 *
 * 只有置信度 >= 0.75 且最像的一家相似度 >= 0.20 才允许自动归类（autoAssignable）；
 * 中等把握只作为“待归类”里的建议；个人姓名、微信转账、扫码付款等聚合名一律不猜。
 */
class MerchantGuesser private constructor(private val known: List<Known>) {

    private data class Known(val merchant: String, val category: String, val features: Set<String>)

    data class Neighbor(val merchant: String, val category: String, val similarity: Double)

    data class Guess(
        val category: String,
        /** 最像的 3 家里同一类别所占的相似度权重比例（0..1）。 */
        val confidence: Double,
        /** 和最近邻商户的相似度（0..1）。 */
        val bestSimilarity: Double,
        val neighbors: List<Neighbor>,
    ) {
        val autoAssignable: Boolean
            get() = confidence >= AUTO_MIN_CONFIDENCE && bestSimilarity >= AUTO_MIN_SIMILARITY

        val suggestible: Boolean
            get() = confidence >= SUGGEST_MIN_CONFIDENCE && bestSimilarity >= SUGGEST_MIN_SIMILARITY
    }

    fun guess(merchant: String): Guess? {
        if (isBlockedMerchant(merchant)) return null
        val query = features(merchant)
        if (query.isEmpty()) return null

        val scored = ArrayList<Pair<Known, Double>>()
        for (item in known) {
            val similarity = dice(query, item.features)
            if (similarity > 0.0) scored.add(item to similarity)
        }
        if (scored.isEmpty()) return null
        scored.sortWith(
            compareByDescending<Pair<Known, Double>> { it.second }.thenBy { it.first.merchant },
        )
        val top = scored.take(TOP_K)

        val votes = LinkedHashMap<String, Double>()
        for ((item, similarity) in top) {
            votes[item.category] = (votes[item.category] ?: 0.0) + similarity
        }
        val total = votes.values.sum()
        if (total <= 0.0) return null
        val best = votes.maxByOrNull { it.value }?.key ?: return null
        val confidence = votes.getValue(best) / total
        return Guess(
            category = best,
            confidence = confidence,
            bestSimilarity = top.first().second,
            neighbors = top.map { (item, similarity) -> Neighbor(item.merchant, item.category, similarity) },
        )
    }

    private fun dice(a: Set<String>, b: Set<String>): Double {
        if (a.isEmpty() || b.isEmpty()) return 0.0
        var intersection = 0
        for (feature in a) {
            if (feature in b) intersection++
        }
        return 2.0 * intersection / (a.size + b.size)
    }

    companion object {
        const val AUTO_MIN_CONFIDENCE = 0.75
        const val AUTO_MIN_SIMILARITY = 0.20
        const val SUGGEST_MIN_CONFIDENCE = 0.60
        const val SUGGEST_MIN_SIMILARITY = 0.08

        private const val TOP_K = 3

        /** 只在这几类里猜；“其他”和“留学·生活费”不靠模型猜。 */
        private val GUESS_CATEGORIES = setOf(
            Categories.DINING,
            Categories.TRANSPORT,
            Categories.SHOPPING,
            Categories.LIFE,
        )

        /** 聚合/渠道名和资金划转不是真实商户，不能靠模型猜。 */
        private val AGGREGATE_NAMES = setOf(
            "扫二维码付款", "微信转账", "微信红包", "群收款", "银联消费", "银联入账",
            "支付宝-消费", "财付通", "跨行汇款", "银证转账", "卡存", "网转", "消费", "退款",
        )

        /** 每个类别都常见的公司/店铺形式用词，打分前先去掉，避免把“科技/公司”当特征。 */
        private val GENERIC_TOKENS = listOf(
            "有限责任公司", "股份有限公司", "有限公司", "分公司", "公司",
            "供应链管理", "信息技术", "网络科技", "信息科技", "电子商务",
            "网络", "科技", "技术", "管理", "商贸", "电子", "文化", "发展", "实业", "集团",
            "服务有限", "服务", "销售", "平台", "商户", "官方",
            "旗舰店", "旗舰", "专营店", "专营", "专卖店", "专卖", "自营", "京东",
        )

        private val PUNCTUATION = Regex("[（）()\\s\\-—/·,.，。]")

        /** 开头连续的行政区划前缀（如“西安市未央区”），不代表店名本身，算相似度前先去掉；“超市”不算。 */
        private val REGION_PREFIX = Regex("^[\\u4e00-\\u9fff]{2,8}?(?:自治区|自治州|省|(?<!超)市|区|县)")

        /** 用内置字典 + 用户确认过的规则训练猜词器。 */
        fun train(
            builtin: Map<String, String>,
            userRules: Map<String, String> = emptyMap(),
        ): MerchantGuesser {
            val known = ArrayList<Known>()
            for (source in listOf(builtin, userRules)) {
                for ((name, category) in source) {
                    if (category !in GUESS_CATEGORIES) continue
                    val features = features(name)
                    if (features.isNotEmpty()) known.add(Known(name, category, features))
                }
            }
            return MerchantGuesser(known)
        }

        /** 个人姓名、聚合商户名、理财类资金划转一律不猜。 */
        internal fun isBlockedMerchant(merchant: String): Boolean {
            val key = Categorizer.normalize(merchant)
            if (key.isEmpty()) return true
            if (PatternSuggester.isLikelyPersonName(key)) return true
            if (key in AGGREGATE_NAMES) return true
            if (key.startsWith("理财") || key.startsWith("银证")) return true
            return false
        }

        /** 去掉括号分店、标点、开头行政区划、通用公司后缀，只留下有辨识度的店名字眼。 */
        internal fun cleanName(merchant: String): String {
            var name = Categorizer.brandKey(merchant)
            name = PUNCTUATION.replace(name, "")
            while (true) {
                val match = REGION_PREFIX.find(name) ?: break
                if (match.value.length >= name.length) break
                name = name.substring(match.value.length)
            }
            for (token in GENERIC_TOKENS) {
                name = name.replace(token, "")
            }
            return name
        }

        /** 店名的单字 + 双字组特征集合。 */
        internal fun features(merchant: String): Set<String> {
            val name = cleanName(merchant)
            if (name.isEmpty()) return emptySet()
            val result = LinkedHashSet<String>()
            for (i in name.indices) result.add(name.substring(i, i + 1))
            for (i in 0 until name.length - 1) result.add(name.substring(i, i + 2))
            return result
        }
    }
}
