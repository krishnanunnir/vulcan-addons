package dev.vulcanlauncher.ext.desk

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
 * Zero-permission Vulcan extension (hardened):
 * - Authenticates Binder caller (`callingPackage == "dev.vulcanlauncher"`).
 * - Uses native Chronometer Hero block (1 Hz smooth countdown, zero IPC!), 7-day orange Streak Dots, Hydration
 *   progress row, and inline action chips directly on Home and Now.
 */
class VulcanDeskProvider : ContentProvider() {
    override fun onCreate(): Boolean = true

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
        if (callingPackage != "dev.vulcanlauncher") return null
        val ctx = context ?: return null
        val now = System.currentTimeMillis()
        val openPi =
            PendingIntent.getActivity(
                ctx,
                1,
                Intent(ctx, DeskSettingsActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        return when (method) {
            "action" -> {
                when (arg) {
                    "focus_toggle" ->
                        if (DeskStore.isFocusRunning(ctx, now)) DeskStore.pauseFocus(ctx, now)
                        else DeskStore.startOrResumeFocus(ctx, now)
                    "focus_reset" -> DeskStore.resetFocus(ctx)
                    "water_add" -> DeskStore.addWater(ctx)
                    "water_reset" -> DeskStore.resetWater(ctx)
                }
                runCatching {
                    ctx.contentResolver.notifyChange(Uri.parse("content://dev.vulcanlauncher.ext.desk.provider/vulcan"), null)
                }
                Bundle().apply { putString("json", """{"ok":true}""") }
            }
            "glance" -> {
                val running = DeskStore.isFocusRunning(ctx, now)
                val remMs = DeskStore.focusRemainingMs(ctx, now)
                val mins = ((remMs + 59_999L) / 60_000L).toInt()
                val text = if (running && mins > 0) "Focus ${mins}m · Deep work" else ""
                Bundle().apply {
                    putString(
                        "json",
                        JSONObject()
                            .put("text", text)
                            .put("expiresAt", if (running) DeskStore.focusEndMs(ctx) else 0L)
                            .toString(),
                    )
                    putParcelable("tap", openPi)
                }
            }
            "card",
            "now_card" -> {
                val cardId = arg.orEmpty().ifEmpty { "focus" }
                val running = DeskStore.isFocusRunning(ctx, now)
                val remMs = DeskStore.focusRemainingMs(ctx, now)
                val mins = ((remMs + 59_999L) / 60_000L).toInt()
                val focusPct =
                    if (running || remMs > 0L) {
                        (((DeskStore.FOCUS_TOTAL_MS - remMs) * 100L) / DeskStore.FOCUS_TOTAL_MS).toInt().coerceIn(5, 100)
                    } else 0
                val cups = DeskStore.waterCups(ctx)
                val waterPct = (cups * 100 / DeskStore.WATER_GOAL).coerceIn(0, 100)
                val blocks = JSONArray()

                if (cardId == "streak") {
                    blocks.put(
                        JSONObject()
                            .put("type", "hero")
                            .put("value", "$cups / ${DeskStore.WATER_GOAL}")
                            .put("label", "DAILY HABITS")
                            .put("badge", "6 DAY STREAK")
                            .put("tone", "accent")
                            .put("symbol", "flame"),
                    )
                    blocks.put(
                        JSONObject()
                            .put("type", "dots")
                            .put("values", JSONArray(listOf(3, 3, 2, 3, 0, 3, if (cups >= 6) 3 else 2)))
                            .put("labels", JSONArray(listOf("M", "T", "W", "T", "F", "S", "S")))
                            .put("altText", "6 of 7 days active this week"),
                    )
                } else {
                    val hero =
                        JSONObject()
                            .put("type", "hero")
                            .put("label", if (running) "DEEP WORK" else "FOCUS SESSION")
                            .put("detail", if (running) "Live countdown · tap Pause anytime" else "25 min Pomodoro · no internet permission")
                            .put("badge", if (running) "LIVE" else if (remMs > 0L) "PAUSED" else "READY")
                            .put("tone", if (running) "accent" else "neutral")
                            .put("symbol", "clock")
                            .put("progress", if (running || remMs > 0L) focusPct else 0)
                    if (running) {
                        hero.put("chronometerTargetMs", DeskStore.focusEndMs(ctx)).put("countDown", true)
                    } else {
                        hero.put("value", if (remMs > 0L) "${mins}:00" else "25:00")
                    }
                    blocks.put(hero)

                    blocks.put(
                        JSONObject()
                            .put("type", "dots")
                            .put("values", JSONArray(listOf(3, 3, 2, 3, 0, 3, if (running) 3 else 2)))
                            .put("labels", JSONArray(listOf("M", "T", "W", "T", "F", "S", "S")))
                            .put("altText", "6 of 7 days active this week"),
                    )

                    val rows = JSONArray()
                    rows.put(
                        JSONObject()
                            .put("title", "Hydration")
                            .put("subtitle", "Tap to log a cup")
                            .put("value", "$cups / ${DeskStore.WATER_GOAL}")
                            .put("symbol", "droplet")
                            .put("progress", waterPct)
                            .put("actionId", "water_add")
                            .put("inline", true),
                    )
                    blocks.put(JSONObject().put("type", "rows").put("items", rows))

                    val chips =
                        JSONArray().apply {
                            put(
                                JSONObject()
                                    .put("label", if (running) "Pause" else "Start 25m")
                                    .put("actionId", "focus_toggle")
                                    .put("inline", true),
                            )
                            put(
                                JSONObject()
                                    .put("label", "+1 cup")
                                    .put("actionId", "water_add")
                                    .put("inline", true),
                            )
                            if (running || remMs > 0L) {
                                put(
                                    JSONObject()
                                        .put("label", "Reset")
                                        .put("actionId", "focus_reset")
                                        .put("inline", true),
                                )
                            }
                        }
                    blocks.put(JSONObject().put("type", "chips").put("items", chips))
                }

                val json =
                    JSONObject()
                        .put("title", "Focus & Habits")
                        .put("blocks", blocks)
                        .put("footer", "0 permissions · inline controls")
                Bundle().apply {
                    putString("json", json.toString())
                    putParcelable("tap", openPi)
                }
            }
            "search" -> {
                val q = arg?.trim().orEmpty()
                val results = JSONArray()
                if (q.isNotEmpty()) {
                    val normQ = q.lowercase().replace("-", "").replace(" ", "")
                    for (n in DeskStore.notes(ctx)) {
                        val normTitle = n.title.lowercase().replace("-", "").replace(" ", "")
                        val normBody = n.body.lowercase().replace("-", "").replace(" ", "")
                        if (normTitle.contains(normQ) || normBody.contains(normQ)) {
                            results.put(
                                JSONObject()
                                    .put("title", n.title)
                                    .put("subtitle", n.body)
                                    .put("value", "Copy")
                                    .put("symbol", "edit")
                                    .put("copyText", n.body),
                            )
                        }
                    }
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
