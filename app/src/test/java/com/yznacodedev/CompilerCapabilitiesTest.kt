package com.yznacodedev

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CompilerCapabilitiesTest {
    @Test
    fun localRuntimesAreAccuratelyIdentified() {
        listOf("HTML", "CSS", "JavaScript", "Python").forEach { language ->
            assertEquals(ExecutionMode.LOCAL, CompilerCapabilities.forLanguage(language)?.mode)
        }
    }

    @Test
    fun nativeToolchainsAreNotPretendedToBeInstalled() {
        listOf("Rust", "C", "C++", "C#", "Node.js", "Go", "Java", "Kotlin", "Dart").forEach { language ->
            val capability = CompilerCapabilities.forLanguage(language)
            assertNotNull(capability)
            assertEquals(ExecutionMode.REMOTE_ENDPOINT, capability!!.mode)
            assertFalse(capability.available)
        }
    }

    @Test
    fun webToolingIsClearlySeparatedFromNativeRuntimes() {
        assertEquals(ExecutionMode.WEB_LIBRARY, CompilerCapabilities.forLanguage("TypeScript")?.mode)
        assertEquals(ExecutionMode.WEB_LIBRARY, CompilerCapabilities.forLanguage("React / JSX")?.mode)
        assertEquals(ExecutionMode.WEB_LIBRARY, CompilerCapabilities.forLanguage("Three.js")?.mode)
    }

    @Test
    fun languageLookupIsCaseInsensitive() {
        assertEquals("JavaScript", CompilerCapabilities.forLanguage("javascript")?.language)
    }
}
