package com.yznacodedev

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class CompilerServiceTest {
    @Test
    fun addsPistonApiPathToServerRoot() {
        assertEquals(
            "https://compiler.example/api/v2",
            CompilerService.normalizeApiRoot("https://compiler.example/")
        )
    }

    @Test
    fun preservesExplicitPistonApiPath() {
        assertEquals(
            "https://compiler.example/api/v2/piston",
            CompilerService.normalizeApiRoot("https://compiler.example/api/v2/piston")
        )
    }

    @Test
    fun preservesGenericApiV2Path() {
        assertEquals(
            "https://compiler.example/api/v2",
            CompilerService.normalizeApiRoot("https://compiler.example/api/v2")
        )
    }

    @Test
    fun rejectsInsecureRemoteEndpoints() {
        assertThrows(IllegalArgumentException::class.java) {
            CompilerService.normalizeApiRoot("http://compiler.example")
        }
    }

    @Test
    fun rejectsLookalikeLocalhostHosts() {
        assertThrows(IllegalArgumentException::class.java) {
            CompilerService.normalizeApiRoot("http://localhost.evil.example")
        }
    }

    @Test
    fun acceptsPrivateLanHttpEndpoint() {
        assertEquals("http://192.168.1.20:8080/api/v2", CompilerService.normalizeApiRoot("http://192.168.1.20:8080"))
    }

    @Test
    fun rejectsCompilerUrlsWithCredentials() {
        assertThrows(IllegalArgumentException::class.java) {
            CompilerService.normalizeApiRoot("https://user:pass@compiler.example")
        }
    }
}
