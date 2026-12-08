package com.drivedash.util

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import kotlin.math.roundToInt

fun fmtDur(min: Double): String { val m = min.roundToInt(); return if (m < 60) "$m min" else "${m / 60} h ${m % 60} min" }
fun fmtKm(km: Double): String = String.format(Locale.getDefault(), if (km < 10) "%.1f km" else "%.0f km", km)
fun fmtEff(v: Double): String = String.format(Locale.getDefault(), "%.1f", v)
fun fmtRupees(v: Double): String = "₹" + String.format(Locale.getDefault(), "%,.0f", v)
fun fmtAmount(v: Double): String = String.format(Locale.getDefault(), "%.1f", v)
private val timeFmt = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
fun fmtTime(ms: Long): String = timeFmt.format(Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()))
private val dateFmt = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
fun fmtDate(ms: Long): String = dateFmt.format(Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()))
fun fmtAgo(ms: Long): String {
    val m = (System.currentTimeMillis() - ms) / 60_000
    return when { m < 1 -> "just now"; m < 60 -> "$m min ago"; m < 48 * 60 -> "${m / 60} h ago"; else -> "${m / 1440} days ago" }
}
