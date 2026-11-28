package org.medleakcheck.record.domain

import androidx.annotation.StringRes
import java.text.NumberFormat
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import org.medleakcheck.record.R

/** Formats an ISO date (`2026-09-28`) or date-time (`2025-02-21T08:30:00`) for display; falls back to the raw text. */
fun formatDate(iso: String?, locale: Locale = Locale.getDefault()): String {
    if (iso.isNullOrBlank()) return ""
    val fmt = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)
    return try {
        if (iso.length > 10) LocalDateTime.parse(iso.substringBefore('.')).toLocalDate().format(fmt) else LocalDate.parse(iso).format(fmt)
    } catch (_: Exception) {
        iso
    }
}

fun formatCount(n: Long, locale: Locale = Locale.getDefault()): String = NumberFormat.getIntegerInstance(locale).format(n)

/** Which crowd sentence to show: "Only about 1 person ..." for a crowd of one, "About N people ..." otherwise. */
@StringRes
fun crowdSentenceRes(crowd: Long): Int = if (crowd <= 1L) R.string.crowd_one else R.string.crowd_many

/** Score 0-100 as a fraction for the gauge, clamped. */
fun gaugeFraction(score: Int): Float = score.coerceIn(0, 100) / 100f

/** A study duration like 120 months is shown in whole years when possible: (years?, value). */
fun durationParts(months: Int): Pair<Boolean, Int> = if (months >= 12 && months % 12 == 0) true to months / 12 else false to months

/** Bits of information with one decimal ("26.3"). */
fun formatBits(bits: Double, locale: Locale = Locale.getDefault()): String = String.format(locale, "%.1f", bits)
