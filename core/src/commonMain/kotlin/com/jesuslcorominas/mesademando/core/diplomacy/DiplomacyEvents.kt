package com.jesuslcorominas.mesademando.core.diplomacy

import com.jesuslcorominas.mesademando.core.game.GameEvent
import com.jesuslcorominas.mesademando.core.game.Rejection
import com.jesuslcorominas.mesademando.core.nation.NationId
import com.jesuslcorominas.mesademando.core.nation.Side

/** Why a nation entered the war. */
sealed interface WarEntryCause {
    /** Its delayed entry came due: [turn] started. */
    data class Scheduled(
        val turn: Int,
    ) : WarEntryCause

    /** [aggressor] attacked it or entered its territory. */
    data class Attacked(
        val aggressor: NationId,
    ) : WarEntryCause
}

/** Events of the diplomatic state, for the turn summary of the interface. */
sealed interface DiplomacyEvent : GameEvent {
    /**
     * [nation] entered the war fighting for [side]. For a neutral, [side] is the one it joined, opposite
     * to its aggressor; for a nation with a delayed entry, its own side.
     */
    data class NationEnteredWar(
        val nation: NationId,
        val side: Side,
        val cause: WarEntryCause,
    ) : DiplomacyEvent
}

/** Why an aggression is not allowed. The rule that tried it (movement, combat) rejects its action. */
sealed interface DiplomacyRejection : Rejection {
    data class UnknownNation(
        val nation: NationId,
    ) : DiplomacyRejection {
        override val message get() = "Nation $nation is not in the game"
    }

    /** [nation] is not at war (a neutral, or a nation before its entry), so it cannot attack anybody. */
    data class AggressorNotAtWar(
        val nation: NationId,
    ) : DiplomacyRejection {
        override val message get() = "Nation $nation is not at war and cannot attack"
    }

    /** [target] fights on the side of [aggressor] or on an allied one. */
    data class NotAnEnemy(
        val aggressor: NationId,
        val target: NationId,
    ) : DiplomacyRejection {
        override val message get() = "Nation $aggressor cannot attack $target: they are not enemies"
    }

    /** [nation] is out of the war and its entry does not allow it to be attacked before its turn. */
    data class CannotBeAttacked(
        val nation: NationId,
    ) : DiplomacyRejection {
        override val message get() = "Nation $nation cannot be attacked before it enters the war"
    }
}
