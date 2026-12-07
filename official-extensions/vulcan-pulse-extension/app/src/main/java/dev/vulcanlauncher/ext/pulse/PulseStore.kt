package dev.vulcanlauncher.ext.pulse

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.os.SystemClock
import java.util.Locale
import kotlin.math.roundToInt

data class PulseSnapshot(
    val batteryPct: Int,
    val charging: Boolean,
    val full: Boolean,
    val chargeLabel: String,
    val tempC: String,
    val voltageV: String,
    val ramUsedGb: String,
    val ramTotalGb: String,
    val ramPct: Int,
    val storageFreeGb: String,
    val storageTotalGb: String,
    val storagePct: Int,
    val uptimeShort: String,
    val deviceSummary: String,
    val ramHistory: List<Float>,
) {
    val badge: String
        get() =
            when {
                full -> "FULL"
                charging -> "CHARGING"
                batteryPct <= 20 -> "LOW"
                else -> "HEALTHY"
            }

    val tone: String
        get() =
            when {
                batteryPct <= 20 && !charging -> "warn"
                charging || full -> "ok"
                else -> "accent"
            }
}

object PulseStore {
    private const val PREFS = "vulcan_pulse"
    private const val KEY_HIST = "ram_history"
    private const val KEY_GLANCE_LOW_ONLY = "glance_low_only"
    private const val MAX_POINTS = 14

    fun glanceLowOnly(ctx: Context): Boolean =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_GLANCE_LOW_ONLY, false)

    fun setGlanceLowOnly(ctx: Context, lowOnly: Boolean) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_GLANCE_LOW_ONLY, lowOnly).apply()
    }

    fun read(ctx: Context, recordSample: Boolean = true): PulseSnapshot {
        val bat = ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = bat?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = bat?.getIntExtra(BatteryManager.EXTRA_SCALE, 100)?.takeIf { it > 0 } ?: 100
        val batteryPct = if (level >= 0) ((level * 100f) / scale).roundToInt().coerceIn(0, 100) else 0
        val status = bat?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING
        val full = status == BatteryManager.BATTERY_STATUS_FULL
        val plugged = bat?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
        val source =
            when (plugged) {
                BatteryManager.BATTERY_PLUGGED_AC -> "AC"
                BatteryManager.BATTERY_PLUGGED_USB -> "USB"
                BatteryManager.BATTERY_PLUGGED_WIRELESS -> "Wireless"
                else -> ""
            }
        val chargeLabel =
            when {
                full -> "Full"
                charging && source.isNotEmpty() -> "Charging ($source)"
                charging -> "Charging"
                else -> "On battery"
            }
        val tempTenths = bat?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0
        val tempC = String.format(Locale.US, "%.1f", tempTenths / 10f)
        val mv = bat?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) ?: 0
        val voltageV = String.format(Locale.US, "%.2f", mv / 1000f)

        val am = ctx.getSystemService(ActivityManager::class.java)
        val mi = ActivityManager.MemoryInfo()
        am?.getMemoryInfo(mi)
        val totalRam = mi.totalMem.coerceAtLeast(1L)
        val usedRam = (totalRam - mi.availMem).coerceIn(0L, totalRam)
        val ramPct = ((usedRam * 100.0) / totalRam).roundToInt().coerceIn(0, 100)
        val ramUsedGb = String.format(Locale.US, "%.1f", usedRam / 1_073_741_824.0)
        val ramTotalGb = String.format(Locale.US, "%.1f", totalRam / 1_073_741_824.0)

        val stat = StatFs(Environment.getDataDirectory().path)
        val totalStorage = stat.totalBytes.coerceAtLeast(1L)
        val freeStorage = stat.availableBytes.coerceIn(0L, totalStorage)
        val usedStorage = totalStorage - freeStorage
        val storagePct = ((usedStorage * 100.0) / totalStorage).roundToInt().coerceIn(0, 100)
        val storageFreeGb = String.format(Locale.US, "%.1f", freeStorage / 1_000_000_000.0)
        val storageTotalGb = String.format(Locale.US, "%.0f", totalStorage / 1_000_000_000.0)

        val uptimeSec = SystemClock.elapsedRealtime() / 1000L
        val days = uptimeSec / 86_400L
        val hours = (uptimeSec % 86_400L) / 3600L
        val mins = (uptimeSec % 3600L) / 60L
        val uptimeShort =
            when {
                days > 0 -> "${days}d ${hours}h"
                hours > 0 -> "${hours}h ${mins}m"
                else -> "${mins}m"
            }

        val history = loadOrAppendHistory(ctx, ramPct.toFloat(), recordSample)
        val deviceSummary = "${Build.MODEL} · Android ${Build.VERSION.RELEASE} · API ${Build.VERSION.SDK_INT}"
        return PulseSnapshot(
            batteryPct = batteryPct,
            charging = charging,
            full = full,
            chargeLabel = chargeLabel,
            tempC = tempC,
            voltageV = voltageV,
            ramUsedGb = ramUsedGb,
            ramTotalGb = ramTotalGb,
            ramPct = ramPct,
            storageFreeGb = storageFreeGb,
            storageTotalGb = storageTotalGb,
            storagePct = storagePct,
            uptimeShort = uptimeShort,
            deviceSummary = deviceSummary,
            ramHistory = history,
        )
    }

    private fun loadOrAppendHistory(ctx: Context, sample: Float, append: Boolean): List<Float> {
        val prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val existing =
            prefs
                .getString(KEY_HIST, null)
                ?.split(",")
                ?.mapNotNull { it.toFloatOrNull() }
                ?.takeLast(MAX_POINTS)
                .orEmpty()
        val list =
            if (existing.size < 6) {
                // Seed initial bars around the current RAM load so the bar chart renders cleanly on first launch.
                val base = sample.coerceIn(18f, 88f)
                listOf(-8f, -5f, -2f, 4f, 1f, -4f, 3f, 6f, 2f, -1f, 3f, 0f).map { (base + it).coerceIn(8f, 98f) }
            } else {
                existing.toMutableList()
            }
        val out =
            if (append) {
                (list + sample).takeLast(MAX_POINTS)
            } else {
                list.takeLast(MAX_POINTS)
            }
        if (append) {
            prefs.edit().putString(KEY_HIST, out.joinToString(",") { it.roundToInt().toString() }).apply()
        }
        return out
    }
}
