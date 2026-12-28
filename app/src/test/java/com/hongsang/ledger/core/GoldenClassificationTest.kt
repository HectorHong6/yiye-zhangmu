package com.hongsang.ledger.core

import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * 公开品牌与通用规则的分类回归集（夹具均为公开品牌或虚构示例）。
 * 用合成短信（金额、余额、日期固定为虚构值）跑完整的 SmsParser -> Categorizer，
 * 任何一次字典/关键词/解析改动把已知商户分错都会在这里失败。
 */
class GoldenClassificationTest {

    private val zone = ZoneId.of("Asia/Shanghai")
    private val receivedAt: Long =
        LocalDateTime.of(2026, 12, 26, 12, 1).atZone(zone).toInstant().toEpochMilli()

    private data class GoldenRow(val merchant: String, val txType: String, val expected: String)

    private fun loadRows(): List<GoldenRow> {
        val stream = javaClass.getResourceAsStream("/golden_merchants.tsv")
            ?: error("缺少测试资源 golden_merchants.tsv")
        val rows = ArrayList<GoldenRow>()
        stream.bufferedReader(Charsets.UTF_8).useLines { lines ->
            lines.forEach { line ->
                val text = line.trim()
                if (text.isEmpty() || text.startsWith("#")) return@forEach
                val parts = text.split('\t')
                if (parts.size >= 3) {
                    rows.add(GoldenRow(parts[0].trim(), parts[1].trim(), parts[2].trim()))
                }
            }
        }
        return rows
    }

    private fun syntheticSms(merchant: String, txType: String): String =
        "尾号1234卡12月26日12:00支出(${txType}财付通-$merchant)1.00元，余额100.00元。【工商银行】"

    @Test
    fun goldenRealMerchantsClassifyWithFullAccuracy() {
        val rows = loadRows()
        assertTrue("回归集应有至少 70 条，实际 ${rows.size}", rows.size >= 70)

        val mismatches = ArrayList<String>()
        var correct = 0
        for (row in rows) {
            val parsed = SmsParser.parse(syntheticSms(row.merchant, row.txType), receivedAt, zone)
            if (parsed == null) {
                mismatches.add("${row.merchant}: 解析失败")
                continue
            }
            val actual = Categorizer.categorize(parsed.merchant, parsed.txType, emptyMap()).category
            if (actual == row.expected) {
                correct++
            } else {
                mismatches.add("${row.merchant}: 期望 ${row.expected} 实际 $actual")
            }
        }
        val accuracy = correct.toDouble() / rows.size
        println("Golden classification accuracy: $correct/${rows.size} = ${"%.1f".format(accuracy * 100)}%")
        assertTrue(
            "准确率 ${"%.1f".format(accuracy * 100)}% (${correct}/${rows.size})，错例: $mismatches",
            mismatches.isEmpty(),
        )
    }
}
