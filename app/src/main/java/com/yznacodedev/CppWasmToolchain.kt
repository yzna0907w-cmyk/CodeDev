package com.yznacodedev

import android.content.Context
import android.webkit.WebResourceResponse
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.GZIPInputStream

/**
 * Installs a pinned Clang/LLD WebAssembly package into app-private storage.
 * The toolchain is downloaded once; compilation and execution then work without network access.
 */
object CppWasmToolchainInstaller {
    const val VERSION = "21.1.4-3"
    private const val PACKAGE_URL =
        "https://registry.npmjs.org/@yowasp/clang/-/clang-$VERSION.tgz"
    private const val MAX_ARCHIVE_BYTES = 90L * 1024L * 1024L
    private const val MAX_EXPANDED_BYTES = 220L * 1024L * 1024L
    private const val MAX_ENTRIES = 6000

    private fun toolchainRoot(context: Context) = File(context.filesDir, "toolchains")

    fun isInstalled(context: Context): Boolean {
        val root = toolchainRoot(context)
        return File(root, "cpp-clang/gen/bundle.js").isFile &&
            File(root, "cpp-engine/clang-worker.mjs").isFile &&
            File(root, "cpp-engine/wasi-host.mjs").isFile
    }

    fun install(context: Context): Long {
        if (isInstalled(context)) return 0L
        val archive = File(context.cacheDir, "codedev-clang-$VERSION.tgz")
        val root = toolchainRoot(context)
        val available = context.filesDir.usableSpace
        require(available >= 180L * 1024L * 1024L) {
            "At least 180 MB of free device storage is needed for the optional offline C/C++ compiler."
        }
        try {
            download(archive)
            val clangDir = File(root, "cpp-clang")
            if (clangDir.exists()) clangDir.deleteRecursively()
            clangDir.mkdirs()
            val expanded = extractPackage(archive, clangDir)
            require(File(clangDir, "gen/bundle.js").isFile) {
                "The compiler package did not contain its expected WebAssembly entry point."
            }
            copyAsset(context, "cpp-engine/clang-worker.mjs", File(root, "cpp-engine/clang-worker.mjs"))
            copyAsset(context, "cpp-engine/wasi-host.mjs", File(root, "cpp-engine/wasi-host.mjs"))
            copyAsset(context, "cpp-engine/THIRD_PARTY_NOTICES.txt", File(root, "cpp-engine/THIRD_PARTY_NOTICES.txt"))
            return expanded
        } catch (error: Exception) {
            File(root, "cpp-clang").deleteRecursively()
            File(root, "cpp-engine").deleteRecursively()
            throw error
        } finally {
            archive.delete()
        }
    }

    private fun download(destination: File) {
        val connection = (URL(PACKAGE_URL).openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = false
            connectTimeout = 20_000
            readTimeout = 60_000
            setRequestProperty("Accept", "application/octet-stream")
            setRequestProperty("User-Agent", "CodeDev-Android")
        }
        try {
            val status = connection.responseCode
            require(status in 200..299) {
                if (status in 300..399) "Compiler package redirected unexpectedly; installation stopped safely."
                else "Compiler package download failed with HTTP $status."
            }
            val declared = connection.contentLengthLong
            require(declared <= MAX_ARCHIVE_BYTES) { "Compiler package archive is larger than the allowed download size." }
            connection.inputStream.use { input ->
                FileOutputStream(destination).use { output ->
                    val buffer = ByteArray(32 * 1024)
                    var total = 0L
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        total += count
                        require(total <= MAX_ARCHIVE_BYTES) { "Compiler package archive exceeded the download limit." }
                        output.write(buffer, 0, count)
                    }
                    require(total > 0) { "Compiler package download was empty." }
                }
            }
        } finally {
            connection.disconnect()
        }
    }

    private fun extractPackage(archive: File, destination: File): Long {
        var expanded = 0L
        var entries = 0
        val root = destination.canonicalFile
        GZIPInputStream(BufferedInputStream(FileInputStream(archive))).use { input ->
            val header = ByteArray(512)
            while (readBlock(input, header)) {
                if (header.all { it == 0.toByte() }) break
                entries++
                require(entries <= MAX_ENTRIES) { "Compiler package contains too many files." }
                val name = readString(header, 0, 100)
                val prefix = readString(header, 345, 155)
                val rawPath = (if (prefix.isBlank()) name else "$prefix/$name").removePrefix("package/")
                val size = parseOctal(header, 124, 12)
                val type = header[156].toInt().toChar()
                val regularFile = type == '\u0000' || type == '0'
                if (regularFile && rawPath.isNotBlank()) {
                    require(!rawPath.startsWith('/') &&
                        rawPath.split('/').none { it.isBlank() || it == "." || it == ".." }) {
                        "Compiler package contains an unsafe file path."
                    }
                    expanded += size
                    require(expanded <= MAX_EXPANDED_BYTES) {
                        "Expanded compiler toolchain exceeds the 220 MB safety limit."
                    }
                    val target = File(destination, rawPath).canonicalFile
                    require(target.path.startsWith(root.path + File.separator)) {
                        "Compiler package attempted to write outside its installation directory."
                    }
                    target.parentFile?.mkdirs()
                    FileOutputStream(target).use { output -> copyExactly(input, output, size) }
                } else {
                    skipExactly(input, size)
                }
                val padding = (512 - (size % 512)) % 512
                skipExactly(input, padding)
            }
        }
        return expanded
    }

    private fun readBlock(input: InputStream, block: ByteArray): Boolean {
        var offset = 0
        while (offset < block.size) {
            val count = input.read(block, offset, block.size - offset)
            if (count < 0) {
                require(offset == 0) { "Compiler package archive ended unexpectedly." }
                return false
            }
            offset += count
        }
        return true
    }

    private fun readString(block: ByteArray, offset: Int, length: Int): String {
        val end = (offset until offset + length).firstOrNull { block[it] == 0.toByte() } ?: offset + length
        return String(block, offset, end - offset, Charsets.UTF_8).trim()
    }

    private fun parseOctal(block: ByteArray, offset: Int, length: Int): Long {
        val raw = String(block, offset, length, Charsets.US_ASCII).trim('\u0000', ' ')
        if (raw.isBlank()) return 0L
        return raw.toLongOrNull(8) ?: throw IllegalArgumentException("Compiler package contains an invalid archive entry.")
    }

    private fun copyExactly(input: InputStream, output: FileOutputStream, size: Long) {
        var remaining = size
        val buffer = ByteArray(32 * 1024)
        while (remaining > 0) {
            val count = input.read(buffer, 0, minOf(buffer.size.toLong(), remaining).toInt())
            require(count > 0) { "Compiler package archive ended unexpectedly." }
            output.write(buffer, 0, count)
            remaining -= count
        }
    }

    private fun skipExactly(input: InputStream, size: Long) {
        var remaining = size
        while (remaining > 0) {
            val skipped = input.skip(remaining)
            if (skipped > 0) remaining -= skipped
            else {
                require(input.read() >= 0) { "Compiler package archive ended unexpectedly." }
                remaining--
            }
        }
    }

    private fun copyAsset(context: Context, asset: String, destination: File) {
        destination.parentFile?.mkdirs()
        context.assets.open(asset).use { input ->
            FileOutputStream(destination).use { output -> input.copyTo(output) }
        }
    }

    fun serve(context: Context, requestPath: String): WebResourceResponse {
        val relative = requestPath.removePrefix("/toolchain/").trimStart('/')
        val root = toolchainRoot(context).canonicalFile
        val file = File(root, relative).canonicalFile
        if (!file.path.startsWith(root.path + File.separator) || !file.isFile) {
            return WebResourceResponse("text/plain", "UTF-8", 404, "Not Found", emptyMap(), "Not found".byteInputStream())
        }
        val mime = when (file.extension.lowercase()) {
            "mjs", "js" -> "text/javascript"
            "json", "map" -> "application/json"
            "wasm" -> "application/wasm"
            "html" -> "text/html"
            "css" -> "text/css"
            "txt", "hpp", "h", "c", "cpp" -> "text/plain"
            else -> "application/octet-stream"
        }
        val encoding = if (mime.startsWith("text/") || mime == "application/json") "UTF-8" else null
        return WebResourceResponse(mime, encoding, FileInputStream(file))
    }
}

object CppOfflineRunnerPage {
    fun build(language: String, source: String, entryPath: String, projectFiles: Map<String, String>): String {
        val payloadFiles = JSONObject()
        projectFiles.forEach { (path, content) ->
            val extension = path.substringAfterLast('.', "").lowercase()
            if (extension in setOf("c", "h", "cc", "cpp", "cxx", "hpp", "hxx")) {
                payloadFiles.put(path, content)
            }
        }
        payloadFiles.put(entryPath, source)
        val filesJson = payloadFiles.toString().replace("<", "\\u003c")
        val entryJson = JSONObject.quote(entryPath).replace("<", "\\u003c")
        val languageJson = JSONObject.quote(language).replace("<", "\\u003c")
        val sourceJson = JSONObject.quote(source).replace("<", "\\u003c")
        return """<!doctype html>
<html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<meta name="color-scheme" content="dark"><title>CodeDev Offline C/C++</title>
<style>
*{box-sizing:border-box}body{margin:0;padding:16px;background:#09080d;color:#f4eff8;font:14px system-ui,sans-serif}
h2{font-size:18px;margin:0 0 6px}p{color:#a79daf;font-size:12px;line-height:1.5}
textarea{display:block;width:100%;min-height:110px;margin:10px 0;padding:12px;border:1px solid #30283b;border-radius:10px;background:#121019;color:#f4eff8;font:12px ui-monospace,monospace;resize:vertical}
#source{min-height:260px}button{border:0;border-radius:10px;padding:12px 18px;background:#ff65b7;color:#210d1a;font-weight:700}
#status{color:#ff9ed0;font-size:12px;margin:12px 0}pre{white-space:pre-wrap;overflow-wrap:anywhere;min-height:110px;padding:12px;border:1px solid #30283b;border-radius:10px;background:#050505;color:#d6e4ec;font:12px ui-monospace,monospace}
</style></head><body>
<h2>Offline C/C++ compiler</h2>
<p>Clang runs on this device through WebAssembly. Your source and project files stay local. This sandbox has no filesystem or network access; C++ exceptions are disabled.</p>
<label>Source code</label><textarea id="source" spellcheck="false"></textarea>
<label>Standard input</label><textarea id="stdin" spellcheck="false" placeholder="Optional program input"></textarea>
<button id="run">Compile and run offline</button><div id="status">Ready · no source has been uploaded</div><pre id="output"></pre>
<script>
const config={language:${languageJson},entryPath:${entryJson},files:${filesJson}};
const source=document.getElementById('source');
source.value=${sourceJson};
const stdin=document.getElementById('stdin'),output=document.getElementById('output'),status=document.getElementById('status'),button=document.getElementById('run');
let worker=null,timer=null,busy=false;
function createWorker(){
 if(worker)return;
 worker=new Worker('/toolchain/cpp-engine/clang-worker.mjs',{type:'module'});
 worker.onmessage=event=>{
  const data=event.data||{};
  if(data.type==='status')status.textContent=data.status==='loading'?'Loading local Clang runtime…':data.status==='compiling'?'Compiling on this device…':data.status==='running'?'Running locally…':data.status;
  if(data.type==='output')output.textContent+=data.text||'';
  if(data.type==='progress'&&data.total)status.textContent='Loading compiler '+Math.round(data.done*100/data.total)+'%';
  if(data.type==='done'){clearTimeout(timer);busy=false;button.disabled=false;status.textContent='Finished locally · exit code '+data.exitCode;}
 };
 worker.onerror=event=>{clearTimeout(timer);busy=false;button.disabled=false;status.textContent='Compiler error';output.textContent+='\\n'+(event.message||'Worker failed');worker.terminate();worker=null;};
}
button.addEventListener('click',()=>{
 if(busy)return;
 createWorker();busy=true;button.disabled=true;output.textContent='';status.textContent='Preparing local compiler…';
 clearTimeout(timer);
 timer=setTimeout(()=>{if(worker)worker.terminate();worker=null;busy=false;button.disabled=false;status.textContent='Stopped: local compile exceeded 60 seconds.';},60000);
 worker.postMessage({type:'run',language:config.language,entryPath:config.entryPath,files:config.files,code:source.value,stdin:stdin.value});
});
</script></body></html>"""
    }
}
