package com.hongsang.ledger.core

/** 消费用途的 6 个大类。字典与规则只能落到这几类里。 */
object Categories {
    const val DINING = "餐饮"
    const val TRANSPORT = "出行"
    const val SHOPPING = "购物"
    const val LIFE = "生活服务"
    const val STUDY_ABROAD = "留学·生活费"
    const val OTHER = "其他"

    val ALL: List<String> = listOf(DINING, TRANSPORT, SHOPPING, LIFE, STUDY_ABROAD, OTHER)
}

/** 分类结果的来源，用于决定重跑规则时是否覆盖。 */
object CategorySource {
    const val BUILTIN = "BUILTIN"
    const val KEYWORD = "KEYWORD"
    const val TXTYPE = "TXTYPE"
    const val DEFAULT = "DEFAULT"
    /** 用户选定后记住的商户规则。 */
    const val LEARNED = "LEARNED"
    /** 模型自动判断（MerchantGuesser）猜出来并记住的商户规则。 */
    const val MODEL = "MODEL"
    /** 手动指定的单笔分类，重跑规则不覆盖。 */
    const val MANUAL = "MANUAL"
}

/** 资金流向：消费支出 vs 自己账户之间/理财的资金划转 vs 消费退款（冲减原支出，不计收入）。 */
enum class Flow { SPENDING, TRANSFER, REFUND }
