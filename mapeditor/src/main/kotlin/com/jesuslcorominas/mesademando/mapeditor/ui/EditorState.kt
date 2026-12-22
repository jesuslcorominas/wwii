package com.jesuslcorominas.mesademando.mapeditor.ui

import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import com.jesuslcorominas.mesademando.core.map.City
import com.jesuslcorominas.mesademando.core.map.HexCoord
import com.jesuslcorominas.mesademando.core.map.InvalidMapException
import com.jesuslcorominas.mesademando.core.map.MapDraft
import com.jesuslcorominas.mesademando.core.map.MapIssue
import com.jesuslcorominas.mesademando.core.map.Terrain
import com.jesuslcorominas.mesademando.core.map.Territory
import com.jesuslcorominas.mesademando.core.map.TerritoryId
import com.jesuslcorominas.mesademando.mapeditor.model.AtomicFiles
import com.jesuslcorominas.mesademando.mapeditor.model.Calibration
import com.jesuslcorominas.mesademando.mapeditor.model.History
import com.jesuslcorominas.mesademando.mapeditor.model.InvalidRetouchesException
import com.jesuslcorominas.mesademando.mapeditor.model.IssueLocator
import com.jesuslcorominas.mesademando.mapeditor.model.MapFiles
import com.jesuslcorominas.mesademando.mapeditor.model.Point
import com.jesuslcorominas.mesademando.mapeditor.model.RetouchDiff
import com.jesuslcorominas.mesademando.mapeditor.model.Retouches
import com.jesuslcorominas.mesademando.mapeditor.model.RetouchesFiles
import com.jesuslcorominas.mesademando.mapeditor.model.addTerritory
import com.jesuslcorominas.mesademando.mapeditor.model.clearStrait
import com.jesuslcorominas.mesademando.mapeditor.model.hexAt
import com.jesuslcorominas.mesademando.mapeditor.model.paintTerritory
import com.jesuslcorominas.mesademando.mapeditor.model.removeHex
import com.jesuslcorominas.mesademando.mapeditor.model.removeTerritory
import com.jesuslcorominas.mesademando.mapeditor.model.setCity
import com.jesuslcorominas.mesademando.mapeditor.model.setStrait
import com.jesuslcorominas.mesademando.mapeditor.model.setTerrain
import com.jesuslcorominas.mesademando.mapeditor.model.toggleAirport
import com.jesuslcorominas.mesademando.mapeditor.model.toggleMountain
import com.jesuslcorominas.mesademando.mapeditor.model.toggleRiver
import com.jesuslcorominas.mesademando.mapeditor.model.updateTerritory
import com.jesuslcorominas.mesademando.mapeditor.model.withMetadata
import kotlinx.serialization.SerializationException
import org.jetbrains.skia.Image
import java.io.File
import java.io.IOException
import kotlin.math.exp

enum class Tool(
    val label: String,
) {
    INSPECT("Inspeccionar"),
    LAND("Tierra"),
    SEA("Mar"),
    LAKE("Lago"),
    ERASE("Quitar hex"),
    TERRITORY("Territorio"),
    MOUNTAIN("Montaña"),
    AIRPORT("Aeropuerto"),
    CITY("Ciudad"),
    RIVER("Río"),
    STRAIT("Estrecho"),
    MOVE_GRID("Mover rejilla"),
}

/** A strait being placed: its sea hex, then its first shore. */
data class StraitPick(
    val sea: HexCoord,
    val firstShore: HexCoord? = null,
)

/** Everything the editor window shows. Map edits go through [MapDraft] operations and [History]. */
class EditorState {
    var draft by mutableStateOf(MapDraft(id = "new-map", name = "Mapa nuevo"))
        private set
    var file by mutableStateOf<File?>(null)
        private set
    var dirty by mutableStateOf(false)
        private set
    private var calibrationState by mutableStateOf(Calibration())

    /** Grid and image settings; changing them counts as an unsaved change (they go to the sidecar). */
    var calibration: Calibration
        get() = calibrationState
        set(value) {
            if (value != calibrationState) {
                calibrationState = value
                dirty = true
            }
        }
    var image by mutableStateOf<ImageBitmap?>(null)
        private set

    var tool by mutableStateOf(Tool.INSPECT)
    var selectedTerritory by mutableStateOf<TerritoryId?>(null)
    var hover by mutableStateOf<HexCoord?>(null)
    var straitPick by mutableStateOf<StraitPick?>(null)
        private set
    var cityEditing by mutableStateOf<HexCoord?>(null)
    var status by mutableStateOf("")
    var selectedIssue by mutableStateOf<MapIssue?>(null)
        private set

    // View: screen = image * scale + offset.
    var scale by mutableStateOf(1f)
        private set
    var offset by mutableStateOf(Offset.Zero)
        private set
    var canvasSize by mutableStateOf(Size.Zero)

    private val history = History<MapDraft>()
    private var strokeStart: MapDraft? = null
    private var lastStrokeHex: HexCoord? = null
    private val strokeVisited = mutableSetOf<Any>()

    val issues: List<MapIssue> by derivedStateOf { draft.issues() }
    val issueHexes: Set<HexCoord> by derivedStateOf { issues.flatMap { IssueLocator.hexesOf(it, draft) }.toSet() }
    val highlighted: Set<HexCoord> by derivedStateOf {
        selectedIssue?.let { IssueLocator.hexesOf(it, draft).toSet() }.orEmpty()
    }
    var canUndo by mutableStateOf(false)
        private set
    var canRedo by mutableStateOf(false)
        private set

    /**
     * The map the retouches file describes: the draft as read from disk, and after each export the
     * exported draft. Saving does not change it. Null for a new map, which has nothing to retouch.
     */
    var retouchBase by mutableStateOf<MapDraft?>(null)
        private set

    // The file exported to in this session: later exports go there, composed with what it holds.
    private var retouchFile: File? = null

    val canExportRetouches: Boolean get() = retouchBase != null

    /** Whether the draft has changes that no export carries yet. */
    val hasUnexportedChanges: Boolean get() = retouchBase.let { it != null && it != draft }

    val title: String get() = (file?.name ?: "Sin guardar") + (if (dirty) " *" else "") + " — Editor del mapa"

    // ---- Files -----------------------------------------------------------------------------

    fun newMap() {
        resetTo(MapDraft(id = "new-map", name = "Mapa nuevo"), null)
        status = "Mapa nuevo"
    }

    fun open(target: File) {
        val loaded =
            try {
                MapFiles.read(target)
            } catch (e: InvalidMapException) {
                status = "No se pudo abrir ${target.name}: " + e.issues.joinToString("; ") { it.message }
                return
            } catch (e: IOException) {
                status = "No se pudo leer ${target.path}: ${e.message}"
                return
            }
        resetTo(loaded, target)
        retouchBase = loaded
        val warnings = mutableListOf<String>()
        val sidecar = Calibration.sidecarOf(target)
        if (sidecar.isFile) {
            runCatching { Calibration.decode(sidecar.readText()) }
                .onSuccess { calibration = it }
                .onFailure { warnings += "calibración ignorada (${sidecar.name} no es válido)" }
            calibration.imagePath?.let { path ->
                if (!loadImage(File(path), keepCalibration = true)) warnings += "no se pudo cargar la imagen $path"
            }
        }
        dirty = false
        status = "Abierto ${target.name}" + issuesSuffix() + warnings.joinToString("") { "; $it" }
        fitView()
    }

    /**
     * Saves to [target] (or the current file). Invalid maps are saved too, with a warning. Both texts
     * are encoded before anything is written, and each file is replaced atomically, so a failure never
     * destroys what was on disk. If the map is saved but its calibration is not, the map file becomes
     * the current one and the changes stay unsaved, so saving again retries both.
     */
    fun save(target: File? = file): Boolean {
        val destination = target ?: return false
        val texts =
            try {
                MapFiles.text(draft) to (calibration.encode() + "\n")
            } catch (e: SerializationException) {
                status = "No se pudo guardar ${destination.path}: ${e.message}"
                return false
            }
        try {
            AtomicFiles.writeText(destination, texts.first)
        } catch (e: IOException) {
            status = "No se pudo guardar ${destination.path}: ${e.message}"
            return false
        }
        file = destination
        val sidecar = Calibration.sidecarOf(destination)
        try {
            AtomicFiles.writeText(sidecar, texts.second)
        } catch (e: IOException) {
            status = "Mapa guardado en ${destination.name}, pero no la calibración (${sidecar.name}): ${e.message}"
            return false
        }
        dirty = false
        status = "Guardado ${destination.name}" + issuesSuffix() + unexportedSuffix()
        return true
    }

    private fun unexportedSuffix(): String =
        if (hasUnexportedChanges) {
            ". Aviso: hay cambios sin exportar como retoques; si no se exportan en esta sesión, no saldrán en " +
                "una exportación posterior"
        } else {
            ""
        }

    /**
     * Writes to [target] the retouches from the map as loaded to the draft, composed with the ones
     * [target] already holds. Writes nothing (and says why in the status line) when the draft changes
     * what the file does not cover, or when [target] cannot be read or belongs to another map.
     */
    fun exportRetouches(target: File): Boolean {
        val base = retouchBase ?: return false
        val previous = retouchFile
        if (previous != null && previous.absoluteFile != target.absoluteFile) {
            status = "Los retoques de esta sesión ya se exportaron a ${previous.name}: exporta ahí"
            return false
        }
        val diff =
            when (val result = Retouches.between(base, draft)) {
                is RetouchDiff.NotExportable -> {
                    status = "No se exportan los retoques: " + result.reasons.joinToString(" ")
                    return false
                }
                is RetouchDiff.Exportable -> result.retouches
            }
        val older =
            if (!target.exists()) {
                Retouches(base.id)
            } else {
                try {
                    RetouchesFiles.read(target)
                } catch (e: InvalidRetouchesException) {
                    status = "No se exportan los retoques: ${target.name} no es un fichero de retoques (${e.message})"
                    return false
                } catch (e: IOException) {
                    status = "No se pudo leer ${target.path}: ${e.message}"
                    return false
                }
            }
        if (older.mapId != base.id) {
            status = "No se exportan los retoques: ${target.name} es del mapa «${older.mapId}», no de «${base.id}»"
            return false
        }
        // With nothing new, an existing file is left as it is, byte for byte.
        val unchanged = diff.isEmpty && target.exists()
        if (!unchanged) {
            try {
                RetouchesFiles.write(target, older.then(diff))
            } catch (e: IOException) {
                status = "No se pudo escribir ${target.path}: ${e.message}"
                return false
            }
        }
        retouchBase = draft
        retouchFile = target
        status =
            when {
                unchanged -> "Sin diferencias nuevas; ${target.name} no se ha tocado"
                diff.isEmpty -> "Sin diferencias; ${target.name} creado sin retoques"
                else -> "Retoques exportados a ${target.name}: " + summary(diff)
            }
        return true
    }

    private fun summary(r: Retouches): String =
        listOf(
            "hexes" to r.removedHexes.size + r.addedHexes.size + r.changedHexes.size,
            "ciudades" to r.removedCities.size + r.addedCities.size,
            "estrechos" to r.removedStraits.size + r.addedStraits.size,
            "ríos" to r.removedRivers.size + r.addedRivers.size,
        ).filter { it.second > 0 }.joinToString(", ") { "${it.first} ${it.second}" }

    /** Loads the reference image; false (with a status message) if it cannot be read. */
    fun loadImage(
        source: File,
        keepCalibration: Boolean = false,
    ): Boolean {
        val bitmap =
            runCatching { Image.makeFromEncoded(source.readBytes()).toComposeImageBitmap() }
                .getOrElse {
                    status = "No se pudo cargar la imagen ${source.path}"
                    return false
                }
        image = bitmap
        if (!keepCalibration) calibration = calibration.copy(imagePath = source.absolutePath)
        fitView()
        return true
    }

    private fun resetTo(
        newDraft: MapDraft,
        newFile: File?,
    ) {
        draft = newDraft
        file = newFile
        retouchBase = null
        retouchFile = null
        dirty = false
        history.clear()
        syncHistory()
        calibrationState = Calibration()
        image = null
        selectedTerritory = newDraft.territories.firstOrNull()?.id
        selectedIssue = null
        straitPick = null
        // A stroke in progress belonged to the previous map: its end must not touch the new one.
        strokeStart = null
        lastStrokeHex = null
        strokeVisited.clear()
        fitView()
    }

    private fun issuesSuffix(): String = if (issues.isEmpty()) "" else " (${issues.size} problema(s) del validador)"

    // ---- Editing ---------------------------------------------------------------------------

    private fun commit(change: MapDraft.() -> MapDraft) {
        val before = draft
        val after = before.change()
        if (after === before) return
        history.record(before)
        draft = after
        dirty = true
        syncHistory()
    }

    private fun syncHistory() {
        canUndo = history.canUndo
        canRedo = history.canRedo
        // Selections must keep pointing at things that exist after undo, redo or an edit.
        if (selectedTerritory != null && draft.territories.none { it.id == selectedTerritory }) {
            selectedTerritory = draft.territories.firstOrNull()?.id
        }
        if (selectedIssue != null && selectedIssue !in issues) selectedIssue = null
        straitPick?.let { pick -> if (draft.hexAt(pick.sea)?.terrain != Terrain.SEA) straitPick = null }
    }

    fun undo() {
        if (strokeStart != null) return
        history.undo(draft)?.let {
            draft = it
            dirty = true
        }
        syncHistory()
    }

    fun redo() {
        if (strokeStart != null) return
        history.redo(draft)?.let {
            draft = it
            dirty = true
        }
        syncHistory()
    }

    fun setMetadata(
        id: String,
        name: String,
    ) = commit { withMetadata(id.trim(), name.trim()) }

    fun setCity(
        coord: HexCoord,
        city: City?,
    ) = commit { setCity(coord, city) }

    fun addTerritory(territory: Territory) {
        commit { addTerritory(territory) }
        selectedTerritory = territory.id
    }

    fun updateTerritory(
        id: TerritoryId,
        territory: Territory,
    ) {
        commit { updateTerritory(id, territory) }
        if (selectedTerritory == id) selectedTerritory = territory.id
    }

    fun removeTerritory(id: TerritoryId) {
        commit { removeTerritory(id) }
        if (selectedTerritory == id) selectedTerritory = draft.territories.firstOrNull()?.id
    }

    fun selectTool(newTool: Tool) {
        tool = newTool
        straitPick = null
        status =
            when (newTool) {
                Tool.TERRITORY -> if (selectedTerritory == null) "Crea o elige un territorio en el panel" else ""
                Tool.STRAIT -> "Clic en un hex de mar y después en sus dos orillas; clic en un estrecho lo quita"
                Tool.RIVER -> "Clic cerca de un lado para poner o quitar el río"
                Tool.MOVE_GRID -> "Arrastra para mover el origen de la rejilla"
                else -> ""
            }
    }

    // ---- Pointer ---------------------------------------------------------------------------

    fun toImage(screen: Offset): Point =
        Point(
            ((screen.x - offset.x) / scale).toDouble(),
            (
                (screen.y - offset.y) /
                    scale
            ).toDouble(),
        )

    fun hexAt(screen: Offset): HexCoord = calibration.layout.hexAt(toImage(screen))

    fun startStroke(screen: Offset) {
        strokeVisited.clear()
        lastStrokeHex = null
        // City and strait edits are single clicks that record their own undo step.
        if (tool != Tool.CITY && tool != Tool.STRAIT) strokeStart = draft
        when (tool) {
            Tool.CITY -> {
                val coord = hexAt(screen)
                if (draft.hexAt(coord)?.isLand ==
                    true
                ) {
                    cityEditing = coord
                } else {
                    status = "Las ciudades van en hexes de tierra"
                }
            }
            Tool.STRAIT -> pickStrait(hexAt(screen))
            else -> strokeAt(screen)
        }
    }

    /** Paints every hex between the previous pointer position and this one, so fast drags leave no gaps. */
    fun strokeAt(screen: Offset) {
        val coord = hexAt(screen)
        hover = coord
        // No stroke in progress (a new map was opened with the button down): keep the pointer, paint nothing.
        if (strokeStart == null) return
        if (tool == Tool.RIVER) {
            paintAt(coord, screen)
        } else {
            val path = lastStrokeHex?.lineTo(coord)?.drop(1) ?: listOf(coord)
            path.forEach { paintAt(it, screen) }
        }
        lastStrokeHex = coord
    }

    private fun paintAt(
        coord: HexCoord,
        screen: Offset,
    ) {
        val change: (MapDraft.() -> MapDraft)? =
            when (tool) {
                Tool.LAND -> {
                    { setTerrain(coord, Terrain.LAND) }
                }
                Tool.SEA -> {
                    { setTerrain(coord, Terrain.SEA) }
                }
                Tool.LAKE -> {
                    { setTerrain(coord, Terrain.LAKE) }
                }
                Tool.ERASE -> {
                    { removeHex(coord) }
                }
                Tool.TERRITORY -> selectedTerritory?.let { id -> { paintTerritory(coord, id) } }
                Tool.MOUNTAIN -> onceFor(coord) { toggleMountain(coord) }
                Tool.AIRPORT -> onceFor(coord) { toggleAirport(coord) }
                Tool.RIVER -> {
                    val (a, b) = calibration.layout.nearestSide(toImage(screen))
                    onceFor(setOf(a, b)) { toggleRiver(a, b) }
                }
                Tool.INSPECT, Tool.CITY, Tool.STRAIT, Tool.MOVE_GRID -> null
            }
        change?.let {
            val after = draft.it()
            if (after !== draft) {
                draft = after
                // Unsaved as soon as it is painted, so closing or opening mid-stroke still asks.
                dirty = true
            }
        }
    }

    fun endStroke() {
        lastStrokeHex = null
        val start = strokeStart ?: return
        strokeStart = null
        if (draft !== start) {
            history.record(start)
            dirty = true
            syncHistory()
        }
    }

    /** Toggles act once per hex (or side) in a stroke, so dragging does not flicker them. */
    private fun onceFor(
        key: Any,
        change: MapDraft.() -> MapDraft,
    ): (MapDraft.() -> MapDraft)? = if (strokeVisited.add(key)) change else null

    private fun pickStrait(coord: HexCoord) {
        val pick = straitPick
        val hex = draft.hexAt(coord)
        when {
            pick == null && hex?.strait != null -> {
                commit { clearStrait(coord) }
                status = "Estrecho $coord quitado"
            }
            pick == null && hex?.terrain == Terrain.SEA -> {
                straitPick = StraitPick(coord)
                status = "Estrecho en $coord: clic en la primera orilla"
            }
            pick == null -> status = "Un estrecho es un hex de mar: empieza por el mar"
            !coord.isAdjacentTo(pick.sea) -> status = "La orilla tiene que ser vecina de ${pick.sea}"
            coord == pick.firstShore -> status = "Las dos orillas tienen que ser distintas"
            pick.firstShore == null -> {
                straitPick = pick.copy(firstShore = coord)
                status = "Primera orilla $coord: clic en la segunda"
            }
            else -> {
                commit { setStrait(pick.sea, pick.firstShore, coord) }
                straitPick = null
                status = "Estrecho en ${pick.sea} entre ${pick.firstShore} y $coord"
            }
        }
    }

    fun moveGrid(deltaScreen: Offset) {
        calibration
            .withOrigin(calibration.originX + deltaScreen.x / scale, calibration.originY + deltaScreen.y / scale)
            ?.let { calibration = it }
    }

    fun pan(deltaScreen: Offset) {
        offset += deltaScreen
    }

    fun zoom(
        scrollDelta: Float,
        pivot: Offset,
    ) {
        val newScale = (scale * exp(-scrollDelta * ZOOM_STEP)).coerceIn(MIN_SCALE, MAX_SCALE)
        offset = pivot - (pivot - offset) * (newScale / scale)
        scale = newScale
    }

    // ---- View ------------------------------------------------------------------------------

    fun selectIssue(issue: MapIssue?) {
        selectedIssue = issue
        val coords = issue?.let { IssueLocator.hexesOf(it, draft) }.orEmpty()
        if (coords.isNotEmpty()) centerOn(coords)
    }

    private fun centerOn(coords: List<HexCoord>) {
        val points = coords.map { calibration.layout.center(it) }
        val cx = points.map { it.x }.average().toFloat()
        val cy = points.map { it.y }.average().toFloat()
        offset = Offset(canvasSize.width / 2 - cx * scale, canvasSize.height / 2 - cy * scale)
    }

    /** Fits the image (or the map) in the canvas. */
    fun fitView() {
        if (canvasSize.width <= 0f || canvasSize.height <= 0f) return
        val img = image
        val (w, h) =
            if (img != null) {
                img.width.toFloat() to img.height.toFloat()
            } else {
                val l = calibration.layout
                (l.hexWidth * DEFAULT_COLUMNS).toFloat() to (l.hexHeight * DEFAULT_ROWS * ROW_FACTOR).toFloat()
            }
        scale = minOf(canvasSize.width / w, canvasSize.height / h).coerceIn(MIN_SCALE, MAX_SCALE)
        offset = Offset((canvasSize.width - w * scale) / 2, (canvasSize.height - h * scale) / 2)
    }

    companion object {
        const val DEFAULT_COLUMNS = 48
        const val DEFAULT_ROWS = 44
        private const val ROW_FACTOR = 0.75
        private const val ZOOM_STEP = 0.15f
        private const val MIN_SCALE = 0.05f
        private const val MAX_SCALE = 20f
    }
}
