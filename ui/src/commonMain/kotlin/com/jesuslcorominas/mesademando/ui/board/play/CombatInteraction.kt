package com.jesuslcorominas.mesademando.ui.board.play

import com.jesuslcorominas.mesademando.core.catalog.CounterId
import com.jesuslcorominas.mesademando.core.combat.Battle
import com.jesuslcorominas.mesademando.core.combat.Combat
import com.jesuslcorominas.mesademando.core.combat.CombatPreview
import com.jesuslcorominas.mesademando.core.diplomacy.DiplomacyEvent
import com.jesuslcorominas.mesademando.core.game.ActionResult
import com.jesuslcorominas.mesademando.core.game.CounterLocation
import com.jesuslcorominas.mesademando.core.game.GameAction
import com.jesuslcorominas.mesademando.core.game.GameEvent
import com.jesuslcorominas.mesademando.core.game.GameState
import com.jesuslcorominas.mesademando.core.map.HexCoord
import com.jesuslcorominas.mesademando.core.nation.NationId
import com.jesuslcorominas.mesademando.core.nation.Side

/** What the player is doing in the combat phase. */
sealed interface CombatSelection {
    data object None : CombatSelection

    /**
     * A combat being put together: [attackers] against the counters of [targets], with what the engine says
     * of it ([preview]: its odds, or why it is not legal).
     */
    data class Declaring(
        val side: Side,
        val targets: List<HexCoord>,
        val attackers: List<CounterId>,
        val preview: CombatPreview,
    ) : CombatSelection {
        val action: GameAction.DeclareCombat get() = GameAction.DeclareCombat(side, targets, attackers)

        val legal: CombatPreview.Legal? get() = preview as? CombatPreview.Legal
    }

    /**
     * An advance after combat proposed: [counter] into [hex], with the engine's result of playing it now
     * (an advance throws no die). The open advance stays in the state until the next combat or the end of
     * the phase.
     */
    data class Advancing(
        val side: Side,
        val counter: CounterId,
        val hex: HexCoord,
        val result: ActionResult.Applied,
    ) : CombatSelection {
        val action: GameAction.AdvanceAfterCombat get() = GameAction.AdvanceAfterCombat(side, counter, hex)
    }

    /** [action] brings [nations] into the war: the player has to confirm it in a dialog. [back] is where Cancel goes. */
    data class ConfirmWar(
        val back: CombatSelection,
        val action: GameAction,
        val nations: List<NationId>,
    ) : CombatSelection

    /**
     * A combat already played: the dice of [result] are rolling on the screen. The engine has already applied it,
     * so the map shows the game as it was [before] it until the dice stop: no loss, retreat or change of hands is
     * seen before the roll ends.
     */
    data class Rolling(
        val result: CombatResult,
        val before: GameState,
    ) : CombatSelection

    /** A combat already played, shown until the player goes on. */
    data class Result(
        val result: CombatResult,
    ) : CombatSelection
}

/** A combat the engine has just played: the [battle] it was and the [events] it gave. */
data class CombatResult(
    val battle: Battle,
    val events: List<GameEvent>,
)

/** What the screen has to do after an interaction of the combat phase, besides showing the new selection. */
sealed interface CombatEffect {
    data object Nothing : CombatEffect

    /** Apply [action] to the game; for a combat, [battle] is the one its preview gave. */
    data class Apply(
        val action: GameAction,
        val battle: Battle? = null,
    ) : CombatEffect

    /** Zoom the camera in to the play level, centred on [hex]. */
    data class ZoomTo(
        val hex: HexCoord,
    ) : CombatEffect
}

/** A new selection of the combat phase and what to do with it. */
data class CombatOutcome(
    val selection: CombatSelection,
    val effect: CombatEffect = CombatEffect.Nothing,
)

/**
 * The rules of the board's taps in the combat phase, as a pure function of the game and the current
 * selection (ADR 0031). It decides no game rule: the candidates come from [CombatOptions], whether a combat
 * is legal and its odds from [Combat.preview], and what an advance does from the engine ([PlayLog.preview]).
 * A combat is never applied to preview it: the engine would throw its dice.
 *
 * The phase is the one whose actions include [GameAction.DeclareCombat] ([canPlay]), played by the sides
 * in [humanSides].
 */
class CombatInteraction(
    private val humanSides: Set<Side>,
) {
    /** Whether the active side of [log] fights on this screen now. */
    fun canPlay(log: PlayLog): Boolean {
        val state = log.state
        return !state.isOver &&
            state.activeSide in humanSides &&
            GameAction.DeclareCombat::class in log.context.ruleset.actionsIn(state.phase)
    }

    /**
     * A tap on [hex]. Below the play zoom ([closeEnough] false) a tap on a target or on a counter that can
     * attack only asks to zoom in on it.
     */
    fun tap(
        log: PlayLog,
        selection: CombatSelection,
        hex: HexCoord,
        closeEnough: Boolean,
    ): CombatOutcome {
        if (!canPlay(log)) return CombatOutcome(CombatSelection.None)
        val context = log.context
        val state = log.state
        val targets = CombatOptions.targets(context, state)
        val own = ownReadyAt(log, hex)
        if (!closeEnough) {
            val worthZooming = hex in targets || own != null || advancerOrHex(log, hex)
            return CombatOutcome(selection, if (worthZooming) CombatEffect.ZoomTo(hex) else CombatEffect.Nothing)
        }
        return when (selection) {
            is CombatSelection.ConfirmWar, is CombatSelection.Rolling -> CombatOutcome(selection)
            is CombatSelection.Declaring -> declaringTap(log, selection, hex, targets, own)
            is CombatSelection.Advancing -> advancingTap(log, selection, hex, targets, own)
            is CombatSelection.Result, CombatSelection.None -> idleTap(log, hex, targets, own)
        }
    }

    /**
     * The combat of the first open obligation, as a tap on the first open target its counter alone can attack
     * would propose it.
     */
    fun pickObligation(log: PlayLog): CombatOutcome {
        if (!canPlay(log)) return CombatOutcome(CombatSelection.None)
        val (obliged, open) =
            Combat.openObligations(log.context, log.state).entries.firstOrNull()
                ?: return CombatOutcome(CombatSelection.None)
        return proposeObligation(log, obliged, open)
    }

    /**
     * Going to [obligation] from the list of the panel: the camera on its counter and the combat of its first
     * open target the counter alone can attack, with the counter among the attackers, so that the map marks it
     * and its other open targets. Nothing when the obligation is no longer open.
     */
    fun goToObligation(
        log: PlayLog,
        obligation: Obligation,
    ): CombatOutcome {
        if (!canPlay(log)) return CombatOutcome(CombatSelection.None)
        val counter = obligation.counter
        val open = Combat.openObligations(log.context, log.state)[counter] ?: return CombatOutcome(CombatSelection.None)
        val hex = log.state.hexOf(counter) ?: return CombatOutcome(CombatSelection.None)
        val target = open.firstOrNull { Combat.canAttackAlone(log.context, log.state, counter, it) }
        val proposal = target?.let { CombatOptions.proposal(log.context, log.state, listOf(it)) }.orEmpty()
        val attackers = if (counter in proposal) proposal else listOf(counter)
        val selection = target?.let { rebuild(log, listOf(it), attackers) } ?: CombatSelection.None
        return CombatOutcome(selection, CombatEffect.ZoomTo(hex))
    }

    /**
     * «Roll the dice» or «Advance»: plays the selection, after the dialog if it brings nations into the war.
     * A combat the engine does not accept is not played.
     */
    fun confirm(selection: CombatSelection): CombatOutcome =
        when (selection) {
            is CombatSelection.Declaring -> {
                val legal = selection.legal
                when {
                    legal == null -> CombatOutcome(selection)
                    else -> confirmOrAsk(selection, selection.action, legal.events, legal.battle)
                }
            }
            is CombatSelection.Advancing -> confirmOrAsk(selection, selection.action, selection.result.events, null)
            is CombatSelection.ConfirmWar -> CombatOutcome(selection.back, apply(selection.back, selection.action))
            else -> CombatOutcome(selection)
        }

    /** Back one step: the dialog to what asked for it, anything else to nothing. A rolling combat is not interrupted. */
    fun cancel(selection: CombatSelection): CombatOutcome =
        CombatOutcome(
            when (selection) {
                is CombatSelection.ConfirmWar -> selection.back
                is CombatSelection.Rolling -> selection
                else -> CombatSelection.None
            },
        )

    /** [battle] has just been played from [before] and gave [events]: the dice roll. */
    fun rolled(
        battle: Battle,
        events: List<GameEvent>,
        before: GameState,
    ): CombatSelection = CombatSelection.Rolling(CombatResult(battle, events), before)

    /**
     * The game the map shows with [selection] on [log]: while the dice roll, the one before the combat; once they
     * stop (or with anything else selected), the game as it is.
     */
    fun boardState(
        log: PlayLog,
        selection: CombatSelection,
    ): GameState = (selection as? CombatSelection.Rolling)?.before ?: log.state

    /** The dice stopped: the result shows. */
    fun stopRolling(selection: CombatSelection): CombatSelection =
        if (selection is CombatSelection.Rolling) CombatSelection.Result(selection.result) else selection

    /**
     * After a result («Continue») or an advance: the next advance to propose if one is open, or nothing.
     * The first counter of the open advance that the engine lets into the first hex it can reach.
     */
    fun next(log: PlayLog): CombatSelection {
        if (!canPlay(log)) return CombatSelection.None
        val open = log.state.combat.pendingAdvance ?: return CombatSelection.None
        for (hex in open.hexes) {
            for (counter in open.counters) {
                advance(log, counter, hex)?.let { return it }
            }
        }
        return CombatSelection.None
    }

    private fun idleTap(
        log: PlayLog,
        hex: HexCoord,
        targets: Set<HexCoord>,
        own: CounterId?,
    ): CombatOutcome {
        if (hex in targets) return CombatOutcome(declare(log, listOf(hex)) ?: CombatSelection.None)
        val open = own?.let { Combat.openObligations(log.context, log.state)[it] }
        if (own != null && open != null) return proposeObligation(log, own, open)
        return CombatOutcome(CombatSelection.None)
    }

    /**
     * The combat of the first [open] target of [obliged] that it alone can attack: an obligation stays open while
     * there is one, but the first of its list may be a hex it cannot attack, such as one with only aircraft.
     */
    private fun proposeObligation(
        log: PlayLog,
        obliged: CounterId,
        open: List<HexCoord>,
    ): CombatOutcome {
        val target =
            open.firstOrNull { Combat.canAttackAlone(log.context, log.state, obliged, it) }
                ?: return CombatOutcome(CombatSelection.None)
        return CombatOutcome(declare(log, listOf(target)) ?: CombatSelection.None)
    }

    private fun declaringTap(
        log: PlayLog,
        selection: CombatSelection.Declaring,
        hex: HexCoord,
        targets: Set<HexCoord>,
        own: CounterId?,
    ): CombatOutcome {
        val context = log.context
        val state = log.state
        if (hex in selection.targets) {
            val rest = selection.targets - hex
            if (rest.isEmpty()) return CombatOutcome(CombatSelection.None)
            val attackers = selection.attackers.filter { it in CombatOptions.attackers(context, state, rest) }
            return CombatOutcome(rebuild(log, rest, attackers.ifEmpty { CombatOptions.proposal(context, state, rest) }))
        }
        if (hex in targets) return CombatOutcome(rebuild(log, selection.targets + hex, selection.attackers))
        if (own != null) {
            if (own in selection.attackers) {
                val rest = selection.attackers - own
                if (rest.isEmpty()) return CombatOutcome(CombatSelection.None)
                return CombatOutcome(rebuild(log, selection.targets, rest))
            }
            if (own in CombatOptions.attackers(context, state, selection.targets)) {
                return CombatOutcome(rebuild(log, selection.targets, selection.attackers + own))
            }
        }
        return CombatOutcome(CombatSelection.None)
    }

    private fun advancingTap(
        log: PlayLog,
        selection: CombatSelection.Advancing,
        hex: HexCoord,
        targets: Set<HexCoord>,
        own: CounterId?,
    ): CombatOutcome {
        val open = log.state.combat.pendingAdvance ?: return idleTap(log, hex, targets, own)
        if (hex == selection.hex) return confirm(selection)
        if (hex in open.hexes) {
            val proposal =
                advance(log, selection.counter, hex)
                    ?: open.counters.firstNotNullOfOrNull { advance(log, it, hex) }
            return CombatOutcome(proposal ?: selection)
        }
        val counter = log.state.countersAt(hex).firstOrNull { it in open.counters }
        if (counter != null) {
            val proposal =
                advance(log, counter, selection.hex)
                    ?: open.hexes.firstNotNullOfOrNull { advance(log, counter, it) }
            return CombatOutcome(proposal ?: selection)
        }
        return idleTap(log, hex, targets, own)
    }

    private fun confirmOrAsk(
        selection: CombatSelection,
        action: GameAction,
        events: List<GameEvent>,
        battle: Battle?,
    ): CombatOutcome {
        val wars = events.filterIsInstance<DiplomacyEvent.NationEnteredWar>().map { it.nation }
        return if (wars.isEmpty()) {
            CombatOutcome(selection, CombatEffect.Apply(action, battle))
        } else {
            CombatOutcome(CombatSelection.ConfirmWar(selection, action, wars))
        }
    }

    private fun apply(
        back: CombatSelection,
        action: GameAction,
    ): CombatEffect = CombatEffect.Apply(action, (back as? CombatSelection.Declaring)?.legal?.battle)

    private fun declare(
        log: PlayLog,
        targets: List<HexCoord>,
    ): CombatSelection.Declaring? {
        val attackers = CombatOptions.proposal(log.context, log.state, targets)
        if (attackers.isEmpty()) return null
        return rebuild(log, targets, attackers)
    }

    private fun rebuild(
        log: PlayLog,
        targets: List<HexCoord>,
        attackers: List<CounterId>,
    ): CombatSelection.Declaring =
        CombatSelection.Declaring(
            side = log.state.activeSide,
            targets = targets,
            attackers = attackers,
            preview = CombatOptions.preview(log.context, log.state, targets, attackers),
        )

    private fun advance(
        log: PlayLog,
        counter: CounterId,
        hex: HexCoord,
    ): CombatSelection.Advancing? {
        val side = log.state.activeSide
        val result = log.preview(GameAction.AdvanceAfterCombat(side, counter, hex)) as? ActionResult.Applied
        return result?.let { CombatSelection.Advancing(side, counter, hex, it) }
    }

    private fun advancerOrHex(
        log: PlayLog,
        hex: HexCoord,
    ): Boolean {
        val open = log.state.combat.pendingAdvance ?: return false
        return hex in open.hexes || log.state.countersAt(hex).any { it in open.counters }
    }

    /** The counter of the active side on [hex] that has not fought, if any (the carrier of a stack). */
    private fun ownReadyAt(
        log: PlayLog,
        hex: HexCoord,
    ): CounterId? = log.state.countersAt(hex).firstOrNull { CombatOptions.isReady(log.context, log.state, it) }
}

/** Where [counter] is on the board, if it is. */
internal fun GameState.hexOf(counter: CounterId): HexCoord? = (locationOf(counter) as? CounterLocation.OnMap)?.hex
