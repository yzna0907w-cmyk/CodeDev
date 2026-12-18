package com.yznacodedev

import org.junit.Assert.assertTrue
import org.junit.Assert.assertEquals
import org.junit.Test

class WebPreviewBuilderTest {
    @Test
    fun htmlPreviewInlinesLocalCssAndJavascript() {
        val files = mapOf(
            "index.html" to """<html><head><link rel="stylesheet" href="style.css"><script src="script.js"></script></head><body><h1>Hi</h1></body></html>""",
            "style.css" to "h1 { color: red; }",
            "script.js" to "console.log('ready');"
        )
        val html = WebPreviewBuilder.build("index.html", files)
        assertTrue(html.contains("h1 { color: red; }"))
        assertTrue(html.contains("console.log('ready');"))
        assertTrue(html.contains("codedev-console"))
        assertTrue(!html.contains("src=\"script.js\""))
    }

    @Test
    fun javascriptFilesRunAsModuleInAnOutputPage() {
        val html = WebPreviewBuilder.build("main.js", mapOf("main.js" to "console.log('hello');"))
        assertTrue(html.contains("type=\"module\""))
        assertTrue(html.contains("console.log('hello');"))
        assertTrue(html.contains("JavaScript is running"))
    }
    @Test
    fun typescriptPreviewRequiresAndUsesDownloadedCompiler() {
        val missing = WebPreviewBuilder.build("main.ts", mapOf("main.ts" to "const answer: number = 42;"))
        assertTrue(missing.contains("TypeScript Compiler not installed"))
        val runtime = "var ts = { ScriptTarget: { ES2020: 1 }, ModuleKind: { CommonJS: 1 }, JsxEmit: { React: 1 }, transpile: function(s) { return s; } };"
        val html = WebPreviewBuilder.build("main.ts", mapOf(
            "main.ts" to "const answer: number = 42;",
            "vendor/typescript-5.7.3.js" to runtime
        ))
        assertTrue(html.contains("ts.transpile"))
        assertTrue(html.contains("const answer: number = 42;"))
    }

    @Test
    fun tsxPreviewRequiresReactAndUsesTheLocalCompilerAndReactAssets() {
        val source = "import React from 'react'; const App = () => <h1>Hello</h1>;"
        val runtime = "var ts = { ScriptTarget: { ES2020: 1 }, ModuleKind: { CommonJS: 1 }, JsxEmit: { React: 1 }, transpile: function(s) { return s; } };"
        val missingReact = WebPreviewBuilder.build("App.tsx", mapOf("App.tsx" to source, "vendor/typescript-5.7.3.js" to runtime))
        assertTrue(missingReact.contains("Install React + ReactDOM"))
        val html = WebPreviewBuilder.build("App.tsx", mapOf(
            "App.tsx" to source,
            "vendor/typescript-5.7.3.js" to runtime,
            "vendor/react-18.3.1.production.min.js" to "window.React = {};",
            "vendor/react-dom-18.3.1.production.min.js" to "window.ReactDOM = {};"
        ))
        assertTrue(html.contains("ts.transpile"))
        assertTrue(html.contains("window.React"))
    }

    @Test
    fun jsxPreviewUsesInstalledBabelAndReact() {
        val source = "const App = () => <h1>Hello</h1>;"
        val missing = WebPreviewBuilder.build("App.jsx", mapOf("App.jsx" to source))
        assertTrue(missing.contains("Install Babel Standalone"))
        val html = WebPreviewBuilder.build("App.jsx", mapOf(
            "App.jsx" to source,
            "vendor/babel-7.26.4.min.js" to "window.Babel = {};",
            "vendor/react-18.3.1.production.min.js" to "window.React = {};",
            "vendor/react-dom-18.3.1.production.min.js" to "window.ReactDOM = {};"
        ))
        assertTrue(html.contains("Babel.transform"))
        assertTrue(html.contains("React / JSX preview"))
    }

    @Test
    fun typescriptSourceIsSafelyQuotedInsideThePreviewScript() {
        val runtime = "var ts = { ScriptTarget: { ES2020: 1 }, ModuleKind: { CommonJS: 1 }, JsxEmit: { React: 1 }, transpile: function(s) { return s; } };"
        val source = """const html = "</script><script>alert(1)</script>";"""
        val html = WebPreviewBuilder.build("main.ts", mapOf(
            "main.ts" to source,
            "vendor/typescript-5.7.3.js" to runtime
        ))
        assertTrue(html.contains("\\u003c/script>"))
        assertTrue(!html.contains("var source = " + "\"" + source + "\";"))
    }


    @Test
    fun previewResolvesRootRelativeAndCacheBustedLocalAssets() {
        val html = WebPreviewBuilder.build("src/index.html", mapOf(
            "src/index.html" to """<html><head><link rel="stylesheet" href="/assets/site.css?v=3"></head><body><script src="/scripts/app.js?v=9"></script></body></html>""",
            "assets/site.css" to "body { color: purple; }",
            "scripts/app.js" to "console.log('loaded once');"
        ))
        assertTrue(html.contains("body { color: purple; }"))
        assertTrue(html.contains("console.log('loaded once');"))
        assertTrue(!html.contains("src=\"/scripts/app.js?v=9\""))
    }

    @Test
    fun previewResolvesNestedRelativeAssetsFromHtmlDirectory() {
        val html = WebPreviewBuilder.build("src/pages/index.html", mapOf(
            "src/pages/index.html" to """<html><head><link rel="stylesheet" href="../styles/site.css"></head><body><script src="../scripts/app.js"></script></body></html>""",
            "src/styles/site.css" to "main { display: grid; }",
            "src/scripts/app.js" to "console.log('nested');"
        ))
        assertTrue(html.contains("main { display: grid; }"))
        assertTrue(html.contains("console.log('nested');"))
    }

    @Test
    fun previewBasePathUsesHtmlDocumentDirectory() {
        assertEquals("src/pages/", WebPreviewBuilder.previewBasePath("src/pages/index.html", mapOf(
            "src/pages/index.html" to "<html></html>",
            "src/scripts/app.js" to "console.log('x')"
        )))
    }

    @Test
    fun previewBasePathUsesSelectedScriptDirectoryWithoutHtml() {
        assertEquals("src/scripts/", WebPreviewBuilder.previewBasePath("src/scripts/app.js", mapOf(
            "src/scripts/app.js" to "console.log('x')"
        )))
    }

    @Test
    fun bundledCssRebasesLocalImagesRelativeToStylesheet() {
        val html = WebPreviewBuilder.build("src/pages/index.html", mapOf(
            "src/pages/index.html" to """<html><head><link rel="stylesheet" href="../styles/site.css"></head><body></body></html>""",
            "src/styles/site.css" to """body { background-image: url("../images/background.png"); }"""
        ))
        assertTrue(html.contains("""url("/src/images/background.png")"""))
    }
}
