package dev.vulcanlauncher.ext.weather

import android.app.PendingIntent
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Intent
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import java.text.DateFormat
import java.util.Date
import org.json.JSONArray
import org.json.JSONObject

/**
 * Reference Vulcan Extension v1 ContentProvider (hardened):
 * - Authenticates Binder caller (`callingPackage == "dev.vulcanlauncher"`).
 * - Serves rich native Appliance Blocks (`hero`, `sparkline`, `columns`, `rows`) for both Home cards and Now page.
 * - Supports live city lookup on explicitly prefixed drawer searches (`w tokyo`).
 */
class VulcanWeatherProvider : ContentProvider() {
    override fun onCreate(): Boolean = true

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
        if (callingPackage != "dev.vulcanlauncher") return null
        val ctx = context ?: return null
        val snap = WeatherStore.cached(ctx)
        WeatherStore.refreshAsync(ctx, cached = snap)
        val openPi =
            PendingIntent.getActivity(
                ctx,
                1,
                Intent(ctx, WeatherSettingsActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        return when (method) {
            "glance" -> {
                val json =
                    if (snap == null) JSONObject().put("text", "")
                    else
                        JSONObject()
                            .put("text", "${snap.temp}${snap.unit} ${snap.condition}")
                            .put("expiresAt", snap.updatedAtMs + WeatherStore.EXPIRY_MS)
                Bundle().apply {
                    putString("json", json.toString())
                    putParcelable("tap", openPi)
                }
            }
            "card",
            "now_card" -> {
                if (snap == null) {
                    val blocks = JSONArray()
                    blocks.put(
                        JSONObject()
                            .put("type", "hero")
                            .put("value", "—°")
                            .put("label", WeatherStore.city(ctx))
                            .put("detail", "Fetching weather…")
                            .put("tone", "neutral")
                            .put("symbol", "partly_cloudy"),
                    )
                    val json =
                        JSONObject()
                            .put("title", "Weather")
                            .put("blocks", blocks)
                            .put("footer", "Open-Meteo")
                    return Bundle().apply {
                        putString("json", json.toString())
                        putParcelable("tap", openPi)
                    }
                }
                val cardId = arg.orEmpty().ifEmpty { "forecast" }
                val today = snap.days.firstOrNull()
                val badge = if (today != null) "H ${today.high}° L ${today.low}°" else ""
                val blocks = JSONArray()
                blocks.put(
                    JSONObject()
                        .put("type", "hero")
                        .put("value", "${snap.temp}°")
                        .put("label", snap.city)
                        .put("detail", "${snap.condition} · Feels ${snap.feelsLike}° · Wind ${snap.windKmh} km/h")
                        .put("badge", badge)
                        .put("tone", "neutral")
                        .put("symbol", snap.symbol),
                )
                if (cardId != "compact") {
                    if (snap.hours.size >= 4) {
                        val pts = JSONArray()
                        for (h in snap.hours) pts.put(h.temp)
                        val minT = snap.hours.minOf { it.temp }
                        val maxT = snap.hours.maxOf { it.temp }
                        blocks.put(
                            JSONObject()
                                .put("type", "sparkline")
                                .put("values", pts)
                                .put("minLabel", "Low $minT°")
                                .put("maxLabel", "High $maxT°")
                                .put("altText", "Hourly temperatures from $minT to $maxT degrees"),
                        )
                        val cols = JSONArray()
                        for (h in snap.hours.drop(1).chunked(2).map { it.first() }.take(4)) {
                            cols.put(
                                JSONObject()
                                    .put("label", h.label)
                                    .put("value", "${h.temp}°")
                                    .put("symbol", h.symbol),
                            )
                        }
                        if (cols.length() >= 2) {
                            blocks.put(JSONObject().put("type", "columns").put("items", cols))
                        }
                    } else if (snap.days.size >= 2) {
                        val cols = JSONArray()
                        for (d in snap.days.drop(1).take(3)) {
                            cols.put(
                                JSONObject()
                                    .put("label", d.day)
                                    .put("value", "${d.high}°/${d.low}°")
                                    .put("symbol", d.symbol),
                            )
                        }
                        blocks.put(JSONObject().put("type", "columns").put("items", cols))
                    }
                }
                val updated = DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(snap.updatedAtMs))
                val json =
                    JSONObject()
                        .put("title", "Weather")
                        .put("blocks", blocks)
                        .put("footer", "Updated $updated · Open-Meteo")
                        .put("expiresAt", snap.updatedAtMs + WeatherStore.EXPIRY_MS)
                Bundle().apply {
                    putString("json", json.toString())
                    putParcelable("tap", openPi)
                }
            }
            "search" -> {
                val q = arg?.trim().orEmpty()
                val prefixed = extras?.getBoolean("prefixed", false) == true
                val results = JSONArray()
                val itemTaps = Bundle()
                var idx = 0
                val live =
                    if (prefixed && q.length >= 2 && (snap == null || !snap.city.contains(q, ignoreCase = true))) {
                        WeatherStore.lookupCitySync(ctx, q)
                    } else null
                if (live != null) {
                    val today = live.days.firstOrNull()
                    val hiLo = if (today != null) " · H ${today.high}° L ${today.low}°" else ""
                    results.put(
                        JSONObject()
                            .put("title", live.city)
                            .put("subtitle", "${live.condition} · Feels ${live.feelsLike}${live.unit}$hiLo")
                            .put("value", "${live.temp}${live.unit}")
                            .put("symbol", live.symbol)
                            .put("copyText", "${live.city}: ${live.temp}${live.unit} ${live.condition}"),
                    )
                    itemTaps.putParcelable((idx++).toString(), openPi)
                }
                if (snap != null) {
                    val today = snap.days.firstOrNull()
                    val hiLo = if (today != null) " · H ${today.high}° L ${today.low}°" else ""
                    results.put(
                        JSONObject()
                            .put("title", snap.city)
                            .put("subtitle", "${snap.condition} · Humidity ${snap.humidity}%$hiLo")
                            .put("value", "${snap.temp}${snap.unit}")
                            .put("symbol", snap.symbol)
                            .put("copyText", "${snap.city}: ${snap.temp}${snap.unit} ${snap.condition}"),
                    )
                    itemTaps.putParcelable((idx++).toString(), openPi)
                }
                Bundle().apply {
                    putString("json", JSONObject().put("results", results).toString())
                    putBundle("item_taps", itemTaps)
                }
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
