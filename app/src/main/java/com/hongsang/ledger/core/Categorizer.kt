package com.hongsang.ledger.core

/** 一次分类的结果：类别 + 来源（BUILTIN/KEYWORD/TXTYPE/DEFAULT/LEARNED/MANUAL）。 */
data class CategoryDecision(val category: String, val source: String)

/**
 * 纯函数分类器，不依赖 Android，可直接单测。
 *
 * 顺序（先命中先返回）：
 *  1. 用户学过的规则（LEARNED，来自 merchant_rules 表；精确商户或去掉分店括号的品牌名）
 *  2. 内置字典（精确匹配 → 品牌别名 → 截断商户名按最长前缀匹配）
 *  3. 优先级更高的关键词（医院/药房/电话卡/旅行用品，避免被“旗舰店”带偏）
 *  4. 普通关键词规则（给字典里没有的新商户兜底）
 *  5. 业务类型兜底（缴费 -> 生活服务，跨行汇款/银证转账等 -> 其他）
 *  6. 其他（DEFAULT）
 */
object Categorizer {

    /** 前缀匹配的最短长度，避免 "美团" 这类短词条误吞不相关的新商户。 */
    private const val MIN_PREFIX_LENGTH = 4
    private const val MIN_BRAND_LENGTH = 2
    /** 截断名与字典规范名最多允许相差的字数。 */
    private const val MAX_CANONICAL_EXTRA = 4
    /** 短于这个长度的商户名不参与截断归并（避免 "美团"、"沙县" 这类短品牌被并进长名）。 */
    private const val MIN_CANONICAL_LENGTH = 6

    /** 资金只是搬家、不是花掉的业务类型。 */
    private val TRANSFER_TYPES = setOf("跨行汇款", "银证转账", "理财", "金融付款")

    /** 退款既不是消费支出也不是收入：冲减被退的那笔支出。 */
    private const val REFUND_TYPE = "退款"

    fun detectFlow(txType: String): Flow = when (txType.trim()) {
        REFUND_TYPE -> Flow.REFUND
        in TRANSFER_TYPES -> Flow.TRANSFER
        else -> Flow.SPENDING
    }

    /** 先于普通关键词判断的规则：这些词出现时不能被“旗舰店/旅行”之类带偏。 */
    private val EARLY_RULES: List<Pair<String, List<String>>> = listOf(
        Categories.LIFE to listOf("医院", "医学院", "药房", "医药", "药店", "诊所", "体检", "口腔", "电话卡"),
        Categories.SHOPPING to listOf("旅行用品"),
    )

    private val KEYWORD_RULES: List<Pair<String, List<String>>> = listOf(
        Categories.TRANSPORT to listOf(
            "滴滴", "高德", "轨道", "地铁", "公交", "铁路", "中铁", "航空", "机场", "酒店", "宾馆",
            "旅店", "民宿", "旅行", "旅游", "携程", "去哪儿", "同程", "艺龙", "酷讯", "汉庭", "智行",
            "蒜芽", "打车", "出行", "火车", "机票", "哈啰", "单车", "微旅通",
            // 通用出行/住宿/票务词
            "网约车", "出租车", "顺风车", "专车", "快车", "拼车", "代驾", "租车", "包车",
            "高铁", "动车", "火车站", "汽车站", "客运", "长途汽车", "航班", "飞机", "值机",
            "轻轨", "有轨电车", "轮渡", "船票", "邮轮", "游轮", "景区", "景点", "门票",
            "游乐园", "主题乐园", "度假村", "旅馆", "客栈", "青旅", "招待所",
            "高速公路", "通行费", "ETC", "停车", "加油站", "充电桩", "骑行", "电单车",
        ),
        Categories.DINING to listOf(
            "便利", "超市", "零食", "好想来", "赵一鸣", "鲜果", "水果", "售货机", "餐饮", "餐厅",
            "饭店", "面馆", "面店", "粉馆", "盖饭", "盖码饭", "盖浇", "烤肉", "烧烤", "串串", "火锅",
            "自助", "生煎", "咖啡", "奶茶", "蜜雪", "瑞幸", "面包", "蛋糕", "点心", "汉堡", "炸鸡",
            "包子", "饺子", "卤味", "卤蛋", "凉菜", "食品", "米线", "麻辣烫", "饿了么", "拉扎斯",
            "三快", "美团", "外卖", "烟酒", "每一天", "7-Eleven", "7-11", "Fantuan", "锅盔",
            "夹馍", "驴蹄子面", "羊杂", "羊肉面", "汤锅", "菠菜面", "大肉面", "沙县", "蘸水菜",
            "华润万家", "蜜饯", "果干",
            // 通用食物/品类词（不依赖具体店名）
            "牛肉面", "拉面", "刀削面", "小面", "凉皮", "擀面皮", "米皮", "凉面", "拌面", "烩面",
            "板面", "臊子面", "泡馍", "胡辣汤", "烧饼", "烧卖", "煎饼", "手抓饼", "烤冷面", "锅贴",
            "蒸饺", "烧麦", "馄饨", "抄手", "云吞", "汤包", "小笼包", "灌汤包", "花卷", "馒头",
            "油条", "豆浆", "豆腐脑", "粥铺", "粥店", "粥屋", "米粉", "螺蛳粉", "酸辣粉", "土豆粉",
            "肠粉", "快餐", "盒饭", "便当", "炒菜", "川菜", "湘菜", "粤菜", "东北菜", "西北菜",
            "家常菜", "烤鱼", "酸菜鱼", "水煮鱼", "小龙虾", "炸串", "冒菜", "香锅", "干锅", "卤肉",
            "烤鸭", "烧腊", "黄焖鸡", "大盘鸡", "煲仔饭", "砂锅", "石锅拌饭", "肉蟹煲", "寿司",
            "日料", "韩料", "披萨", "比萨", "牛排", "沙拉", "轻食", "食堂", "小吃", "夜宵", "早餐",
            "甜品", "糖水", "烘焙", "冰淇淋", "雪糕", "果汁", "果茶", "酸奶", "饭团", "烤肠",
        ),
        Categories.SHOPPING to listOf(
            "京东", "旗舰店", "专营店", "专卖店", "得物", "拼多多", "格物致品", "天猫", "淘宝",
            "唯品会", "商贸", "百货", "电子商务", "服饰", "配饰", "家居", "数码", "旗舰", "供应链",
            "贸易", "抖音月付", "成人用品",
            // 通用购物品类词
            "服装", "鞋帽", "箱包", "化妆品", "美妆", "珠宝", "首饰", "钟表", "母婴",
            "玩具", "文具", "图书", "书店", "家具", "家纺", "厨具", "建材", "五金",
            "商场", "购物中心", "免税店", "奥特莱斯", "商城", "电商", "海淘", "代购",
        ),
        Categories.LIFE to listOf(
            "医院", "医学院", "药房", "医药", "药店", "诊所", "体检", "口腔", "缴费", "话费", "电费",
            "水费", "燃气", "物业", "理发", "美容", "健身", "网吧", "网咖", "电竞", "娱乐", "影城",
            "电影", "网游", "打印", "快印", "图文", "维修", "鲜花", "花店", "快递", "洗浴",
            "足疗", "洗衣", "长安大学", "服务费",
            // 通用生活服务词
            "卫生院", "社区卫生", "妇幼", "眼科", "牙科", "中医", "疫苗", "挂号", "康复",
            "理疗", "推拿", "按摩", "针灸", "采耳", "美发", "美甲", "美睫", "纹绣", "医美",
            "干洗", "洗鞋", "修鞋", "裁缝", "改衣", "配镜", "验光", "照相馆", "摄影",
            "写真", "证件照", "家政", "保洁", "搬家", "开锁", "配钥匙", "管道疏通",
            "家电维修", "手机维修", "电脑维修", "复印", "文印", "菜鸟驿站", "快递驿站",
            "物流", "寄件", "供暖", "暖气费", "宽带", "网费", "流量费", "营业厅",
            "自来水", "供电", "宠物店", "宠物美容", "游泳馆", "球馆", "羽毛球", "篮球馆",
            "瑜伽", "舞蹈", "剧本杀", "密室", "桌游", "台球", "保龄球", "棋牌", "KTV", "影院",
        ),
        Categories.STUDY_ABROAD to listOf("微信转账", "留学", "换汇"),
    )

    private val TXTYPE_FALLBACK = mapOf(
        "缴费" to Categories.LIFE,
        "跨行汇款" to Categories.OTHER,
        "银证转账" to Categories.OTHER,
        "理财" to Categories.OTHER,
        "金融付款" to Categories.OTHER,
        "银联消费" to Categories.OTHER,
    )

    fun categorize(
        merchant: String,
        txType: String,
        learned: Map<String, String> = emptyMap(),
        builtin: Map<String, String> = BuiltinDictionary.merchants,
    ): CategoryDecision {
        val key = normalize(merchant)
        if (key.isNotEmpty()) {
            learned[key]?.let { return CategoryDecision(it, CategorySource.LEARNED) }
            val brand = brandKey(merchant)
            if (brand.length >= MIN_BRAND_LENGTH && brand != key) {
                learned[brand]?.let { return CategoryDecision(it, CategorySource.LEARNED) }
            }
            builtin[key]?.let { return CategoryDecision(it, CategorySource.BUILTIN) }
            if (brand.length >= MIN_BRAND_LENGTH && brand != key) {
                builtin[brand]?.let { return CategoryDecision(it, CategorySource.BUILTIN) }
            }

            // 短信截断的商户名（如 "艺龙网信息技术（北京）有限…"）按最长前缀匹配字典词条
            if (key.length >= MIN_PREFIX_LENGTH) {
                var best: String? = null
                var bestLen = 0
                for ((rawKey, category) in builtin) {
                    val dictKey = normalize(rawKey)
                    if (dictKey.length < MIN_PREFIX_LENGTH) continue
                    if (dictKey.startsWith(key) || key.startsWith(dictKey)) {
                        if (dictKey.length > bestLen) {
                            best = category
                            bestLen = dictKey.length
                        }
                    }
                }
                if (best != null) return CategoryDecision(best, CategorySource.BUILTIN)
            }
        }

        for ((category, keywords) in EARLY_RULES) {
            if (keywords.any { it in merchant }) return CategoryDecision(category, CategorySource.KEYWORD)
        }
        for ((category, keywords) in KEYWORD_RULES) {
            if (keywords.any { it in merchant }) return CategoryDecision(category, CategorySource.KEYWORD)
        }
        TXTYPE_FALLBACK[txType.trim()]?.let { return CategoryDecision(it, CategorySource.TXTYPE) }
        return CategoryDecision(Categories.OTHER, CategorySource.DEFAULT)
    }

    /** 去掉首尾空白和短信截断留下的省略号，用于字典/规则匹配。 */
    fun normalize(merchant: String): String =
        merchant.trim().trimEnd('…', ' ', '　').trim()

    /**
     * 把短信截断的商户名归到字典里最长的规范名（"宝鸡吉利汽车后勤服务有限公" -> "宝鸡吉利汽车后勤服务有限公司"）。
     * 只有字典名比截断名多出不超过 4 个字时才合并，避免把品牌名并进"品牌+分店"的长名里。
     */
    fun canonicalMerchant(
        merchant: String,
        dictKeys: Set<String> = BuiltinDictionary.rawKeys,
    ): String {
        val key = normalize(merchant)
        // 只有较长的名字才可能是被短信截断的商户名；短品牌名（如 "美团"）不能被并进更长的条目
        if (key.length < MIN_CANONICAL_LENGTH) return key
        var best: String? = null
        for (rawKey in dictKeys) {
            val dictKey = normalize(rawKey)
            if (dictKey.length <= key.length) continue
            if (!dictKey.startsWith(key)) continue
            if (dictKey.length - key.length > MAX_CANONICAL_EXTRA) continue
            if (best == null || dictKey.length > best.length) best = dictKey
        }
        return best ?: key
    }

    /**
     * 品牌名：去掉分店括号及其后的部分（"九街于记（大明宫万达店）" -> "九街于记"，
     * "花间密码(华远海蓝城店)" -> "花间密码"），用于跨分店命中同一规则。
     */
    fun brandKey(merchant: String): String {
        val normalized = normalize(merchant)
        val idx = normalized.indexOfFirst { it == '(' || it == '（' }
        if (idx >= MIN_BRAND_LENGTH) {
            val head = normalized.substring(0, idx).trim()
            if (head.length >= MIN_BRAND_LENGTH) return head
        }
        return normalized
    }
}
