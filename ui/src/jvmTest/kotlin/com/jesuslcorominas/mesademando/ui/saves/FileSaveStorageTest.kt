package com.jesuslcorominas.mesademando.ui.saves

import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FileSaveStorageTest {
    private val root: File = Files.createTempDirectory("wwii-saves").toFile()
    private val dir = File(root, "saves")
    private val storage = FileSaveStorage(dir)

    @AfterTest
    fun cleanUp() {
        root.walkBottomUp().forEach { it.setWritable(true) }
        root.deleteRecursively()
    }

    @Test
    fun anEmptyStorageHasNoEntries() {
        assertEquals(StorageResult.Ok(emptyList()), storage.names())
        assertEquals(StorageResult.Ok(null), storage.read("a.save"))
    }

    @Test
    fun writesReadsReplacesAndDeletes() {
        assertIs<StorageResult.Ok<Unit>>(storage.write("a.save", "first"))
        assertIs<StorageResult.Ok<Unit>>(storage.write("b.save", "other"))
        assertIs<StorageResult.Ok<Unit>>(storage.write("a.save", "second"))

        assertEquals(StorageResult.Ok("second"), storage.read("a.save"))
        assertEquals(setOf("a.save", "b.save"), (storage.names() as StorageResult.Ok).value.toSet())

        assertIs<StorageResult.Ok<Unit>>(storage.delete("a.save"))
        assertIs<StorageResult.Ok<Unit>>(storage.delete("a.save"))
        assertEquals(StorageResult.Ok(listOf("b.save")), storage.names())
    }

    @Test
    fun leavesNoTemporaryFileBehind() {
        storage.write("a.save", "text")

        assertEquals(listOf("a.save"), dir.list()!!.toList())
    }

    @Test
    fun temporaryAndHiddenFilesAreNotEntries() {
        dir.mkdirs()
        File(dir, "a.save.tmp").writeText("half")
        File(dir, ".DS_Store").writeText("")

        assertEquals(StorageResult.Ok(emptyList()), storage.names())
    }

    @Test
    fun namesWithPathsAreRefused() {
        for (name in listOf("../x.save", "a/b.save", ".hidden", "")) {
            assertIs<StorageResult.Failed>(storage.write(name, "text"), name)
            assertIs<StorageResult.Failed>(storage.read(name), name)
        }
        assertTrue(!File(root, "x.save").exists())
    }

    @Test
    fun aFailedWriteIsAResultNotAnException() {
        dir.mkdirs()
        dir.setWritable(false)

        assertIs<StorageResult.Failed>(storage.write("a.save", "text"))
        assertNull((storage.read("a.save") as StorageResult.Ok).value)
    }

    @Test
    fun aFailedWriteWithoutRoomForTheTextIsFullWhateverTheMessage() {
        dir.mkdirs()
        dir.setWritable(false)
        val noRoom = FileSaveStorage(dir, usableSpace = { 3 })

        val failed = assertIs<StorageResult.Failed>(noRoom.write("a.save", "text"))
        assertTrue(failed.full)
    }

    @Test
    fun aFailedWriteWithRoomIsNotFull() {
        dir.mkdirs()
        dir.setWritable(false)
        val room = FileSaveStorage(dir, usableSpace = { Long.MAX_VALUE })

        assertFalse(assertIs<StorageResult.Failed>(room.write("a.save", "text")).full)
    }

    @Test
    fun aFailedWriteWithNoFreeSpaceAtAllIsFull() {
        dir.mkdirs()
        dir.setWritable(false)
        val empty = FileSaveStorage(dir, usableSpace = { 0 })

        assertTrue(assertIs<StorageResult.Failed>(empty.write("a.save", "text")).full)
    }

    @Test
    fun aFailedWriteIsNotFullWhenTheFreeSpaceCannotBeRead() {
        dir.mkdirs()
        dir.setWritable(false)
        val unknown = FileSaveStorage(dir, usableSpace = { null })

        assertFalse(assertIs<StorageResult.Failed>(unknown.write("a.save", "text")).full)
    }

    @Test
    fun theFreeSpaceIsReadFromTheFirstFolderThatExists() {
        val read = mutableListOf<File>()
        root.setWritable(false)
        FileSaveStorage(dir, usableSpace = {
            read += it
            0
        }).write("a.save", "text")

        assertEquals(listOf(root), read)
    }

    @Test
    fun aMissingFolderThatCannotBeCreatedFailsToWrite() {
        root.setWritable(false)

        assertIs<StorageResult.Failed>(storage.write("a.save", "text"))
    }
}
