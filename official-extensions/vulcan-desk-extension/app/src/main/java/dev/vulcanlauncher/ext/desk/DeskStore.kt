package dev.vulcanlauncher.ext.desk

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class NoteItem(val title: String, val body: String)

object DeskStore {
    private const val PREFS = "vulcan_desk"
    const val FOCUS_TOTAL_MS = 25 * 60_000L
    const val WATER_GOAL = 8

    private val DEFAULT_NOTES =
        listOf(
            NoteItem("Home Wi-Fi", "vulcan-5g-8842"),
            NoteItem("Flight PNR", "6E-492K · Gate B4 · 18:40"),
            NoteItem("Groceries", "Coffee beans, oat milk, limes"),
            NoteItem("Launch Checklist", "Ship Vulcan Extensions v1 + Weather demo"),
        )

    private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun waterCups(ctx: Context): Int = prefs(ctx).getInt("water", 5)

    fun addWater(ctx: Context): Int {
        val next = (waterCups(ctx) + 1).coerceAtMost(WATER_GOAL)
        prefs(ctx).edit().putInt("water", next).apply()
        return next
    }

    fun resetWater(ctx: Context) {
        prefs(ctx).edit().putInt("water", 0).apply()
    }

    fun focusEndMs(ctx: Context): Long = prefs(ctx).getLong("focusEndMs", 0L)

    fun focusPausedRemainingMs(ctx: Context): Long = prefs(ctx).getLong("focusPausedMs", 0L)

    fun focusRemainingMs(ctx: Context, nowMs: Long = System.currentTimeMillis()): Long {
        val end = focusEndMs(ctx)
        if (end > 0L) return (end - nowMs).coerceAtLeast(0L)
        return focusPausedRemainingMs(ctx).coerceAtLeast(0L)
    }

    fun isFocusRunning(ctx: Context, nowMs: Long = System.currentTimeMillis()): Boolean = focusEndMs(ctx) > nowMs

    fun startOrResumeFocus(ctx: Context, nowMs: Long = System.currentTimeMillis()) {
        val paused = focusPausedRemainingMs(ctx)
        val dur = if (paused > 1_000L) paused else FOCUS_TOTAL_MS
        prefs(ctx).edit().putLong("focusEndMs", nowMs + dur).putLong("focusPausedMs", 0L).apply()
    }

    fun pauseFocus(ctx: Context, nowMs: Long = System.currentTimeMillis()) {
        val rem = (focusEndMs(ctx) - nowMs).coerceAtLeast(0L)
        prefs(ctx).edit().putLong("focusEndMs", 0L).putLong("focusPausedMs", rem).apply()
    }

    fun resetFocus(ctx: Context) {
        prefs(ctx).edit().putLong("focusEndMs", 0L).putLong("focusPausedMs", 0L).apply()
    }

    fun notes(ctx: Context): List<NoteItem> {
        val raw = prefs(ctx).getString("notes", null) ?: return DEFAULT_NOTES
        val arr = runCatching { JSONArray(raw) }.getOrNull() ?: return DEFAULT_NOTES
        val out = ArrayList<NoteItem>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val t = o.optString("title", "").trim()
            val b = o.optString("body", "").trim()
            if (t.isNotEmpty()) out += NoteItem(t, b)
        }
        return out.ifEmpty { DEFAULT_NOTES }
    }

    fun addNote(ctx: Context, title: String, body: String) {
        val list = listOf(NoteItem(title.trim(), body.trim())) + notes(ctx)
        val arr = JSONArray()
        for (n in list.take(20)) arr.put(JSONObject().put("title", n.title).put("body", n.body))
        prefs(ctx).edit().putString("notes", arr.toString()).apply()
    }
}
