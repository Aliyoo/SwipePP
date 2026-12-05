package com.example.data.textindex

import java.util.Locale

/**
 * Shared OCR text normalization and receipt heuristics.
 *
 * SQLite FTS tokenizers do not segment continuous Chinese text. The index therefore
 * stores overlapping CJK bigrams plus Latin alphanumeric tokens; queries are normalized through
 * the exact same path so a user-facing phrase can match OCR text without a segmented tokenizer.
 */
object PhotoTextSearchProcessor {
    const val OCR_TEXT_VERSION = 1
    const val RECEIPT_DOCUMENT_THRESHOLD = 45
    private const val MAX_STORED_OCR_CHARS = 12_000
    private const val MAX_QUERY_TERMS = 32

    fun cappedOcrText(raw: String): String {
        val normalized = raw.replace(Regex("\\s+"), " ").trim()
        return normalized.take(MAX_STORED_OCR_CHARS)
    }

    fun tokensFor(text: String): List<String> {
        val lower = text.lowercase(Locale.ROOT)
        val tokens = LinkedHashSet<String>()
        val latin = StringBuilder()
        val cjk = StringBuilder()

        fun flushLatin() {
            if (latin.length >= 2) tokens.add(latin.toString())
            latin.clear()
        }

        fun flushCjk() {
            val value = cjk.toString()
            if (value.length == 1) {
                tokens.add(value)
            } else if (value.length > 1) {
                for (i in 0 until value.length - 1) {
                    tokens.add(value.substring(i, i + 2))
                }
            }
            cjk.clear()
        }

        var index = 0
        while (index < lower.length) {
            val ch = lower[index]
            when {
                ch.isCjkUnified() -> {
                    flushLatin()
                    cjk.append(ch)
                }
                ch.isLetterOrDigit() -> {
                    flushCjk()
                    latin.append(ch)
                }
                ch.isWhitespace() -> {
                    flushLatin()
                    val nextNonWhitespace = lower.asSequence().drop(index + 1)
                        .firstOrNull { !it.isWhitespace() }
                    // OCR often wraps Chinese receipt lines mid-phrase. Join those visual line
                    // breaks for indexing while retaining whitespace as a boundary elsewhere.
                    if (cjk.isNotEmpty() && nextNonWhitespace?.isCjkUnified() != true) flushCjk()
                    if (cjk.isNotEmpty() && nextNonWhitespace == null) flushCjk()
                }
                else -> {
                    flushLatin()
                    flushCjk()
                }
            }
            index++
        }
        flushLatin()
        flushCjk()
        return tokens.toList()
    }

    fun ftsDocument(rawOcrText: String): String =
        tokensFor(cappedOcrText(rawOcrText)).joinToString(" ")

    /** Returns the exact normalized terms whose FTS hit sets must intersect for a user query. */
    fun ftsTerms(userQuery: String): List<String> =
        tokensFor(userQuery).distinct().take(MAX_QUERY_TERMS)

    fun receiptScore(rawOcrText: String): Int {
        val text = rawOcrText.lowercase(Locale.ROOT)
        if (text.isBlank()) return 0
        var score = 0
        for ((term, weight) in RECEIPT_TERM_WEIGHTS) {
            if (text.contains(term)) score += weight
        }
        if (CURRENCY_AMOUNT_REGEX.containsMatchIn(text)) score += 12
        if (DATE_LIKE_REGEX.containsMatchIn(text)) score += 4 // hardcoded-string-ok: OCR matching token, not user-visible copy
        return score.coerceAtMost(100)
    }

    fun isReceiptLike(rawOcrText: String): Boolean = receiptScore(rawOcrText) >= RECEIPT_DOCUMENT_THRESHOLD

    private fun Char.isCjkUnified(): Boolean =
        this in '\u4E00'..'\u9FFF' || this in '\u3400'..'\u4DBF'

    private val RECEIPT_TERM_WEIGHTS = linkedMapOf(
        "发票" to 35, // hardcoded-string-ok: OCR matching token, not user-visible copy
        "收据" to 30, // hardcoded-string-ok: OCR matching token, not user-visible copy
        "receipt" to 30,
        "invoice" to 30,
        "小票" to 25, // hardcoded-string-ok: OCR matching token, not user-visible copy
        "税号" to 20, // hardcoded-string-ok: OCR matching token, not user-visible copy
        "纳税人" to 16, // hardcoded-string-ok: OCR matching token, not user-visible copy
        "合计" to 12, // hardcoded-string-ok: OCR matching token, not user-visible copy
        "总额" to 12, // hardcoded-string-ok: OCR matching token, not user-visible copy
        "金额" to 10, // hardcoded-string-ok: OCR matching token, not user-visible copy
        "total" to 10,
        "amount" to 10,
        "支付方式" to 10, // hardcoded-string-ok: OCR matching token, not user-visible copy
        "订单号" to 10, // hardcoded-string-ok: OCR matching token, not user-visible copy
        "order" to 6,
        "商户" to 8, // hardcoded-string-ok: OCR matching token, not user-visible copy
        "收银" to 8 // hardcoded-string-ok: OCR matching token, not user-visible copy
    )
    private val CURRENCY_AMOUNT_REGEX = Regex("(?:¥|￥|rmb|cny|total|amount)\\s*[:：]?\\s*\\d+(?:\\.\\d{1,2})?|\\b\\d+\\.\\d{2}\\b")
    private val DATE_LIKE_REGEX = Regex("\\b(?:19|20)\\d{2}[-/.年]\\d{1,2}[-/.月]\\d{1,2}") // hardcoded-string-ok: OCR matching token, not user-visible copy
}
