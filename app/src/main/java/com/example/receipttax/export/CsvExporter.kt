package com.example.receipttax.export

import com.example.receipttax.data.Category
import com.example.receipttax.data.Receipt

/** Excel で文字化けしないよう、先頭に UTF-8 BOM を付けた CSV を作る。 */
object CsvExporter {
    const val BOM = "﻿"
    private const val NEWLINE = "\r\n"

    /** [labelOf] は分類名の表示（設定で変えた名前）を返す。 */
    fun toCsv(receipts: List<Receipt>, labelOf: (Category) -> String = { it.label }): String {
        val sb = StringBuilder(BOM)
        sb.append(listOf("日付", "店名", "金額", "分類", "メモ").joinToString(",") { quote(it) })
        sb.append(NEWLINE)
        for (r in receipts) {
            val fields = listOf(
                r.date,
                r.store,
                r.amount?.toString() ?: "",
                labelOf(Category.fromName(r.category)),
                r.memo,
            )
            sb.append(fields.joinToString(",") { quote(it) }).append(NEWLINE)
        }
        return sb.toString()
    }

    private fun quote(v: String) = "\"" + v.replace("\"", "\"\"") + "\""
}
