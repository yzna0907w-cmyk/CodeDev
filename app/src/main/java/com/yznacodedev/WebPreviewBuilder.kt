package com.yznacodedev

/** Builds a self-contained WebView preview from the current project files. */
object WebPreviewBuilder {
    fun previewBasePath(selectedPath: String, files: Map<String, String>): String {
        val selected = normalize(selectedPath)
        val extension = selected.substringAfterLast('.', "").lowercase()
        val htmlEntry = if (extension in setOf("html", "htm")) selected else files.keys
            .filter { it.substringAfterLast('.', "").lowercase() in setOf("html", "htm") }
            .sortedWith(compareBy<String> { if (it.equals("index.html", true)) 0 else 1 }.thenBy { it })
            .firstOrNull() ?: selected
        val directory = htmlEntry.substringBeforeLast('/', "")
        return if (directory.isBlank()) "" else "$directory/"
    }

    fun buildProjectPreview(selectedPath: String, files: Map<String, String>): String {
        val selected = normalize(selectedPath)
        val extension = selected.substringAfterLast('.', "").lowercase()
        val htmlEntry = if (extension in setOf("html", "htm")) selected else files.keys
            .filter { it.substringAfterLast('.', "").lowercase() in setOf("html", "htm") }
            .sortedWith(compareBy<String> { if (it.equals("index.html", true)) 0 else 1 }.thenBy { it })
            .firstOrNull() ?: return build(selectedPath, files)

        val source = files[htmlEntry].orEmpty()
        var html = bundleHtml(htmlEntry, source, files)
        if (selected != htmlEntry) {
            when (extension) {
                "css" -> {
                    val linked = Regex("""(?is)<link\b[^>]*href\s*=\s*["']([^"']+)["'][^>]*>""")
                        .findAll(source).any { resolveReference(htmlEntry, it.groupValues[1]) == selected }
                    if (!linked) html = injectBefore(html, Regex("(?i)</head>"),
                        "<style>\n" + escapeStyle(rewriteCssAssetUrls(selected, files[selected].orEmpty())) + "\n</style>")
                }
                "js", "mjs", "ts", "tsx", "jsx" -> {
                    val linked = Regex("""(?is)<script\b([^>]*)\bsrc\s*=\s*["']([^"']+)["'][^>]*>\s*</script>""")
                        .findAll(source).any { resolveReference(htmlEntry, it.groupValues[2]) == selected }
                    if (!linked) {
                        val script = when (extension) {
                            "ts", "tsx" -> files["vendor/typescript-5.7.3.js"]?.let {
                                typescriptScript(files[selected].orEmpty(), it, files, extension == "tsx")
                            } ?: "<pre>Install TypeScript Compiler from Languages & libraries to preview .ts/.tsx.</pre>"
                            "jsx" -> babelScript(files[selected].orEmpty(), files)
                            else -> {
                                val type = if (extension == "mjs") """ type="module"""" else ""
                                "<script$type>\n" + escapeScript(files[selected].orEmpty()) + "\n</script>"
                            }
                        }
                        html = injectBefore(html, Regex("(?i)</body>"), script)
                    }
                }
            }
        }
        return addConsole(html)
    }

    private fun injectBefore(html: String, closingTag: Regex, content: String): String {
        val match = closingTag.find(html) ?: return html + content
        return html.replaceRange(match.range.first, match.range.first, content)
    }

    fun build(entryPath: String, files: Map<String, String>): String {
        val entry = normalize(entryPath)
        val source = files[entry].orEmpty()
        val extension = entry.substringAfterLast('.', "").lowercase()
        val html = when (extension) {
            "css" -> """<!doctype html><html><head><meta name="viewport" content="width=device-width, initial-scale=1"><style>""" +
                escapeStyle(source) + """</style></head><body><main class="codedev-sample"><h1>CSS preview</h1><p>This page is styled by the current stylesheet.</p><button>Example button</button></main></body></html>"""
            "js", "mjs" -> javascriptPage(source)
            "ts", "tsx" -> {
                val runtime = files["vendor/typescript-5.7.3.js"]
                if (runtime == null) missingRuntimePage("TypeScript Compiler", ".ts/.tsx")
                else typescriptPage(source, runtime, files, extension == "tsx")
            }
            "jsx" -> babelPage(source, files)
            "html", "htm" -> bundleHtml(entry, source, files)
            else -> """<!doctype html><html><body style="font:14px system-ui;padding:24px"><h2>Preview unavailable</h2><p>Run an HTML, CSS, JavaScript, TypeScript or JSX file.</p></body></html>"""
        }
        return addConsole(html)
    }

    private fun bundleHtml(entry: String, source: String, files: Map<String, String>): String {
        val linkPattern = Regex("""(?is)<link\b[^>]*href\s*=\s*["']([^"']+)["'][^>]*>""")
        var html = linkPattern.replace(source) { match ->
            val target = resolveReference(entry, match.groupValues[1])
            val css = target?.let(files::get)
            if (target != null && target.substringAfterLast('.', "").equals("css", true) && css != null)
                "<style>\n" + escapeStyle(rewriteCssAssetUrls(target, css)) + "\n</style>"
            else match.value
        }

        val scriptPattern = Regex("""(?is)<script\b([^>]*)\bsrc\s*=\s*["']([^"']+)["'][^>]*>\s*</script>""")
        html = scriptPattern.replace(html) { match ->
            val target = resolveReference(entry, match.groupValues[2])
            val script = target?.let(files::get)
            val extension = target?.substringAfterLast('.', "")?.lowercase()
            when {
                target == null || script == null -> match.value
                extension == "js" || extension == "mjs" -> {
                    val module = target.endsWith(".mjs", true) ||
                        Regex("""(?i)\btype\s*=\s*["']module["']""").containsMatchIn(match.groupValues[1])
                    val type = if (module) """ type="module"""" else ""
                    "<script$type>\n" + escapeScript(script) + "\n</script>"
                }
                extension == "ts" || extension == "tsx" -> {
                    val runtime = files["vendor/typescript-5.7.3.js"]
                    if (runtime == null) "<pre>Install TypeScript Compiler to run " + target.substringAfterLast('/') + "</pre>"
                    else typescriptScript(script, runtime, files, extension == "tsx")
                }
                extension == "jsx" -> babelScript(script, files)
                else -> match.value
            }
        }
        return html
    }

    private fun typescriptPage(source: String, runtime: String, files: Map<String, String>, jsx: Boolean): String =
        """<!doctype html><html><head><meta name="viewport" content="width=device-width, initial-scale=1"><title>TypeScript preview</title></head>
<body style="font:14px system-ui;padding:20px;background:#101820;color:#edf4f7"><h2>TypeScript preview</h2><div id="root"></div>""" +
            typescriptScript(source, runtime, files, jsx) + "</body></html>"

    private fun typescriptScript(source: String, runtime: String, files: Map<String, String>, jsx: Boolean): String {
        val react = if (jsx) {
            val reactRuntime = files["vendor/react-18.3.1.production.min.js"]
            val domRuntime = files["vendor/react-dom-18.3.1.production.min.js"]
            if (reactRuntime == null || domRuntime == null)
                return "<pre>Install React + ReactDOM to preview TSX/React components.</pre>"
            "<script>\n" + escapeScript(reactRuntime) + "\n</script>\n<script>\n" +
                escapeScript(domRuntime) + "\n</script>"
        } else ""
        val bootstrap = """
(function(){
  var source = SOURCE_LITERAL;
  var output = ts.transpile(source, {
    target: ts.ScriptTarget.ES2020,
    module: ts.ModuleKind.CommonJS,
    jsx: ts.JsxEmit.React,
    esModuleInterop: true
  });
  var module = { exports: {} };
  var exports = module.exports;
  var require = function(name) {
    if (name === "react") return window.React;
    if (name === "react-dom") return window.ReactDOM;
    if (name === "react-dom/client") return { createRoot: window.ReactDOM.createRoot.bind(window.ReactDOM) };
    throw new Error("Module not available in this preview: " + name);
  };
  new Function("exports", "require", "module", output)(exports, require, module);
})();
""".replace("SOURCE_LITERAL", quoteJavaScript(source))
        return "<script>\n" + escapeScript(runtime) + "\n</script>\n" + react +
            "\n<script>\n" + bootstrap + "\n</script>"
    }

    private fun babelPage(source: String, files: Map<String, String>): String =
        """<!doctype html><html><head><meta name="viewport" content="width=device-width, initial-scale=1"><title>React / JSX preview</title></head>
<body style="font:14px system-ui;padding:20px;background:#101820;color:#edf4f7"><h2>React / JSX preview</h2><div id="root"></div>""" +
            babelScript(source, files) + "</body></html>"

    private fun babelScript(source: String, files: Map<String, String>): String {
        val babel = files["vendor/babel-7.26.4.min.js"]
            ?: return "<pre>Install Babel Standalone from Languages & libraries to preview .jsx files.</pre>"
        val react = files["vendor/react-18.3.1.production.min.js"]
        val dom = files["vendor/react-dom-18.3.1.production.min.js"]
        if (react == null || dom == null) return "<pre>Install React + ReactDOM to preview .jsx files.</pre>"
        val bootstrap = """
(function(){
  var source = SOURCE_LITERAL;
  var output = Babel.transform(source, { presets: ["env", "react"] }).code;
  var module = { exports: {} };
  var exports = module.exports;
  var require = function(name) {
    if (name === "react") return window.React;
    if (name === "react-dom") return window.ReactDOM;
    if (name === "react-dom/client") return { createRoot: window.ReactDOM.createRoot.bind(window.ReactDOM) };
    throw new Error("Module not available in this preview: " + name);
  };
  new Function("exports", "require", "module", output)(exports, require, module);
})();
""".replace("SOURCE_LITERAL", quoteJavaScript(source))
        return "<script>\n" + escapeScript(react) + "\n</script>\n<script>\n" +
            escapeScript(dom) + "\n</script>\n<script>\n" + escapeScript(babel) +
            "\n</script>\n<script>\n" + bootstrap + "\n</script>"
    }

    private fun missingRuntimePage(name: String, extension: String): String =
        """<!doctype html><html><body style="font:14px system-ui;padding:24px"><h2>""" + name +
            " not installed</h2><p>Install " + name + " from Languages & libraries, then preview " +
            extension + " files again.</p></body></html>"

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
                  var box=panel();box.textContent+=(box.textContent?"\n":"")+level+": "+line;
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

    private fun rewriteCssAssetUrls(cssPath: String, source: String): String {
        val pattern = Regex("""(?i)url\\(\\s*(['"]?)([^)'"]+)\\1\\s*\\)""")
        return pattern.replace(source) { match ->
            val reference = match.groupValues[2].trim()
            val resolved = resolveReference(cssPath, reference)
            if (resolved == null) match.value else """url("/$resolved")"""
        }
    }

    private fun resolveReference(entry: String, reference: String): String? {
        if (reference.startsWith("data:", true) || reference.startsWith("http://", true) ||
            reference.startsWith("https://", true) || reference.startsWith("blob:", true) || reference.startsWith("//")
        ) return null
        val cleanReference = reference.substringBefore('#').substringBefore('?')
        if (cleanReference.isBlank()) return null
        val relative = cleanReference.removePrefix("/")
        val base = if (cleanReference.startsWith("/")) "" else entry.substringBeforeLast('/', "")
        return runCatching { normalize(if (base.isEmpty()) relative else "$base/$relative") }
            .getOrNull()?.takeIf { it.isNotBlank() }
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


    private fun quoteJavaScript(value: String): String = buildString {
        append('"')
        value.forEach { character ->
            when (character) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '<' -> append("\\u003c")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                '\b' -> append("\\b")
                '\u000C' -> append("\\f")
                '\u2028' -> append("\\u2028")
                '\u2029' -> append("\\u2029")
                else -> if (character.code < 0x20) append("\\u%04x".format(character.code)) else append(character)
            }
        }
        append('"')
    }

    private fun escapeStyle(source: String): String = source.replace(Regex("(?i)</style"), "<\\/style")
    private fun escapeScript(source: String): String = source.replace(Regex("(?i)</script"), "<\\/script")
}
