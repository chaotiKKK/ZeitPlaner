package de.zeitplaner.app.domain.planner

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class PeriodTest {

    @Test
    fun isoWeeks_usesCorrectNumberOfWeeks() {
        assertEquals(53, IsoWeeks.weeksInYear(2020)) // leap year starting on Wednesday
        assertEquals(52, IsoWeeks.weeksInYear(2021))
        assertEquals(52, IsoWeeks.weeksInYear(2024))
        assertEquals(52, IsoWeeks.weeksInYear(2025))
        assertEquals(53, IsoWeeks.weeksInYear(2026)) // January 1 is a Thursday
        assertEquals(52, IsoWeeks.weeksInYear(2027))
    }

    @Test
    fun weekRef_resolvesIsoWeekBoundaries() {
        assertEquals(WeekRef(2020, 53), IsoWeeks.weekRef(LocalDate.of(2021, 1, 3)))
        assertEquals(WeekRef(2021, 1), IsoWeeks.weekRef(LocalDate.of(2021, 1, 4)))
        assertEquals(WeekRef(2026, 1), IsoWeeks.weekRef(LocalDate.of(2025, 12, 29)))
        assertEquals(WeekRef(2026, 1), IsoWeeks.weekRef(LocalDate.of(2026, 1, 1)))
        assertEquals(WeekRef(2026, 53), IsoWeeks.weekRef(LocalDate.of(2026, 12, 31)))
        // January 1, 2027 is a Friday and still belongs to ISO week 53 of 2026.
        assertEquals(WeekRef(2026, 53), IsoWeeks.weekRef(LocalDate.of(2027, 1, 1)))
        assertEquals(WeekRef(2027, 1), IsoWeeks.weekRef(LocalDate.of(2027, 1, 4)))
    }

    @Test
    fun weekStart_returnsMondayOfIsoWeek() {
        assertEquals(LocalDate.of(2021, 1, 4), WeekRef(2021, 1).startDate())
        assertEquals(LocalDate.of(2020, 12, 28), WeekRef(2020, 53).startDate())
        assertEquals(LocalDate.of(2025, 12, 29), WeekRef(2026, 1).startDate())
        assertEquals(LocalDate.of(2026, 3, 2), WeekRef(2026, 10).startDate())
    }

    @Test
    fun weekRef_rejectsWeeksThatDoNotExistInYear() {
        assertThrows(IllegalArgumentException::class.java) { WeekRef(2025, 53) }
        assertThrows(IllegalArgumentException::class.java) { WeekRef(2026, 54) }
        assertThrows(IllegalArgumentException::class.java) { WeekRef(2026, 0) }
    }

    @Test
    fun weekRef_plusWeeks_crossesYearBoundary() {
        assertEquals(WeekRef(2027, 1), WeekRef(2026, 53).plusWeeks(1))
        assertEquals(WeekRef(2027, 1), WeekRef(2026, 52).plusWeeks(2))
        assertEquals(WeekRef(2026, 1), WeekRef(2025, 52).plusWeeks(1))
        assertEquals(WeekRef(2026, 53), WeekRef(2026, 1) + 52)
    }

    @Test
    fun weekSpan_countsWeeksAcrossYears() {
        val span = WeekSpan(WeekRef(2026, 53), WeekRef(2027, 2))
        assertEquals(3, span.weeks)
        assertEquals(listOf(WeekRef(2026, 53), WeekRef(2027, 1), WeekRef(2027, 2)), span.weekRefs().toList())
        assertEquals(listOf(WeekRef(2026, 53)), span.weeksInYear(2026))
        assertEquals(listOf(WeekRef(2027, 1), WeekRef(2027, 2)), span.weeksInYear(2027))
        assertTrue(WeekRef(2027, 2) in span)
        assertEquals(LocalDate.of(2027, 1, 17), span.endDateInclusive)
    }

    @Test
    fun quarterSpans_use13WeeksAnd53WeekYears() {
        assertEquals(WeekSpan(WeekRef(2026, 1), WeekRef(2026, 13)), PeriodResolver.quarter(2026, 1))
        assertEquals(WeekSpan(WeekRef(2026, 14), WeekRef(2026, 26)), PeriodResolver.quarter(2026, 2))
        assertEquals(WeekSpan(WeekRef(2026, 27), WeekRef(2026, 39)), PeriodResolver.quarter(2026, 3))
        assertEquals(WeekSpan(WeekRef(2026, 40), WeekRef(2026, 53)), PeriodResolver.quarter(2026, 4))
        assertEquals(WeekSpan(WeekRef(2025, 40), WeekRef(2025, 52)), PeriodResolver.quarter(2025, 4))
        assertThrows(IllegalArgumentException::class.java) { PeriodResolver.quarter(2026, 5) }
    }

    @Test
    fun monthSpans_useWeeksWhoseThursdayFallsInMonth() {
        assertEquals(WeekSpan(WeekRef(2026, 1), WeekRef(2026, 5)), PeriodResolver.month(2026, 1))
        assertEquals(WeekSpan(WeekRef(2026, 6), WeekRef(2026, 9)), PeriodResolver.month(2026, 2))
        assertEquals(WeekSpan(WeekRef(2026, 10), WeekRef(2026, 13)), PeriodResolver.month(2026, 3))
        assertEquals(WeekSpan(WeekRef(2026, 49), WeekRef(2026, 53)), PeriodResolver.month(2026, 12))
        assertEquals(WeekSpan(WeekRef(2027, 9), WeekRef(2027, 12)), PeriodResolver.month(2027, 3))
        assertThrows(IllegalArgumentException::class.java) { PeriodResolver.month(2026, 13) }
    }

    @Test
    fun weekListParser_parsesListsRangesAndSeparators() {
        assertEquals(listOf(10, 12, 13, 14), WeekListParser.parse("10, 12–14"))
        assertEquals(listOf(5, 6, 7, 9), WeekListParser.parse("kw 5 bis 7; 9"))
        assertEquals(listOf(1, 2, 3), WeekListParser.parse("KW 1-3"))
        assertEquals(listOf(7), WeekListParser.parse(" 7 "))
        assertEquals(emptyList<Int>(), WeekListParser.parse(""))
        assertEquals(emptyList<Int>(), WeekListParser.parse("   "))
    }

    @Test
    fun weekListParser_rejectsInvalidInput() {
        assertNull(WeekListParser.parse("0"))
        assertNull(WeekListParser.parse("54"))
        assertNull(WeekListParser.parse("14-12"))
        assertNull(WeekListParser.parse("abc"))
        assertNull(WeekListParser.parse("10, xyz"))
        assertNull(WeekListParser.parse("10-"))
    }

    @Test
    fun weekListParser_formatsCompressedRangesAndRoundTrips() {
        assertEquals("10, 12–14", WeekListParser.format(listOf(14, 10, 12, 13, 12)))
        assertEquals("5–7", WeekListParser.format(listOf(5, 6, 7)))
        assertEquals("", WeekListParser.format(emptyList()))
        val weeks = listOf(1, 2, 3, 10, 11, 53)
        assertEquals(weeks, WeekListParser.parse(WeekListParser.format(weeks)))
    }
}
