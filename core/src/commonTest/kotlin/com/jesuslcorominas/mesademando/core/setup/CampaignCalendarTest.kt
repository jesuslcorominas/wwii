package com.jesuslcorominas.mesademando.core.setup

import com.jesuslcorominas.mesademando.core.catalog.TestCatalogs
import com.jesuslcorominas.mesademando.core.setup.json.SetupJson
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNull

class CampaignCalendarTest {
    private val calendar = CampaignCalendar(YearMonth(1939, 9), monthsPerTurn = 4)

    @Test
    fun eachTurnCoversItsMonthsAcrossYears() {
        assertEquals(TurnPeriod(YearMonth(1939, 9), YearMonth(1939, 12)), calendar.periodOf(1))
        assertEquals(TurnPeriod(YearMonth(1940, 1), YearMonth(1940, 4)), calendar.periodOf(2))
        assertEquals(TurnPeriod(YearMonth(1941, 5), YearMonth(1941, 8)), calendar.periodOf(6))
        val monthly = CampaignCalendar(YearMonth(1940, 11), monthsPerTurn = 1)
        assertEquals(TurnPeriod(YearMonth(1941, 2), YearMonth(1941, 2)), monthly.periodOf(4))
    }

    @Test
    fun consecutiveTurnsLeaveNoGap() {
        for (turn in 1..17) {
            assertEquals(calendar.periodOf(turn).last.plus(1), calendar.periodOf(turn + 1).first, "turn $turn")
        }
    }

    @Test
    fun invalidValuesAreRejected() {
        assertFailsWith<IllegalArgumentException> { YearMonth(1939, 0) }
        assertFailsWith<IllegalArgumentException> { YearMonth(1939, 13) }
        assertFailsWith<IllegalArgumentException> { CampaignCalendar(YearMonth(1939, 9), 0) }
        assertFailsWith<IllegalArgumentException> { calendar.periodOf(0) }
    }

    @Test
    fun theCalendarIsOptionalInTheSetupAndRoundTrips() {
        val catalog = TestCatalogs.valid()
        assertNull(SetupJson.decode(TestSetups.VALID, catalog).calendar)

        val text = TestSetups.VALID.replace("\"turns\": 4,", "\"turns\": 4, $CALENDAR,")
        val setup = SetupJson.decode(text, catalog)

        assertEquals(CampaignCalendar(YearMonth(1943, 1), 3), setup.calendar)
        assertEquals(setup, SetupJson.decode(SetupJson.encode(setup), catalog))
    }

    @Test
    fun anInvalidCalendarIsAMalformedSetup() {
        val catalog = TestCatalogs.valid()
        for (broken in listOf(
            CALENDAR.replace("\"startMonth\": 1", "\"startMonth\": 13"),
            CALENDAR.replace("\"monthsPerTurn\": 3", "\"monthsPerTurn\": 0"),
        )) {
            val text = TestSetups.VALID.replace("\"turns\": 4,", "\"turns\": 4, $broken,")
            val error = assertFailsWith<InvalidSetupException>(text) { SetupJson.decode(text, catalog) }
            assertIs<SetupIssue.MalformedDocument>(error.issues.single(), text)
        }
    }

    private companion object {
        const val CALENDAR = "\"calendar\": { \"startYear\": 1943, \"startMonth\": 1, \"monthsPerTurn\": 3 }"
    }
}
