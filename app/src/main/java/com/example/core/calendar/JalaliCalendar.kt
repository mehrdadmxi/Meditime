package com.example.core.calendar

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

data class JalaliDate(
    val year: Int,
    val month: Int,
    val day: Int,
)

object JalaliCalendar {

    private val jalaliMonthsFa = listOf(
        "فروردین", "اردیبهشت", "خرداد", "تیر", "مرداد", "شهریور",
        "مهر", "آبان", "آذر", "دی", "بهمن", "اسفند"
    )

    private val jalaliMonthsEn = listOf(
        "Farvardin", "Ordibehesht", "Khordad", "Tir", "Mordad", "Shahrivar",
        "Mehr", "Aban", "Azar", "Dey", "Bahman", "Esfand"
    )

    private val gregorianMonthsFa = listOf(
        "ژانویه", "فوریه", "مارس", "آوریل", "مه", "ژوئن",
        "ژوئیه", "اوت", "سپتامبر", "اکتبر", "نوامبر", "دسامبر"
    )

    private val weekdaysFa = mapOf(
        DayOfWeek.SATURDAY to "شنبه",
        DayOfWeek.SUNDAY to "یکشنبه",
        DayOfWeek.MONDAY to "دوشنبه",
        DayOfWeek.TUESDAY to "سه‌شنبه",
        DayOfWeek.WEDNESDAY to "چهارشنبه",
        DayOfWeek.THURSDAY to "پنج‌شنبه",
        DayOfWeek.FRIDAY to "جمعه",
    )

    private val weekdaysShortFa = mapOf(
        DayOfWeek.SATURDAY to "ش",
        DayOfWeek.SUNDAY to "ی",
        DayOfWeek.MONDAY to "د",
        DayOfWeek.TUESDAY to "س",
        DayOfWeek.WEDNESDAY to "چ",
        DayOfWeek.THURSDAY to "پ",
        DayOfWeek.FRIDAY to "ج",
    )

    fun gregorianToJalali(date: LocalDate): JalaliDate {
        val gy = date.year
        val gm = date.monthValue
        val gd = date.dayOfMonth

        val gDaysInMonth = intArrayOf(0, 31, 59, 90, 120, 151, 181, 212, 243, 273, 304, 334)
        val gy2 = if (gm > 2) gy + 1 else gy
        var days = 355666 + (365 * gy) + ((gy2 + 3) / 4) - ((gy2 + 99) / 100) + ((gy2 + 399) / 400) + gd + gDaysInMonth[gm - 1]
        var jy = -1595 + (33 * (days / 12053))
        days %= 12053
        jy += 4 * (days / 1461)
        days %= 1461
        if (days > 365) {
            jy += (days - 1) / 365
            days = (days - 1) % 365
        }
        val jm: Int
        val jd: Int
        if (days < 186) {
            jm = 1 + (days / 31)
            jd = 1 + (days % 31)
        } else {
            jm = 7 + ((days - 186) / 30)
            jd = 1 + ((days - 186) % 30)
        }
        return JalaliDate(jy, jm, jd)
    }

    fun toLocalizedDigits(input: String, isPersian: Boolean): String {
        if (!isPersian) return input
        val persianDigits = charArrayOf('۰', '۱', '۲', '۳', '۴', '۵', '۶', '۷', '۸', '۹')
        val sb = StringBuilder(input.length)
        for (ch in input) {
            if (ch in '0'..'9') {
                sb.append(persianDigits[ch - '0'])
            } else {
                sb.append(ch)
            }
        }
        return sb.toString()
    }

    fun formatInt(value: Int, isPersian: Boolean): String =
        toLocalizedDigits(value.toString(), isPersian)

    fun formatDate(
        date: LocalDate,
        calendarType: String,
        isPersian: Boolean,
        includeWeekday: Boolean = true,
    ): String {
        val weekday = if (includeWeekday) {
            if (isPersian) weekdaysFa[date.dayOfWeek].orEmpty() + "، "
            else date.dayOfWeek.name.lowercase().replaceFirstChar { it.uppercase() }.take(3) + ", "
        } else ""

        return if (calendarType == "jalali") {
            val j = gregorianToJalali(date)
            val monthName = if (isPersian) jalaliMonthsFa[j.month - 1] else jalaliMonthsEn[j.month - 1]
            val formatted = "$weekday${j.day} $monthName ${j.year}"
            toLocalizedDigits(formatted, isPersian)
        } else {
            val formatted = if (isPersian) {
                "$weekday${date.dayOfMonth} ${gregorianMonthsFa[date.monthValue - 1]} ${date.year}"
            } else {
                date.format(DateTimeFormatter.ofPattern("EEE, MMM d, yyyy", Locale.US))
            }
            toLocalizedDigits(formatted, isPersian)
        }
    }

    fun formatShortDate(date: LocalDate, calendarType: String, isPersian: Boolean): String {
        return if (calendarType == "jalali") {
            val j = gregorianToJalali(date)
            val raw = String.format(Locale.US, "%04d/%02d/%02d", j.year, j.month, j.day)
            toLocalizedDigits(raw, isPersian)
        } else {
            val raw = date.format(DateTimeFormatter.ofPattern("yyyy/MM/dd", Locale.US))
            toLocalizedDigits(raw, isPersian)
        }
    }

    fun formatTime(timeStr: String, is24h: Boolean, isPersian: Boolean): String {
        val parsed = runCatching { LocalTime.parse(timeStr) }.getOrNull() ?: return toLocalizedDigits(timeStr, isPersian)
        val raw = if (is24h) {
            parsed.format(DateTimeFormatter.ofPattern("HH:mm", Locale.US))
        } else {
            val hour12 = if (parsed.hour % 12 == 0) 12 else parsed.hour % 12
            val suffix = if (isPersian) {
                if (parsed.hour < 12) "ق.ظ" else "ب.ظ"
            } else {
                if (parsed.hour < 12) "AM" else "PM"
            }
            String.format(Locale.US, "%d:%02d %s", hour12, parsed.minute, suffix)
        }
        return toLocalizedDigits(raw, isPersian)
    }

    fun formatEpochMillisTime(millis: Long, is24h: Boolean, isPersian: Boolean): String {
        val localTime = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalTime()
        val raw = localTime.format(DateTimeFormatter.ofPattern("HH:mm", Locale.US))
        return formatTime(raw, is24h, isPersian)
    }

    fun weekdayLabel(isoDay: Int, isPersian: Boolean, short: Boolean = false): String {
        val dow = DayOfWeek.of(isoDay)
        return if (isPersian) {
            if (short) weekdaysShortFa[dow].orEmpty() else weekdaysFa[dow].orEmpty()
        } else {
            val name = dow.name.lowercase().replaceFirstChar { it.uppercase() }
            if (short) name.take(2) else name.take(3)
        }
    }
}
