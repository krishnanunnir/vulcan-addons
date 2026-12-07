package dev.vulcanlauncher.ext.horizon

import android.app.PendingIntent
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Intent
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject

/**
 * Zero-permission Year Progress, 12-Month Dot-Matrix, World Clocks & Countdown extension inspired by
 * Time KWGT, Nothing OS dot-matrix widgets, and viral r/KWGT Year Progress setups.
 * Authenticates Binder caller (`callingPackage == "dev.vulcanlauncher"`) on every IPC call.
 */
class VulcanHorizonProvider : ContentProvider() {
    override fun onCreate(): Boolean = true

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
        if (callingPackage != "dev.vulcanlauncher") return null
        val ctx = context ?: return null
        val nowMs = System.currentTimeMillis()
        val openPi =
            PendingIntent.getActivity(
                ctx,
                1,
                Intent(ctx, HorizonSettingsActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        val s = HorizonStore.snapshot(ctx, nowMs)
        val pctStr = String.format(Locale.US, "%.1f%%", s.yearPctFloat)
        return when (method) {
            "glance" -> {
                val text = "${s.year} · $pctStr · ${s.countdownDaysLeft}d to ${s.countdownTitle}"
                Bundle().apply {
                    putString("json", JSONObject().put("text", text).toString())
                    putParcelable("tap", openPi)
                }
            }
            "card",
            "now_card" -> {
                val cardId = arg.orEmpty().ifEmpty { "year" }
                val blocks = JSONArray()
                when (cardId) {
                    "world" -> {
                        val cols = JSONArray()
                        for (city in HorizonStore.DEFAULT_STRIP) {
                            val (timeStr, _, sym) = HorizonStore.formatCity(city, nowMs)
                            cols.put(
                                JSONObject()
                                    .put("label", city.code)
                                    .put("value", timeStr)
                                    .put("symbol", sym),
                            )
                        }
                        blocks.put(JSONObject().put("type", "columns").put("items", cols))
                    }
                    "countdown" -> {
                        val remMs = (s.countdownTargetMs - nowMs).coerceAtLeast(0L)
                        val hero =
                            JSONObject()
                                .put("type", "hero")
                                .put("label", s.countdownTitle.uppercase(Locale.US))
                                .put("detail", "${s.countdownDateText} · ${s.countdownDaysLeft} days remaining")
                                .put("badge", if (s.countdownDaysLeft <= 30) "SOON" else "COUNTDOWN")
                                .put("tone", "accent")
                                .put("symbol", "clock")
                                .put("progress", s.countdownProgressPct)
                        if (remMs in 1L..86_400_000L) {
                            hero.put("chronometerTargetMs", s.countdownTargetMs).put("countDown", true)
                        } else {
                            hero.put("value", "${s.countdownDaysLeft}d")
                        }
                        blocks.put(hero)
                    }
                    else -> {
                        blocks.put(
                            JSONObject()
                                .put("type", "hero")
                                .put("label", "${s.year} PROGRESS")
                                .put("value", pctStr)
                                .put("detail", "Day ${s.dayOfYear} of ${s.daysInYear} · ${s.daysLeft} days left")
                                .put("badge", s.quarterLabel)
                                .put("tone", "accent")
                                .put("progress", s.yearPctInt),
                        )
                        val dotValues = JSONArray()
                        for (m in 0 until 12) {
                            val level =
                                when {
                                    m < s.monthIndex -> 3
                                    m == s.monthIndex -> 2
                                    else -> 0
                                }
                            dotValues.put(level)
                        }
                        blocks.put(
                            JSONObject()
                                .put("type", "dots")
                                .put("values", dotValues)
                                .put("labels", JSONArray(listOf("J", "F", "M", "A", "M", "J", "J", "A", "S", "O", "N", "D")))
                                .put("altText", "Month ${s.monthIndex + 1} of 12"),
                        )
                        val cols = JSONArray()
                        cols.put(JSONObject().put("label", "WEEK").put("value", "${s.weekOfYear}/${s.weeksInYear}"))
                        cols.put(JSONObject().put("label", "MONTH").put("value", "${s.monthPctInt}%"))
                        cols.put(JSONObject().put("label", "TODAY").put("value", "${s.dayPctInt}%"))
                        blocks.put(JSONObject().put("type", "columns").put("items", cols))
                    }
                }
                val json =
                    JSONObject()
                        .put("title", "Horizon")
                        .put("blocks", blocks)
                        .put("footer", "0 permissions · ${s.countdownDaysLeft}d to ${s.countdownTitle}")
                Bundle().apply {
                    putString("json", json.toString())
                    putParcelable("tap", openPi)
                }
            }
            "search" -> {
                val q = arg?.trim().orEmpty().lowercase(Locale.US)
                val results = JSONArray()
                if (q.isEmpty() || "year".contains(q) || "progress".contains(q) || s.year.toString().contains(q)) {
                    results.put(
                        JSONObject()
                            .put("title", "${s.year} Year Progress")
                            .put("subtitle", "Day ${s.dayOfYear}/${s.daysInYear} · ${s.daysLeft}d left · Week ${s.weekOfYear}")
                            .put("value", pctStr)
                            .put("symbol", "clock")
                            .put("copyText", "${s.year} is $pctStr complete (Day ${s.dayOfYear}/${s.daysInYear})"),
                    )
                }
                val matchingCities =
                    if (q.isEmpty()) HorizonStore.DEFAULT_STRIP
                    else
                        HorizonStore.ALL_CITIES.filter {
                            it.name.lowercase(Locale.US).contains(q) ||
                                it.code.lowercase(Locale.US).contains(q) ||
                                it.tzId.lowercase(Locale.US).contains(q)
                        }
                for (city in matchingCities.take(4)) {
                    val (timeStr, sub, sym) = HorizonStore.formatCity(city, nowMs)
                    results.put(
                        JSONObject()
                            .put("title", city.name)
                            .put("subtitle", sub)
                            .put("value", timeStr)
                            .put("symbol", sym)
                            .put("copyText", "${city.name}: $timeStr ($sub)"),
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
