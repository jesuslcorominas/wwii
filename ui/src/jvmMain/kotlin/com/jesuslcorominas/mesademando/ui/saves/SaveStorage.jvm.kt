package com.jesuslcorominas.mesademando.ui.saves

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import java.io.File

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
