package com.jesuslcorominas.mesademando.ui.newgame

import com.jesuslcorominas.mesademando.core.game.GameContext
import com.jesuslcorominas.mesademando.core.game.GameEngine
import com.jesuslcorominas.mesademando.core.game.PlayerSeats
import com.jesuslcorominas.mesademando.core.game.StandardRuleset
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.core.ruleset.AfterLastTurn
import com.jesuslcorominas.mesademando.core.ruleset.RuleBlock
import com.jesuslcorominas.mesademando.core.ruleset.RulesConfig
import com.jesuslcorominas.mesademando.core.ruleset.RulesDescription
import com.jesuslcorominas.mesademando.core.ruleset.RulesPreset
import com.jesuslcorominas.mesademando.core.victory.VictoryGoals

/**
 * What the new game screen has chosen, as plain data. Every option comes from [library]; the
 * choices are ids and sides of those data, never fixed lists.
 */
data class NewGameModel(
    val library: GameLibrary,
    val setupId: String,
    val presetId: String,
    /** Blocks taken from another preset than [presetId], by preset id. */
    val blockSources: Map<RuleBlock, String> = emptyMap(),
    val afterLastTurn: AfterLastTurn,
    val seats: Map<Side, Seat>,
    val difficulty: AiDifficulty = AiDifficulty.NORMAL,
    val optionsExpanded: Boolean = false,
) {
    val setup: PlayableSetup get() = library.setups.first { it.setup.id == setupId }

    val preset: RulesPreset get() = setup.preset(presetId)

    /** The preset each block comes from: [blockSources] or, by default, the chosen preset. */
    fun sourceOf(block: RuleBlock): RulesPreset = blockSources[block]?.let(setup::preset) ?: preset

    /** At least one side has to be played by a person. */
    val canStart: Boolean get() = seats.values.any { it is Seat.Player }

    /** The difficulty only matters when the AI plays some side. */
    val showsDifficulty: Boolean get() = seats.values.any { it == Seat.AI }

    /** Whether the sides go to more than one person (hotseat): then the seats show the player numbers. */
    val isHotseat: Boolean get() =
        seats.values
            .filterIsInstance<Seat.Player>()
            .distinct()
            .size > 1

    /**
     * The seat after the current one of [side] when tapping it: the next player, up to one more than the players
     * of the other sides (a new person), then the AI, then player 1 again. The players stay numbered 1, 2…
     * without gaps ([selectSeat]).
     */
    fun nextSeat(side: Side): Seat {
        val others =
            seats
                .filterKeys { it != side }
                .values
                .filterIsInstance<Seat.Player>()
                .distinct()
                .size
        return when (val seat = seats.getValue(side)) {
            Seat.Ai -> Seat.YOU
            is Seat.Player -> if (seat.number <= others) Seat.Player(seat.number + 1) else Seat.AI
        }
    }

    /** The config the game will be played with. */
    val rulesConfig: RulesConfig
        get() = preset.build(blocks = blockSources.mapValues { setup.preset(it.value) }, afterLastTurn = afterLastTurn)

    /** Where [rulesConfig] comes from among the presets of the setup. */
    val rulesDescription: RulesDescription get() = RulesDescription.of(rulesConfig, setup.presets)

    /** What it takes to win the game that would start now. */
    fun victoryGoals(): VictoryGoals = VictoryGoals.of(contextOf(rulesConfig))

    private fun contextOf(config: RulesConfig): GameContext =
        GameContext(setup.map, setup.catalog, setup.setup, StandardRuleset(config))

    /** Another campaign or scenario: its first preset, its own default end and seats. */
    fun selectSetup(id: String): NewGameModel = initial(library, id).copy(difficulty = difficulty)

    /** Another base preset; blocks that now come from it stop being changes. */
    fun selectPreset(id: String): NewGameModel {
        val next = setup.preset(id)
        return copy(
            presetId = next.id,
            blockSources = blockSources.filterValues { it != next.id },
            afterLastTurn = next.config.victory.afterLastTurn,
        )
    }

    fun selectBlockSource(
        block: RuleBlock,
        presetId: String,
    ): NewGameModel {
        setup.preset(presetId)
        val fromBase = presetId == this.presetId
        return copy(
            blockSources = if (fromBase) blockSources - block else blockSources + (block to presetId),
        )
    }

    fun selectAfterLastTurn(rule: AfterLastTurn): NewGameModel = copy(afterLastTurn = rule)

    fun selectSeat(
        side: Side,
        seat: Seat,
    ): NewGameModel {
        require(side in seats) { "Side $side does not play in ${setup.setup.id}" }
        return copy(seats = numberedInOrder(seats + (side to seat)))
    }

    fun selectDifficulty(difficulty: AiDifficulty): NewGameModel = copy(difficulty = difficulty)

    fun toggleOptions(): NewGameModel = copy(optionsExpanded = !optionsExpanded)

    /** Starts the game with [seed]: the engine's initial state, the seats and the difficulty. */
    fun start(seed: Long): GameSession {
        check(canStart) { "A game needs at least one side played by a person" }
        val chosen = setup
        val config = rulesConfig
        val context = contextOf(config)
        val bySeat = seats.entries.groupBy({ it.value }, { it.key })
        return GameSession(
            context = context,
            initialState = GameEngine(context).start(seed),
            seats =
                PlayerSeats(
                    bySeat.entries.associate { (seat, sides) ->
                        val player =
                            when (seat) {
                                Seat.Ai -> GameSession.AI
                                is Seat.Player -> GameSession.playerId(seat.number)
                            }
                        player to sides.toSet()
                    },
                ),
            aiProfileId = difficulty.profileId,
            rules = RulesDescription.of(config, chosen.presets),
            sides = chosen.sides,
        )
    }

    companion object {
        /** [seats] with its players renumbered 1, 2… in the order of their numbers, so no number is skipped. */
        private fun numberedInOrder(seats: Map<Side, Seat>): Map<Side, Seat> {
            val numbers =
                seats.values
                    .filterIsInstance<Seat.Player>()
                    .map { it.number }
                    .distinct()
                    .sorted()
            return seats.mapValues { (_, seat) ->
                if (seat is Seat.Player) Seat.Player(numbers.indexOf(seat.number) + 1) else seat
            }
        }

        /**
         * The screen as it opens: [setupId] (by default the first setup of the data), its first preset with
         * its own end of campaign rule, the first side yours and the rest for the AI.
         */
        fun initial(
            library: GameLibrary,
            setupId: String =
                library.setups
                    .first()
                    .setup.id,
        ): NewGameModel {
            val setup = library.setups.first { it.setup.id == setupId }
            val preset = setup.presets.first()
            return NewGameModel(
                library = library,
                setupId = setup.setup.id,
                presetId = preset.id,
                afterLastTurn = preset.config.victory.afterLastTurn,
                seats = setup.sides.mapIndexed { index, side -> side to if (index == 0) Seat.YOU else Seat.AI }.toMap(),
            )
        }
    }
}
