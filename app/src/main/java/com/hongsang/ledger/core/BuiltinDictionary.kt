package com.hongsang.ledger.core

/**
 * 内置初始分类字典：商户名 -> 6 大类之一。
 * 数据放在 resources/builtin_merchant_categories.tsv（每行 `商户名<TAB>类别`），
 * 不写死在代码里；以后改字典只需改这个文本文件。
 *
 * 加载时额外派生“品牌别名”：把带分店括号的商户（如 九街于记（大明宫万达店））
 * 去掉括号后缀得到品牌名（九街于记），仅当该品牌下只有一个类别时才收录，
 * 这样“九街于记（大融城店）”这类新分店也能直接命中。
 */
object BuiltinDictionary {

    private const val RESOURCE_PATH = "/builtin_merchant_categories.tsv"
    private const val MIN_BRAND_LENGTH = 2

    /** 字典原始条目（已归一化，不含品牌别名），截断商户名归并只认这些。 */
    private val raw: Map<String, String> by lazy { loadRaw() }

    val rawKeys: Set<String> get() = raw.keys

    /** 字典原始条目（不含品牌别名），猜词器和截断归并用它，避免别名重复参与训练。 */
    val rawMerchants: Map<String, String> get() = raw

    val merchants: Map<String, String> by lazy { withBrandAliases(raw) }

    private fun loadRaw(): Map<String, String> {
        val result = LinkedHashMap<String, String>()
        val stream = BuiltinDictionary::class.java.getResourceAsStream(RESOURCE_PATH) ?: return result
        stream.bufferedReader(Charsets.UTF_8).useLines { lines ->
            lines.forEach { line ->
                val text = line.trim()
                if (text.isEmpty() || text.startsWith("#")) return@forEach
                val parts = text.split('\t')
                if (parts.size >= 2) {
                    // 与 Categorizer.normalize 保持一致：去掉首尾省略号/空白，便于和解析出的商户名对齐
                    val merchant = Categorizer.normalize(parts[0])
                    val category = parts[1].trim()
                    if (merchant.isNotEmpty() && category in Categories.ALL) {
                        result[merchant] = category
                    }
                }
            }
        }
        return result
    }

    private fun withBrandAliases(raw: Map<String, String>): Map<String, String> {
        val result = LinkedHashMap(raw)
        val brandCategories = LinkedHashMap<String, MutableSet<String>>()
        for ((merchant, category) in raw) {
            val brand = Categorizer.brandKey(merchant)
            if (brand.length >= MIN_BRAND_LENGTH && brand != merchant) {
                brandCategories.getOrPut(brand) { LinkedHashSet() }.add(category)
            }
        }
        for ((brand, cats) in brandCategories) {
            if (brand !in result && cats.size == 1) {
                result[brand] = cats.first()
            }
        }
        return result
    }
}
