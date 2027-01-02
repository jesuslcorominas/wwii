package com.jesuslcorominas.mesademando.mapeditor

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyShortcut
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.FrameWindowScope
import androidx.compose.ui.window.MenuBar
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.jesuslcorominas.mesademando.core.map.Territory
import com.jesuslcorominas.mesademando.mapeditor.model.cityIds
import com.jesuslcorominas.mesademando.mapeditor.model.hexAt
import com.jesuslcorominas.mesademando.mapeditor.ui.CityDialog
import com.jesuslcorominas.mesademando.mapeditor.ui.EditorState
import com.jesuslcorominas.mesademando.mapeditor.ui.EditorTheme
import com.jesuslcorominas.mesademando.mapeditor.ui.MapCanvas
import com.jesuslcorominas.mesademando.mapeditor.ui.SidePanel
import com.jesuslcorominas.mesademando.mapeditor.ui.TerritoryDialog
import com.jesuslcorominas.mesademando.mapeditor.ui.UnsavedChangesDialog
import com.jesuslcorominas.mesademando.mapeditor.ui.UnsavedChangesGuard
import java.awt.FileDialog
import java.io.File

private val isMac = System.getProperty("os.name").orEmpty().startsWith("Mac")

private fun shortcut(
    key: Key,
    shift: Boolean = false,
) = KeyShortcut(key, meta = isMac, ctrl = !isMac, shift = shift)

/** Internal map digitizing tool. Optional argument: a map JSON file to open. */
fun main(args: Array<String>) =
    application {
        val state = remember { EditorState().also { s -> args.firstOrNull()?.let { s.open(File(it)) } } }
        val guard = remember { UnsavedChangesGuard { state.dirty } }

        fun guarded(action: () -> Unit) = guard.request(action)

        Window(
            onCloseRequest = { guarded(::exitApplication) },
            title = state.title,
            state = rememberWindowState(size = DpSize(1400.dp, 900.dp)),
        ) {
            EditorTheme {
                EditorMenu(state, ::guarded)
                EditorWindowContent(state)
                if (guard.pending != null) {
                    UnsavedChangesDialog(
                        onSave = { guard.saveAndContinue { saveOrAsk(state) } },
                        onDiscard = guard::discardAndContinue,
                        onCancel = guard::cancel,
                    )
                }
            }
        }
    }

@androidx.compose.runtime.Composable
private fun FrameWindowScope.EditorMenu(
    state: EditorState,
    guarded: (() -> Unit) -> Unit,
) {
    MenuBar {
        Menu("Archivo") {
            Item("Nuevo", shortcut = shortcut(Key.N)) { guarded { state.newMap() } }
            Item("Abrir…", shortcut = shortcut(Key.O)) {
                guarded { chooseFile(window, "Abrir mapa", FileDialog.LOAD, "*.json")?.let { state.open(it) } }
            }
            Item("Guardar", shortcut = shortcut(Key.S)) { saveOrAsk(state) }
            Item("Guardar como…", shortcut = shortcut(Key.S, shift = true)) { saveAs(state) }
            Item("Exportar retoques…", enabled = state.canExportRetouches) {
                chooseFile(window, "Exportar retoques", FileDialog.SAVE, "${state.draft.id}.retouches.json")
                    ?.let { state.exportRetouches(it) }
            }
            Separator()
            Item("Cargar imagen de referencia…", shortcut = shortcut(Key.I)) {
                chooseFile(window, "Imagen de referencia", FileDialog.LOAD, null)?.let { state.loadImage(it) }
            }
        }
        Menu("Edición") {
            Item("Deshacer", enabled = state.canUndo, shortcut = shortcut(Key.Z)) { state.undo() }
            Item("Rehacer", enabled = state.canRedo, shortcut = shortcut(Key.Z, shift = true)) { state.redo() }
        }
        Menu("Vista") {
            Item("Encajar", shortcut = shortcut(Key.Zero)) { state.fitView() }
        }
    }
}

@androidx.compose.runtime.Composable
private fun EditorWindowContent(state: EditorState) {
    var territoryEditing by remember { mutableStateOf<Territory?>(null) }
    var territoryDialogOpen by remember { mutableStateOf(false) }

    // The side panel takes the whole height of the window; the status line only goes under the map.
    Row(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Column(Modifier.weight(1f).fillMaxHeight()) {
            MapCanvas(state, Modifier.weight(1f).fillMaxWidth())
            Text(
                state.status.ifEmpty { " " },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }
        SidePanel(
            state,
            onEditTerritory = {
                territoryEditing = it
                territoryDialogOpen = true
            },
            modifier = Modifier.width(380.dp).fillMaxHeight(),
        )
    }

    state.cityEditing?.let { coord ->
        CityDialog(
            coord = coord,
            current = state.draft.hexAt(coord)?.city,
            takenIds = state.draft.cityIds(),
            onDismiss = { state.cityEditing = null },
            onSave = {
                state.setCity(coord, it)
                state.cityEditing = null
            },
        )
    }
    if (territoryDialogOpen) {
        val editing = territoryEditing
        TerritoryDialog(
            current = editing,
            takenIds =
                state.draft.territories
                    .map { it.id }
                    .toSet(),
            onDismiss = { territoryDialogOpen = false },
            onSave = {
                if (editing == null) state.addTerritory(it) else state.updateTerritory(editing.id, it)
                territoryDialogOpen = false
            },
        )
    }
}

private fun saveOrAsk(state: EditorState): Boolean = if (state.file != null) state.save() else saveAs(state)

private fun saveAs(state: EditorState): Boolean {
    val target = chooseFile(null, "Guardar mapa", FileDialog.SAVE, "${state.draft.id}.json") ?: return false
    // The file dialog already asked before overwriting the chosen name; only add ".json" when that
    // does not land on another existing file, which the dialog never asked about.
    val withExtension = File(target.parentFile, target.name + ".json")
    val destination = if (target.name.endsWith(".json") || withExtension.exists()) target else withExtension
    return state.save(destination)
}

private fun chooseFile(
    parent: java.awt.Frame?,
    title: String,
    mode: Int,
    fileName: String?,
): File? {
    val dialog = FileDialog(parent, title, mode)
    fileName?.let { dialog.file = it }
    dialog.isVisible = true
    val name = dialog.file ?: return null
    return File(dialog.directory, name)
}
