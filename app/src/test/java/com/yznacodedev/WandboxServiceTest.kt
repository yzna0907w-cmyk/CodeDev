package com.yznacodedev

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WandboxServiceTest {
    @Test
    fun parsesLiveCompilerCatalog() {
        val compilers = WandboxService.parseCompilers(
            """[
              {"name":"gcc-head","language":"C++","version":"17.0.0","display-name":"GCC HEAD"},
              {"name":"rust-1.80","language":"Rust","version":"1.80.0"},
              {"name":"gcc-c","language":"C","version":"14.1.0"}
            ]"""
        )
        assertEquals(3, compilers.size)
        assertEquals("GCC HEAD · 17.0.0", compilers.first { it.name == "gcc-head" }.label)
    }

    @Test
    fun resolvesCplusplusAliasesWithoutConfusingC() {
        val compilers = WandboxService.parseCompilers(
            """[
              {"name":"gcc-c","language":"C","version":"14"},
              {"name":"gcc-cpp","language":"C++","version":"14"}
            ]"""
        )
        assertEquals(listOf("gcc-cpp"), WandboxService.findCompilers(compilers, "C++").map { it.name })
    }

    @Test
    fun resolvesNodeAndShellLanguageAliases() {
        val compilers = WandboxService.parseCompilers(
            """[
              {"name":"node","language":"JavaScript","version":"22"},
              {"name":"bash","language":"Bash","version":"5"}
            ]"""
        )
        assertTrue(WandboxService.findCompilers(compilers, "Node.js").isNotEmpty())
        assertTrue(WandboxService.findCompilers(compilers, "Shell").isNotEmpty())
    }

    @Test
    fun buildsPayloadWithProjectHeadersAndOtherSources() {
        val compiler = WandboxCompiler("gcc-head", "C++", "17", "GCC")
        val payload = WandboxService.buildPayload(
            compiler = compiler,
            source = "#include \"helper.hpp\"\\nint main() { return answer(); }",
            stdin = "input",
            projectFiles = mapOf(
                "main.cpp" to "ignored duplicate entry",
                "include/helper.hpp" to "inline int answer() { return 0; }",
                "src/helper.cpp" to "int helper() { return 1; }",
                "notes.txt" to "not source"
            ),
            entryPath = "main.cpp"
        )
        assertEquals("gcc-head", payload.getString("compiler"))
        assertEquals("input", payload.getString("stdin"))
        val codes = payload.getJSONArray("codes")
        assertEquals(2, codes.length())
        assertEquals("include/helper.hpp", codes.getJSONObject(0).getString("file"))
        assertEquals("src/helper.cpp", codes.getJSONObject(1).getString("file"))
    }

    @Test
    fun rejectsTraversalInProjectSourcePaths() {
        val compiler = WandboxCompiler("gcc-head", "C++", "17", "GCC")
        org.junit.Assert.assertThrows(IllegalArgumentException::class.java) {
            WandboxService.buildPayload(
                compiler, "int main() {}", "", mapOf("../outside.hpp" to "bad"), "main.cpp"
            )
        }
    }

    @Test
    fun ignoresMalformedCatalogEntries() {
        val compilers = WandboxService.parseCompilers(
            """[{"name":"","language":"Rust"},{"name":"ok","language":"Rust"}]"""
        )
        assertEquals(listOf("ok"), compilers.map { it.name })
    }
}
