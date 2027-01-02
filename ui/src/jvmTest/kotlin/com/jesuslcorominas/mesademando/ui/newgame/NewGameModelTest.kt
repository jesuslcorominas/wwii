package com.jesuslcorominas.mesademando.ui.newgame

import com.jesuslcorominas.mesademando.core.ai.AiProfiles
import com.jesuslcorominas.mesademando.core.game.GameEngine
import com.jesuslcorominas.mesademando.core.game.PlayerId
import com.jesuslcorominas.mesademando.core.nation.Side
import com.jesuslcorominas.mesademando.core.ruleset.AfterLastTurn
import com.jesuslcorominas.mesademando.core.ruleset.CityVictoryCondition
import com.jesuslcorominas.mesademando.core.ruleset.RuleBlock
import com.jesuslcorominas.mesademando.core.ruleset.json.RulesJson
import com.jesuslcorominas.mesademando.core.victory.VictoryGoals
import com.jesuslcorominas.mesademando.ui.TestData
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NewGameModelTest {
    private val documents = TestData.documents()
    private val library by lazy { GameLibrary.of(documents) }
    private val presetIds by lazy { documents.rulesets.map { RulesJson.decode(it).id } }

    @Test
    fun optionsComeFromTheRealData() {
        val setup = library.setups.first()
        assertEquals("europe-1939", setup.setup.id)
        assertEquals(18, setup.setup.lastTurn)
        // Every preset of data/rulesets/ fits the campaign, in the order the data give them.
        assertEquals(presetIds.toSet(), setup.presets.map { it.id }.toSet())
        assertEquals(listOf("europe-1939-classic", "europe-1939-advanced"), setup.presets.map { it.id })
        // The playing sides are the catalog's, in its order, without neutrals.
        assertEquals(setup.catalog.playingSides, setup.sides)
        assertTrue(Side.NEUTRAL !in setup.sides)
        assertEquals(3, setup.sides.size)
    }

    @Test
    fun anotherDataSetGivesOtherOptionsWithTheSameCode() {
        // The same theatre with the third side folded into the second one: two sides, and only the presets
        // whose turn order still fits.
        val catalogText = documents.catalogs.single()
        val third = Side.USSR.name.lowercase()
        val second = Side.WESTERN_ALLIES.name.lowercase()
        val twoSideCatalog = catalogText.replace("\"side\": \"$third\"", "\"side\": \"$second\"")
        val twoSideRules =
            documents.rulesets.map {
                it.replace("\"sides\": [\"axis\", \"$third\", \"$second\"]", "\"sides\": [\"axis\", \"$second\"]")
            }
        val twoSideSetups = documents.setups.map { it.replace("\"side\": \"$third\"", "\"side\": \"$second\"") }
        val twoSides =
            GameLibrary.of(
                documents.copy(catalogs = listOf(twoSideCatalog), setups = twoSideSetups, rulesets = twoSideRules),
            )
        val setup = twoSides.setups.first()
        assertEquals(listOf(Side.AXIS, Side.WESTERN_ALLIES), setup.sides)
        assertTrue(setup.presets.isNotEmpty())
        val model = NewGameModel.initial(twoSides)
        assertEquals(mapOf(Side.AXIS to Seat.YOU, Side.WESTERN_ALLIES to Seat.AI), model.seats)
        assertEquals(setOf(Side.AXIS), model.start(seed = 3).yourSides)
    }

    @Test
    fun presetsComeInTheOrderOfTheirDataNotOfTheFiles() {
        val byOrder =
            library.setups
                .first()
                .presets
                .map { it.id }

        // The files read the other way round give the same list.
        val reversed = GameLibrary.of(documents.copy(rulesets = documents.rulesets.reversed()))
        assertEquals(
            byOrder,
            reversed.setups
                .first()
                .presets
                .map { it.id },
        )

        // Without an order of their own, the presets keep the order of the files.
        val unordered = documents.rulesets.map { it.replace(Regex("\\n  \"order\": \\d+,"), "") }
        assertTrue(unordered.none { "\"order\"" in it })
        assertEquals(
            unordered.map { RulesJson.decode(it).id },
            GameLibrary
                .of(documents.copy(rulesets = unordered))
                .setups
                .first()
                .presets
                .map { it.id },
        )
    }

    @Test
    fun dataWithoutAFittingPresetOfferNothing() {
        assertTrue(GameLibrary.of(documents.copy(rulesets = emptyList())).setups.isEmpty())
        assertTrue(GameLibrary.of(documents.copy(maps = emptyList())).setups.isEmpty())
    }

    @Test
    fun initialChoices() {
        val model = NewGameModel.initial(library)
        val setup = library.setups.first()
        assertEquals(setup.presets.first().id, model.presetId)
        assertEquals(
            setup.presets
                .first()
                .config.victory.afterLastTurn,
            model.afterLastTurn,
        )
        assertEquals(Seat.YOU, model.seats.getValue(setup.sides.first()))
        assertTrue(setup.sides.drop(1).all { model.seats[it] == Seat.AI })
        assertEquals(AiDifficulty.NORMAL, model.difficulty)
        assertFalse(model.optionsExpanded)
        assertTrue(model.rulesDescription.isPlainPreset)
    }

    @Test
    fun startBuildsTheConfigOfTheChosenOptions() {
        val (base, other) = library.setups.first().presets
        val model =
            NewGameModel
                .initial(library)
                .selectPreset(base.id)
                .selectBlockSource(RuleBlock.COMBAT, other.id)
                .selectBlockSource(RuleBlock.TRANSPORT, other.id)
                .selectAfterLastTurn(AfterLastTurn.KEEP_PLAYING)
                .selectDifficulty(AiDifficulty.HARD)
        val expected =
            base.build(
                blocks = mapOf(RuleBlock.COMBAT to other, RuleBlock.TRANSPORT to other),
                afterLastTurn = AfterLastTurn.KEEP_PLAYING,
            )
        val session = model.start(seed = 42)
        assertEquals(expected, session.context.ruleset.config)
        assertEquals(expected, session.initialState.rules)
        assertEquals(GameEngine(session.context).start(42), session.initialState)
        assertEquals("hard", session.aiProfileId)
        assertEquals(base, session.rules.base)
        assertEquals(setOf(RuleBlock.COMBAT, RuleBlock.TRANSPORT), session.rules.changedBlocks.keys)
        assertEquals(AfterLastTurn.KEEP_PLAYING, session.rules.afterLastTurn)
    }

    @Test
    fun seatsGoToTheirPlayers() {
        val sides = library.setups.first().sides
        val model =
            NewGameModel
                .initial(library)
                .selectSeat(sides[1], Seat.YOU)
        val session = model.start(seed = 7)
        assertEquals(setOf(sides[0], sides[1]), session.seats.sidesOf(GameSession.YOU))
        assertEquals(sides.drop(2).toSet(), session.seats.sidesOf(GameSession.AI))
        assertEquals(sides, session.sides)
    }

    @Test
    fun aGameNeedsOneSideOfYours() {
        val sides = library.setups.first().sides
        val allAi = sides.fold(NewGameModel.initial(library)) { model, side -> model.selectSeat(side, Seat.AI) }
        assertFalse(allAi.canStart)
        assertTrue(allAi.showsDifficulty)
        assertFailsWith<IllegalStateException> { allAi.start(seed = 1) }

        val allYours = sides.fold(allAi) { model, side -> model.selectSeat(side, Seat.YOU) }
        assertTrue(allYours.canStart)
        assertFalse(allYours.showsDifficulty)
        val session = allYours.start(seed = 1)
        assertNull(session.seats.seats[GameSession.AI])
        assertEquals("normal", session.aiProfileId)
    }

    @Test
    fun tappingASeatGoesThroughThePlayersAndThenTheAi() {
        val (first, second, third) = library.setups.first().sides

        fun taps(
            start: NewGameModel,
            side: Side,
            count: Int,
        ): List<Seat> {
            var model = start
            return List(count) {
                model = model.selectSeat(side, model.nextSeat(side))
                model.seats.getValue(side)
            }
        }
        val initial = NewGameModel.initial(library)
        // One player so far: the second side can join them, be a new player 2 or go to the AI.
        assertEquals(listOf(Seat.YOU, Seat.Player(2), Seat.AI, Seat.YOU), taps(initial, second, 4))
        // With players 1 and 2 taken, the third side can also be a new player 3.
        val two = initial.selectSeat(second, Seat.Player(2))
        assertEquals(listOf(Seat.YOU, Seat.Player(2), Seat.Player(3), Seat.AI), taps(two, third, 4))
        // The only player goes to the AI and back: there is no player 2 to be without a player 1.
        assertEquals(listOf(Seat.AI, Seat.YOU), taps(initial, first, 2))
    }

    @Test
    fun playersAreNumberedWithoutGaps() {
        val sides = library.setups.first().sides
        val three =
            NewGameModel
                .initial(library)
                .selectSeat(sides[1], Seat.Player(2))
                .selectSeat(sides[2], Seat.Player(3))
        // Player 2 goes to the AI: player 3 becomes player 2.
        val gap = three.selectSeat(sides[1], Seat.AI)
        assertEquals(mapOf(sides[0] to Seat.YOU, sides[1] to Seat.AI, sides[2] to Seat.Player(2)), gap.seats)
        assertEquals(setOf(sides[2]), gap.start(seed = 1).seats.sidesOf(GameSession.playerId(2)))

        // Whatever is tapped, the players are always 1, 2… up to their count.
        val random = Random(26)
        var model = NewGameModel.initial(library)
        repeat(300) {
            val side = sides[random.nextInt(sides.size)]
            model = model.selectSeat(side, model.nextSeat(side))
            val numbers =
                model.seats.values
                    .filterIsInstance<Seat.Player>()
                    .map { it.number }
                    .toSet()
            assertEquals((1..numbers.size).toSet(), numbers, "Seats ${model.seats}")
        }
    }

    @Test
    fun oneHumanPlayerIsNotHotseat() {
        val sides = library.setups.first().sides
        val single = NewGameModel.initial(library).selectSeat(sides[1], Seat.YOU)
        assertFalse(single.isHotseat)
        val session = single.start(seed = 3)
        assertFalse(session.isHotseat)
        assertEquals(listOf(GameSession.YOU), session.humanPlayers)
        assertEquals(setOf(sides[0], sides[1]), session.yourSides)
    }

    @Test
    fun hotseatSeatsGoToNumberedPlayers() {
        val sides = library.setups.first().sides
        val model = NewGameModel.initial(library).selectSeat(sides[1], Seat.Player(2))
        assertTrue(model.isHotseat)
        assertTrue(model.canStart)
        val session = model.start(seed = 5)
        val second = GameSession.playerId(2)
        assertEquals(PlayerId("local-2"), second)
        assertEquals(setOf(sides[0]), session.seats.sidesOf(GameSession.YOU))
        assertEquals(setOf(sides[1]), session.seats.sidesOf(second))
        assertEquals(sides.drop(2).toSet(), session.seats.sidesOf(GameSession.AI))
        assertTrue(session.isHotseat)
        assertEquals(listOf(GameSession.YOU, second), session.humanPlayers)
        assertEquals(setOf(sides[0], sides[1]), session.yourSides)
        assertEquals(2, GameSession.playerNumber(second))
        assertNull(GameSession.playerNumber(GameSession.AI))
    }

    @Test
    fun changingTheBasePresetDropsBlocksThatNowComeFromIt() {
        val (first, second) = library.setups.first().presets
        val model =
            NewGameModel
                .initial(library)
                .selectBlockSource(RuleBlock.COMBAT, second.id)
                .selectPreset(second.id)
        assertTrue(model.blockSources.isEmpty())
        assertEquals(second, model.sourceOf(RuleBlock.COMBAT))
        val back =
            model
                .selectBlockSource(
                    RuleBlock.MOUNTAIN,
                    first.id,
                ).selectBlockSource(RuleBlock.MOUNTAIN, second.id)
        assertTrue(back.blockSources.isEmpty())
    }

    @Test
    fun difficultyIdsAreTheAiProfileIds() {
        // Every difficulty selects an AI profile of core, and the default one is a real profile too.
        AiDifficulty.entries.forEach { difficulty ->
            assertEquals(difficulty.profileId, AiProfiles.byId(difficulty.profileId)?.id, "Profile of $difficulty")
        }
        assertEquals(AiProfiles.byIdOrDefault(null).id, AiDifficulty.NORMAL.profileId)
    }

    /** What [model] says it takes to win is what the engine will judge in the game it starts. */
    private fun assertGoalsOfTheGame(model: NewGameModel) {
        val context = model.start(seed = 1).context
        assertEquals(VictoryGoals.of(context), model.victoryGoals(), "${model.setupId} ${model.rulesConfig}")
        assertEquals(
            context.cityVictory.filterIsInstance<CityVictoryCondition.HoldAll>().map { it.cities },
            model.victoryGoals().keyCities,
        )
    }

    @Test
    fun howToWinIsThatOfTheGameWithEverySetupPresetAndOption() {
        for (setup in library.setups) {
            val opened = NewGameModel.initial(library, setup.setup.id)
            for (preset in setup.presets) {
                val model = opened.selectPreset(preset.id)
                assertGoalsOfTheGame(model)
                for (source in setup.presets) {
                    RuleBlock.entries.forEach { assertGoalsOfTheGame(model.selectBlockSource(it, source.id)) }
                }
                for (rule in AfterLastTurn.entries) {
                    assertEquals(rule, model.selectAfterLastTurn(rule).victoryGoals().afterLastTurn)
                }
            }
        }
    }

    @Test
    fun theCityVictoryBlockOfAnotherPresetChangesHowToWin() {
        val model = NewGameModel.initial(library)
        val other = model.setup.presets.first { it.config.cityVictory != model.preset.config.cityVictory }
        val changed = model.selectBlockSource(RuleBlock.CITY_VICTORY, other.id)

        assertNotEquals(model.victoryGoals(), changed.victoryGoals())
        assertEquals(model.selectPreset(other.id).victoryGoals().endGoals, changed.victoryGoals().endGoals)
    }
}
