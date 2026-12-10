package com.yznacodedev

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ArchiveExtractorTest {
    @Test
    fun extractsFilesAndKeepsExistingFiles() {
        val root = createTempDir(prefix = "codedev-archive-test")
        try {
            val workspace = WorkspaceStore(root)
            workspace.write("index.html", "existing")
            val result = ArchiveExtractor.extract(
                zipOf("index.html" to "replacement", "src/main.js" to "console.log(1)"),
                workspace
            )
            assertEquals("existing", workspace.read("index.html"))
            assertEquals("replacement", workspace.read("index (2).html"))
            assertEquals("console.log(1)", workspace.read("src/main.js"))
            assertEquals(2, result.files.size)
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun rejectsArchivePathTraversal() {
        val root = createTempDir(prefix = "codedev-archive-test")
        try {
            val workspace = WorkspaceStore(root)
            val result = runCatching {
                ArchiveExtractor.extract(zipOf("../outside.txt" to "bad"), workspace)
            }
            assertTrue(result.isFailure)
            assertTrue(workspace.listFiles().isEmpty())
        } finally {
            root.deleteRecursively()
        }
    }

    private fun zipOf(vararg files: Pair<String, String>): ByteArrayInputStream {
        val output = ByteArrayOutputStream()
        ZipOutputStream(output).use { zip ->
            files.forEach { (name, content) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(content.toByteArray())
                zip.closeEntry()
            }
        }
        return ByteArrayInputStream(output.toByteArray())
    }
}
