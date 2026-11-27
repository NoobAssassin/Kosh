package com.example.domain.formatting

import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

object DateTimeFormatterUtil {
    private val indiaLocale = Locale.Builder().setLanguage("en").setRegion("IN").build()
    private val zoneId: ZoneId get() = ZoneId.systemDefault()

    private val dateFormatter = DateTimeFormatter.ofPattern("dd MMM yyyy", indiaLocale)
    private val shortDateFormatter = DateTimeFormatter.ofPattern("dd MMM", indiaLocale)
    private val timeFormatter = DateTimeFormatter.ofPattern("hh:mm a", indiaLocale)
    private val dateTimeFormatter = DateTimeFormatter.ofPattern("dd MMM yyyy, hh:mm a", indiaLocale)
    private val monthYearFormatter = DateTimeFormatter.ofPattern("MMMM yyyy", indiaLocale)

    fun formatDate(epochMillis: Long): String {
        val dt = Instant.ofEpochMilli(epochMillis).atZone(zoneId)
        return dt.format(dateFormatter)
    }

    fun formatShortDate(epochMillis: Long): String {
        val dt = Instant.ofEpochMilli(epochMillis).atZone(zoneId)
        return dt.format(shortDateFormatter)
    }

    fun formatTime(epochMillis: Long): String {
        val dt = Instant.ofEpochMilli(epochMillis).atZone(zoneId)
        return dt.format(timeFormatter)
    }

    fun formatDateTime(epochMillis: Long): String {
        val dt = Instant.ofEpochMilli(epochMillis).atZone(zoneId)
        return dt.format(dateTimeFormatter)
    }

    fun formatMonthYear(year: Int, month: Int): String {
        return YearMonth.of(year, month).format(monthYearFormatter)
    }

    fun monthBoundsMillis(year: Int, month: Int): Pair<Long, Long> {
        val ym = YearMonth.of(year, month)
        val start = ym.atDay(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
        val end = ym.plusMonths(1).atDay(1).atStartOfDay(zoneId).toInstant().toEpochMilli() - 1L
        return start to end
    }

    fun currentYearMonth(): Pair<Int, Int> {
        val now = LocalDate.now(zoneId)
        return now.year to now.monthValue
    }

    fun toLocalDate(epochMillis: Long): LocalDate {
        return Instant.ofEpochMilli(epochMillis).atZone(zoneId).toLocalDate()
    }
}
