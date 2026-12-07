package dev.vulcanlauncher.ext.horizon

import android.content.Context
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.ceil
import kotlin.math.roundToInt

data class WorldCity(val code: String, val name: String, val tzId: String)

data class HorizonSnapshot(
    val year: Int,
    val dayOfYear: Int,
    val daysInYear: Int,
    val daysLeft: Int,
    val yearPctFloat: Float,
    val yearPctInt: Int,
    val quarterLabel: String,
    val monthIndex: Int,
    val monthPctInt: Int,
    val weekOfYear: Int,
    val weeksInYear: Int,
    val dayPctInt: Int,
    val countdownTitle: String,
    val countdownTargetMs: Long,
    val countdownDaysLeft: Int,
    val countdownDateText: String,
    val countdownProgressPct: Int,
)

object HorizonStore {
    private const val PREFS = "vulcan_horizon"
    private const val KEY_EVENT_NAME = "event_name"
    private const val KEY_EVENT_TARGET_MS = "event_target_ms"

    val ALL_CITIES =
        listOf(
            WorldCity("BLR", "Bengaluru", "Asia/Kolkata"),
            WorldCity("TYO", "Tokyo", "Asia/Tokyo"),
            WorldCity("LON", "London", "Europe/London"),
            WorldCity("NYC", "New York", "America/New_York"),
            WorldCity("SF", "San Francisco", "America/Los_Angeles"),
            WorldCity("BER", "Berlin", "Europe/Berlin"),
            WorldCity("DXB", "Dubai", "Asia/Dubai"),
            WorldCity("SIN", "Singapore", "Asia/Singapore"),
            WorldCity("SYD", "Sydney", "Australia/Sydney"),
            WorldCity("PAR", "Paris", "Europe/Paris"),
            WorldCity("TOR", "Toronto", "America/Toronto"),
            WorldCity("SEL", "Seoul", "Asia/Seoul"),
        )

    val DEFAULT_STRIP = ALL_CITIES.take(4)

    fun eventName(ctx: Context, nextYear: Int): String =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_EVENT_NAME, null)?.takeIf { it.isNotBlank() }
            ?: "New Year $nextYear"

    fun eventTargetMs(ctx: Context, nowMs: Long): Long {
        val stored = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong(KEY_EVENT_TARGET_MS, 0L)
        if (stored > nowMs) return stored
        val cal = Calendar.getInstance().apply { timeInMillis = nowMs }
        val next =
            Calendar.getInstance().apply {
                set(cal.get(Calendar.YEAR) + 1, Calendar.JANUARY, 1, 0, 0, 0)
                set(Calendar.MILLISECOND, 0)
            }
        return next.timeInMillis
    }

    fun setCountdown(ctx: Context, name: String, targetMs: Long) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_EVENT_NAME, name.trim())
            .putLong(KEY_EVENT_TARGET_MS, targetMs)
            .apply()
    }

    fun clearCountdown(ctx: Context) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_EVENT_NAME)
            .remove(KEY_EVENT_TARGET_MS)
            .apply()
    }

    fun snapshot(ctx: Context, nowMs: Long = System.currentTimeMillis()): HorizonSnapshot {
        val cal = Calendar.getInstance().apply { timeInMillis = nowMs }
        val year = cal.get(Calendar.YEAR)
        val dayOfYear = cal.get(Calendar.DAY_OF_YEAR)
        val daysInYear = cal.getActualMaximum(Calendar.DAY_OF_YEAR).coerceAtLeast(365)
        val monthIdx = cal.get(Calendar.MONTH) // 0..11
        val dayOfMonth = cal.get(Calendar.DAY_OF_MONTH)
        val daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH).coerceAtLeast(28)
        val minsToday = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        val dayFraction = minsToday / 1440.0
        val exactYearPct = (((dayOfYear - 1 + dayFraction) / daysInYear) * 100.0).coerceIn(0.0, 100.0)
        val daysLeft = (daysInYear - dayOfYear).coerceAtLeast(0)
        val quarter = (monthIdx / 3) + 1
        val monthShort = SimpleDateFormat("MMM", Locale.US).format(Date(nowMs)).uppercase(Locale.US)
        val monthPct = (((dayOfMonth - 1 + dayFraction) / daysInMonth) * 100.0).roundToInt().coerceIn(0, 100)
        val dayPct = (dayFraction * 100.0).roundToInt().coerceIn(0, 100)
        val week = cal.get(Calendar.WEEK_OF_YEAR).coerceIn(1, 53)
        val weeksInYear = cal.getActualMaximum(Calendar.WEEK_OF_YEAR).coerceAtLeast(52)

        val title = eventName(ctx, year + 1)
        val targetMs = eventTargetMs(ctx, nowMs)
        val remMs = (targetMs - nowMs).coerceAtLeast(0L)
        val countdownDays = ceil(remMs / 86_400_000.0).toInt().coerceAtLeast(0)
        val dateText = SimpleDateFormat("MMM d, yyyy", Locale.US).format(Date(targetMs))
        val countdownPct = (100 - (countdownDays * 100 / daysInYear)).coerceIn(5, 100)

        return HorizonSnapshot(
            year = year,
            dayOfYear = dayOfYear,
            daysInYear = daysInYear,
            daysLeft = daysLeft,
            yearPctFloat = exactYearPct.toFloat(),
            yearPctInt = exactYearPct.roundToInt().coerceIn(0, 100),
            quarterLabel = "Q$quarter · $monthShort",
            monthIndex = monthIdx,
            monthPctInt = monthPct,
            weekOfYear = week,
            weeksInYear = weeksInYear,
            dayPctInt = dayPct,
            countdownTitle = title,
            countdownTargetMs = targetMs,
            countdownDaysLeft = countdownDays,
            countdownDateText = dateText,
            countdownProgressPct = countdownPct,
        )
    }

    fun formatCity(city: WorldCity, nowMs: Long): Triple<String, String, String> {
        val tz = TimeZone.getTimeZone(city.tzId)
        val cal = Calendar.getInstance(tz).apply { timeInMillis = nowMs }
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        val timeFmt = SimpleDateFormat("HH:mm", Locale.US).apply { timeZone = tz }
        val dayFmt = SimpleDateFormat("EEE, MMM d", Locale.US).apply { timeZone = tz }
        val offsetHrs = tz.getOffset(nowMs) / 3_600_000f
        val offsetStr =
            if (offsetHrs % 1f == 0f) String.format(Locale.US, "UTC%+.0f", offsetHrs)
            else String.format(Locale.US, "UTC%+.1f", offsetHrs)
        val symbol = if (hour in 6..18) "sun" else "moon"
        return Triple(timeFmt.format(Date(nowMs)), "${dayFmt.format(Date(nowMs))} · $offsetStr", symbol)
    }
}
