package com.jesuslcorominas.mesademando.ui.saves

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import java.io.File

/** Saved games of the Android app go to its private files folder, `files/saves`. */
@Composable
internal actual fun rememberSaveStorage(): SaveStorage {
    val context = LocalContext.current.applicationContext
    return remember(context) { FileSaveStorage(File(context.filesDir, "saves")) }
}
