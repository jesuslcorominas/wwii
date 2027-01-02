package com.jesuslcorominas.mesademando.mapeditor.model

import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.FileAlreadyExistsException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import java.nio.file.StandardOpenOption
import java.util.UUID

/**
 * Writes files so that a failure half way (a full disk, say) never leaves the old file truncated:
 * the text goes to a temporary file in the same directory, which then replaces the target.
 *
 * The temporary file is flushed to disk (`force`) before the replacement, which is an atomic move;
 * the directory is flushed after it where the platform allows it. If the file system does not support
 * the atomic move, it falls back to a plain move with `REPLACE_EXISTING`: still a rename within the
 * same directory, and still only once the new text is complete on disk, but without the guarantee that
 * no reader can see a state in between.
 *
 * Saving needs write permission on the directory (for the temporary file), and a read-only file in a
 * writable directory is replaced like any other.
 */
object AtomicFiles {
    /**
     * Replaces [target] with [text] in UTF-8. Throws [IOException] and leaves [target] as it was. A
     * symbolic link is followed (the file it points to is replaced), and the new file keeps the POSIX
     * permissions of the old one.
     */
    fun writeText(
        target: File,
        text: String,
    ) {
        val path = target.toPath().toAbsolutePath().let { if (Files.exists(it)) it.toRealPath() else it }
        val temp = createTemporary(path)
        try {
            FileChannel.open(temp, StandardOpenOption.WRITE).use { channel ->
                val bytes = ByteBuffer.wrap(text.toByteArray(Charsets.UTF_8))
                while (bytes.hasRemaining()) channel.write(bytes)
                channel.force(true)
            }
            copyPermissions(from = path, to = temp)
            try {
                Files.move(temp, path, ATOMIC_MOVE, REPLACE_EXISTING)
            } catch (unsupported: AtomicMoveNotSupportedException) {
                Files.move(temp, path, REPLACE_EXISTING)
            }
            syncDirectory(path.parent)
        } finally {
            Files.deleteIfExists(temp)
        }
    }

    /**
     * A new file next to [target], created like any other file (`createTempFile` would make it owner-only),
     * so a map saved for the first time gets the usual permissions of the user's umask.
     */
    private fun createTemporary(target: Path): Path {
        while (true) {
            val candidate = target.resolveSibling(".${target.fileName}.${UUID.randomUUID()}.tmp")
            try {
                return Files.createFile(candidate)
            } catch (taken: FileAlreadyExistsException) {
                // Another file has that name: try another one.
            }
        }
    }

    /**
     * Flushes the directory entry of the rename, so it survives a power cut. Best effort: some platforms
     * (Windows) cannot open a directory as a channel, and the move is already done.
     */
    private fun syncDirectory(directory: Path) {
        try {
            FileChannel.open(directory, StandardOpenOption.READ).use { it.force(true) }
        } catch (unsupported: IOException) {
            // Nothing else to do: the file is in place, only its durability after a crash is less certain.
        }
    }

    /** Temporary files are created owner-only; the saved file should keep the permissions it had. */
    private fun copyPermissions(
        from: Path,
        to: Path,
    ) {
        if (!Files.exists(from)) return
        try {
            Files.setPosixFilePermissions(to, Files.getPosixFilePermissions(from))
        } catch (notPosix: UnsupportedOperationException) {
            // Not a POSIX file system: the temporary file keeps the defaults of the platform.
        }
    }
}
