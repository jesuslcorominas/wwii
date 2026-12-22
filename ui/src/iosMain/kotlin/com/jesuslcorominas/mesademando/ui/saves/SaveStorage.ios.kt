package com.jesuslcorominas.mesademando.ui.saves

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSString
import platform.Foundation.NSURL
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.NSUserDomainMask
import platform.Foundation.create
import platform.Foundation.stringWithContentsOfFile
import platform.Foundation.writeToFile

/**
 * Saved games of the iOS app, as files in `Application Support/saves` of its container. `writeToFile` with
 * `atomically` writes to a temporary file and renames it, so an entry is never left half written.
 */
@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
private class FileSaveStorage : SaveStorage {
    private val files = NSFileManager.defaultManager

    private val dir: String? by lazy {
        val base = files.URLsForDirectory(NSApplicationSupportDirectory, NSUserDomainMask).firstOrNull() as? NSURL
        base?.path?.let { "$it/saves" }
    }

    override fun names(): StorageResult<List<String>> =
        storageCall {
            val path = requireDir()
            if (!files.fileExistsAtPath(path)) return@storageCall emptyList()
            files
                .contentsOfDirectoryAtPath(path, null)
                .orEmpty()
                .filterIsInstance<String>()
                .filter { !it.startsWith(".") }
        }

    override fun read(name: String): StorageResult<String?> =
        storageCall {
            val path = pathOf(name)
            if (!files.fileExistsAtPath(path)) {
                null
            } else {
                NSString.stringWithContentsOfFile(path, NSUTF8StringEncoding, null)
                    ?: throw IllegalStateException("Cannot read $name")
            }
        }

    override fun write(
        name: String,
        text: String,
    ): StorageResult<Unit> =
        storageCall {
            val path = pathOf(name)
            if (!files.fileExistsAtPath(requireDir())) {
                check(files.createDirectoryAtPath(requireDir(), true, null, null)) { "Cannot create the saves folder" }
            }
            check(NSString.create(string = text).writeToFile(path, true, NSUTF8StringEncoding, null)) {
                "Cannot write $name"
            }
        }

    override fun delete(name: String): StorageResult<Unit> =
        storageCall {
            val path = pathOf(name)
            if (files.fileExistsAtPath(path)) check(files.removeItemAtPath(path, null)) { "Cannot delete $name" }
        }

    private fun requireDir(): String = checkNotNull(dir) { "No Application Support folder" }

    private fun pathOf(name: String): String {
        require(name.isNotEmpty() && !name.startsWith(".") && '/' !in name) { "Invalid entry name" }
        return "${requireDir()}/$name"
    }
}

@Composable
internal actual fun rememberSaveStorage(): SaveStorage = remember { FileSaveStorage() }
