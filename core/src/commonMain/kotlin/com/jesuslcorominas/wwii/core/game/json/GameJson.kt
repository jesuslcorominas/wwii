package com.jesuslcorominas.wwii.core.game.json

import com.jesuslcorominas.wwii.core.catalog.CounterId
import com.jesuslcorominas.wwii.core.combat.CombatLog
import com.jesuslcorominas.wwii.core.combat.PendingAdvance
import com.jesuslcorominas.wwii.core.game.CounterLocation
import com.jesuslcorominas.wwii.core.game.DrawReason
import com.jesuslcorominas.wwii.core.game.GameAction
import com.jesuslcorominas.wwii.core.game.GameResult
import com.jesuslcorominas.wwii.core.game.GameState
import com.jesuslcorominas.wwii.core.game.NationStatus
import com.jesuslcorominas.wwii.core.game.PhaseId
import com.jesuslcorominas.wwii.core.game.RngState
import com.jesuslcorominas.wwii.core.game.RulesetId
import com.jesuslcorominas.wwii.core.game.SavedGame
import com.jesuslcorominas.wwii.core.game.TurnPosition
import com.jesuslcorominas.wwii.core.game.VictoryReason
import com.jesuslcorominas.wwii.core.map.CityId
import com.jesuslcorominas.wwii.core.map.HexCoord
import com.jesuslcorominas.wwii.core.map.TerritoryId
import com.jesuslcorominas.wwii.core.movement.MovementLog
import com.jesuslcorominas.wwii.core.nation.NationId
import com.jesuslcorominas.wwii.core.nation.Side
import com.jesuslcorominas.wwii.core.ruleset.json.toRulesConfig
import com.jesuslcorominas.wwii.core.ruleset.json.toRulesDto
import com.jesuslcorominas.wwii.core.transport.TransportLog
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull

/**
 * Reads and writes game states and saved games (initial state plus actions) in the JSON format
 * described in `docs/motor-estado.md`. Encoding is stable: the same state always gives the same text.
 *
 * Decoding checks the format, not the rules: whether the state fits a map, catalog and ruleset is
 * checked by `GameEngine` when actions are applied or replayed.
 */
object GameJson {
    /** Version written by the encoders and the only one the decoders accept. */
    const val FORMAT_VERSION = 8

    @OptIn(ExperimentalSerializationApi::class)
    private val compact =
        Json {
            encodeDefaults = false
            explicitNulls = false
        }

    @OptIn(ExperimentalSerializationApi::class)
    private val pretty =
        Json(compact) {
            prettyPrint = true
            prettyPrintIndent = "  "
        }

    fun encodeState(
        state: GameState,
        prettyPrint: Boolean = false,
    ): String =
        json(prettyPrint).encodeToString(StateDocument.serializer(), StateDocument(FORMAT_VERSION, state.toDto()))

    /** Throws [InvalidGameDocumentException] when [text] is not a game state of a supported version. */
    fun decodeState(text: String): GameState = decode(text, StateDocument.serializer()) { it.state.toDomain() }

    fun encodeSavedGame(
        game: SavedGame,
        prettyPrint: Boolean = false,
    ): String =
        json(prettyPrint).encodeToString(
            SavedGameDocument.serializer(),
            SavedGameDocument(FORMAT_VERSION, game.initial.toDto(), game.actions.map { it.toDto() }),
        )

    /** Throws [InvalidGameDocumentException] when [text] is not a saved game of a supported version. */
    fun decodeSavedGame(text: String): SavedGame =
        decode(text, SavedGameDocument.serializer()) { document ->
            SavedGame(document.initial.toDomain(), document.actions.map { it.toDomain() })
        }

    private fun json(prettyPrint: Boolean) = if (prettyPrint) pretty else compact

    private fun <D, T> decode(
        text: String,
        deserializer: DeserializationStrategy<D>,
        toDomain: (D) -> T,
    ): T {
        val document =
            try {
                val root = compact.parseToJsonElement(text)
                if (root !is JsonObject) throw malformed("root must be a JSON object")
                val version =
                    (root["formatVersion"] as? JsonPrimitive)?.intOrNull
                        ?: throw malformed("missing integer formatVersion")
                if (version != FORMAT_VERSION) {
                    throw InvalidGameDocumentException(
                        listOf(GameDocumentIssue.UnsupportedFormatVersion(version, FORMAT_VERSION)),
                    )
                }
                compact.decodeFromJsonElement(deserializer, root)
            } catch (e: SerializationException) {
                throw malformed(e.message ?: "invalid JSON")
            }
        return try {
            toDomain(document)
        } catch (e: IllegalArgumentException) {
            throw malformed(e.message ?: "invalid value")
        }
    }

    private fun malformed(detail: String) =
        InvalidGameDocumentException(listOf(GameDocumentIssue.MalformedDocument(detail)))

    private fun GameState.toDto() =
        StateDto(
            map = mapId,
            catalog = catalogId,
            setup = setupId,
            ruleset = rulesetId.value,
            rules = rules.toRulesDto(),
            seed = seed.toString(),
            rng = rng.value.toString(),
            turn = position.turn,
            side = position.side.toDto(),
            phase = position.phase.value,
            turnOrder = turnOrder.map { it.toDto() },
            counters =
                counters.entries.sortedBy { it.key.value }.map {
                    CounterStateDto(
                        it.key.value,
                        it.value.toDto(),
                    )
                },
            cities =
                cityOwners.entries.sortedBy { it.key.value }.map {
                    CityOwnerDto(
                        it.key.value,
                        it.value.value,
                    )
                },
            nations =
                nations.entries
                    .sortedBy { it.key.value }
                    .map { NationStatusDto(it.key.value, it.value.side.toDto(), it.value.atWar) },
            moved = movement.moved.map { it.value }.sorted(),
            mustAttack =
                movement.mustAttack.entries
                    .sortedBy { it.key.value }
                    .map { (counter, targets) -> MustAttackDto(counter.value, targets.sorted().map { it.toDto() }) },
            fought = combat.fought.map { it.value }.sorted(),
            // Kept in the order of the combat, like the casualties.
            pendingAdvance =
                combat.pendingAdvance?.let { advance ->
                    PendingAdvanceDto(advance.hexes.map { it.toDto() }, advance.counters.map { it.value })
                },
            transportSpent = transport.spent.toAmounts(),
            bridgeCrossings = transport.bridgeCrossings.toAmounts(),
            result = result?.toDto(),
        )

    private fun GameResult.toDto(): ResultDto =
        when (this) {
            is GameResult.Won ->
                WonDto(
                    sides = sides.map { it.toDto() },
                    reason =
                        when (reason) {
                            VictoryReason.SURRENDER -> VictoryReasonDto.SURRENDER
                            VictoryReason.ANNIHILATION -> VictoryReasonDto.ANNIHILATION
                            VictoryReason.FORCE_RATIO -> VictoryReasonDto.FORCE_RATIO
                            VictoryReason.HOLD_ALL_CITIES -> VictoryReasonDto.HOLD_ALL_CITIES
                            VictoryReason.HOLD_CITIES_AT_END -> VictoryReasonDto.HOLD_CITIES_AT_END
                        },
                    turn = turn,
                )
            is GameResult.Drawn ->
                DrawnDto(
                    reason =
                        when (reason) {
                            DrawReason.CAMPAIGN_OVER -> DrawReasonDto.CAMPAIGN_OVER
                            DrawReason.SIMULTANEOUS_VICTORY -> DrawReasonDto.SIMULTANEOUS_VICTORY
                        },
                    turn = turn,
                )
        }

    private fun ResultDto.toDomain(): GameResult {
        require(turn >= 1) { "a game ends at the end of a campaign turn, was turn $turn" }
        return when (this) {
            is WonDto -> {
                require(sides.distinct().size == sides.size) { "a side appears more than once in the winners" }
                GameResult.Won(
                    sides = sides.map { it.toDomain() },
                    reason =
                        when (reason) {
                            VictoryReasonDto.SURRENDER -> VictoryReason.SURRENDER
                            VictoryReasonDto.ANNIHILATION -> VictoryReason.ANNIHILATION
                            VictoryReasonDto.FORCE_RATIO -> VictoryReason.FORCE_RATIO
                            VictoryReasonDto.HOLD_ALL_CITIES -> VictoryReason.HOLD_ALL_CITIES
                            VictoryReasonDto.HOLD_CITIES_AT_END -> VictoryReason.HOLD_CITIES_AT_END
                        },
                    turn = turn,
                )
            }
            is DrawnDto ->
                GameResult.Drawn(
                    turn = turn,
                    reason =
                        when (reason) {
                            DrawReasonDto.CAMPAIGN_OVER -> DrawReason.CAMPAIGN_OVER
                            DrawReasonDto.SIMULTANEOUS_VICTORY -> DrawReason.SIMULTANEOUS_VICTORY
                        },
                )
        }
    }

    private fun Map<CounterId, Int>.toAmounts(): List<CounterAmountDto> =
        entries.sortedBy { it.key.value }.map { CounterAmountDto(it.key.value, it.value) }

    private fun List<CounterAmountDto>.toCounterMap(what: String): Map<CounterId, Int> {
        require(map { it.counter }.distinct().size == size) { "a counter appears more than once in $what" }
        require(all { it.amount >= 0 }) { "$what amounts must not be negative" }
        return associate { CounterId(it.counter) to it.amount }
    }

    private fun StateDto.toDomain(): GameState {
        val counterIds = counters.map { it.id }
        require(counterIds.distinct().size == counterIds.size) { "a counter appears more than once" }
        require(cities.map { it.city }.distinct().size == cities.size) { "a city appears more than once" }
        require(nations.map { it.nation }.distinct().size == nations.size) { "a nation appears more than once" }
        require(turn >= 0) { "turn must not be negative, was $turn" }
        require(turnOrder.isNotEmpty()) { "turnOrder must not be empty" }
        require(turnOrder.distinct().size == turnOrder.size) { "a side appears more than once in turnOrder" }
        require(GameSideDto.NEUTRAL !in turnOrder) { "neutrals do not take turns" }
        require(moved.distinct().size == moved.size) { "a counter appears more than once in moved" }
        require(mustAttack.map { it.counter }.distinct().size == mustAttack.size) {
            "a counter appears more than once in mustAttack"
        }
        require(mustAttack.all { it.targets.isNotEmpty() && it.counter in moved }) {
            "every counter in mustAttack has targets and has moved"
        }
        require(fought.distinct().size == fought.size) { "a counter appears more than once in fought" }
        require(pendingAdvance == null || pendingAdvance.counters.all { it in fought }) {
            "every counter of pendingAdvance has fought"
        }
        // The engine ends a game at the position of the phase that closed it.
        require(
            result == null || result.turn == turn,
        ) { "the result is of turn ${result?.turn}, the position of $turn" }
        return GameState(
            mapId = map,
            catalogId = catalog,
            setupId = setup,
            rulesetId = RulesetId(ruleset),
            rules = rules.toRulesConfig(),
            seed = requireNotNull(seed.toLongOrNull()) { "seed must be a 64-bit integer, was $seed" },
            rng = RngState(requireNotNull(rng.toLongOrNull()) { "rng must be a 64-bit integer, was $rng" }),
            position = TurnPosition(turn, side.toDomain(), PhaseId(phase)),
            turnOrder = turnOrder.map { it.toDomain() },
            counters = counters.associate { CounterId(it.id) to it.location.toDomain() },
            cityOwners = cities.associate { CityId(it.city) to NationId(it.nation) },
            nations = nations.associate { NationId(it.nation) to NationStatus(it.side.toDomain(), it.atWar) },
            movement =
                MovementLog(
                    moved = moved.map(::CounterId).toSet(),
                    mustAttack =
                        mustAttack.associate {
                            CounterId(it.counter) to
                                it.targets.map { hex -> hex.toDomain() }
                        },
                ),
            combat =
                CombatLog(
                    fought = fought.map(::CounterId).toSet(),
                    pendingAdvance =
                        pendingAdvance?.let { advance ->
                            PendingAdvance(advance.hexes.map { it.toDomain() }, advance.counters.map(::CounterId))
                        },
                ),
            transport =
                TransportLog(
                    spent = transportSpent.toCounterMap("transportSpent"),
                    bridgeCrossings = bridgeCrossings.toCounterMap("bridgeCrossings"),
                ),
            result = result?.toDomain(),
        )
    }

    private fun CounterLocation.toDto(): LocationDto =
        when (this) {
            is CounterLocation.OnMap -> OnMapDto(hex.toDto())
            is CounterLocation.PendingDeployment -> PendingDeploymentDto(territory.value)
            CounterLocation.Reserve -> ReserveDto
            is CounterLocation.Aboard -> AboardDto(carrier.value)
            CounterLocation.Eliminated -> EliminatedDto
        }

    private fun LocationDto.toDomain(): CounterLocation =
        when (this) {
            is OnMapDto -> CounterLocation.OnMap(hex.toDomain())
            is PendingDeploymentDto -> CounterLocation.PendingDeployment(TerritoryId(territory))
            ReserveDto -> CounterLocation.Reserve
            is AboardDto -> CounterLocation.Aboard(CounterId(carrier))
            EliminatedDto -> CounterLocation.Eliminated
        }

    private fun GameAction.toDto(): ActionDto =
        when (this) {
            is GameAction.EndPhase -> EndPhaseDto(side.toDto())
            is GameAction.PlaceCounter -> PlaceCounterDto(side.toDto(), counter.value, hex.toDto())
            is GameAction.MoveCounter -> MoveCounterDto(side.toDto(), counter.value, path.map { it.toDto() })
            is GameAction.DeclareCombat ->
                DeclareCombatDto(side.toDto(), targets.map { it.toDto() }, attackers.map { it.value })
            is GameAction.Embark -> EmbarkDto(side.toDto(), counter.value, carrier.value, path.map { it.toDto() })
            is GameAction.Disembark -> DisembarkDto(side.toDto(), counter.value, hex.toDto())
            is GameAction.AdvanceAfterCombat -> AdvanceAfterCombatDto(side.toDto(), counter.value, hex.toDto())
        }

    private fun ActionDto.toDomain(): GameAction =
        when (this) {
            is EndPhaseDto -> GameAction.EndPhase(side.toDomain())
            is PlaceCounterDto -> GameAction.PlaceCounter(side.toDomain(), CounterId(counter), hex.toDomain())
            is MoveCounterDto -> GameAction.MoveCounter(side.toDomain(), CounterId(counter), path.map { it.toDomain() })
            is DeclareCombatDto ->
                GameAction.DeclareCombat(side.toDomain(), targets.map { it.toDomain() }, attackers.map(::CounterId))
            is EmbarkDto ->
                GameAction.Embark(side.toDomain(), CounterId(counter), CounterId(carrier), path.map { it.toDomain() })
            is DisembarkDto -> GameAction.Disembark(side.toDomain(), CounterId(counter), hex.toDomain())
            is AdvanceAfterCombatDto ->
                GameAction.AdvanceAfterCombat(side.toDomain(), CounterId(counter), hex.toDomain())
        }

    private fun HexCoord.toDto() = HexDto(q, r)

    private fun HexDto.toDomain() = HexCoord(q, r)

    private fun GameSideDto.toDomain() =
        when (this) {
            GameSideDto.AXIS -> Side.AXIS
            GameSideDto.WESTERN_ALLIES -> Side.WESTERN_ALLIES
            GameSideDto.USSR -> Side.USSR
            GameSideDto.NEUTRAL -> Side.NEUTRAL
        }

    private fun Side.toDto() =
        when (this) {
            Side.AXIS -> GameSideDto.AXIS
            Side.WESTERN_ALLIES -> GameSideDto.WESTERN_ALLIES
            Side.USSR -> GameSideDto.USSR
            Side.NEUTRAL -> GameSideDto.NEUTRAL
        }
}
