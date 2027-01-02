package com.jesuslcorominas.mesademando.core.ai

/**
 * How the heuristic player plays: a level of difficulty as data. A game configuration keeps the [id]
 * (or the whole profile) and gives it to [HeuristicAi]; nothing in the interface needs to know what each
 * value means.
 *
 * @property id stable identifier, saved with the game configuration.
 * @property minAttackOdds lowest chance of winning (0 to 1) for an attack the player chooses freely, when the
 *   losers of a combat are not eliminated. When they are, the expected exchange decides instead (see
 *   [AttackJudge]). Attacks it is obliged to make (zones of control) do not look at it.
 * @property lossAversion how much an own counter lost weighs against an enemy counter lost. When the losers of
 *   a combat are eliminated, it is also how much margin an attack needs to be worth making.
 * @property cityAttackBonus value of taking or emptying a hex with a city, in counters, times the city value.
 * @property defenseWeight how much guarding a threatened own city weighs when moving and placing.
 * @property advanceWeight how much getting closer to enemy and objective cities weighs.
 * @property neutralInvasionRatio own land counters near a neutral's territory per counter of the neutral
 *   needed to invade it when it has a motive.
 * @property hostileNeutralRatio the same ratio when the neutral would join an enemy side.
 * @property blunderPermille chance, per thousand decisions, of taking one of the next best choices instead of
 *   the best one. Drawn from a generator derived from the game's seed.
 * @property budget limits on the work done per phase, which bound the time of a turn.
 */
data class AiProfile(
    val id: String,
    val minAttackOdds: Double,
    val lossAversion: Double,
    val cityAttackBonus: Double,
    val defenseWeight: Double,
    val advanceWeight: Double,
    val neutralInvasionRatio: Double,
    val hostileNeutralRatio: Double,
    val blunderPermille: Int,
    val budget: AiBudget = AiBudget(),
) {
    init {
        require(id.isNotBlank()) { "An AI profile needs an id" }
        require(minAttackOdds in 0.0..1.0) { "minAttackOdds must be between 0 and 1" }
        require(lossAversion >= 0.0 && cityAttackBonus >= 0.0) { "Weights must not be negative" }
        require(defenseWeight >= 0.0 && advanceWeight >= 0.0) { "Weights must not be negative" }
        require(neutralInvasionRatio > 0.0 && hostileNeutralRatio > 0.0) { "Ratios must be positive" }
        require(blunderPermille in 0..PERMILLE) { "blunderPermille must be between 0 and $PERMILLE" }
    }

    companion object {
        const val PERMILLE = 1000
    }
}

/**
 * Limits on the work of one phase. They are counts, not time, so the same game always gets the same
 * actions; the time they give is measured in the tests.
 *
 * @property maxActionsPerPhase actions tried in one phase, applied or rejected, before closing it.
 * @property maxMoveCandidates destinations checked in full (path, zone of control) per counter.
 * @property maxAttackSets attacker groups previewed per target hex.
 * @property maxZoneChecks moves into an enemy zone of control simulated per counter to see whether the attack
 *   that would follow is good enough.
 * @property maxAttackPlans enemy hexes per movement phase for which the player tries to gather counters around
 *   them for an attack.
 * @property maxPlanMovers counters moved next to one target for one attack plan.
 */
data class AiBudget(
    val maxActionsPerPhase: Int = 600,
    val maxMoveCandidates: Int = 8,
    val maxAttackSets: Int = 24,
    val maxZoneChecks: Int = 2,
    val maxAttackPlans: Int = 12,
    val maxPlanMovers: Int = 4,
) {
    init {
        require(maxActionsPerPhase > 0 && maxMoveCandidates > 0) { "Budget limits must be positive" }
        require(maxAttackSets > 0 && maxZoneChecks >= 0) { "Budget limits must be positive" }
        require(maxAttackPlans >= 0 && maxPlanMovers > 0) { "Budget limits must be positive" }
    }
}

/** The predefined levels, by stable id. */
object AiProfiles {
    val EASY =
        AiProfile(
            id = "easy",
            minAttackOdds = 0.4,
            lossAversion = 0.8,
            cityAttackBonus = 0.5,
            defenseWeight = 0.6,
            advanceWeight = 1.0,
            neutralInvasionRatio = 3.0,
            hostileNeutralRatio = 4.0,
            blunderPermille = 250,
            budget = AiBudget(maxMoveCandidates = 4, maxAttackSets = 12, maxZoneChecks = 1, maxAttackPlans = 6),
        )

    val NORMAL =
        AiProfile(
            id = "normal",
            minAttackOdds = 0.55,
            lossAversion = 1.0,
            cityAttackBonus = 1.0,
            defenseWeight = 1.0,
            advanceWeight = 1.0,
            neutralInvasionRatio = 3.0,
            hostileNeutralRatio = 4.0,
            blunderPermille = 0,
        )

    val HARD =
        AiProfile(
            id = "hard",
            minAttackOdds = 0.6,
            lossAversion = 1.2,
            cityAttackBonus = 1.5,
            defenseWeight = 1.3,
            advanceWeight = 1.1,
            neutralInvasionRatio = 2.5,
            hostileNeutralRatio = 3.5,
            blunderPermille = 0,
            budget =
                AiBudget(
                    maxMoveCandidates = 12,
                    maxAttackSets = 40,
                    maxZoneChecks = 3,
                    maxAttackPlans = 20,
                    maxPlanMovers = 5,
                ),
        )

    /** Every predefined level, from easiest to hardest. */
    val all: List<AiProfile> = listOf(EASY, NORMAL, HARD)

    /** The level a game gets when its configuration names none or an unknown one. */
    val default: AiProfile = NORMAL

    /** The predefined level with [id], or null if there is none. */
    fun byId(id: String): AiProfile? = all.firstOrNull { it.id == id }

    /** The predefined level with [id], or [default] if there is none. */
    fun byIdOrDefault(id: String?): AiProfile = id?.let(::byId) ?: default
}
