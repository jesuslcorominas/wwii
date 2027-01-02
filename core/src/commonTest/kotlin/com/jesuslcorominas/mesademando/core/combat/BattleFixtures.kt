package com.jesuslcorominas.mesademando.core.combat

import com.jesuslcorominas.mesademando.core.catalog.CounterId
import com.jesuslcorominas.mesademando.core.catalog.CounterType
import com.jesuslcorominas.mesademando.core.game.GameRng
import com.jesuslcorominas.mesademando.core.game.RngState
import com.jesuslcorominas.mesademando.core.map.HexCoord
import com.jesuslcorominas.mesademando.core.ruleset.CombatSystem
import com.jesuslcorominas.mesademando.core.ruleset.LoserOutcome
import kotlin.test.assertTrue
import kotlin.test.fail

/** Battles built by hand for the combat systems, away from any map. */
object BattleFixtures {
    val SCALED_FACES = listOf(2, 3, 3, 4, 4, 5)
    val TEN_FACES = (0..9).toList()

    val scaled = ScaledDieResolver(CombatSystem.ScaledDie(SCALED_FACES, maxCountersPerSide = 2))
    val unitRetreat = UnitRollsResolver(CombatSystem.UnitRolls(TEN_FACES), LoserOutcome.Retreat(true, true), 8)
    val unitEliminated = UnitRollsResolver(CombatSystem.UnitRolls(TEN_FACES), LoserOutcome.Eliminated, null)

    /** Attackers stand in row 0, defenders in row 1: (q, 0) touches (q - 1, 1) and (q, 1). */
    fun attacker(
        n: Int,
        factor: Int,
        type: CounterType = CounterType.LAND,
        q: Int = n,
        bonus: Int = 0,
    ) = Fighter(CounterId("A-$n"), type, HexCoord(q, 0), factor, rollBonus = bonus)

    fun defender(
        n: Int,
        factor: Int,
        type: CounterType = CounterType.LAND,
        q: Int = n,
        bonus: Int = 0,
    ) = Fighter(CounterId("D-$n"), type, HexCoord(q, 1), factor, rollBonus = bonus)

    fun battle(
        attackers: List<Fighter>,
        defenders: List<Fighter>,
        kind: BattleKind = BattleKind.SURFACE,
    ) = Battle(kind, attackers, defenders)

    /** A combined attack: a land counter and an aircraft with [attackerFactor] against one defender. */
    fun combined(
        attackerFactor: Int,
        defender: Fighter,
    ) = Battle(
        BattleKind.COMBINED,
        listOf(
            Fighter(CounterId("A-1"), CounterType.LAND, HexCoord(1, 0), attackerFactor),
            Fighter(CounterId("A-2"), CounterType.AIR, HexCoord(2, 0), attackerFactor),
        ),
        listOf(defender),
    )
}

/** Gives the faces of the test in order and fails if the system throws more or a face its die does not have. */
class ScriptedFaces(
    vararg faces: Int,
) : FaceSource {
    private val left = ArrayDeque(faces.toList())

    override fun roll(faces: List<Int>): Int {
        val face = left.removeFirstOrNull() ?: fail("The combat threw more dice than scripted")
        assertTrue(face in faces, "Face $face is not on the die $faces")
        return face
    }

    val allUsed: Boolean get() = left.isEmpty()
}

/** A fair die from the game's generator, for the simulations that check the odds. */
class SeededFaces(
    seed: Long,
) : FaceSource {
    private var state = RngState.seeded(seed)

    override fun roll(faces: List<Int>): Int {
        val (index, next) = GameRng.nextInt(state, faces.size)
        state = next
        return faces[index]
    }
}
