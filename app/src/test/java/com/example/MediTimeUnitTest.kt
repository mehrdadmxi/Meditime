package com.example

import com.example.core.calendar.JalaliCalendar
import com.example.core.calendar.JalaliDate
import com.example.data.local.AuditEntry
import com.example.data.local.LocalJsonCodec
import com.example.data.local.ScheduleTimeDose
import com.example.data.local.SnoozeEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], manifest = Config.NONE)
class MediTimeUnitTest {

    @Test
    fun jalaliConversion_knownNowruzDatesMatchExpected() {
        // 2024-03-20 (leap year 1402 ended on Esfand 29) -> 1403/01/01
        assertEquals(JalaliDate(1403, 1, 1), JalaliCalendar.gregorianToJalali(LocalDate.of(2024, 3, 20)))
        // 2025-03-21 (1403 was leap year -> 1404/01/01)
        assertEquals(JalaliDate(1404, 1, 1), JalaliCalendar.gregorianToJalali(LocalDate.of(2025, 3, 21)))
        // 2026-03-21 -> 1405/01/01
        assertEquals(JalaliDate(1405, 1, 1), JalaliCalendar.gregorianToJalali(LocalDate.of(2026, 3, 21)))
        // 2023-03-21 -> 1402/01/01
        assertEquals(JalaliDate(1402, 1, 1), JalaliCalendar.gregorianToJalali(LocalDate.of(2023, 3, 21)))
    }

    @Test
    fun localizedDigitsAndTimeFormatting_workForPersianAndEnglish() {
        val faTime24 = JalaliCalendar.formatTime("08:30", is24h = true, isPersian = true)
        assertEquals("۰۸:۳۰", faTime24)

        val faTime12Pm = JalaliCalendar.formatTime("14:05", is24h = false, isPersian = true)
        assertTrue(faTime12Pm.contains("ب.ظ"))
        assertTrue(faTime12Pm.contains("۲:۰۵"))

        val enTime12Am = JalaliCalendar.formatTime("00:15", is24h = false, isPersian = false)
        assertEquals("12:15 AM", enTime12Am)
    }

    @Test
    fun localJsonCodec_roundTripsSchedulesSnoozesAndAudits() {
        val schedules = listOf(
            ScheduleTimeDose(time = "08:00", dosageAmount = 1.0, dosageUnit = "قرص"),
            ScheduleTimeDose(time = "21:30", dosageAmount = 0.5, dosageUnit = "قرص")
        )
        val decodedSchedules = LocalJsonCodec.decodeScheduleEntries(LocalJsonCodec.encodeScheduleEntries(schedules))
        assertEquals(schedules, decodedSchedules)

        val snoozes = listOf(SnoozeEntry(snoozedAtMillis = 1_700_000_000_000L, snoozedUntilMillis = 1_700_000_600_000L, minutes = 10))
        val decodedSnoozes = LocalJsonCodec.decodeSnoozeHistory(LocalJsonCodec.encodeSnoozeHistory(snoozes))
        assertEquals(snoozes, decodedSnoozes)

        val audits = listOf(AuditEntry(timestampMillis = 1_700_000_100_000L, previousStatus = "upcoming", newStatus = "taken", note = "Manual"))
        val decodedAudits = LocalJsonCodec.decodeAuditHistory(LocalJsonCodec.encodeAuditHistory(audits))
        assertEquals(audits, decodedAudits)
    }
}
