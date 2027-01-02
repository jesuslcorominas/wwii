package com.jesuslcorominas.mesademando.core.ruleset

/**
 * A group of rules that only make sense together, the unit of the loose options: a game can take a
 * whole block from another preset, never a single value of it.
 */
enum class RuleBlock {
    COMBAT,
    MOUNTAIN,
    PASS_OVER,
    TRANSPORT,
    TURN_ORDER,
    CITY_CAPTURE,
    CITY_VICTORY,
    SPECIAL_REINFORCEMENTS,
    WAR_ENTRY,
    ;

    /** The part of [config] this block covers. */
    fun valueIn(config: RulesConfig): Any =
        when (this) {
            COMBAT -> config.combat
            MOUNTAIN -> config.mountain
            PASS_OVER -> config.passOver
            TRANSPORT -> config.transport
            TURN_ORDER -> config.turnOrder
            CITY_CAPTURE -> config.cityCapture
            CITY_VICTORY -> config.cityVictory
            SPECIAL_REINFORCEMENTS -> config.specials
            WAR_ENTRY -> config.warEntry
        }
}

/** This config with [block] taken whole from [from]; every other value stays. */
fun RulesConfig.withBlock(
    block: RuleBlock,
    from: RulesConfig,
): RulesConfig =
    when (block) {
        RuleBlock.COMBAT -> copy(combat = from.combat)
        RuleBlock.MOUNTAIN -> copy(mountain = from.mountain)
        RuleBlock.PASS_OVER -> copy(passOver = from.passOver)
        RuleBlock.TRANSPORT -> copy(transport = from.transport)
        RuleBlock.TURN_ORDER -> copy(turnOrder = from.turnOrder)
        RuleBlock.CITY_CAPTURE -> copy(cityCapture = from.cityCapture)
        RuleBlock.CITY_VICTORY -> copy(cityVictory = from.cityVictory)
        RuleBlock.SPECIAL_REINFORCEMENTS -> copy(specials = from.specials)
        RuleBlock.WAR_ENTRY -> copy(warEntry = from.warEntry)
    }

/** This config with each block of [blocks] taken whole from the config it maps to. */
fun RulesConfig.withBlocks(blocks: Map<RuleBlock, RulesConfig>): RulesConfig =
    blocks.entries.fold(this) { config, (block, from) -> config.withBlock(block, from) }

/**
 * The parts in which this config differs from [other], by name: the blocks (`combat`, `transport`…)
 * plus `movement` and `victory`. Empty when both are equal.
 */
fun RulesConfig.differencesFrom(other: RulesConfig): List<String> {
    val blocks = RuleBlock.entries.filter { it.valueIn(this) != it.valueIn(other) }.map { it.name.lowercase() }
    val shared =
        listOfNotNull(
            "movement".takeIf { movement != other.movement },
            "victory".takeIf { victory != other.victory },
        )
    return shared + blocks
}
