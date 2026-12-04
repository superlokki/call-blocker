package com.example.callblocker.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ArcepPrefixMatcherTest {

    @Test
    fun `normalizeFrenchNumber handles national, +33, 0033, and formatted numbers`() {
        assertEquals("0162123456", ArcepPrefixMatcher.normalizeFrenchNumber("0162123456"))
        assertEquals("0162123456", ArcepPrefixMatcher.normalizeFrenchNumber("+33162123456"))
        assertEquals("0162123456", ArcepPrefixMatcher.normalizeFrenchNumber("0033162123456"))
        assertEquals("0162123456", ArcepPrefixMatcher.normalizeFrenchNumber("+33 1 62 12 34 56"))
        assertEquals("0948001122", ArcepPrefixMatcher.normalizeFrenchNumber("09.48.00.11.22"))
        assertEquals("0612345678", ArcepPrefixMatcher.normalizeFrenchNumber("06-12-34-56-78"))
    }

    @Test
    fun `normalizeFrenchNumber handles overseas DROM ARCEP international formats`() {
        assertEquals("0947500123", ArcepPrefixMatcher.normalizeFrenchNumber("+590947500123"))
        assertEquals("0947500123", ArcepPrefixMatcher.normalizeFrenchNumber("00590947500123"))
        assertEquals("0947600123", ArcepPrefixMatcher.normalizeFrenchNumber("+594947600123"))
        assertEquals("0947700123", ArcepPrefixMatcher.normalizeFrenchNumber("+596947700123"))
        assertEquals("0947800123", ArcepPrefixMatcher.normalizeFrenchNumber("+262947800123"))
        assertEquals("0947900123", ArcepPrefixMatcher.normalizeFrenchNumber("+262947900123"))
    }

    @Test
    fun `normalizeFrenchNumber returns null for invalid, short, or non-French numbers`() {
        assertNull(ArcepPrefixMatcher.normalizeFrenchNumber(null))
        assertNull(ArcepPrefixMatcher.normalizeFrenchNumber(""))
        assertNull(ArcepPrefixMatcher.normalizeFrenchNumber("   "))
        assertNull(ArcepPrefixMatcher.normalizeFrenchNumber("3900"))
        assertNull(ArcepPrefixMatcher.normalizeFrenchNumber("+441621234567"))
        assertNull(ArcepPrefixMatcher.normalizeFrenchNumber("+15551234567"))
        assertNull(ArcepPrefixMatcher.normalizeFrenchNumber("+330162123456"))
        assertNull(ArcepPrefixMatcher.normalizeFrenchNumber("+590690123456"))
        assertNull(ArcepPrefixMatcher.normalizeFrenchNumber("abc0162123456"))
    }

    @Test
    fun `isBuiltInTelemarketing matches all 12 metropolitan and 5 overseas ARCEP roots`() {
        val metroRoots = listOf(
            "0162", "0163", "0270", "0271", "0377", "0378",
            "0424", "0425", "0568", "0569", "0948", "0949"
        )
        metroRoots.forEach { root ->
            val national = "${root}123456"
            val e164 = "+33${root.substring(1)}123456"
            assertTrue("Expected national $national to match", ArcepPrefixMatcher.isBuiltInTelemarketing(national))
            assertTrue("Expected E.164 $e164 to match", ArcepPrefixMatcher.isBuiltInTelemarketing(e164))
        }

        val dromRoots = listOf("09475", "09476", "09477", "09478", "09479")
        dromRoots.forEach { root ->
            val national = "${root}12345"
            assertTrue("Expected DROM $national to match", ArcepPrefixMatcher.isBuiltInTelemarketing(national))
        }
    }

    @Test
    fun `isBuiltInTelemarketing ignores regular French landlines, mobiles, and foreign numbers`() {
        assertFalse(ArcepPrefixMatcher.isBuiltInTelemarketing("+33612345678"))
        assertFalse(ArcepPrefixMatcher.isBuiltInTelemarketing("0712345678"))
        assertFalse(ArcepPrefixMatcher.isBuiltInTelemarketing("0142685000"))
        assertFalse(ArcepPrefixMatcher.isBuiltInTelemarketing("0161999999"))
        assertFalse(ArcepPrefixMatcher.isBuiltInTelemarketing("0947499999"))
        assertFalse(ArcepPrefixMatcher.isBuiltInTelemarketing("+44162123456"))
        assertFalse(ArcepPrefixMatcher.isBuiltInTelemarketing(null))
    }
}
