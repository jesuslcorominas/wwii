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
        blockTemporaryFile()

        assertIs<StorageResult.Failed>(storage.write("a.save", "text"))
        assertNull((storage.read("a.save") as StorageResult.Ok).value)
    }

    @Test
    fun aFailedWriteWithoutRoomForTheTextIsFullWhateverTheMessage() {
        blockTemporaryFile()
        val noRoom = FileSaveStorage(dir, usableSpace = { 3 })

        val failed = assertIs<StorageResult.Failed>(noRoom.write("a.save", "text"))
        assertTrue(failed.full)
    }

    @Test
    fun aFailedWriteWithRoomIsNotFull() {
        blockTemporaryFile()
        val room = FileSaveStorage(dir, usableSpace = { Long.MAX_VALUE })

        assertFalse(assertIs<StorageResult.Failed>(room.write("a.save", "text")).full)
    }

    @Test
    fun aFailedWriteWithNoFreeSpaceAtAllIsFull() {
        blockTemporaryFile()
        val empty = FileSaveStorage(dir, usableSpace = { 0 })

        assertTrue(assertIs<StorageResult.Failed>(empty.write("a.save", "text")).full)
    }

    @Test
    fun aFailedWriteIsNotFullWhenTheFreeSpaceCannotBeRead() {
        blockTemporaryFile()
        val unknown = FileSaveStorage(dir, usableSpace = { null })

        assertFalse(assertIs<StorageResult.Failed>(unknown.write("a.save", "text")).full)
    }

    @Test
    fun theFreeSpaceIsReadFromTheFirstFolderThatExists() {
        val read = mutableListOf<File>()
        FileSaveStorage(folderThatCannotBeCreated(), usableSpace = {
            read += it
            0
        }).write("a.save", "text")

        assertEquals(listOf(root), read)
    }

    @Test
    fun aMissingFolderThatCannotBeCreatedFailsToWrite() {
        val missing = FileSaveStorage(folderThatCannotBeCreated())

        assertIs<StorageResult.Failed>(missing.write("a.save", "text"))
    }

    // The writes are made to fail without permissions: on Windows a read-only folder still takes new files.

    /** Makes the writes of "a.save" fail in a folder that exists: a folder takes the place of its temporary file. */
    private fun blockTemporaryFile() {
        val temporary = File(dir, "a.save.tmp")

        assertTrue(temporary.mkdirs(), "the folder in the way was not created")
    }

    /** A folder that is missing and cannot be created: its name is longer than file systems allow (255). */
    private fun folderThatCannotBeCreated(): File {
        val folder = File(root, "x".repeat(300))

        assertFalse(folder.mkdir(), "the folder was created")
        assertFalse(folder.exists(), "the folder exists")
        return folder
    }
}
