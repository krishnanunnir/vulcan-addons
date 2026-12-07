package dev.vulcanlauncher.ext.pulse

import android.app.PendingIntent
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Intent
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import org.json.JSONArray
import org.json.JSONObject

/**
 * Zero-permission system telemetry extension inspired by popular KWGT system monitor packs (Nothing / Morph / One4KWGT).
 * Authenticates Binder caller (`callingPackage == "dev.vulcanlauncher"`) on every IPC call.
 */
class VulcanPulseProvider : ContentProvider() {
    override fun onCreate(): Boolean = true

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
        if (callingPackage != "dev.vulcanlauncher") return null
        val ctx = context ?: return null
        val openPi =
            PendingIntent.getActivity(
                ctx,
                1,
                Intent(ctx, PulseSettingsActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        return when (method) {
            "action" -> {
                PulseStore.read(ctx, recordSample = true)
                runCatching {
                    ctx.contentResolver.notifyChange(Uri.parse("content://dev.vulcanlauncher.ext.pulse.provider/vulcan"), null)
                }
                Bundle().apply { putString("json", """{"ok":true}""") }
            }
            "glance" -> {
                val s = PulseStore.read(ctx, recordSample = false)
                val lowOnly = PulseStore.glanceLowOnly(ctx)
                val show = !lowOnly || s.charging || s.batteryPct <= 25
                val text = if (show) "${s.batteryPct}% · ${s.tempC}°C · RAM ${s.ramPct}%" else ""
                Bundle().apply {
                    putString("json", JSONObject().put("text", text).toString())
                    putParcelable("tap", openPi)
                }
            }
            "card",
            "now_card" -> {
                val cardId = arg.orEmpty().ifEmpty { "system" }
                val s = PulseStore.read(ctx, recordSample = true)
                val blocks = JSONArray()
                when (cardId) {
                    "battery" -> {
                        blocks.put(
                            JSONObject()
                                .put("type", "hero")
                                .put("label", "BATTERY")
                                .put("value", "${s.batteryPct}%")
                                .put("detail", "${s.chargeLabel} · ${s.tempC}°C · ${s.voltageV}V")
                                .put("badge", s.badge)
                                .put("tone", s.tone)
                                .put("symbol", "bolt")
                                .put("progress", s.batteryPct),
                        )
                    }
                    "storage" -> {
                        val rows = JSONArray()
                        rows.put(
                            JSONObject()
                                .put("title", "Memory (RAM)")
                                .put("subtitle", "${s.ramUsedGb} / ${s.ramTotalGb} GB used")
                                .put("value", "${s.ramPct}%")
                                .put("symbol", "bolt")
                                .put("progress", s.ramPct),
                        )
                        rows.put(
                            JSONObject()
                                .put("title", "Internal Storage")
                                .put("subtitle", "${s.storageFreeGb} GB free of ${s.storageTotalGb} GB")
                                .put("value", "${s.storagePct}%")
                                .put("symbol", "grid")
                                .put("progress", s.storagePct),
                        )
                        blocks.put(JSONObject().put("type", "rows").put("items", rows))
                    }
                    else -> {
                        blocks.put(
                            JSONObject()
                                .put("type", "hero")
                                .put("label", "DEVICE TELEMETRY")
                                .put("value", "${s.batteryPct}%")
                                .put("detail", "${s.chargeLabel} · ${s.tempC}°C · ${s.voltageV}V")
                                .put("badge", s.badge)
                                .put("tone", s.tone)
                                .put("symbol", "bolt")
                                .put("progress", s.batteryPct),
                        )
                        val pts = JSONArray()
                        for (v in s.ramHistory) pts.put(v)
                        blocks.put(
                            JSONObject()
                                .put("type", "sparkline")
                                .put("values", pts)
                                .put("style", "bars")
                                .put("minLabel", "RAM load")
                                .put("maxLabel", "${s.ramPct}%")
                                .put("altText", "Memory usage history ending at ${s.ramPct} percent"),
                        )
                        val cols = JSONArray()
                        cols.put(
                            JSONObject()
                                .put("label", "RAM")
                                .put("value", "${s.ramUsedGb}/${s.ramTotalGb}G"),
                        )
                        cols.put(
                            JSONObject()
                                .put("label", "FREE")
                                .put("value", "${s.storageFreeGb} GB"),
                        )
                        cols.put(
                            JSONObject()
                                .put("label", "UPTIME")
                                .put("value", s.uptimeShort),
                        )
                        blocks.put(JSONObject().put("type", "columns").put("items", cols))
                    }
                }
                val json =
                    JSONObject()
                        .put("title", "System Pulse")
                        .put("blocks", blocks)
                        .put("footer", "0 permissions · ${s.deviceSummary}")
                Bundle().apply {
                    putString("json", json.toString())
                    putParcelable("tap", openPi)
                }
            }
            "search" -> {
                val q = arg?.trim().orEmpty().lowercase()
                val s = PulseStore.read(ctx, recordSample = false)
                val all =
                    listOf(
                        Triple(
                            "Battery",
                            "${s.chargeLabel} · ${s.tempC}°C · ${s.voltageV}V",
                            "${s.batteryPct}%",
                        ) to ("bolt" to "Battery ${s.batteryPct}% (${s.chargeLabel}, ${s.tempC}°C, ${s.voltageV}V)"),
                        Triple(
                            "Memory (RAM)",
                            "${s.ramUsedGb} GB used of ${s.ramTotalGb} GB",
                            "${s.ramPct}%",
                        ) to ("bolt" to "RAM ${s.ramUsedGb}/${s.ramTotalGb} GB (${s.ramPct}%)"),
                        Triple(
                            "Internal Storage",
                            "${s.storageFreeGb} GB free of ${s.storageTotalGb} GB",
                            "${s.storagePct}%",
                        ) to ("grid" to "Storage ${s.storageFreeGb} GB free / ${s.storageTotalGb} GB (${s.storagePct}% used)"),
                        Triple(
                            "Device & Uptime",
                            s.deviceSummary,
                            s.uptimeShort,
                        ) to ("info" to "${s.deviceSummary} · Uptime ${s.uptimeShort}"),
                    )
                val matches =
                    if (q.isEmpty()) all
                    else
                        all.filter { (t, meta) ->
                            t.first.lowercase().contains(q) ||
                                t.second.lowercase().contains(q) ||
                                meta.second.lowercase().contains(q)
                        }
                val results = JSONArray()
                for ((t, meta) in matches.take(4)) {
                    results.put(
                        JSONObject()
                            .put("title", t.first)
                            .put("subtitle", t.second)
                            .put("value", t.third)
                            .put("symbol", meta.first)
                            .put("copyText", meta.second),
                    )
                }
                Bundle().apply { putString("json", JSONObject().put("results", results).toString()) }
            }
            else -> null
        }
    }

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?,
    ): Cursor? = null

    override fun getType(uri: Uri): String? = null

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0

    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0
}
