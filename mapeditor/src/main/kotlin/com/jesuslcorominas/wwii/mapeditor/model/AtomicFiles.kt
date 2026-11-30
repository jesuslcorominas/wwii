package com.jesuslcorominas.wwii.mapeditor.model

import java.io.File
import java.io.IOException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING

/**
 * Writes files so that a failure half way (a full disk, say) never leaves the old file truncated:
 * the text goes to a temporary file in the same directory, which then replaces the target.
 *
 * The replacement is an atomic move. If the file system does not support it, it falls back to a
 * plain move with `REPLACE_EXISTING`: still a rename within the same directory, and still only once
 * the new text is complete on disk, but without the guarantee that no reader can see a state in between.
 */
object AtomicFiles {
    /** Replaces [target] with [text] in UTF-8. Throws [IOException] and leaves [target] as it was. */
    fun writeText(
        target: File,
        text: String,
    ) {
        val path = target.toPath().toAbsolutePath()
        val temp = Files.createTempFile(path.parent, ".${path.fileName}.", ".tmp")
        try {
            Files.writeString(temp, text)
            try {
                Files.move(temp, path, ATOMIC_MOVE, REPLACE_EXISTING)
            } catch (unsupported: AtomicMoveNotSupportedException) {
                Files.move(temp, path, REPLACE_EXISTING)
            }
        } finally {
            Files.deleteIfExists(temp)
        }
    }
}
