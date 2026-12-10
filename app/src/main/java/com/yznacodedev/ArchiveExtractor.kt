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
        val existingPaths = workspace.listFiles().toMutableSet()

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

                require(!rawPath.startsWith("/") && !Regex("^[A-Za-z]:").containsMatchIn(rawPath)) {
                    "Archive contains an absolute file path"
                }
                val normalized = rawPath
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

                val parts = normalized.split('/')
                val leaf = parts.last()
                val parent = parts.dropLast(1).joinToString("/")
                val extension = leaf.substringAfterLast('.', "").takeIf { leaf.contains('.') }
                val stem = if (extension == null) leaf else leaf.removeSuffix(".$extension")
                var destination = normalized
                var suffix = 2
                while (destination in existingPaths) {
                    val duplicate = if (extension == null) "$stem ($suffix)" else "$stem ($suffix).$extension"
                    destination = if (parent.isEmpty()) duplicate else "$parent/$duplicate"
                    suffix++
                }
                workspace.writeBytes(destination, output.toByteArray())
                existingPaths += destination
                extracted += destination
                zip.closeEntry()
            }
        }

        return ArchiveExtractResult(extracted, directories, totalBytes)
    }
}
