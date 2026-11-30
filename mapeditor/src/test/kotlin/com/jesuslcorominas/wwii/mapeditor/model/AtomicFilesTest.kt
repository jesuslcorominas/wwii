package com.jesuslcorominas.wwii.mapeditor.model

import java.io.File
import java.io.IOException
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class AtomicFilesTest {
    private val dir: File = createTempDirectory("mapeditor").toFile()

    private fun names(): Set<String> = dir.list()!!.toSet()

    @Test
    fun writingReplacesTheFileAndLeavesNoTemporaryFile() {
        val target = File(dir, "map.json").apply { writeText("old text, longer than the new one") }
        AtomicFiles.writeText(target, "new")
        assertEquals("new", target.readText())
        assertEquals(setOf("map.json"), names())
    }

    @Test
    fun writingCreatesAMissingFile() {
        val target = File(dir, "map.json")
        AtomicFiles.writeText(target, "ñandú\n")
        assertEquals("ñandú\n", target.readText())
        assertEquals(setOf("map.json"), names())
    }

    @Test
    fun aFailedReplacementLeavesTheTargetAsItWasAndNoTemporaryFile() {
        // A directory with something in it cannot be replaced by a file.
        val target = File(dir, "map.json").apply { mkdir() }
        File(target, "keep.txt").writeText("kept")
        assertFailsWith<IOException> { AtomicFiles.writeText(target, "new") }
        assertTrue(target.isDirectory)
        assertEquals("kept", File(target, "keep.txt").readText())
        assertEquals(setOf("map.json"), names())
    }

    @Test
    fun aMissingDirectoryFailsWithAnIoException() {
        assertFailsWith<IOException> { AtomicFiles.writeText(File(dir, "missing/map.json"), "new") }
        assertEquals(emptySet(), names())
    }
}
