package com.jesuslcorominas.mesademando.ui.tutorial

import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.core.ruleset.RulesPreset
import com.jesuslcorominas.mesademando.ui.newgame.AiDifficulty
import com.jesuslcorominas.mesademando.ui.newgame.GameLibrary
import com.jesuslcorominas.mesademando.ui.newgame.GameSession
import com.jesuslcorominas.mesademando.ui.newgame.NewGameModel
import com.jesuslcorominas.mesademando.ui.newgame.PlayableSetup
import com.jesuslcorominas.mesademando.ui.newgame.Seat
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * The game of the tutorial as `data/tutorial/tutorial.json` writes it: ids of the data, not checked against them
 * until [resolve].
 */
@Serializable
data class TutorialDefinition(
    val formatVersion: Int,
    val setup: String,
    /** Side the person plays, by its name in the data (the lower case name of a [Side]). */
    val side: String,
    val ruleset: String,
    val difficulty: String,
    val seed: Long,
) {
    /**
     * The tutorial these ids name in [library]. Unlike a saved game, nothing falls back to a default: an id that
     * does not match throws [IllegalArgumentException] with the reason.
     */
    fun resolve(library: GameLibrary): Tutorial {
        require(formatVersion == FORMAT_VERSION) { "Unknown tutorial format version $formatVersion" }
        val playable = requireNotNull(library.setups.firstOrNull { it.setup.id == setup }) { "Unknown setup $setup" }
        val person =
            requireNotNull(Side.entries.firstOrNull { it.name.lowercase() == side }) { "Unknown side $side" }
        require(person in playable.sides) { "Side $side does not play in $setup" }
        return Tutorial(
            library = library,
            setup = playable,
            side = person,
            preset =
                requireNotNull(playable.presets.firstOrNull { it.id == ruleset }) {
                    "No ruleset $ruleset fits $setup"
                },
            difficulty =
                requireNotNull(AiDifficulty.entries.firstOrNull { it.profileId == difficulty }) {
                    "Unknown difficulty $difficulty"
                },
            seed = seed,
        )
    }

    companion object {
        private const val FORMAT_VERSION = 1

        private val json = Json { ignoreUnknownKeys = true }

        /** Throws [IllegalArgumentException] if [text] is not a definition. */
        fun decode(text: String): TutorialDefinition = json.decodeFromString(serializer(), text)
    }
}

/** A [TutorialDefinition] matched with the data of [library]. */
class Tutorial(
    private val library: GameLibrary,
    val setup: PlayableSetup,
    /** Side the person plays; the AI plays the others. */
    val side: Side,
    val preset: RulesPreset,
    val difficulty: AiDifficulty,
    val seed: Long,
) {
    /** This tutorial with the data of [library], the same ones named in another language. */
    fun inLibrary(library: GameLibrary): Tutorial {
        if (library === this.library) return this
        val named = library.setups.first { it.setup.id == setup.setup.id }
        return Tutorial(library, named, side, named.preset(preset.id), difficulty, seed)
    }

    /** A new game of the tutorial: every call gives the same initial state. */
    fun session(): GameSession =
        NewGameModel
            .initial(library, setup.setup.id)
            .selectPreset(preset.id)
            .selectDifficulty(difficulty)
            .copy(seats = setup.sides.associateWith { if (it == side) Seat.YOU else Seat.AI })
            .start(seed)
}
