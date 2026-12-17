package com.example.receipttax.ocr

import java.text.Normalizer
import java.time.LocalDate

/** 読み取り結果から推定した項目。*Confident が false の項目は一覧で赤く表示する。 */
data class ParsedReceipt(
    val date: String?,
    val dateConfident: Boolean,
    val store: String?,
    val storeConfident: Boolean,
    val amount: Int?,
    val amountConfident: Boolean,
)

/** OCR の全文テキストから「日付」「店名」「合計金額」を推定する純粋関数群。 */
object ReceiptParser {

    fun parse(rawText: String): ParsedReceipt {
        val lines = rawText.lines().map(::normalizeLine).filter { it.isNotEmpty() }
        val date = findDate(lines)
        val store = findStore(lines)
        val amount = findAmount(lines)
        return ParsedReceipt(
            date = date?.first,
            dateConfident = date?.second ?: false,
            store = store?.first,
            storeConfident = store?.second ?: false,
            amount = amount?.first,
            amountConfident = amount?.second ?: false,
        )
    }

    /** 全角→半角（NFKC）、連続空白の圧縮。 */
    internal fun normalizeLine(s: String): String =
        Normalizer.normalize(s, Normalizer.Form.NFKC).replace(Regex("\\s+"), " ").trim()

    // ---------------------------------------------------------------- 日付

    private val WESTERN = Regex("""(?<!\d)(20\d{2})\s*[/.\-年]\s*(\d{1,2})\s*[/.\-月]\s*(\d{1,2})\s*日?(?!\d)""")
    private val ERA = Regex("""(?<![A-Za-z])(令和|平成|昭和|R|H|S)\s*\.?\s*(\d{1,2}|元)\s*[/.\-年]\s*(\d{1,2})\s*[/.\-月]\s*(\d{1,2})\s*日?(?!\d)""")
    private val SHORT = Regex("""(?<![\d/])(\d{2})/(\d{1,2})/(\d{1,2})(?![\d/])""")

    internal fun findDate(lines: List<String>): Pair<String, Boolean>? {
        for (line in lines) {
            WESTERN.find(line)?.let { m ->
                toIso(m.groupValues[1].toInt(), m.groupValues[2].toInt(), m.groupValues[3].toInt())
                    ?.let { return it to true }
            }
            ERA.find(line)?.let { m ->
                val n = if (m.groupValues[2] == "元") 1 else m.groupValues[2].toInt()
                val base = when (m.groupValues[1]) {
                    "令和", "R" -> 2018
                    "平成", "H" -> 1988
                    else -> 1925
                }
                toIso(base + n, m.groupValues[3].toInt(), m.groupValues[4].toInt())
                    ?.let { return it to true }
            }
        }
        // 2桁年（26/12/18）は誤読の可能性があるので自信なし扱い
        for (line in lines) {
            SHORT.find(line)?.let { m ->
                toIso(2000 + m.groupValues[1].toInt(), m.groupValues[2].toInt(), m.groupValues[3].toInt())
                    ?.let { return it to false }
            }
        }
        return null
    }

    private fun toIso(year: Int, month: Int, day: Int): String? {
        if (year !in 2000..2100) return null
        return try {
            LocalDate.of(year, month, day).toString() // yyyy-MM-dd
        } catch (e: Exception) {
            null
        }
    }

    // ---------------------------------------------------------------- 金額

    /** この語より後ろの数字は「合計」ではない。 */
    private val EXCLUDE = Regex("お預|預り|預かり|お釣|釣り|釣銭|おつり|税率|消費税|内税|外税|対象|ポイント|現金|クレジット|支払|お返し|割引|値引")
    private val STRONG_LABEL = Regex("""合\s*計|総\s*計|お会計|ご請求|請求額|(?<![A-Za-z])TOTAL""", RegexOption.IGNORE_CASE)
    private val TAX_LABEL = Regex("""税\s*込""")
    private val KEI_LABEL = Regex("""(?<!小)計""")

    private val MARKED = Regex("""(?:¥|\\)\s*(\d{1,3}(?:,\d{3})+|\d+)|(\d{1,3}(?:,\d{3})+|\d+)\s*円""")
    private val PLAIN = Regex("""(?<![\d.,])(\d{1,3}(?:,\d{3})+|\d{1,7})(?![\d,]|\.\d|\s*[%点個枚])""")
    private val ONLY_NUMBER = Regex("""^(?:¥|\\)?\s*[\d,]+\s*円?$""")

    internal fun findAmount(lines: List<String>): Pair<Int, Boolean>? {
        for (label in listOf(STRONG_LABEL, TAX_LABEL, KEI_LABEL)) {
            val values = labelCandidates(lines, label)
            if (values.isNotEmpty()) return values.max() to (values.distinct().size == 1)
        }
        // 最後の手段：除外行以外にある ¥/円 付き数字の最大値（自信なし）
        val fallback = lines
            .filterNot { EXCLUDE.containsMatchIn(it) }
            .flatMap { markedNumbers(it) }
        return fallback.maxOrNull()?.let { it to false }
    }

    private fun labelCandidates(lines: List<String>, label: Regex): List<Int> {
        val out = mutableListOf<Int>()
        lines.forEachIndexed { i, line ->
            for (m in label.findAll(line)) {
                var rest = line.substring(m.range.last + 1)
                EXCLUDE.find(rest)?.let { rest = rest.substring(0, it.range.first) }
                var nums = numbersAfterLabel(rest)
                if (nums.isEmpty() && rest.none { it.isDigit() }) {
                    // 金額が次の行にあるレイアウト
                    val next = lines.getOrNull(i + 1)
                    if (next != null && !EXCLUDE.containsMatchIn(next)) {
                        nums = markedNumbers(next).ifEmpty {
                            if (ONLY_NUMBER.matches(next)) plainNumbers(next) else emptyList()
                        }
                    }
                }
                out += nums
            }
        }
        return out
    }

    private fun numbersAfterLabel(rest: String): List<Int> = markedNumbers(rest).ifEmpty { plainNumbers(rest) }

    private fun markedNumbers(s: String): List<Int> =
        MARKED.findAll(s).mapNotNull { toAmount(it.groupValues[1].ifEmpty { it.groupValues[2] }) }.toList()

    private fun plainNumbers(s: String): List<Int> =
        PLAIN.findAll(s).mapNotNull { toAmount(it.groupValues[1]) }.toList()

    private fun toAmount(digits: String): Int? =
        digits.replace(",", "").toIntOrNull()?.takeIf { it in 1..9_999_999 }

    // ---------------------------------------------------------------- 店名

    private val STORE_NOISE = Regex(
        """領収|レシート|receipt|TEL|電話|〒|https?:|www\.|@|登録番号|インボイス|T\d{13}|担当|レジ|No\.|伝票|日時|ありがとう|いらっしゃい|毎度|お買上|様|御中|\d{2,4}-\d{2,4}-\d{3,4}""",
        RegexOption.IGNORE_CASE,
    )
    private val ADDRESS = Regex("""[都道府県].*[市区町村郡]|\d+丁目""")
    private val LETTER = Regex("""[぀-ヿ一-鿿A-Za-z]""")
    private val EDGE_SYMBOLS = Regex("""^[^\p{L}\p{N}]+|[^\p{L}\p{N}]+$""")

    private data class StoreCandidate(val name: String, val score: Double, val confident: Boolean)

    internal fun findStore(lines: List<String>): Pair<String, Boolean>? {
        var best: StoreCandidate? = null
        lines.take(8).forEachIndexed { index, line ->
            if (STORE_NOISE.containsMatchIn(line) || ADDRESS.containsMatchIn(line)) return@forEachIndexed
            if (findDate(listOf(line)) != null) return@forEachIndexed
            val compact = line.replace(" ", "")
            if (compact.isEmpty()) return@forEachIndexed
            val letters = LETTER.findAll(compact).count()
            val digits = compact.count { it.isDigit() }
            val ratio = letters.toDouble() / compact.length
            if (letters < 2 || ratio < 0.5 || digits > 3) return@forEachIndexed
            val score = ratio - index * 0.04
            val current = best
            if (current == null || score > current.score) {
                val confident = ratio >= 0.8 && letters >= 3 && index <= 3
                best = StoreCandidate(line.replace(EDGE_SYMBOLS, "").take(30), score, confident)
            }
        }
        return best?.let { it.name to it.confident }
    }
}
