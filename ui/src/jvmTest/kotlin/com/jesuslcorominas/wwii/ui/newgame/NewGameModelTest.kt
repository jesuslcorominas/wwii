package com.jesuslcorominas.wwii.ui.newgame

import com.jesuslcorominas.wwii.core.ai.AiProfiles
import com.jesuslcorominas.wwii.core.game.GameEngine
import com.jesuslcorominas.wwii.core.game.PlayerId
import com.jesuslcorominas.wwii.core.nation.Side
import com.jesuslcorominas.wwii.core.ruleset.AfterLastTurn
import com.jesuslcorominas.wwii.core.ruleset.RuleBlock
import com.jesuslcorominas.wwii.core.ruleset.json.RulesJson
import com.jesuslcorominas.wwii.ui.TestData
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NewGameModelTest {
    private val documents = TestData.documents()
    private val library by lazy { GameLibrary.of(documents) }
    private val presetIds by lazy { documents.rulesets.map { RulesJson.decode(it).id } }

    @Test
    fun optionsComeFromTheRealData() {
        val setup = library.setups.single()
        assertEquals("europe-1939", setup.setup.id)
        assertEquals(18, setup.setup.turns)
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
        val setup = twoSides.setups.single()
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
                .single()
                .presets
                .map { it.id }

        // The files read the other way round give the same list.
        val reversed = GameLibrary.of(documents.copy(rulesets = documents.rulesets.reversed()))
        assertEquals(
            byOrder,
            reversed.setups
                .single()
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
                .single()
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
        val sides = library.setups.first().sides
        val side = sides.first()
        var model = NewGameModel.initial(library)
        val visited =
            (1..sides.size + 1).map {
                model = model.selectSeat(side, model.nextSeat(side))
                model.seats.getValue(side)
            }
        val players = (2..sides.size).map { Seat.Player(it) }
        assertEquals(players + Seat.AI + Seat.YOU, visited)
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
}
