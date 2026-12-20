package com.jesuslcorominas.wwii.core.setup

import com.jesuslcorominas.wwii.core.catalog.TestCatalogs
import com.jesuslcorominas.wwii.core.map.CityId
import com.jesuslcorominas.wwii.core.map.TerritoryId
import com.jesuslcorominas.wwii.core.nation.NationId
import com.jesuslcorominas.wwii.core.nation.Side
import com.jesuslcorominas.wwii.core.ruleset.CityVictoryCondition
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The scenario fields of a setup and their checks against the catalog. */
class ScenarioValidationTest {
    private val base = TestSetups.valid()
    private val catalog = TestCatalogs.valid()
    private val aa = NationId("AA")
    private val bb = NationId("BB")
    private val cc = NationId("CC")
    private val zz = NationId("ZZ")

    /** The test setup with the given scenario fields; the base setup has none. */
    private fun build(
        activeNations: List<NationId>? = null,
        initialCityOwners: Map<CityId, NationId> = emptyMap(),
        initialStatus: Map<NationId, StartingStatus> = emptyMap(),
        region: List<TerritoryId>? = null,
        victory: List<CityVictoryCondition>? = null,
        specials: List<SpecialReinforcement> = base.specials,
        deployment: List<Deployment> = base.deployment,
        reinforcements: List<Reinforcement> = base.reinforcements,
    ): GameSetup =
        GameSetup.build(
            base.id,
            base.name,
            base.catalogId,
            base.lastTurn,
            deployment,
            reinforcements,
            specials,
            catalog,
            region = region,
            activeNations = activeNations,
            initialCityOwners = initialCityOwners,
            initialStatus = initialStatus,
            victory = victory,
        )

    private fun issuesOf(
        activeNations: List<NationId>? = null,
        initialCityOwners: Map<CityId, NationId> = emptyMap(),
        initialStatus: Map<NationId, StartingStatus> = emptyMap(),
        specials: List<SpecialReinforcement> = base.specials,
    ): List<SetupIssue> =
        assertFailsWith<InvalidSetupException> {
            build(activeNations, initialCityOwners, initialStatus, specials = specials)
        }.issues

    @Test
    fun aSetupWithoutScenarioFieldsPlaysTheWholeCatalog() {
        assertNull(base.region)
        assertNull(base.activeNations)
        assertNull(base.victory)
        assertTrue(base.initialCityOwners.isEmpty())
        assertTrue(base.initialStatus.isEmpty())
        assertTrue(catalog.nations.all { base.isActive(it.id) })
        assertEquals(Side.WESTERN_ALLIES, base.startingSideOf(bb, catalog))
    }

    @Test
    fun scenarioFieldsAreKept() {
        val owners = mapOf(CityId("bravo-port") to aa)
        val status = mapOf(bb to StartingStatus(Side.AXIS, atWar = true))
        val victory = listOf(CityVictoryCondition.HoldAll(listOf(CityId("bravo-city"))))

        val setup =
            build(
                activeNations = listOf(aa, bb, cc),
                initialCityOwners = owners,
                initialStatus = status,
                region = listOf(TerritoryId("AA"), TerritoryId("BB")),
                victory = victory,
                specials = emptyList(),
            )

        assertEquals(listOf(aa, bb, cc), setup.activeNations)
        assertEquals(owners, setup.initialCityOwners)
        assertEquals(status, setup.initialStatus)
        assertEquals(victory, setup.victory)
        assertTrue(setup.inRegion(TerritoryId("BB")))
        assertTrue(!setup.inRegion(TerritoryId("BC")))
        assertEquals(Side.AXIS, setup.startingSideOf(bb, catalog))
    }

    @Test
    fun scenarioFieldsAreOwnCopies() {
        val region = mutableListOf(TerritoryId("AA"), TerritoryId("BB"))
        val active = mutableListOf(aa, bb, cc)
        val owners = mutableMapOf(CityId("bravo-port") to aa)
        val status = mutableMapOf(aa to StartingStatus(Side.AXIS, atWar = true))
        val setup =
            build(
                activeNations = active,
                initialCityOwners = owners,
                initialStatus = status,
                region = region,
                specials = emptyList(),
            )

        region.clear()
        active.clear()
        owners.clear()
        status.clear()

        assertEquals(listOf(TerritoryId("AA"), TerritoryId("BB")), setup.region)
        assertEquals(listOf(aa, bb, cc), setup.activeNations)
        assertEquals(mapOf(CityId("bravo-port") to aa), setup.initialCityOwners)
        assertEquals(mapOf(aa to StartingStatus(Side.AXIS, atWar = true)), setup.initialStatus)
    }

    @Test
    fun activeNationsMustBeAKnownNonEmptyListWithoutRepeats() {
        assertEquals(listOf<SetupIssue>(SetupIssue.EmptyActiveNations), issuesOf(activeNations = emptyList()))
        assertEquals(
            listOf<SetupIssue>(SetupIssue.DuplicateActiveNation(aa), SetupIssue.UnknownNation(zz)),
            issuesOf(activeNations = listOf(aa, aa, bb, cc, zz)),
        )
    }

    @Test
    fun everythingTheSetupNamesMustBeActive() {
        // Without CC nor BB: the reinforcement of CC, the deployment and the specials of BB, the owner
        // and the status all name inactive nations.
        assertEquals(
            listOf<SetupIssue>(
                SetupIssue.InactiveNation(bb, "deployment"),
                SetupIssue.InactiveNation(cc, "reinforcement"),
                SetupIssue.InactiveNation(bb, "special late-bravo"),
                SetupIssue.InactiveNation(bb, "special bravo-volunteers"),
                SetupIssue.InactiveNation(bb, "special bravo-joins-axis"),
                SetupIssue.InactiveNation(bb, "nationStatus"),
                SetupIssue.InactiveNation(bb, "cityOwners"),
            ),
            issuesOf(
                activeNations = listOf(aa),
                initialCityOwners = mapOf(CityId("alfa-city") to bb),
                initialStatus = mapOf(bb to StartingStatus(Side.WESTERN_ALLIES, atWar = true)),
            ),
        )
    }

    @Test
    fun statusAndOwnersNameKnownNations() {
        assertEquals(
            listOf<SetupIssue>(SetupIssue.UnknownNation(zz)),
            issuesOf(
                initialCityOwners = mapOf(CityId("alfa-city") to zz),
                initialStatus = mapOf(zz to StartingStatus(Side.AXIS, atWar = true)),
            ),
        )
    }

    @Test
    fun aNeutralIsNotAtWar() {
        assertEquals(
            listOf<SetupIssue>(SetupIssue.NeutralAtWar(bb)),
            issuesOf(initialStatus = mapOf(bb to StartingStatus(Side.NEUTRAL, atWar = true))),
        )
    }

    @Test
    fun specialSidesFollowTheStartingSideOfTheScenario() {
        // The scenario puts BB on the Axis from the start: joining the Axis is no change any more.
        val issues = issuesOf(initialStatus = mapOf(bb to StartingStatus(Side.AXIS, atWar = true)))

        assertTrue(SetupIssue.InvalidSide(SpecialId("bravo-joins-axis"), bb, Side.AXIS) in issues)
        assertTrue(SetupIssue.InvalidSide(SpecialId("bravo-volunteers"), bb, Side.AXIS) in issues)
    }
}
