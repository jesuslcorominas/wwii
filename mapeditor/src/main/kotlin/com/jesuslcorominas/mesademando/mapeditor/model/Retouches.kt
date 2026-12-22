package com.jesuslcorominas.mesademando.mapeditor.model

import com.jesuslcorominas.mesademando.core.map.City
import com.jesuslcorominas.mesademando.core.map.CityId
import com.jesuslcorominas.mesademando.core.map.Hex
import com.jesuslcorominas.mesademando.core.map.HexCoord
import com.jesuslcorominas.mesademando.core.map.MapDraft
import com.jesuslcorominas.mesademando.core.map.Strait
import com.jesuslcorominas.mesademando.core.map.Terrain
import com.jesuslcorominas.mesademando.core.map.TerritoryId

/*
 * Retouches: the differences between a generated map and the same map retouched in the editor, as
 * the map generator applies them at the end of a run (format and order of application in
 * tools/mapgen/README.md). Nothing here knows a concrete map.
 */

/** The fields of a hex that change; null means unchanged. Cities and straits have their own lists. */
data class HexChange(
    val coord: HexCoord,
    val terrain: Terrain? = null,
    val territory: TerritoryId? = null,
    val mountain: Boolean? = null,
    val airport: Boolean? = null,
) {
    val isEmpty: Boolean get() = terrain == null && territory == null && mountain == null && airport == null
}

data class PlacedCity(
    val coord: HexCoord,
    val city: City,
)

data class PlacedStrait(
    val coord: HexCoord,
    val strait: Strait,
)

/** A river side, its ends ordered by (q, r) as the generator orders them. */
data class RiverSide private constructor(
    val a: HexCoord,
    val b: HexCoord,
) {
    companion object {
        private val ORDER = compareBy<HexCoord>({ it.q }, { it.r })

        fun of(
            x: HexCoord,
            y: HexCoord,
        ): RiverSide = if (ORDER.compare(x, y) <= 0) RiverSide(x, y) else RiverSide(y, x)

        val CANONICAL: Comparator<RiverSide> =
            Comparator { s, t -> ORDER.compare(s.a, t.a).takeIf { it != 0 } ?: ORDER.compare(s.b, t.b) }
    }
}

data class Retouches(
    val mapId: String,
    val removedHexes: List<HexCoord> = emptyList(),
    /** New hexes, without city or strait. */
    val addedHexes: List<Hex> = emptyList(),
    val changedHexes: List<HexChange> = emptyList(),
    val removedCities: List<CityId> = emptyList(),
    val addedCities: List<PlacedCity> = emptyList(),
    val removedStraits: List<HexCoord> = emptyList(),
    val addedStraits: List<PlacedStrait> = emptyList(),
    val removedRivers: List<RiverSide> = emptyList(),
    val addedRivers: List<RiverSide> = emptyList(),
) {
    val isEmpty: Boolean
        get() =
            removedHexes.isEmpty() &&
                addedHexes.isEmpty() &&
                changedHexes.isEmpty() &&
                removedCities.isEmpty() &&
                addedCities.isEmpty() &&
                removedStraits.isEmpty() &&
                addedStraits.isEmpty() &&
                removedRivers.isEmpty() &&
                addedRivers.isEmpty()

    /** The same retouches in the order the file is written: hexes by (r, q), cities by id, rivers by their ends. */
    fun canonical(): Retouches =
        copy(
            removedHexes = removedHexes.distinct().sorted(),
            addedHexes = addedHexes.sortedBy { it.coord },
            changedHexes = changedHexes.sortedBy { it.coord },
            removedCities = removedCities.distinct().sortedBy { it.value },
            addedCities = addedCities.sortedBy { it.city.id.value },
            removedStraits = removedStraits.distinct().sorted(),
            addedStraits = addedStraits.sortedBy { it.coord },
            removedRivers = removedRivers.distinct().sortedWith(RiverSide.CANONICAL),
            addedRivers = addedRivers.distinct().sortedWith(RiverSide.CANONICAL),
        )

    /**
     * The retouches that take the unretouched map straight to the result of applying these and then
     * [newer], where [newer] was computed against the map these ones produce. Composing with empty
     * retouches gives the same retouches.
     */
    fun then(newer: Retouches): Retouches {
        val hexes = composeHexes(newer)
        val newerCityIds = newer.addedCities.map { it.city.id }.toSet()
        val olderCityIds = addedCities.map { it.city.id }.toSet()
        val newerStraits = newer.addedStraits.map { it.coord }.toSet()
        val olderStraits = addedStraits.map { it.coord }.toSet()
        return Retouches(
            mapId = mapId,
            removedHexes = hexes.removed,
            addedHexes = hexes.added,
            changedHexes = hexes.changed,
            removedCities = removedCities + newer.removedCities.filter { it !in olderCityIds },
            addedCities =
                addedCities.filter { it.city.id !in newer.removedCities && it.city.id !in newerCityIds } +
                    newer.addedCities,
            removedStraits = removedStraits + newer.removedStraits.filter { it !in olderStraits },
            addedStraits =
                addedStraits.filter { it.coord !in newer.removedStraits && it.coord !in newerStraits } +
                    newer.addedStraits,
            // A river the older retouches removed and the newer ones put back was there all along.
            removedRivers =
                (removedRivers + newer.removedRivers.filter { it !in addedRivers })
                    .filter { it !in newer.addedRivers },
            addedRivers =
                addedRivers.filter { it !in newer.removedRivers } +
                    newer.addedRivers.filter { it !in removedRivers },
        ).canonical()
    }

    private class HexLists(
        val removed: List<HexCoord>,
        val added: List<Hex>,
        val changed: List<HexChange>,
    )

    // What happens to one hex, starting from the unretouched map.
    private sealed interface HexFate {
        data object Removed : HexFate

        data class Added(
            val hex: Hex,
        ) : HexFate

        data class Changed(
            val change: HexChange,
        ) : HexFate

        data class Replaced(
            val hex: Hex,
        ) : HexFate
    }

    private fun fates(): Map<HexCoord, HexFate> {
        val out = linkedMapOf<HexCoord, HexFate>()
        removedHexes.forEach { out[it] = HexFate.Removed }
        addedHexes.forEach {
            out[it.coord] =
                if (out[it.coord] == HexFate.Removed) HexFate.Replaced(it) else HexFate.Added(it)
        }
        changedHexes.forEach { change ->
            out[change.coord] =
                when (val fate = out[change.coord]) {
                    is HexFate.Added -> HexFate.Added(fate.hex.with(change))
                    is HexFate.Replaced -> HexFate.Replaced(fate.hex.with(change))
                    else -> HexFate.Changed(change)
                }
        }
        return out
    }

    private fun composeHexes(newer: Retouches): HexLists {
        val result = fates().toMutableMap()
        newer.fates().forEach { (coord, fate) ->
            val older = result[coord]
            val composed: HexFate? =
                when (fate) {
                    HexFate.Removed -> if (older is HexFate.Added) null else HexFate.Removed
                    // Only a hex that was not on the unretouched map is added: one the older retouches
                    // added, or one the newer ones add where nothing was. Any other is replaced.
                    is HexFate.Added ->
                        if (older == null || older is HexFate.Added) fate else HexFate.Replaced(fate.hex)
                    is HexFate.Replaced ->
                        if (older is HexFate.Added) HexFate.Added(fate.hex) else fate
                    is HexFate.Changed ->
                        when (older) {
                            null -> fate
                            HexFate.Removed -> older
                            is HexFate.Added -> HexFate.Added(older.hex.with(fate.change))
                            is HexFate.Replaced -> HexFate.Replaced(older.hex.with(fate.change))
                            is HexFate.Changed -> HexFate.Changed(older.change.then(fate.change))
                        }
                }
            if (composed == null) result.remove(coord) else result[coord] = composed
        }
        val removed = result.filterValues { it == HexFate.Removed || it is HexFate.Replaced }.keys.toList()
        val added =
            result.values.mapNotNull {
                when (it) {
                    is HexFate.Added -> it.hex
                    is HexFate.Replaced -> it.hex
                    else -> null
                }
            }
        val changed = result.values.filterIsInstance<HexFate.Changed>().map { it.change }
        return HexLists(removed, added, changed)
    }

    companion object {
        /**
         * The retouches from [base] (the map as loaded) to [draft], or the reasons they cannot be
         * exported: what the file does not cover (the territory list, the map id and name) and land
         * hexes without a territory.
         */
        fun between(
            base: MapDraft,
            draft: MapDraft,
        ): RetouchDiff {
            val reasons = notExportable(base, draft)
            if (reasons.isNotEmpty()) return RetouchDiff.NotExportable(reasons)
            val before = base.hexes.associateBy { it.coord }
            val after = draft.hexes.associateBy { it.coord }
            val beforeCities = base.placedCities()
            val afterCities = draft.placedCities()
            val beforeStraits = base.placedStraits()
            val afterStraits = draft.placedStraits()
            val beforeRivers = base.rivers.map { RiverSide.of(it.first, it.second) }.toSet()
            val afterRivers = draft.rivers.map { RiverSide.of(it.first, it.second) }.toSet()
            val retouches =
                Retouches(
                    mapId = base.id,
                    removedHexes = before.keys.filter { it !in after },
                    addedHexes =
                        after.values.filter { it.coord !in before }.map {
                            it.copy(
                                city = null,
                                strait = null,
                            )
                        },
                    changedHexes =
                        after.values
                            .mapNotNull { hex -> before[hex.coord]?.let { changeOf(it, hex) } }
                            .filterNot { it.isEmpty },
                    removedCities = beforeCities.filter { afterCities[it.key] != it.value }.keys.toList(),
                    addedCities = afterCities.filter { beforeCities[it.key] != it.value }.values.toList(),
                    removedStraits = beforeStraits.filter { afterStraits[it.key] != it.value }.keys.toList(),
                    addedStraits = afterStraits.filter { beforeStraits[it.key] != it.value }.values.toList(),
                    removedRivers = (beforeRivers - afterRivers).toList(),
                    addedRivers = (afterRivers - beforeRivers).toList(),
                ).canonical()
            return RetouchDiff.Exportable(retouches)
        }

        private fun notExportable(
            base: MapDraft,
            draft: MapDraft,
        ): List<String> {
            val reasons = mutableListOf<String>()
            if (base.id != draft.id) reasons += "El id del mapa cambió de «${base.id}» a «${draft.id}»."
            if (base.name != draft.name) reasons += "El nombre del mapa cambió de «${base.name}» a «${draft.name}»."
            // The generator works out `discontiguous` from the hexes, so it is not compared.
            val before = base.territories.associate { it.id to it.copy(discontiguous = false) }
            val after = draft.territories.associate { it.id to it.copy(discontiguous = false) }
            (before.keys - after.keys).forEach { reasons += "Territorio quitado: $it." }
            (after.keys - before.keys).forEach { reasons += "Territorio añadido: $it." }
            before.keys.intersect(after.keys).filter { before[it] != after[it] }.forEach {
                reasons += "Territorio cambiado: $it."
            }
            draft.hexes.filter { it.isLand && it.territory == null }.forEach {
                reasons += "Hex (${it.coord.q}, ${it.coord.r}): tierra sin territorio."
            }
            return reasons
        }

        private fun changeOf(
            before: Hex,
            after: Hex,
        ): HexChange {
            val terrain = after.terrain.takeIf { it != before.terrain }
            if (!after.isLand) return HexChange(after.coord, terrain = terrain)
            return HexChange(
                coord = after.coord,
                terrain = terrain,
                territory = after.territory.takeIf { it != before.territory },
                mountain = after.mountain.takeIf { it != before.mountain },
                airport = after.airport.takeIf { it != before.airport },
            )
        }

        private fun MapDraft.placedCities(): Map<CityId, PlacedCity> =
            hexes.mapNotNull { hex -> hex.city?.let { PlacedCity(hex.coord, it) } }.associateBy { it.city.id }

        private fun MapDraft.placedStraits(): Map<HexCoord, PlacedStrait> =
            hexes.mapNotNull { hex -> hex.strait?.let { PlacedStrait(hex.coord, it) } }.associateBy { it.coord }
    }
}

sealed interface RetouchDiff {
    data class Exportable(
        val retouches: Retouches,
    ) : RetouchDiff

    data class NotExportable(
        val reasons: List<String>,
    ) : RetouchDiff
}

private val Terrain.isWater: Boolean get() = this != Terrain.LAND

/** This hex with [change] applied, as the generator applies it: water drops what only land has. */
private fun Hex.with(change: HexChange): Hex {
    val terrain = change.terrain ?: terrain
    if (terrain.isWater) return Hex(coord, terrain)
    return copy(
        terrain = terrain,
        territory = change.territory ?: territory,
        mountain = change.mountain ?: mountain,
        airport = change.airport ?: airport,
        strait = null,
    )
}

/**
 * [newer] after this change. When the hex goes back from water to land, the land fields the newer
 * change leaves out are written as false: the unretouched hex may have had them.
 */
private fun HexChange.then(newer: HexChange): HexChange {
    val terrain = newer.terrain ?: terrain
    if (terrain != null && terrain.isWater) return HexChange(coord, terrain = terrain)
    val backToLand = this.terrain?.isWater == true && newer.terrain == Terrain.LAND
    return HexChange(
        coord = coord,
        terrain = terrain,
        territory = newer.territory ?: territory,
        mountain = newer.mountain ?: mountain ?: false.takeIf { backToLand },
        airport = newer.airport ?: airport ?: false.takeIf { backToLand },
    )
}
