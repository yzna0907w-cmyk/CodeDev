package com.yznacodedev

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.rules.TemporaryFolder

class WorkspaceStoreTest {
    @Test
    fun writesReadsAndListsProjectFiles() {
        val folder = TemporaryFolder()
        folder.create()
        val store = WorkspaceStore(File(folder.root, "workspace"))
        store.write("src/main.kt", "fun main() = Unit")
        assertEquals("fun main() = Unit", store.read("src/main.kt"))
        assertEquals(listOf("src/main.kt"), store.listFiles())
    }

    @Test
    fun rejectsPathsOutsideWorkspace() {
        val folder = TemporaryFolder()
        folder.create()
        val store = WorkspaceStore(File(folder.root, "workspace"))
        val failure = runCatching { store.write("../outside.txt", "no") }.exceptionOrNull()
        assertTrue(failure is IllegalArgumentException)
        assertTrue(!File(folder.root, "outside.txt").exists())
    }

    @Test
    fun starterProjectContainsSeparateWebFiles() {
        val folder = TemporaryFolder()
        folder.create()
        val store = WorkspaceStore(File(folder.root, "workspace"))
        store.createStarterProject()
        assertEquals(setOf("index.html", "script.js", "style.css"), store.listFiles().toSet())
        assertTrue(store.read("index.html").contains("style.css"))
    }

    @Test
    fun readsBinaryProjectAssetsWithoutChangingTheirBytes() {
        val folder = TemporaryFolder()
        folder.create()
        val store = WorkspaceStore(File(folder.root, "workspace"))
        val expected = byteArrayOf(0, 1, 2, 3, -1)
        store.writeBytes("assets/pixel.bin", expected)
        assertTrue(store.readBytes("assets/pixel.bin").contentEquals(expected))
    }
}
