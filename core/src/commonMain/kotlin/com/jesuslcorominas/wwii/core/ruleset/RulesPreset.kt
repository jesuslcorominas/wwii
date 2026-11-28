package com.jesuslcorominas.wwii.core.ruleset

/**
 * A named, predefined config such as the classic or the advanced ruleset of a campaign. Presets are data
 * of each theatre (`data/rulesets/`), loaded with `RulesJson`; the engine knows none of them.
 */
data class RulesPreset(
    /** Stable id, for the interface and for [RulesDescription]. */
    val id: String,
    /** Name shown to players. */
    val name: String,
    val config: RulesConfig,
) {
    init {
        require(id.isNotBlank()) { "Preset id must not be blank" }
        require(name.isNotBlank()) { "Preset name must not be blank" }
    }

    /**
     * This preset's config with each block of [blocks] taken from the preset it maps to, and
     * [afterLastTurn] for the end of the campaign.
     */
    fun build(
        blocks: Map<RuleBlock, RulesPreset> = emptyMap(),
        afterLastTurn: AfterLastTurn = AfterLastTurn.DRAW,
    ): RulesConfig =
        config
            .withBlocks(blocks.mapValues { it.value.config })
            .let { it.copy(victory = it.victory.copy(afterLastTurn = afterLastTurn)) }
}

/**
 * Where a config comes from among some presets: [base] preset, the blocks that differ from it with the
 * preset each one comes from (null when it matches none) and the end of campaign rule.
 * [sharedRulesMatch] is false when movement or the force ratio differ from the base preset.
 *
 * Worked out from the values with [of]; nothing is stored apart from the config.
 */
data class RulesDescription(
    val base: RulesPreset,
    val changedBlocks: Map<RuleBlock, RulesPreset?>,
    val afterLastTurn: AfterLastTurn,
    val sharedRulesMatch: Boolean,
) {
    /** Exactly the base preset, with no change but maybe the end of campaign rule. */
    val isPlainPreset: Boolean get() = changedBlocks.isEmpty() && sharedRulesMatch

    /** Short label for logs: `classic`, `classic+transport:advanced+keep_playing`, `advanced+pass_over:custom`… */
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

    companion object {
        /** Describes [config] in terms of [presets]; the base is the one that matches more blocks (the first on a tie). */
        fun of(
            config: RulesConfig,
            presets: List<RulesPreset>,
        ): RulesDescription {
            require(presets.isNotEmpty()) { "At least one preset is needed to describe a config" }
            val matches =
                RuleBlock.entries.associateWith { block ->
                    presets.firstOrNull { block.valueIn(it.config) == block.valueIn(config) }
                }
            val base = presets.maxBy { preset -> matches.count { it.value == preset } }
            return RulesDescription(
                base = base,
                changedBlocks = matches.filterValues { it != base },
                afterLastTurn = config.victory.afterLastTurn,
                sharedRulesMatch =
                    config.movement == base.config.movement &&
                        config.victory.forceRatio == base.config.victory.forceRatio,
            )
        }
    }
}
