package com.yznacodedev

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WebLibraryInstallerTest {
    @Test
    fun catalogHasUniquePinnedPackagesAndSafeDestinations() {
        assertEquals(WebLibraryInstaller.catalog.size, WebLibraryInstaller.catalog.map { it.id }.toSet().size)
        WebLibraryInstaller.catalog.forEach { library ->
            assertTrue(library.version.isNotBlank())
            assertTrue(library.files.isNotEmpty())
            library.files.forEach { file ->
                assertTrue(file.url.startsWith("https://cdn.jsdelivr.net/npm/"))
                assertTrue(file.path.startsWith("vendor/"))
                assertTrue(!file.path.contains(".."))
            }
        }
    }

    @Test
    fun expectedWebAndDeveloperToolsAreAvailable() {
        val ids = WebLibraryInstaller.catalog.map { it.id }.toSet()
        listOf("react", "three", "typescript", "babel", "vue", "alpine", "lucide", "lodash", "axios").forEach {
            assertTrue("Missing package $it", it in ids)
        }
    }
}
