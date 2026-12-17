package com.example.receipttax.export

import com.example.receipttax.data.Category
import com.example.receipttax.data.Receipt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CsvExporterTest {
    @Test fun startsWithBomAndHeader() {
        val csv = CsvExporter.toCsv(emptyList())
        assertTrue(csv.startsWith("﻿\"日付\",\"店名\",\"金額\",\"分類\",\"相手\",\"目的\""))
        assertEquals(0xEF, csv.toByteArray(Charsets.UTF_8)[0].toInt() and 0xFF)
    }

    @Test fun escapesQuotesAndKeepsCommas() {
        val r = Receipt(
            category = Category.ENTERTAINMENT.name,
            date = "2026-12-18",
            store = "店\"A\",本店",
            amount = 1080,
            partner = "〇〇社",
            purpose = "打ち合わせ",
        )
        val lines = CsvExporter.toCsv(listOf(r)).split("\r\n")
        assertEquals("\"2026-12-18\",\"店\"\"A\"\",本店\",\"1080\",\"接待交際費\",\"〇〇社\",\"打ち合わせ\"", lines[1])
    }

    @Test fun nullAmountIsEmpty() {
        val r = Receipt(category = Category.SUPPLIES.name)
        assertTrue(CsvExporter.toCsv(listOf(r)).contains("\"\",\"\",\"\",\"消耗品費\""))
    }
}
