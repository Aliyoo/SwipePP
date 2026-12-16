package com.example

import com.example.data.textindex.PhotoTextSearchProcessor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhotoTextSearchProcessorTest {
    @Test
    fun chineseTextIsIndexedAsOverlappingBigramsAcrossOcrLineBreaks() {
        val tokens = PhotoTextSearchProcessor.tokensFor("发票\n抬头：Example Store")
        assertTrue("发票" in tokens)
        assertTrue("票抬" in tokens)
        assertTrue("抬头" in tokens)
        assertTrue("example" in tokens)
        assertTrue("store" in tokens)
    }

    @Test
    fun ftsTermsUseIndexedTokensForStrictIntersection() {
        val terms = PhotoTextSearchProcessor.ftsTerms("星巴克 2026")
        assertTrue("星巴" in terms)
        assertTrue("巴克" in terms)
        assertTrue("2026" in terms)
    }

    @Test
    fun receiptHeuristicAcceptsChineseInvoiceAndRejectsOrdinaryCaption() {
        assertTrue(
            PhotoTextSearchProcessor.isReceiptLike(
                "发票 商户：咖啡店 合计金额 ￥36.50 税号 91310000 2026-01-02"
            )
        )
        assertFalse(PhotoTextSearchProcessor.isReceiptLike("周末和朋友在公园野餐"))
    }
}
