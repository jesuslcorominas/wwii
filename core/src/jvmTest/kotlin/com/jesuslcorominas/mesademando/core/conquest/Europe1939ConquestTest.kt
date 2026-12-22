package com.jesuslcorominas.mesademando.core.conquest

import com.jesuslcorominas.mesademando.core.catalog.CounterId
import com.jesuslcorominas.mesademando.core.catalog.json.CatalogJson
import com.jesuslcorominas.mesademando.core.game.ActionResult
import com.jesuslcorominas.mesademando.core.game.CounterLocation
import com.jesuslcorominas.mesademando.core.game.GameAction
import com.jesuslcorominas.mesademando.core.game.GameContext
import com.jesuslcorominas.mesademando.core.game.GameEngine
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.game.StandardRuleset
import com.jesuslcorominas.mesademando.core.game.TurnPosition
import com.jesuslcorominas.mesademando.core.map.CityId
import com.jesuslcorominas.mesademando.core.map.HexCoord
import com.jesuslcorominas.mesademando.core.map.Terrain
import com.jesuslcorominas.mesademando.core.map.TerritoryId
import com.jesuslcorominas.mesademando.core.map.json.MapJson
import com.jesuslcorominas.mesademando.core.nation.NationId
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.core.ruleset.Europe1939Rulesets
import com.jesuslcorominas.mesademando.core.ruleset.RulesPreset
import com.jesuslcorominas.mesademando.core.setup.json.SetupJson
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * Conquest on the real Europe 1939 data with both presets: France and its colonies, Italy with Libya and
 * Albania, a territory of one city and a real encirclement.
 */
class Europe1939ConquestTest {
    private val dataDir = File(requireNotNull(System.getProperty("wwii.dataDir")) { "wwii.dataDir is not set" })
    private val map = MapJson.decode(File(dataDir, "maps/europe-1939.json").readText())
    private val catalog = CatalogJson.decode(File(dataDir, "catalogs/europe-1939.json").readText())
    private val setup = SetupJson.decode(File(dataDir, "setup/europe-1939.json").readText(), catalog)

    private val deu = NationId("DEU")
    private val fra = NationId("FRA")
    private val gbr = NationId("GBR")
    private val ita = NationId("ITA")

    private val france = TerritoryId("FRA")
    private val algeria = TerritoryId("FRA-DZA")
    private val frenchColonies = listOf("FRA-DZA", "FRA-MAR", "FRA-SYR", "FRA-TUN").map(::TerritoryId)
    private val italy = TerritoryId("ITA")
    private val libya = TerritoryId("ITA-LBY")
    private val albania = TerritoryId("ITA-ALB")

    private val paris = CityId("paris")
    private val tirana = CityId("tirana")
    private val tripoli = CityId("tripoli")

    private fun context(preset: RulesPreset) = GameContext(map, catalog, setup, StandardRuleset(preset.config))

    private fun land(
        nation: NationId,
        number: Int,
    ) = CounterId("${nation.value}-L${number.toString().padStart(2, '0')}")

    private fun cityHex(city: CityId) = requireNotNull(map.cityHex(city))

    private fun citiesOf(territory: TerritoryId) = map.hexesOf(territory).mapNotNull { map.hex(it)?.city?.id }

    /** A land hex of [territory] without a city. */
    private fun plainHexOf(territory: TerritoryId) = map.hexesOf(territory).first { map.hex(it)?.city == null }

    /** Turn 2, end phase of [side], with only [placed] on the board and the cities of [owners] in other hands. */
    private fun state(
        context: GameContext,
        side: Side,
        placed: Map<CounterId, HexCoord>,
        owners: Map<CityId, NationId> = emptyMap(),
    ): GameState {
        val start = GameEngine(context).start(seed = 1939)
        return start.copy(
            position = TurnPosition(2, side, StandardRuleset.END),
            turnOrder = listOf(Side.AXIS, Side.USSR, Side.WESTERN_ALLIES),
            counters =
                start.counters.mapValues { (id, _) ->
                    placed[id]?.let { CounterLocation.OnMap(it) } ?: CounterLocation.Reserve
                },
            cityOwners = start.cityOwners + owners,
        )
    }

    private fun endTurn(
        context: GameContext,
        state: GameState,
    ): ActionResult.Applied = assertIs(GameEngine(context).apply(state, GameAction.EndPhase(state.activeSide)))

    @Test
    fun everyTerritoryOfTheRealMapHasACity() {
        // A territory without cities could never be conquered; the real map has none.
        assertEquals(emptyList(), map.territories.filter { citiesOf(it.id).isEmpty() }.map { it.id })
    }

    @Test
    fun franceFallsAloneAndItsColoniesKeepFighting() {
        for (preset in Europe1939Rulesets.all) {
            val context = context(preset)
            val owners = (citiesOf(france) - paris).associateWith { deu }
            val placed =
                mapOf(
                    land(deu, 1) to cityHex(paris),
                    land(fra, 1) to plainHexOf(france),
                    land(fra, 2) to plainHexOf(algeria),
                    CounterId("FRA-A01") to map.hexesOf(france).last { map.hex(it)?.city == null },
                    land(gbr, 1) to map.hexesOf(france).filter { map.hex(it)?.city == null }[1],
                )

            val result = endTurn(context, state(context, Side.AXIS, placed, owners))

            val events = result.events.filterIsInstance<ConquestEvent>()
            assertEquals(
                listOf(
                    ConquestEvent.CityCaptured(paris, fra, deu),
                    ConquestEvent.TerritoryConquered(france, fra),
                    ConquestEvent.CountersSurrendered(france, listOf(land(fra, 1))),
                ),
                events,
                preset.id,
            )
            val after = result.state
            assertEquals(CounterLocation.Eliminated, after.locationOf(land(fra, 1)))
            assertIs<CounterLocation.OnMap>(after.locationOf(land(fra, 2)), "the army in Algeria does not surrender")
            assertIs<CounterLocation.OnMap>(after.locationOf(CounterId("FRA-A01")), "aircraft do not surrender")
            assertIs<CounterLocation.OnMap>(after.locationOf(land(gbr, 1)), "allies do not surrender")
            frenchColonies.forEach { assertEquals(TerritoryStatus.FREE, Conquest.statusOf(context, after, it)) }
            assertFalse(Conquest.isConquered(context, after, fra), "France still has its colonies")
        }
    }

    @Test
    fun franceIsConqueredWithItsLastColonyAndLiberatedByABritishArmy() {
        for (preset in Europe1939Rulesets.all) {
            val context = context(preset)
            val lastColonyCity = citiesOf(algeria).first()
            val owners =
                (listOf(france) + frenchColonies)
                    .flatMap(::citiesOf)
                    .filter { it != lastColonyCity }
                    .associateWith { if (it in citiesOf(france)) deu else ita }
            val fallen =
                endTurn(context, state(context, Side.AXIS, mapOf(land(ita, 1) to cityHex(lastColonyCity)), owners))

            assertEquals(
                listOf(
                    ConquestEvent.CityCaptured(lastColonyCity, fra, ita),
                    ConquestEvent.TerritoryConquered(algeria, fra),
                    ConquestEvent.NationConquered(fra),
                ),
                fallen.events.filterIsInstance<ConquestEvent>(),
                preset.id,
            )
            assertTrue(Conquest.isConquered(context, fallen.state, fra))

            val british =
                fallen.state.copy(
                    position = TurnPosition(2, Side.WESTERN_ALLIES, StandardRuleset.END),
                    counters = fallen.state.counters + (land(gbr, 1) to CounterLocation.OnMap(cityHex(paris))),
                )
            val liberated = endTurn(context, british)

            assertEquals(
                listOf(
                    ConquestEvent.CityCaptured(paris, deu, fra),
                    ConquestEvent.TerritoryLiberated(france, fra),
                    ConquestEvent.NationLiberated(fra),
                ),
                liberated.events.filterIsInstance<ConquestEvent>(),
                preset.id,
            )
            assertEquals(fra, liberated.state.ownerOf(paris), "Paris goes back to France")
            assertEquals(TerritoryStatus.INVADED, Conquest.statusOf(context, liberated.state, france))
        }
    }

    @Test
    fun libyaAndAlbaniaAreConqueredApartFromItaly() {
        for (preset in Europe1939Rulesets.all) {
            val context = context(preset)
            val owners = (citiesOf(libya) - tripoli).associateWith { gbr }
            val placed =
                mapOf(
                    land(gbr, 1) to cityHex(tripoli),
                    land(gbr, 2) to cityHex(tirana),
                    land(ita, 1) to plainHexOf(libya),
                )

            val result = endTurn(context, state(context, Side.WESTERN_ALLIES, placed, owners))

            assertEquals(
                listOf(
                    ConquestEvent.CityCaptured(tirana, ita, gbr),
                    ConquestEvent.CityCaptured(tripoli, ita, gbr),
                    ConquestEvent.TerritoryConquered(albania, ita),
                    ConquestEvent.TerritoryConquered(libya, ita),
                    ConquestEvent.CountersSurrendered(libya, listOf(land(ita, 1))),
                ),
                result.events.filterIsInstance<ConquestEvent>(),
                preset.id,
            )
            assertEquals(TerritoryStatus.FREE, Conquest.statusOf(context, result.state, italy))
            assertFalse(Conquest.isConquered(context, result.state, ita))
            assertEquals(7, Conquest.cityCount(result.state, Side.WESTERN_ALLIES, citiesOf(libya) + citiesOf(albania)))
        }
    }

    @Test
    fun aTerritoryOfOneCityFallsWithItsOnlyCity() {
        for (preset in Europe1939Rulesets.all) {
            val context = context(preset)
            assertEquals(listOf(tirana), citiesOf(albania))

            val result = endTurn(context, state(context, Side.WESTERN_ALLIES, mapOf(land(gbr, 1) to cityHex(tirana))))

            assertEquals(TerritoryStatus.CONQUERED, Conquest.statusOf(context, result.state, albania), preset.id)
        }
    }

    @Test
    fun leHavreEncircledByLandOnlyFallsWithTheClassicRules() {
        val leHavre = CityId("le-havre")
        val around =
            map
                .neighborsInMap(cityHex(leHavre))
                .filter { it.terrain == Terrain.LAND }
                .mapIndexed { index, hex -> land(deu, index + 1) to hex.coord }
                .toMap()
        assertEquals(3, around.size, "le-havre is on the coast with three land neighbours")

        val classic = context(Europe1939Rulesets.classic)
        assertEquals(deu, endTurn(classic, state(classic, Side.AXIS, around)).state.ownerOf(leHavre))

        val advanced = context(Europe1939Rulesets.advanced)
        assertEquals(fra, endTurn(advanced, state(advanced, Side.AXIS, around)).state.ownerOf(leHavre))
    }

    @Test
    fun aCityEncircledByTwoNationsGoesToTheOneWithTheLowestIdOnATie() {
        val cagliari = CityId("cagliari")
        val (first, second) =
            map
                .neighborsInMap(
                    cityHex(cagliari),
                ).filter { it.terrain == Terrain.LAND }
                .map { it.coord }
        val classic = context(Europe1939Rulesets.classic)

        val result =
            endTurn(
                classic,
                state(
                    classic,
                    Side.WESTERN_ALLIES,
                    mapOf(
                        land(gbr, 1) to first,
                        land(fra, 1) to second,
                    ),
                ),
            )

        assertEquals(fra, result.state.ownerOf(cagliari))
    }

    @Test
    fun ajaccioHasNoLandNeighboursAndCannotBeEncircled() {
        val classic = context(Europe1939Rulesets.classic)
        val ajaccio = CityId("ajaccio")
        assertTrue(map.neighborsInMap(cityHex(ajaccio)).none { it.terrain == Terrain.LAND })

        val result = endTurn(classic, state(classic, Side.AXIS, emptyMap()))

        assertEquals(fra, result.state.ownerOf(ajaccio))
    }
}
