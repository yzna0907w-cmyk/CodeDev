package com.yznacodedev

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CompilerCapabilitiesTest {
    @Test
    fun webLanguagesHaveRealLocalRuntimes() {
        listOf("HTML", "CSS", "JavaScript").forEach { language ->
            assertTrue("$language should have a local runtime", CompilerCapabilities.forLanguage(language)?.available == true)
        }
    }

    @Test
    fun nativeLanguagesAreNotReportedAsCompiled() {
        listOf("Kotlin", "C", "C++").forEach { language ->
            val capability = CompilerCapabilities.forLanguage(language)
            assertNotNull(capability)
            assertFalse("$language must not be advertised as compiled", capability!!.available)
        }
    }

    @Test
    fun languageLookupIsCaseInsensitive() {
        assertEquals("JavaScript", CompilerCapabilities.forLanguage("javascript")?.language)
    }
}
