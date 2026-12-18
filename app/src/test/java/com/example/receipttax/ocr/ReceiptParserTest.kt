package com.example.receipttax.ocr

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** すべて架空のダミー文字列。実際のレシートの内容は使わない。 */
class ReceiptParserTest {

    private fun dateOf(vararg lines: String) = ReceiptParser.findDate(lines.map(ReceiptParser::normalizeLine))
    private fun amountOf(vararg lines: String) = ReceiptParser.findAmount(lines.map(ReceiptParser::normalizeLine))
    private fun storeOf(vararg lines: String) = ReceiptParser.findStore(lines.map(ReceiptParser::normalizeLine))

    // ---- 日付 ----

    @Test fun date_slash() = assertEquals("2026-12-18" to true, dateOf("2026/12/18 14:03"))
    @Test fun date_kanji() = assertEquals("2026-12-18" to true, dateOf("2026年12月18日"))
    @Test fun date_kanjiSingleDigit() = assertEquals("2026-01-05" to true, dateOf("2026年1月5日 (月)"))
    @Test fun date_fullWidth() = assertEquals("2026-12-18" to true, dateOf("２０２６／１２／１８"))
    @Test fun date_reiwaLetter() = assertEquals("2026-12-18" to true, dateOf("R8.12.18"))
    @Test fun date_reiwaKanji() = assertEquals("2026-12-18" to true, dateOf("令和8年12月18日"))
    @Test fun date_reiwaFirstYear() = assertEquals("2019-05-01" to true, dateOf("令和元年5月1日"))
    @Test fun date_heisei() = assertEquals("2018-03-31" to true, dateOf("H30.3.31"))
    @Test fun date_twoDigitYearIsLowConfidence() = assertEquals("2026-12-18" to false, dateOf("26/12/18"))
    @Test fun date_invalidMonthIgnored() = assertNull(dateOf("2026/13/45"))
    @Test fun date_none() = assertNull(dateOf("ありがとうございました"))
    @Test fun date_phoneNumberIsNotDate() = assertNull(dateOf("TEL 03-1234-5678"))

    // ---- 金額 ----

    @Test fun amount_totalLine() =
        assertEquals(1080 to true, amountOf("小計 ¥1,000", "合計 ¥1,080", "お預り ¥2,000", "お釣り ¥920"))

    @Test fun amount_ignoresChangeAndTendered() =
        assertEquals(540 to true, amountOf("商品A 540", "お預り 10,000円", "合計 540円", "お釣り 9,460円"))

    @Test fun amount_ignoresTaxRateAndTaxLine() =
        assertEquals(1100 to true, amountOf("合計 ¥1,100", "(10%対象 ¥1,000)", "内消費税 100", "税率 10%"))

    @Test fun amount_totalWithPointCount() = assertEquals(1080 to true, amountOf("合計 3点 ¥1,080"))

    @Test fun amount_tenderedOnSameRowIsCut() =
        assertEquals(1080 to true, amountOf("合計 ¥1,080 お預り ¥2,000"))

    @Test fun amount_valueOnNextLine() = assertEquals(2300 to true, amountOf("合 計", "¥2,300"))

    @Test fun amount_fullWidth() = assertEquals(1234 to true, amountOf("合計　￥１，２３４"))

    @Test fun amount_taxIncludedLabel() = assertEquals(980 to true, amountOf("税込 ¥980"))

    @Test fun amount_keiButNotSubtotal() = assertEquals(700 to true, amountOf("小計 ¥600", "計 ¥700"))

    @Test fun amount_conflictingTotalsAreLowConfidence() {
        val r = amountOf("合計 ¥1,000", "合計 ¥1,500")!!
        assertEquals(1500, r.first)
        assertFalse(r.second)
    }

    @Test fun amount_fallbackIsLowConfidence() {
        val r = amountOf("コーヒー ¥450", "ケーキ ¥600", "お預り ¥5,000")!!
        assertEquals(600, r.first)
        assertFalse(r.second)
    }

    @Test fun amount_none() = assertNull(amountOf("ありがとうございました"))

    // 桁区切りの読み違い（下3桁だけ拾ってしまう問題）
    @Test fun amount_spaceInsideNumber() = assertEquals(12345 to true, amountOf("合計 ¥12 345"))
    @Test fun amount_periodAsThousandsSeparator() = assertEquals(1080 to true, amountOf("合計 1.080"))
    @Test fun amount_japaneseCommaAsSeparator() = assertEquals(12345 to true, amountOf("合計 ¥12、345"))
    @Test fun amount_apostropheAsSeparator() = assertEquals(12345 to true, amountOf("合計 12'345円"))
    @Test fun amount_spaceSeparatedBigNumberWithTax() =
        assertEquals(15400 to true, amountOf("小計 14 000", "合計 15 400", "お預り 20 000"))

    // 区切りの前後に空白が入る読み取り（実機で下3桁だけになった事例）
    @Test fun amount_spaceAfterComma() = assertEquals(8990 to true, amountOf("合 計 8, 990"))
    @Test fun amount_spaceBeforeComma() = assertEquals(2100 to true, amountOf("合計 2 ,100"))
    @Test fun amount_spaceAroundComma() = assertEquals(8990 to true, amountOf("合計 8 , 990"))
    @Test fun amount_yenThenSpaceAfterComma() = assertEquals(2100 to true, amountOf("合計 ¥2, 100"))
    @Test fun amount_fullWidthCommaWithSpace() = assertEquals(8990 to true, amountOf("合　計　８，　９９０"))
    @Test fun amount_noSeparatorStillWorks() = assertEquals(990 to true, amountOf("合計 990"))

    // ポイントの数字を拾ってしまう問題
    @Test fun amount_ignoresTotalPointsLine() =
        assertEquals(1080 to true, amountOf("合計ポイント 120", "合計 ¥1,080"))

    @Test fun amount_ignoresPointTotalLine() =
        assertEquals(1080 to true, amountOf("ポイント合計 120P", "合計 ¥1,080"))

    @Test fun amount_ignoresPointsOnSameRow() =
        assertEquals(1080 to true, amountOf("ポイント残高 5,000 合計 ¥1,080"))

    @Test fun amount_ignoresPointsAfterTotal() =
        assertEquals(1080 to true, amountOf("合計 ¥1,080 ポイント 10"))

    @Test fun amount_ignoresTotalQuantity() =
        assertEquals(1080 to true, amountOf("合計点数 3", "合計 ¥1,080"))

    @Test fun amount_pointsOnlyLinesAreNotFallbackAmounts() {
        val r = amountOf("コーヒー ¥450", "今回付与ポイント ¥9,999")!!
        assertEquals(450, r.first)
    }

    // ---- 店名 ----

    @Test fun store_firstTextLine() = assertEquals("サンプル書店 駅前店" to true, storeOf("サンプル書店 駅前店", "東京都千代田区1-2-3", "TEL 03-1234-5678"))

    @Test fun store_skipsReceiptTitleAndPhone() =
        assertEquals("テスト文具店" to true, storeOf("領収書", "03-1234-5678", "テスト文具店", "2026/12/18"))

    @Test fun store_skipsNumericAndSymbolLines() =
        assertEquals("ダミーカフェ" to true, storeOf("*** ---- ***", "0123456789", "ダミーカフェ"))

    @Test fun store_stripsEdgeSymbols() = assertEquals("ダミーカフェ", storeOf("★ダミーカフェ★")?.first)

    @Test fun store_none() = assertNull(storeOf("12345", "---", "2026/12/18"))

    // ---- 全体 ----

    @Test fun parse_wholeReceipt() {
        val text = """
            サンプル商店
            東京都千代田区1-2-3
            TEL 03-1234-5678
            2026年12月18日 14:03
            ノート 2点   ¥600
            小計 ¥600
            合計 ¥660
            お預り ¥1,000
            お釣り ¥340
        """.trimIndent()
        val p = ReceiptParser.parse(text)
        assertEquals("2026-12-18", p.date)
        assertEquals("サンプル商店", p.store)
        assertEquals(660, p.amount)
        assertTrue(p.dateConfident && p.storeConfident && p.amountConfident)
    }

    /** 実機で誤読したレシートの構成を、架空の内容で再現したもの（家電量販店型）。 */
    @Test fun parse_electronicsStyleReceipt() {
        val text = """
            サンプルカメラ
            マルチメディア本店
            電話番号 043-000-0000
            領収書
            様
            2026年12月02日
            13時27分
            お買上明細
            商品A 1点 8, 990
            合 計 8, 990
            (内消費税 817 含む)
            10%対象 8, 990
            (10%内消費税 817 含む)
            ポイントカード充当利用額 8, 990
            つり銭 0
            《ポイント情報》
            今回お求め時のポイント発生 0
            お客様の合計ポイント残高 65, 619
        """.trimIndent()
        val p = ReceiptParser.parse(text)
        assertEquals(8990, p.amount)
        assertTrue(p.amountConfident)
        assertEquals("2026-12-02", p.date)
        assertEquals("サンプルカメラ", p.store)
    }

    /** 同じく、飲食店型（¥付き、ポイント情報あり）。 */
    @Test fun parse_restaurantStyleReceipt() {
        val text = """
            株式会社テスト食堂
            ○○支店
            千葉県△△市□□1-2-3
            お客様相談室 0120-000-000
            登録番号:T0000000000000
            2026年11月25日(水) 11時57分
            領収証
            商品A ¥780
            内税品計 ¥2,100
            合計 ¥2, 100
            (10%対象 ¥2,100内消費税 ¥190)
            PayPay ¥2,100
            獲得ポイント 10P
            利用可能ポイント 260P
        """.trimIndent()
        val p = ReceiptParser.parse(text)
        assertEquals(2100, p.amount)
        assertTrue(p.amountConfident)
        assertEquals("2026-11-25", p.date)
        assertEquals("株式会社テスト食堂", p.store)
    }

    @Test fun parse_emptyTextIsAllLowConfidence() {
        val p = ReceiptParser.parse("")
        assertNull(p.date); assertNull(p.store); assertNull(p.amount)
        assertFalse(p.dateConfident || p.storeConfident || p.amountConfident)
    }
}
