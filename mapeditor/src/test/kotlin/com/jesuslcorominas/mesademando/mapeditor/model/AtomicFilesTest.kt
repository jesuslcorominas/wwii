package com.jesuslcorominas.mesademando.mapeditor.model

import org.junit.Assume.assumeTrue
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.attribute.PosixFileAttributeView
import java.nio.file.attribute.PosixFilePermissions
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class AtomicFilesTest {
    private val dir: File = createTempDirectory("mapeditor").toFile()

    private fun names(): Set<String> = dir.list()!!.toSet()

    /** Skips the test where the file system of [dir] has no POSIX permissions to keep (NTFS, say). */
    private fun assumePosixPermissions() {
        val view = Files.getFileAttributeView(dir.toPath(), PosixFileAttributeView::class.java)
        assumeTrue("the file system has no POSIX permissions", view != null)
    }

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

    @Test
    fun theNewFileKeepsThePermissionsOfTheOldOne() {
        assumePosixPermissions()
        val target = File(dir, "map.json").apply { writeText("old") }
        // Executable, which no umask gives to a new file: losing the permissions cannot go unnoticed.
        val perms = PosixFilePermissions.fromString("rwxr--r--")
        Files.setPosixFilePermissions(target.toPath(), perms)
        AtomicFiles.writeText(target, "new")
        assertEquals(perms, Files.getPosixFilePermissions(target.toPath()))
    }

    @Test
    fun aSymbolicLinkIsFollowed() {
        val real = File(dir, "real.json").apply { writeText("old") }
        val link = File(dir, "link.json")
        Files.createSymbolicLink(link.toPath(), real.toPath())
        AtomicFiles.writeText(link, "new")
        assertTrue(Files.isSymbolicLink(link.toPath()))
        assertEquals("new", real.readText())
        assertEquals(setOf("real.json", "link.json"), names())
    }

    @Test
    fun aNewFileGetsTheUsualPermissionsNotOwnerOnly() {
        assumePosixPermissions()
        val usual = File(dir, "usual.txt").apply { createNewFile() }
        val target = File(dir, "map.json")
        AtomicFiles.writeText(target, "new")
        assertEquals(
            Files.getPosixFilePermissions(usual.toPath()),
            Files.getPosixFilePermissions(target.toPath()),
        )
    }
}
