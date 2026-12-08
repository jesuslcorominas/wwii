package com.jesuslcorominas.wwii.ui.saves

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import java.io.File
import java.io.IOException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * Saved games of the desktop app go to the data folder of the user: `~/Library/Application Support/wwii`
 * on macOS, `%APPDATA%\wwii` on Windows and `$XDG_DATA_HOME/wwii` (or `~/.local/share/wwii`) elsewhere.
 */
internal fun desktopSavesDir(): File {
    val home = File(System.getProperty("user.home"))
    val os = System.getProperty("os.name").orEmpty().lowercase()
    val base =
        when {
            "mac" in os -> File(home, "Library/Application Support")
            "win" in os -> System.getenv("APPDATA")?.let(::File) ?: File(home, "AppData/Roaming")
            else ->
                System.getenv("XDG_DATA_HOME")?.takeIf { it.isNotBlank() }?.let(::File)
                    ?: File(home, ".local/share")
        }
    return File(base, "wwii/saves")
}

@Composable
internal actual fun rememberSaveStorage(): SaveStorage = remember { FileSaveStorage(desktopSavesDir()) }

/**
 * A [SaveStorage] of files in [dir], created when first written. Each write goes to a temporary file that is
 * then renamed over the entry, so an entry is either the old text or the new one, never half of each.
 * Names are plain file names: anything with a path separator or starting with a dot is refused. A write that
 * fails is [StorageResult.Failed.full] when the free space of the folder ([usableSpace], `File.usableSpace`)
 * cannot hold the text: the message of the error depends on the system and its language, the space does not.
 */
class FileSaveStorage(
    private val dir: File,
    private val usableSpace: (File) -> Long = File::getUsableSpace,
) : SaveStorage {
    override fun names(): StorageResult<List<String>> =
        storageCall {
            dir
                .listFiles()
                .orEmpty()
                .filter { it.isFile && !it.name.startsWith(".") && !it.name.endsWith(TEMPORARY) }
                .map { it.name }
        }

    override fun read(name: String): StorageResult<String?> =
        storageCall { file(name).takeIf { it.isFile }?.readText() }

    override fun write(
        name: String,
        text: String,
    ): StorageResult<Unit> =
        when (val written = writeFile(name, text)) {
            is StorageResult.Ok -> written
            is StorageResult.Failed -> if (!written.full && noRoomFor(text)) written.copy(full = true) else written
        }

    private fun writeFile(
        name: String,
        text: String,
    ): StorageResult<Unit> =
        storageCall {
            val target = file(name)
            if (!dir.isDirectory && !dir.mkdirs()) throw IOException("Cannot create $dir")
            val temporary = File(dir, name + TEMPORARY)
            temporary.writeText(text)
            try {
                Files.move(
                    temporary.toPath(),
                    target.toPath(),
                    StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE,
                )
            } catch (e: AtomicMoveNotSupportedException) {
                Files.move(temporary.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
            } finally {
                temporary.delete()
            }
        }

    override fun delete(name: String): StorageResult<Unit> =
        storageCall {
            val target = file(name)
            if (target.exists() && !target.delete()) throw IOException("Cannot delete $target")
        }

    // The free space of the folder, or of its first parent that exists when it is not created yet.
    private fun noRoomFor(text: String): Boolean {
        val existing = generateSequence(dir) { it.parentFile }.firstOrNull { it.exists() } ?: return false
        return usableSpace(existing) < text.encodeToByteArray().size
    }

    private fun file(name: String): File {
        require(name.isNotEmpty() && !name.startsWith(".") && name.none { it == '/' || it == '\\' }) {
            "Invalid entry name"
        }
        return File(dir, name)
    }

    private companion object {
        const val TEMPORARY = ".tmp"
    }
}
