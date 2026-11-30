package com.jesuslcorominas.wwii.mapeditor.model

import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import java.nio.file.StandardOpenOption

/**
 * Writes files so that a failure half way (a full disk, say) never leaves the old file truncated:
 * the text goes to a temporary file in the same directory, which then replaces the target.
 *
 * The temporary file is flushed to disk (`force`) before the replacement, which is an atomic move. If
 * the file system does not support it, it falls back to a plain move with `REPLACE_EXISTING`: still a
 * rename within the same directory, and still only once the new text is complete on disk, but without
 * the guarantee that no reader can see a state in between.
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
        val temp = Files.createTempFile(path.parent, ".${path.fileName}.", ".tmp")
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
        } finally {
            Files.deleteIfExists(temp)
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
