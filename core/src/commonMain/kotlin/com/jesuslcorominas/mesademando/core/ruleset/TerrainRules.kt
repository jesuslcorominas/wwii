package com.jesuslcorominas.mesademando.core.ruleset

/** Mountains, for movement and defense: the [RuleBlock.MOUNTAIN] block. Air counters ignore both. */
data class MountainRules(
    val movement: MountainMovement,
    val defense: MountainDefense,
)

/** What moving through mountains costs. */
sealed interface MountainMovement {
    /** The counter loses [points] of its allowance once if its path enters a mountain hex. */
    data class PenaltyWhenCrossed(
        val points: Int,
    ) : MountainMovement {
        init {
            require(points > 0) { "Mountain penalty must be positive" }
        }
    }

    /** Every mountain hex costs [cost] movement points. */
    data class CostPerHex(
        val cost: Int,
    ) : MountainMovement {
        init {
            require(cost > 1) { "A mountain hex must cost more than a clear one" }
        }
    }
}

/** What a mountain gives its defender. */
sealed interface MountainDefense {
    /** The defender's combat factor is multiplied by [factor]. */
    data class MultiplyFactor(
        val factor: Int,
    ) : MountainDefense {
        init {
            require(factor > 1) { "Mountain multiplier must be greater than 1" }
        }
    }

    /** [bonus] is added to the defender's roll. */
    data class AddToRoll(
        val bonus: Int,
    ) : MountainDefense {
        init {
            require(bonus > 0) { "Mountain bonus must be positive" }
        }
    }
}

/** Whether a counter may move through hexes occupied by other counters: the [RuleBlock.PASS_OVER] block. */
sealed interface PassOverRule {
    /** Never: occupied hexes must be gone around. Enemy counters can never be passed. */
    data object Never : PassOverRule

    /** Through hexes with own surface counters, paying [extraCost] more for each. Never through enemies. */
    data class OwnSurface(
        val extraCost: Int,
    ) : PassOverRule {
        init {
            require(extraCost >= 0) { "Extra cost must not be negative" }
        }
    }
}
