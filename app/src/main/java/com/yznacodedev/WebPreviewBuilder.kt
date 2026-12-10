package com.yznacodedev

/** Builds a self-contained WebView preview from the current project files. */
object WebPreviewBuilder {
    /**
     * Preview the selected web file in the real project page when an HTML entry exists.
     * Selecting a CSS or JS file applies that in-memory editor content to the page,
     * even when the file is not linked from the HTML yet.
     */
    fun buildProjectPreview(selectedPath: String, files: Map<String, String>): String {
        val selected = normalize(selectedPath)
        val extension = selected.substringAfterLast('.', "").lowercase()
        val htmlEntry = if (extension in setOf("html", "htm")) {
            selected
        } else {
            files.keys
                .filter { it.substringAfterLast('.', "").lowercase() in setOf("html", "htm") }
                .sortedWith(compareBy<String> { if (it.equals("index.html", true)) 0 else 1 }.thenBy { it })
                .firstOrNull()
        } ?: return build(selectedPath, files)

        val source = files[htmlEntry].orEmpty()
        var html = bundleHtml(htmlEntry, source, files)
        if (selected != htmlEntry) {
            when (extension) {
                "css" -> {
                    val alreadyLinked = Regex("""(?is)<link\\b[^>]*href\\s*=\\s*["']([^"']+)["'][^>]*>""")
                        .findAll(source)
                        .any { resolveReference(htmlEntry, it.groupValues[1]) == selected }
                    if (!alreadyLinked) {
                        val style = "<style>\\n" + escapeStyle(files[selected].orEmpty()) + "\\n</style>"
                        html = injectBefore(html, Regex("(?i)</head>"), style)
                    }
                }
                "js", "mjs" -> {
                    val alreadyLinked = Regex("""(?is)<script\\b([^>]*)\\bsrc\\s*=\\s*["']([^"']+)["'][^>]*>\\s*</script>""")
                        .findAll(source)
                        .any { resolveReference(htmlEntry, it.groupValues[2]) == selected }
                    if (!alreadyLinked) {
                        val type = if (extension == "mjs") """ type="module"""" else ""
                        val script = "<script$type>\\n" + escapeScript(files[selected].orEmpty()) + "\\n</script>"
                        html = injectBefore(html, Regex("(?i)</body>"), script)
                    }
                }
            }
        }
        return addConsole(html)
    }

    private fun injectBefore(html: String, closingTag: Regex, content: String): String =
        if (closingTag.containsMatchIn(html)) {
            closingTag.replaceFirst(html, content + closingTag.find(html)!!.value)
        } else {
            html + content
        }

    fun build(entryPath: String, files: Map<String, String>): String {
        val entry = normalize(entryPath)
        val source = files[entry].orEmpty()
        val extension = entry.substringAfterLast('.', "").lowercase()
        val html = when (extension) {
            "css" -> (
                """<!doctype html><html><head><meta name="viewport" content="width=device-width, initial-scale=1"><style>""" +
                    escapeStyle(source) +
                    """</style></head><body><main class="codedev-sample"><h1>CSS preview</h1><p>This page is styled by the current stylesheet.</p><button>Example button</button></main></body></html>"""
                )
            "js", "mjs" -> javascriptPage(source)
            "html", "htm" -> bundleHtml(entry, source, files)
            else -> """<!doctype html><html><body style="font:14px system-ui;padding:24px"><h2>Preview unavailable</h2><p>Run an HTML, CSS or JavaScript file.</p></body></html>"""
        }
        return addConsole(html)
    }

    private fun bundleHtml(entry: String, source: String, files: Map<String, String>): String {
        val linkPattern = Regex("""(?is)<link\b[^>]*href\s*=\s*["']([^"']+)["'][^>]*>""")
        var html = linkPattern.replace(source) { match ->
            val target = resolveReference(entry, match.groupValues[1])
            val css = target?.let(files::get)
            if (target != null && target.substringAfterLast('.', "").equals("css", true) && css != null) {
                "<style>\n" + escapeStyle(css) + "\n</style>"
            } else match.value
        }

        val scriptPattern = Regex("""(?is)<script\b([^>]*)\bsrc\s*=\s*["']([^"']+)["'][^>]*>\s*</script>""")
        html = scriptPattern.replace(html) { match ->
            val target = resolveReference(entry, match.groupValues[2])
            val script = target?.let(files::get)
            if (target != null && target.substringAfterLast('.', "").lowercase() in setOf("js", "mjs") && script != null) {
                val module = target.endsWith(".mjs", true) ||
                    Regex("""(?i)\btype\s*=\s*["']module["']""").containsMatchIn(match.groupValues[1])
                val type = if (module) """ type="module"""" else ""
                "<script$type>\n" + escapeScript(script) + "\n</script>"
            } else match.value
        }
        return html
    }

    private fun javascriptPage(source: String): String =
        """<!doctype html>
<html><head><meta name="viewport" content="width=device-width, initial-scale=1"><title>JavaScript output</title></head>
<body style="font:14px system-ui;padding:20px;background:#101820;color:#edf4f7">
<h2>JavaScript is running</h2>
<p>Use console.log(), console.warn() or console.error() to write to the console panel.</p>
<script type="module">
""" + escapeScript(source) + """
</script>
</body></html>
"""

    private fun addConsole(html: String): String {
        val monitor = """
            <style>
              #codedev-console{position:fixed;z-index:2147483647;left:8px;right:8px;bottom:8px;
                max-height:30vh;overflow:auto;padding:8px 10px;border:1px solid #46515b;
                border-radius:10px;background:rgba(12,17,23,.94);color:#dce6ed;
                font:11px/1.5 ui-monospace,monospace;white-space:pre-wrap;pointer-events:none}
              #codedev-console:empty{display:none}
            </style>
            <script>
            (function(){
              function panel(){
                var node=document.getElementById("codedev-console");
                if(!node){node=document.createElement("pre");node.id="codedev-console";(document.body||document.documentElement).appendChild(node);}
                return node;
              }
              function write(level,args){
                try{
                  var line=Array.prototype.map.call(args,function(value){
                    if(typeof value==="string")return value;
                    try{return JSON.stringify(value);}catch(_){return String(value);}
                  }).join(" ");
                  var box=panel();box.textContent+=(box.textContent?"\\n":"")+level+": "+line;
                }catch(_){}
              }
              ["log","info","warn","error"].forEach(function(level){
                var original=console[level];
                console[level]=function(){write(level,arguments);if(original)original.apply(console,arguments);};
              });
              window.addEventListener("error",function(event){write("error",[event.message+" (line "+event.lineno+")"]);});
              window.addEventListener("unhandledrejection",function(event){write("error",[event.reason]);});
            })();
            </script>
        """.trimIndent()
        val headClose = Regex("(?i)</head>")
        return if (headClose.containsMatchIn(html)) headClose.replaceFirst(html, monitor + "</head>") else monitor + html
    }

    private fun resolveReference(entry: String, reference: String): String? {
        if (reference.startsWith("data:", true) || reference.startsWith("http://", true) ||
            reference.startsWith("https://", true) || reference.startsWith("//")
        ) return null
        val base = entry.substringBeforeLast('/', "")
        return runCatching { normalize(if (base.isEmpty()) reference else "$base/$reference") }.getOrNull()
    }

    private fun normalize(path: String): String {
        val parts = mutableListOf<String>()
        path.replace('\\', '/').split('/').forEach { part ->
            when (part) {
                "", "." -> Unit
                ".." -> if (parts.isNotEmpty()) parts.removeAt(parts.lastIndex) else return ""
                else -> parts += part
            }
        }
        return parts.joinToString("/")
    }

    private fun escapeStyle(source: String): String = source.replace(Regex("(?i)</style"), "<\\/style")
    private fun escapeScript(source: String): String = source.replace(Regex("(?i)</script"), "<\\/script")
}
