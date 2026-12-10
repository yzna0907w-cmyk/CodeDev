package com.yznacodedev

import org.junit.Assert.assertTrue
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
}
