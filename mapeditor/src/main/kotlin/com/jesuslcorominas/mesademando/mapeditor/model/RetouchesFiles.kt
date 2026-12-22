package com.jesuslcorominas.mesademando.mapeditor.model

import com.jesuslcorominas.mesademando.core.map.City
import com.jesuslcorominas.mesademando.core.map.CityId
import com.jesuslcorominas.mesademando.core.map.CityKind
import com.jesuslcorominas.mesademando.core.map.Hex
import com.jesuslcorominas.mesademando.core.map.HexCoord
import com.jesuslcorominas.mesademando.core.map.Strait
import com.jesuslcorominas.mesademando.core.map.Terrain
import com.jesuslcorominas.mesademando.core.map.TerritoryId
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull
import java.io.File

/** A retouches file that cannot be read: not JSON, another format version or a malformed entry. */
class InvalidRetouchesException(
    message: String,
) : Exception(message)

/**
 * Retouches files (tools/mapgen/README.md). The text is canonical, so two equal exports give the same
 * file and its diff is easy to review: indented by 2, one entry per line, hexes by (r, q), cities by id
 * and rivers by their ends, every section written even when empty, and a final newline.
 */
object RetouchesFiles {
    const val FORMAT_VERSION = 1

    private val SECTIONS =
        mapOf(
            "hexes" to listOf("removed", "added", "changed"),
            "cities" to listOf("removed", "added"),
            "straits" to listOf("removed", "added"),
            "rivers" to listOf("removed", "added"),
        )

    fun read(file: File): Retouches = decode(file.readText())

    fun write(
        file: File,
        retouches: Retouches,
    ) {
        AtomicFiles.writeText(file, encode(retouches))
    }

    fun decode(text: String): Retouches =
        try {
            decodeChecked(text)
        } catch (e: IllegalArgumentException) {
            // A blank city or territory id.
            throw InvalidRetouchesException(e.message ?: "id vacío")
        }

    private fun decodeChecked(text: String): Retouches {
        val root =
            try {
                Json.parseToJsonElement(text)
            } catch (e: SerializationException) {
                throw InvalidRetouchesException("no es JSON válido (${e.message})")
            } as? JsonObject ?: throw InvalidRetouchesException("no es un objeto JSON")
        val version = (root["formatVersion"] as? JsonPrimitive)?.intOrNull
        if (version != FORMAT_VERSION) {
            throw InvalidRetouchesException(
                "versión de formato ${root["formatVersion"]} no soportada (se espera $FORMAT_VERSION)",
            )
        }
        val mapId = root.string("map", "map")
        val unknown = root.keys - SECTIONS.keys - setOf("formatVersion", "map")
        if (unknown.isNotEmpty()) throw InvalidRetouchesException("claves desconocidas: ${unknown.sorted()}")

        fun list(
            section: String,
            key: String,
        ): List<JsonElement> {
            val part = root[section] ?: return emptyList()
            val obj = part as? JsonObject ?: throw InvalidRetouchesException("$section no es un objeto")
            val extra = obj.keys - SECTIONS.getValue(section).toSet()
            if (extra.isNotEmpty()) {
                throw InvalidRetouchesException(
                    "$section tiene claves desconocidas: ${extra.sorted()}",
                )
            }
            val items = obj[key] ?: return emptyList()
            return (items as? JsonArray ?: throw InvalidRetouchesException("$section.$key no es una lista")).toList()
        }
        return Retouches(
            mapId = mapId,
            removedHexes = list("hexes", "removed").map { it.coord("hexes.removed") },
            addedHexes = list("hexes", "added").map { it.obj("hexes.added").addedHex() },
            changedHexes = list("hexes", "changed").map { it.obj("hexes.changed").hexChange() },
            removedCities = list("cities", "removed").map { CityId(it.text("cities.removed")) },
            addedCities = list("cities", "added").map { it.obj("cities.added").placedCity() },
            removedStraits = list("straits", "removed").map { it.coord("straits.removed") },
            addedStraits = list("straits", "added").map { it.obj("straits.added").placedStrait() },
            removedRivers = list("rivers", "removed").map { it.obj("rivers.removed").side() },
            addedRivers = list("rivers", "added").map { it.obj("rivers.added").side() },
        )
    }

    fun encode(retouches: Retouches): String {
        val r = retouches.canonical()
        val sections =
            listOf(
                "hexes" to
                    listOf(
                        "removed" to r.removedHexes.map { coord(it) },
                        "added" to r.addedHexes.map { addedHex(it) },
                        "changed" to r.changedHexes.map { hexChange(it) },
                    ),
                "cities" to
                    listOf(
                        "removed" to r.removedCities.map { string(it.value) },
                        "added" to r.addedCities.map { placedCity(it) },
                    ),
                "straits" to
                    listOf(
                        "removed" to r.removedStraits.map { coord(it) },
                        "added" to r.addedStraits.map { placedStrait(it) },
                    ),
                "rivers" to
                    listOf(
                        "removed" to r.removedRivers.map { side(it) },
                        "added" to r.addedRivers.map { side(it) },
                    ),
            )
        val body =
            sections.joinToString(",\n") { (section, lists) ->
                val inner =
                    lists.joinToString(",\n") { (key, items) ->
                        if (items.isEmpty()) {
                            "    \"$key\": []"
                        } else {
                            "    \"$key\": [\n" + items.joinToString(",\n") { "      $it" } + "\n    ]"
                        }
                    }
                "  \"$section\": {\n$inner\n  }"
            }
        return "{\n  \"formatVersion\": $FORMAT_VERSION,\n  \"map\": ${string(r.mapId)},\n$body\n}\n"
    }

    // ---- writing, one entry per line
    private fun string(value: String) = JsonPrimitive(value).toString()

    private fun coord(c: HexCoord) = "[${c.q}, ${c.r}]"

    private fun fields(vararg pairs: Pair<String, String?>) =
        pairs.filter { it.second != null }.joinToString(", ", "{", "}") { "\"${it.first}\": ${it.second}" }

    private fun addedHex(h: Hex) =
        fields(
            "q" to "${h.coord.q}",
            "r" to "${h.coord.r}",
            "terrain" to string(h.terrain.wire),
            "territory" to h.territory?.let { string(it.value) },
            "mountain" to "true".takeIf { h.mountain },
            "airport" to "true".takeIf { h.airport },
        )

    private fun hexChange(c: HexChange) =
        fields(
            "q" to "${c.coord.q}",
            "r" to "${c.coord.r}",
            "terrain" to c.terrain?.let { string(it.wire) },
            "territory" to c.territory?.let { string(it.value) },
            "mountain" to c.mountain?.toString(),
            "airport" to c.airport?.toString(),
        )

    private fun placedCity(p: PlacedCity) =
        fields(
            "q" to "${p.coord.q}",
            "r" to "${p.coord.r}",
            "id" to string(p.city.id.value),
            "name" to string(p.city.name),
            "kind" to string(p.city.kind.wire),
        )

    private fun placedStrait(p: PlacedStrait) =
        fields(
            "q" to "${p.coord.q}",
            "r" to "${p.coord.r}",
            "shores" to "[${coord(p.strait.shoreA)}, ${coord(p.strait.shoreB)}]",
        )

    private fun side(s: RiverSide) = fields("a" to coord(s.a), "b" to coord(s.b))

    // ---- reading
    private fun JsonObject.string(
        key: String,
        where: String,
    ): String = this[key]?.text(where) ?: throw InvalidRetouchesException("$where: falta \"$key\"")

    private fun JsonElement.text(where: String): String =
        (this as? JsonPrimitive)?.takeIf { it.isString }?.content
            ?: throw InvalidRetouchesException("$where: se espera un texto, hay $this")

    private fun JsonElement.obj(where: String): JsonObject =
        this as? JsonObject ?: throw InvalidRetouchesException("$where: se espera un objeto, hay $this")

    private fun JsonElement.coord(where: String): HexCoord {
        val values = (this as? JsonArray)?.map { (it as? JsonPrimitive)?.intOrNull }
        if (values == null || values.size != 2 || values.any { it == null }) {
            throw InvalidRetouchesException("$where: se espera [q, r], hay $this")
        }
        return HexCoord(values[0]!!, values[1]!!)
    }

    private fun JsonObject.at(where: String): HexCoord {
        val q = (this["q"] as? JsonPrimitive)?.intOrNull
        val r = (this["r"] as? JsonPrimitive)?.intOrNull
        if (q == null || r == null) throw InvalidRetouchesException("$where: falta q o r en $this")
        return HexCoord(q, r)
    }

    private fun JsonObject.flag(
        key: String,
        where: String,
    ): Boolean? =
        this[key]?.let {
            (it as? JsonPrimitive)?.booleanOrNull ?: throw InvalidRetouchesException("$where: $key no es booleano")
        }

    private fun JsonObject.terrain(where: String): Terrain? =
        this["terrain"]?.let { value ->
            val text = value.text(where)
            Terrain.entries.firstOrNull { it.wire == text }
                ?: throw InvalidRetouchesException("$where: terreno desconocido «$text»")
        }

    private fun JsonObject.addedHex(): Hex {
        val where = "hexes.added"
        return Hex(
            coord = at(where),
            terrain = terrain(where) ?: throw InvalidRetouchesException("$where: falta \"terrain\" en $this"),
            territory = this["territory"]?.let { TerritoryId(it.text(where)) },
            mountain = flag("mountain", where) ?: false,
            airport = flag("airport", where) ?: false,
        )
    }

    private fun JsonObject.hexChange(): HexChange {
        val where = "hexes.changed"
        return HexChange(
            coord = at(where),
            terrain = terrain(where),
            territory = this["territory"]?.let { TerritoryId(it.text(where)) },
            mountain = flag("mountain", where),
            airport = flag("airport", where),
        )
    }

    private fun JsonObject.placedCity(): PlacedCity {
        val where = "cities.added"
        val kindText = this["kind"]?.text(where) ?: CityKind.CITY.wire
        val kind =
            CityKind.entries.firstOrNull { it.wire == kindText }
                ?: throw InvalidRetouchesException("$where: tipo de ciudad desconocido «$kindText»")
        return PlacedCity(at(where), City(CityId(string("id", where)), string("name", where), kind))
    }

    private fun JsonObject.placedStrait(): PlacedStrait {
        val where = "straits.added"
        val shores = (this["shores"] as? JsonArray)?.map { it.coord(where) }
        if (shores == null ||
            shores.size != 2
        ) {
            throw InvalidRetouchesException("$where: se esperan dos orillas en $this")
        }
        return PlacedStrait(at(where), Strait(shores[0], shores[1]))
    }

    private fun JsonObject.side(): RiverSide {
        val a = this["a"]?.coord("rivers") ?: throw InvalidRetouchesException("rivers: falta \"a\" en $this")
        val b = this["b"]?.coord("rivers") ?: throw InvalidRetouchesException("rivers: falta \"b\" en $this")
        return RiverSide.of(a, b)
    }

    private val Terrain.wire: String get() = name.lowercase()

    private val CityKind.wire: String get() = name.lowercase()
}
