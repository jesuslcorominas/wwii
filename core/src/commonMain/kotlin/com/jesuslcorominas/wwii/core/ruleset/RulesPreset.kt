package com.jesuslcorominas.wwii.core.ruleset

import com.jesuslcorominas.wwii.core.catalog.CounterType
import com.jesuslcorominas.wwii.core.map.CityId
import com.jesuslcorominas.wwii.core.nation.NationId
import com.jesuslcorominas.wwii.core.nation.Side

/**
 * The predefined rulesets of the Europe 1939 campaign. They name nations and cities of that campaign by
 * id; another theatre brings its own presets. Values are documented in `docs/reglamento.md`.
 */
enum class RulesPreset(
    /** Stable id, for the interface and for [describe]. */
    val id: String,
) {
    /** Simpler and quicker to learn: one die multiplied by the factors, losers eliminated. */
    CLASSIC("classic"),

    /** More detail: one roll per counter, retreats, wider transport, initiative and city victory. */
    ADVANCED("advanced"),
    ;

    val config: RulesConfig
        get() =
            when (this) {
                CLASSIC -> classic
                ADVANCED -> advanced
            }

    companion object {
        fun fromId(id: String): RulesPreset? = entries.firstOrNull { it.id == id }

        /**
         * The config of [base] with each block of [blocks] taken from the preset it maps to, and
         * [afterLastTurn] for the end of the campaign.
         */
        fun build(
            base: RulesPreset,
            blocks: Map<RuleBlock, RulesPreset> = emptyMap(),
            afterLastTurn: AfterLastTurn = AfterLastTurn.DRAW,
        ): RulesConfig {
            val mixed =
                blocks.entries.fold(
                    base.config,
                ) { config, (block, from) -> config.withBlock(block, from.config) }
            return mixed.copy(victory = mixed.victory.copy(afterLastTurn = afterLastTurn))
        }

        /**
         * Where each block of [config] comes from, worked out from the values (nothing is stored apart).
         * The base is the preset that matches more blocks (the first one on a tie).
         */
        fun describe(config: RulesConfig): RulesDescription {
            val matches =
                RuleBlock.entries.associateWith { block ->
                    entries.firstOrNull { block.valueIn(it.config) == block.valueIn(config) }
                }
            val base = entries.maxBy { preset -> matches.count { it.value == preset } }
            val sharedValues =
                config.movement == base.config.movement && config.victory.forceRatio == base.config.victory.forceRatio
            return RulesDescription(
                base = base,
                changedBlocks = matches.filterValues { it != base },
                afterLastTurn = config.victory.afterLastTurn,
                sharedRulesMatch = sharedValues,
            )
        }

        private val MOVEMENT =
            MovementRules(
                factors = mapOf(CounterType.LAND to 5, CounterType.NAVAL to 8, CounterType.AIR to 12),
                riverCrossingCost = 1,
            )

        private val VICTORY = VictoryRules(forceRatio = 3, afterLastTurn = AfterLastTurn.DRAW)

        private val USSR = NationId("SUN")

        private val CAPITALS_AND_FRONTS =
            listOf(
                "london",
                "paris",
                "moscow",
                "berlin",
                "rome",
                "stalingrad",
                "leningrad",
                "suez",
                "tripoli",
                "helsinki",
            ).map(::CityId)

        private val OBJECTIVE_CITIES =
            CAPITALS_AND_FRONTS +
                listOf(
                    "gibraltar",
                    "kiev",
                    "valletta",
                    "copenhagen",
                    "oslo",
                    "athens",
                    "sofia",
                    "bucharest",
                    "budapest",
                    "belgrade",
                    "warsaw",
                    "brussels",
                    "rotterdam",
                    "algiers",
                    "casablanca",
                    "madrid",
                    "barcelona",
                    "dublin",
                    "ankara",
                    "istanbul",
                    "bern",
                    "stockholm",
                    "amman",
                    "tunis",
                    "kharkov",
                    "kursk",
                ).map(::CityId)

        private val FIXED_ORDER = listOf(Side.AXIS, Side.USSR, Side.WESTERN_ALLIES)

        private val classic =
            RulesConfig(
                movement = MOVEMENT,
                combat =
                    CombatRules(
                        factors = mapOf(CounterType.LAND to 1, CounterType.NAVAL to 1, CounterType.AIR to 1),
                        system = CombatSystem.ScaledDie(faces = listOf(2, 3, 3, 4, 4, 5), maxCountersPerSide = 2),
                        combinedAttack =
                            CombinedAttackRules(
                                attackerFactor = 3,
                                defenderFactor = 2,
                                navalDefenderFactor = 2,
                                bothAttackersLostFrom = null,
                                allowedAgainstMountain = false,
                            ),
                        riverDefenseBonus = 0,
                        multipleZones = MultipleZonesRule.CHOOSE_ONE,
                        loser = LoserOutcome.Eliminated,
                    ),
                mountain =
                    MountainRules(
                        movement = MountainMovement.PenaltyWhenCrossed(points = 1),
                        defense = MountainDefense.MultiplyFactor(factor = 2),
                    ),
                passOver = PassOverRule.Never,
                transport =
                    TransportRules(
                        navalCapacity = 1,
                        airCapacity = 1,
                        embarkCost = EmbarkCost.Points(boarding = 1, landing = 1),
                        straitBridge = null,
                    ),
                turnOrder = TurnOrder(listOf(TurnOrderSegment(1, TurnOrderRule.Fixed(FIXED_ORDER)))),
                cityCapture = CityCaptureRule.OCCUPIED_OR_ENCIRCLED,
                cityVictory = CityVictoryRules(emptyList()),
                specials = SpecialSelection.None,
                warEntry = WarEntryRules(listOf(DelayedEntry(USSR, earliestTurn = 5, unlessAttacked = true))),
                victory = VICTORY,
            )

        private val advanced =
            RulesConfig(
                movement = MOVEMENT,
                combat =
                    CombatRules(
                        factors = mapOf(CounterType.LAND to 5, CounterType.NAVAL to 6, CounterType.AIR to 5),
                        system = CombatSystem.UnitRolls(faces = (0..9).toList()),
                        combinedAttack =
                            CombinedAttackRules(
                                attackerFactor = 7,
                                defenderFactor = 5,
                                navalDefenderFactor = 6,
                                bothAttackersLostFrom = 8,
                                allowedAgainstMountain = false,
                            ),
                        riverDefenseBonus = 1,
                        multipleZones = MultipleZonesRule.ALL_ENGAGED,
                        loser = LoserOutcome.Retreat(winnerMayAdvance = true, friendlyStandCheck = true),
                    ),
                mountain =
                    MountainRules(
                        movement = MountainMovement.CostPerHex(cost = 2),
                        defense = MountainDefense.AddToRoll(bonus = 1),
                    ),
                passOver = PassOverRule.OwnSurface(extraCost = 1),
                transport =
                    TransportRules(
                        navalCapacity = 2,
                        airCapacity = 1,
                        embarkCost = EmbarkCost.WholeMovement,
                        straitBridge = StraitBridge(countersPerTurn = 2, cost = 1),
                    ),
                turnOrder =
                    TurnOrder(
                        listOf(
                            TurnOrderSegment(1, TurnOrderRule.Fixed(FIXED_ORDER)),
                            TurnOrderSegment(
                                8,
                                TurnOrderRule.Initiative(FIXED_ORDER, InitiativeTieBreak.REVERSE_PREVIOUS_ORDER),
                            ),
                            TurnOrderSegment(
                                13,
                                TurnOrderRule.Fixed(listOf(Side.USSR, Side.WESTERN_ALLIES, Side.AXIS)),
                            ),
                        ),
                    ),
                cityCapture = CityCaptureRule.OCCUPIED_AT_END_OF_TURN,
                cityVictory =
                    CityVictoryRules(
                        listOf(
                            CityVictoryCondition.HoldAll(CAPITALS_AND_FRONTS),
                            CityVictoryCondition.HoldAtLeastAtEnd(OBJECTIVE_CITIES, minimum = 20),
                        ),
                    ),
                specials = SpecialSelection.All,
                warEntry = WarEntryRules(listOf(DelayedEntry(USSR, earliestTurn = 6, unlessAttacked = true))),
                victory = VICTORY,
            )
    }
}

/**
 * Where a config comes from: [base] preset, the blocks that differ from it with the preset each one
 * comes from (null when it matches no preset) and the end of campaign rule. [sharedRulesMatch] is false
 * when movement or the force ratio differ from the base preset (a config not built from presets).
 */
data class RulesDescription(
    val base: RulesPreset,
    val changedBlocks: Map<RuleBlock, RulesPreset?>,
    val afterLastTurn: AfterLastTurn,
    val sharedRulesMatch: Boolean,
) {
    /** Exactly a preset, with no change but maybe the end of campaign rule. */
    val isPlainPreset: Boolean get() = changedBlocks.isEmpty() && sharedRulesMatch

    /** Short label for logs and rejections: `classic`, `classic+transport:advanced`, `advanced+custom`... */
    val label: String
        get() =
            buildString {
                append(base.id)
                changedBlocks.forEach { (block, from) ->
                    append('+').append(block.name.lowercase()).append(':').append(from?.id ?: "custom")
                }
                if (!sharedRulesMatch) append("+custom")
                if (afterLastTurn == AfterLastTurn.KEEP_PLAYING) append("+keep_playing")
            }
}
