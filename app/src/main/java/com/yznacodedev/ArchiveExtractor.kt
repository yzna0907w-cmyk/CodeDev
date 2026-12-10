package com.yznacodedev

import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.util.zip.ZipInputStream

data class ArchiveExtractResult(
    val files: List<String>,
    val skippedDirectories: Int,
    val bytesWritten: Long
)

object ArchiveExtractor {
    private const val MAX_ENTRIES = 1500
    private const val MAX_EXPANDED_BYTES = 100L * 1024L * 1024L
    private const val BUFFER_SIZE = 8192

    fun extract(input: InputStream, workspace: WorkspaceStore): ArchiveExtractResult {
        val extracted = mutableListOf<String>()
        var directories = 0
        var totalBytes = 0L
        var entries = 0

        ZipInputStream(input.buffered()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                entries++
                require(entries <= MAX_ENTRIES) { "Archive contains too many entries" }

                val rawPath = entry.name.replace('\\\\', '/')
                if (entry.isDirectory || rawPath.endsWith("/")) {
                    directories++
                    zip.closeEntry()
                    continue
                }

                val normalized = rawPath.trimStart('/')
                require(normalized.isNotBlank()) { "Archive contains an empty file path" }
                val output = ByteArrayOutputStream()
                val buffer = ByteArray(BUFFER_SIZE)
                while (true) {
                    val count = zip.read(buffer)
                    if (count < 0) break
                    totalBytes += count
                    require(totalBytes <= MAX_EXPANDED_BYTES) {
                        "Extracted data exceeds the 100 MB safety limit"
                    }
                    output.write(buffer, 0, count)
                }

                workspace.writeBytes(normalized, output.toByteArray())
                extracted += normalized
                zip.closeEntry()
            }
        }

        return ArchiveExtractResult(extracted, directories, totalBytes)
    }
}
