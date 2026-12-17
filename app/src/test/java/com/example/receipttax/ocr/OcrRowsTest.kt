package com.example.receipttax.ocr

import org.junit.Assert.assertEquals
import org.junit.Test

class OcrRowsTest {
    @Test fun joinsSameHeightBlocksLeftToRight() {
        val text = OcrRows.toText(
            listOf(
                OcrLine("¥1,080", left = 300, top = 202, bottom = 238),
                OcrLine("合計", left = 20, top = 200, bottom = 236),
                OcrLine("サンプル商店", left = 40, top = 20, bottom = 60),
            ),
        )
        assertEquals("サンプル商店\n合計 ¥1,080", text)
    }

    @Test fun keepsSeparateRowsApart() {
        val text = OcrRows.toText(
            listOf(
                OcrLine("B", left = 0, top = 100, bottom = 130),
                OcrLine("A", left = 0, top = 0, bottom = 30),
            ),
        )
        assertEquals("A\nB", text)
    }

    @Test fun emptyInput() = assertEquals("", OcrRows.toText(emptyList()))
}
