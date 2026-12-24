package de.zeitplaner.app.domain.diabetes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class DiabetesDomainTest {

    private val settings = DiabetesSettings()

    // ---------------------------------------------------------------------------------------------
    // Conversion and validation
    // ---------------------------------------------------------------------------------------------

    @Test
    fun `converts mg per dL to mmol per liter and back`() {
        assertEquals(6.0, GlucoseCalculator.toMmolPerLiter(108.1092), 0.0001)
        assertEquals(180.182, GlucoseCalculator.toMgDl(10.0), 0.0001)
        assertEquals("112 mg/dL", GlucoseCalculator.format(112.4, GlucoseUnit.MG_DL))
        assertEquals("6,2 mmol/L", GlucoseCalculator.format(112.0, GlucoseUnit.MMOL_L))
    }

    @Test
    fun `parses user input in both units and rejects implausible values`() {
        assertEquals(112.0, GlucoseCalculator.parseInputToMgDl("112", GlucoseUnit.MG_DL)!!, 0.001)
        assertEquals(112.0, GlucoseCalculator.parseInputToMgDl("112,0", GlucoseUnit.MG_DL)!!, 0.001)
        assertEquals(111.71, GlucoseCalculator.parseInputToMgDl("6,2", GlucoseUnit.MMOL_L)!!, 0.01)
        assertNull(GlucoseCalculator.parseInputToMgDl("19", GlucoseUnit.MG_DL))
        assertNull(GlucoseCalculator.parseInputToMgDl("601", GlucoseUnit.MG_DL))
        assertNull(GlucoseCalculator.parseInputToMgDl("0", GlucoseUnit.MG_DL))
        assertNull(GlucoseCalculator.parseInputToMgDl("abc", GlucoseUnit.MG_DL))
        assertNull(GlucoseCalculator.parseInputToMgDl("", GlucoseUnit.MMOL_L))
    }

    @Test
    fun `validates default settings and rejects invalid thresholds`() {
        assertNull(GlucoseCalculator.validateSettings(settings))
        assertEquals(
            DiabetesSettingsError.ORDER,
            GlucoseCalculator.validateSettings(settings.copy(urgentLowMgDl = 75.0)),
        )
        assertEquals(
            DiabetesSettingsError.ORDER,
            GlucoseCalculator.validateSettings(settings.copy(targetHighMgDl = 250.0)),
        )
        assertEquals(
            DiabetesSettingsError.REPEAT_RANGE,
            GlucoseCalculator.validateSettings(settings.copy(repeatMinutes = 2)),
        )
        assertEquals(
            DiabetesSettingsError.URGENT_HIGH_RANGE,
            GlucoseCalculator.validateSettings(settings.copy(urgentHighMgDl = 500.0)),
        )
    }

    @Test
    fun `classifies values including inclusive target boundaries`() {
        assertEquals(GlucoseStatus.URGENT_LOW, GlucoseCalculator.statusFor(53.9, settings))
        assertEquals(GlucoseStatus.LOW, GlucoseCalculator.statusFor(54.0, settings))
        assertEquals(GlucoseStatus.LOW, GlucoseCalculator.statusFor(69.9, settings))
        assertEquals(GlucoseStatus.IN_RANGE, GlucoseCalculator.statusFor(70.0, settings))
        assertEquals(GlucoseStatus.IN_RANGE, GlucoseCalculator.statusFor(180.0, settings))
        assertEquals(GlucoseStatus.HIGH, GlucoseCalculator.statusFor(180.1, settings))
        assertEquals(GlucoseStatus.HIGH, GlucoseCalculator.statusFor(250.0, settings))
        assertEquals(GlucoseStatus.URGENT_HIGH, GlucoseCalculator.statusFor(250.1, settings))
    }

    // ---------------------------------------------------------------------------------------------
    // Freshness and trend
    // ---------------------------------------------------------------------------------------------

    @Test
    fun `freshness accepts readings up to 30 minutes old and small future skew`() {
        val now = 10_000_000_000L
        assertTrue(GlucoseCalculator.isFresh(now, now))
        assertTrue(GlucoseCalculator.isFresh(now - 30 * 60_000L, now))
        assertFalse(GlucoseCalculator.isFresh(now - 31 * 60_000L, now))
        assertTrue(GlucoseCalculator.isFresh(now + 4 * 60_000L, now))
        assertFalse(GlucoseCalculator.isFresh(now + 6 * 60_000L, now))
    }

    @Test
    fun `computes trend arrows from delta and time gap`() {
        val base = 1_000_000L
        fun trend(prev: Double, latest: Double, minutes: Long) = GlucoseCalculator.computeTrend(
            GlucosePoint(base, prev),
            GlucosePoint(base + minutes * 60_000L, latest),
        )

        assertEquals(GlucoseTrend.RISING_FAST, trend(100.0, 130.0, 10)!!.trend)
        assertEquals(GlucoseTrend.RISING, trend(100.0, 112.0, 10)!!.trend)
        assertEquals(GlucoseTrend.STABLE, trend(100.0, 104.0, 10)!!.trend)
        assertEquals(GlucoseTrend.FALLING, trend(100.0, 88.0, 10)!!.trend)
        assertEquals(GlucoseTrend.FALLING_FAST, trend(100.0, 70.0, 10)!!.trend)
        assertNull(GlucoseCalculator.computeTrend(null, GlucosePoint(base, 100.0)))
        assertNull(
            GlucoseCalculator.computeTrend(
                GlucosePoint(base, 100.0),
                GlucosePoint(base + 91 * 60_000L, 150.0),
            ),
        )
        val info = trend(100.0, 118.0, 15)!!
        assertEquals(15L, info.minutes)
        assertEquals(1.2, info.ratePerMinute, 0.0001)
    }

    // ---------------------------------------------------------------------------------------------
    // Statistics
    // ---------------------------------------------------------------------------------------------

    @Test
    fun `computes time in range below above and GMI for window`() {
        val start = 0L
        val end = 100 * 60_000L
        val points = listOf(
            GlucosePoint(10 * 60_000L, 50.0),  // urgent low
            GlucosePoint(20 * 60_000L, 65.0),  // low
            GlucosePoint(30 * 60_000L, 100.0), // in range
            GlucosePoint(40 * 60_000L, 150.0), // in range
            GlucosePoint(50 * 60_000L, 200.0), // high
            GlucosePoint(60 * 60_000L, 300.0), // urgent high
            GlucosePoint(70 * 60_000L, 110.0), // in range
            GlucosePoint(80 * 60_000L, 120.0), // in range
            GlucosePoint(90 * 60_000L, 130.0), // in range
            GlucosePoint(95 * 60_000L, 140.0), // in range
            GlucosePoint(96 * 60_000L, 90.0),  // in range
            GlucosePoint(97 * 60_000L, 135.0), // in range
            GlucosePoint(200 * 60_000L, 999.0), // outside window (ignored)
        )
        val stats = GlucoseCalculator.stats(points, start, end, settings)
        assertEquals(12, stats.count)
        assertEquals(8.0 / 12.0 * 100.0, stats.timeInRangePercent!!, 0.001)
        assertEquals(2.0 / 12.0 * 100.0, stats.belowRangePercent!!, 0.001)
        assertEquals(2.0 / 12.0 * 100.0, stats.aboveRangePercent!!, 0.001)
        assertEquals(1.0 / 12.0 * 100.0, stats.urgentLowPercent!!, 0.001)
        assertEquals(1.0 / 12.0 * 100.0, stats.urgentHighPercent!!, 0.001)
        assertEquals(50.0, stats.minMgDl!!, 0.001)
        assertEquals(300.0, stats.maxMgDl!!, 0.001)
        val mean = (50 + 65 + 100 + 150 + 200 + 300 + 110 + 120 + 130 + 140 + 90 + 135) / 12.0
        assertEquals(mean, stats.meanMgDl!!, 0.001)
        assertEquals(3.31 + 0.02392 * mean, stats.gmiPercent!!, 0.0001)
    }

    @Test
    fun `omits GMI for sparse data and returns empty stats for empty window`() {
        val sparse = (1..11).map { GlucosePoint(it * 1000L, 120.0) }
        val stats = GlucoseCalculator.stats(sparse, 0, 100_000, settings)
        assertEquals(11, stats.count)
        assertNull(stats.gmiPercent)
        val empty = GlucoseCalculator.stats(emptyList(), 0, 100_000, settings)
        assertEquals(0, empty.count)
        assertNull(empty.meanMgDl)
        assertNull(empty.timeInRangePercent)
    }

    // ---------------------------------------------------------------------------------------------
    // Alarm evaluator
    // ---------------------------------------------------------------------------------------------

    private val now = 1_700_000_000_000L
    private val alarmSettings = settings.copy(alarmsEnabled = true, repeatMinutes = 15)
    private val freshTime = now - 5 * 60_000L

    @Test
    fun `does not alarm when alarms are disabled or reading is stale`() {
        val disabled = GlucoseAlarmEvaluator.evaluate(50.0, freshTime, settings, GlucoseAlarmState(), now)
        assertFalse(disabled.shouldNotify)
        assertNull(disabled.alertLevel)

        val stale = GlucoseAlarmEvaluator.evaluate(
            50.0,
            now - 31 * 60_000L,
            alarmSettings,
            GlucoseAlarmState(),
            now,
        )
        assertFalse(stale.shouldNotify)
        assertEquals(GlucoseAlarmState(), stale.state)
    }

    @Test
    fun `alarms on low high and urgent values and stays silent in range`() {
        val inRange = GlucoseAlarmEvaluator.evaluate(120.0, freshTime, alarmSettings, GlucoseAlarmState(), now)
        assertFalse(inRange.shouldNotify)
        assertNull(inRange.state.lastAlertLevel)

        val low = GlucoseAlarmEvaluator.evaluate(62.0, freshTime, alarmSettings, GlucoseAlarmState(), now)
        assertTrue(low.shouldNotify)
        assertEquals(GlucoseStatus.LOW, low.alertLevel)
        assertEquals(GlucoseStatus.LOW, low.state.lastAlertLevel)
        assertEquals(now, low.state.lastAlertAt)

        val high = GlucoseAlarmEvaluator.evaluate(220.0, freshTime, alarmSettings, GlucoseAlarmState(), now)
        assertTrue(high.shouldNotify)
        assertEquals(GlucoseStatus.HIGH, high.alertLevel)

        val urgentHigh = GlucoseAlarmEvaluator.evaluate(280.0, freshTime, alarmSettings, GlucoseAlarmState(), now)
        assertEquals(GlucoseStatus.URGENT_HIGH, urgentHigh.alertLevel)
    }

    @Test
    fun `repeats after cooldown but not before`() {
        val first = GlucoseAlarmEvaluator.evaluate(200.0, freshTime, alarmSettings, GlucoseAlarmState(), now)
        val active = first.state

        val tooEarly = GlucoseAlarmEvaluator.evaluate(
            205.0,
            now + 5 * 60_000L,
            alarmSettings,
            active,
            now + 10 * 60_000L,
        )
        assertFalse(tooEarly.shouldNotify)
        assertEquals(active, tooEarly.state)

        val due = GlucoseAlarmEvaluator.evaluate(
            205.0,
            now + 15 * 60_000L,
            alarmSettings,
            active,
            now + 15 * 60_000L,
        )
        assertTrue(due.shouldNotify)
        assertEquals(GlucoseStatus.HIGH, due.alertLevel)
        assertEquals(now + 15 * 60_000L, due.state.lastAlertAt)
    }

    @Test
    fun `escalates immediately inside same episode`() {
        val low = GlucoseAlarmEvaluator.evaluate(62.0, freshTime, alarmSettings, GlucoseAlarmState(), now).state
        val urgent = GlucoseAlarmEvaluator.evaluate(
            48.0,
            now + 3 * 60_000L,
            alarmSettings,
            low,
            now + 3 * 60_000L,
        )
        assertTrue(urgent.shouldNotify)
        assertEquals(GlucoseStatus.URGENT_LOW, urgent.alertLevel)
        assertEquals(GlucoseStatus.URGENT_LOW, urgent.state.lastAlertLevel)
    }

    @Test
    fun `uses hysteresis before rearming an episode`() {
        val high = GlucoseAlarmEvaluator.evaluate(190.0, freshTime, alarmSettings, GlucoseAlarmState(), now).state
        // 178 is in range, but only 2 mg/dL below target high: hysteresis holds the episode.
        val hysteresis = GlucoseAlarmEvaluator.evaluate(
            178.0,
            now + 4 * 60_000L,
            alarmSettings,
            high,
            now + 4 * 60_000L,
        )
        assertFalse(hysteresis.shouldNotify)
        assertEquals(GlucoseStatus.HIGH, hysteresis.state.lastAlertLevel)

        // Back above target within the cooldown: still no new alarm.
        val backUp = GlucoseAlarmEvaluator.evaluate(
            182.0,
            now + 6 * 60_000L,
            alarmSettings,
            hysteresis.state,
            now + 6 * 60_000L,
        )
        assertFalse(backUp.shouldNotify)

        // Clear the episode by going 5 mg/dL below target high (175).
        val resolved = GlucoseAlarmEvaluator.evaluate(
            174.0,
            now + 8 * 60_000L,
            alarmSettings,
            hysteresis.state,
            now + 8 * 60_000L,
        )
        assertFalse(resolved.shouldNotify)
        assertNull(resolved.state.lastAlertLevel)
        assertNull(resolved.state.lastAlertAt)

        // A new excursion triggers immediately, independent of the old cooldown.
        val next = GlucoseAlarmEvaluator.evaluate(
            185.0,
            now + 9 * 60_000L,
            alarmSettings,
            resolved.state,
            now + 9 * 60_000L,
        )
        assertTrue(next.shouldNotify)
        assertEquals(GlucoseStatus.HIGH, next.alertLevel)
    }

    @Test
    fun `low hysteresis clears at low threshold plus 5`() {
        val low = GlucoseAlarmEvaluator.evaluate(60.0, freshTime, alarmSettings, GlucoseAlarmState(), now).state
        val stillEpisode = GlucoseAlarmEvaluator.evaluate(74.0, freshTime, alarmSettings, low, now + 2 * 60_000L)
        assertFalse(stillEpisode.shouldNotify)
        assertNotNull(stillEpisode.state.lastAlertLevel)

        val resolved = GlucoseAlarmEvaluator.evaluate(75.0, freshTime, alarmSettings, low, now + 2 * 60_000L)
        assertFalse(resolved.shouldNotify)
        assertNull(resolved.state.lastAlertLevel)
    }

    // ---------------------------------------------------------------------------------------------
    // CSV import/export
    // ---------------------------------------------------------------------------------------------

    private val berlin = ZoneId.of("Europe/Berlin")

    private fun millis(year: Int, month: Int, day: Int, hour: Int, minute: Int, second: Int = 0): Long =
        ZonedDateTime.of(year, month, day, hour, minute, second, 0, berlin).toInstant().toEpochMilli()

    @Test
    fun `parses German CSV with semicolons decimal comma and separate date and time columns`() {
        val csv = """
            Datum;Uhrzeit;Glukose (mmol/L);Notiz
            24.12.2026;08:15;6,2;nüchtern
            24.12.2026;12:30;8,1;nach dem Essen
            24.12.2026;15:00;5,0;
        """.trimIndent()
        val result = GlucoseCsv.parse(csv, berlin)
        assertEquals(0, result.skipped)
        assertEquals(3, result.rows.size)
        assertEquals(millis(2026, 12, 24, 8, 15), result.rows[0].timestamp)
        assertEquals(6.2 * 18.0182, result.rows[0].valueMgDl, 0.001)
        assertEquals("nüchtern", result.rows[0].note)
        assertEquals("nach dem Essen", result.rows[1].note)
        assertEquals("", result.rows[2].note)
    }

    @Test
    fun `parses headerless CSV with timestamp value unit and note`() {
        val csv = "2026-12-24T08:15:00;112;mg/dL;\"Frühstück; klein\"\n2026-12-24 10:00;6.5;mmol/L;\"mit \"\"Zitat\"\"\""
        val result = GlucoseCsv.parse(csv, berlin)
        assertEquals(0, result.skipped)
        assertEquals(2, result.rows.size)
        assertEquals(112.0, result.rows[0].valueMgDl, 0.001)
        assertEquals("Frühstück; klein", result.rows[0].note)
        assertEquals(6.5 * 18.0182, result.rows[1].valueMgDl, 0.001)
        assertEquals("mit \"Zitat\"", result.rows[1].note)
    }

    @Test
    fun `parses comma separated CSV with ISO timestamps and mg per dL header`() {
        val csv = "timestamp,glucose,unit,note\n2026-12-24T08:15:00+01:00,124,mg/dL,test\n"
        val result = GlucoseCsv.parse(csv, berlin)
        assertEquals(1, result.rows.size)
        assertEquals(millis(2026, 12, 24, 8, 15), result.rows[0].timestamp)
        assertEquals(124.0, result.rows[0].valueMgDl, 0.001)
    }

    @Test
    fun `skips rows without unit and invalid values with errors`() {
        val csv = """
            Zeitpunkt;Glukose;Notiz
            2026-12-24 08:00;112;ohne Einheit
            2026-12-24 08:05;6,2 mmol/L;mit Einheit
            2026-12-24 08:10;700 mg/dL;zu hoch
            kaputt;100 mg/dL;kein Datum
        """.trimIndent()
        val result = GlucoseCsv.parse(csv, berlin)
        assertEquals(1, result.rows.size)
        assertEquals(3, result.skipped)
        assertEquals(6.2 * 18.0182, result.rows[0].valueMgDl, 0.001)
        assertTrue(result.errors.size >= 3)
        assertTrue(result.errors.any { it.contains("Einheit") })
    }

    @Test
    fun `export roundtrips readings in both units`() {
        val rows = listOf(
            GlucoseExportRow(millis(2026, 12, 24, 8, 15), 112.0, "nüchtern; \"wichtig\""),
            GlucoseExportRow(millis(2026, 12, 24, 12, 30), 178.0, ""),
        )
        val csvMg = GlucoseCsv.export(rows, GlucoseUnit.MG_DL, berlin)
        assertTrue(csvMg.startsWith("Zeitpunkt;Glukose;Einheit;Notiz\n"))
        val parsedMg = GlucoseCsv.parse(csvMg, berlin)
        assertEquals(0, parsedMg.skipped)
        assertEquals(2, parsedMg.rows.size)
        assertEquals(112.0, parsedMg.rows[0].valueMgDl, 0.001)
        assertEquals("nüchtern; \"wichtig\"", parsedMg.rows[0].note)
        assertEquals(millis(2026, 12, 24, 8, 15), parsedMg.rows[0].timestamp)

        val csvMmol = GlucoseCsv.export(rows, GlucoseUnit.MMOL_L, berlin)
        val parsedMmol = GlucoseCsv.parse(csvMmol, berlin)
        assertEquals(2, parsedMmol.rows.size)
        assertEquals(112.0, parsedMmol.rows[0].valueMgDl, 1.0)
        assertEquals(178.0, parsedMmol.rows[1].valueMgDl, 1.0)
    }

    @Test
    fun `same CSV row yields same external id for deduplication`() {
        val csv = "2026-12-24T08:15:00;112;mg/dL;test\n"
        val first = GlucoseCsv.parse(csv, berlin).rows.single()
        val second = GlucoseCsv.parse(csv, berlin).rows.single()
        assertEquals(first.externalId, second.externalId)
        assertTrue(first.externalId.startsWith("csv:"))
    }

    @Test
    fun `headerless row with note keyword is parsed as data`() {
        val csv = """
            2026-12-24 08:15;112;mg/dL;Wert
            2026-12-24 09:00;120;mg/dL;Notiz
        """.trimIndent()
        val result = GlucoseCsv.parse(csv, berlin)
        assertEquals(0, result.skipped)
        assertEquals(2, result.rows.size)
        assertEquals(112.0, result.rows[0].valueMgDl, 0.001)
        assertEquals("Wert", result.rows[0].note)
        assertEquals("Notiz", result.rows[1].note)
    }

    @Test
    fun `tab delimiter wins tie with decimal comma`() {
        val csv = "2026-12-24T08:15:00\t6,2 mmol/L\n2026-12-24T10:00:00\t5,5 mmol/L"
        val result = GlucoseCsv.parse(csv, berlin)
        assertEquals(0, result.skipped)
        assertEquals(2, result.rows.size)
        assertEquals(6.2 * 18.0182, result.rows[0].valueMgDl, 0.001)
        assertEquals(5.5 * 18.0182, result.rows[1].valueMgDl, 0.001)
    }
}
