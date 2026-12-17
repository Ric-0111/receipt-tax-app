package com.example.receipttax.ocr

import kotlin.math.abs

/** OCR が返した 1 行ぶんの文字と位置。 */
data class OcrLine(val text: String, val left: Int, val top: Int, val bottom: Int)

/**
 * 別ブロックとして認識された「合計」と「¥1,080」のように、同じ高さに並ぶ行を
 * 1 行にまとめて上から順に並べ直す。
 */
object OcrRows {
    fun toText(lines: List<OcrLine>): String {
        val sorted = lines.filter { it.text.isNotBlank() }.sortedBy { it.top + it.bottom }
        val rows = mutableListOf<MutableList<OcrLine>>()
        var rowCenter = 0.0
        var rowHeight = 0
        for (line in sorted) {
            val center = (line.top + line.bottom) / 2.0
            val height = (line.bottom - line.top).coerceAtLeast(1)
            if (rows.isNotEmpty() && abs(center - rowCenter) <= maxOf(height, rowHeight) * 0.5) {
                val row = rows.last()
                row += line
                rowCenter = row.sumOf { (it.top + it.bottom) / 2.0 } / row.size
                rowHeight = maxOf(rowHeight, height)
            } else {
                rows += mutableListOf(line)
                rowCenter = center
                rowHeight = height
            }
        }
        return rows.joinToString("\n") { row -> row.sortedBy { it.left }.joinToString(" ") { it.text } }
    }
}
