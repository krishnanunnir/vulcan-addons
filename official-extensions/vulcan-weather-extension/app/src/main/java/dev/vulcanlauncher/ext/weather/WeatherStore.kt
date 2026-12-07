package dev.vulcanlauncher.ext.weather

import android.content.Context
import android.net.Uri
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.roundToInt
import org.json.JSONArray
import org.json.JSONObject

data class DayForecast(val day: String, val condition: String, val symbol: String, val high: Int, val low: Int)

data class HourPoint(val label: String, val temp: Int, val symbol: String)

data class WeatherSnapshot(
    val city: String,
    val temp: Int,
    val feelsLike: Int,
    val humidity: Int,
    val windKmh: Int,
    val condition: String,
    val symbol: String,
    val unit: String,
    val days: List<DayForecast>,
    val hours: List<HourPoint> = emptyList(),
    val updatedAtMs: Long,
)

/**
 * Local weather cache backed by Open-Meteo (free, no API key). ContentProvider reads return cached snapshots instantly
 * and kick off background refreshes when stale (> 15 min) so IPC calls never block on network I/O.
 */
object WeatherStore {
    private const val PREFS = "vulcan_weather"
    private const val AUTHORITY = "dev.vulcanlauncher.ext.weather.provider"
    private const val STALE_MS = 15 * 60_000L
    const val EXPIRY_MS = 3 * 60 * 60_000L

    private val worker = Executors.newSingleThreadExecutor { r -> Thread(r, "weather-fetch").apply { isDaemon = true } }
    private val refreshing = AtomicBoolean(false)
    private val cityCache = ConcurrentHashMap<String, WeatherSnapshot>()

    private fun notifyVulcan(ctx: Context) {
        runCatching { ctx.contentResolver.notifyChange(Uri.parse("content://$AUTHORITY/vulcan"), null) }
    }

    private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun city(ctx: Context): String = prefs(ctx).getString("city", "Bengaluru") ?: "Bengaluru"

    fun lat(ctx: Context): Double = prefs(ctx).getString("lat", "12.9716")?.toDoubleOrNull() ?: 12.9716

    fun lon(ctx: Context): Double = prefs(ctx).getString("lon", "77.5946")?.toDoubleOrNull() ?: 77.5946

    fun fahrenheit(ctx: Context): Boolean = prefs(ctx).getBoolean("fahrenheit", false)

    fun setLocation(ctx: Context, city: String, lat: Double, lon: Double) {
        prefs(ctx).edit().putString("city", city).putString("lat", lat.toString()).putString("lon", lon.toString()).apply()
    }

    fun setFahrenheit(ctx: Context, f: Boolean) {
        prefs(ctx).edit().putBoolean("fahrenheit", f).apply()
    }

    fun cached(ctx: Context): WeatherSnapshot? {
        val raw = prefs(ctx).getString("snapshot", null) ?: return null
        return runCatching { fromJson(JSONObject(raw)) }.getOrNull()
    }

    /** Triggers a background refresh if [force] or the cache is missing/stale. Never blocks the caller. */
    fun refreshAsync(
        ctx: Context,
        force: Boolean = false,
        cached: WeatherSnapshot? = null,
        onDone: ((Result<WeatherSnapshot>) -> Unit)? = null,
    ) {
        val app = ctx.applicationContext
        val current = cached ?: cached(app)
        val now = System.currentTimeMillis()
        if (!force && current != null && now - current.updatedAtMs < STALE_MS) {
            onDone?.invoke(Result.success(current))
            return
        }
        if (!refreshing.compareAndSet(false, true)) return
        worker.execute {
            try {
                val snap = fetchForecast(city(app), lat(app), lon(app), fahrenheit(app))
                prefs(app).edit().putString("snapshot", toJson(snap).toString()).apply()
                notifyVulcan(app)
                onDone?.invoke(Result.success(snap))
            } catch (e: Exception) {
                onDone?.invoke(Result.failure(e))
            } finally {
                refreshing.set(false)
            }
        }
    }

    /**
     * Live city lookup used during explicitly prefixed drawer searches (`w tokyo`). Cached for 15 minutes per query
     * so repeated keystrokes stay instant.
     */
    fun lookupCitySync(ctx: Context, query: String): WeatherSnapshot? {
        val key = query.trim().lowercase()
        if (key.length < 2) return null
        val now = System.currentTimeMillis()
        cityCache[key]?.takeIf { now - it.updatedAtMs < STALE_MS }?.let { return it }
        return runCatching {
                val enc = URLEncoder.encode(query.trim(), "UTF-8")
                val geoUrl =
                    "https://geocoding-api.open-meteo.com/v1/search?name=$enc&count=1&language=en&format=json"
                val geo = JSONObject(httpGet(geoUrl, timeoutMs = 1_100))
                val first = geo.optJSONArray("results")?.optJSONObject(0) ?: return null
                val name = first.optString("name", query.trim())
                val country = first.optString("country", "")
                val label = if (country.isNotEmpty()) "$name, $country" else name
                val snap =
                    fetchForecast(
                        label,
                        first.getDouble("latitude"),
                        first.getDouble("longitude"),
                        fahrenheit(ctx),
                        timeoutMs = 1_100,
                    )
                cityCache[key] = snap
                snap
            }
            .getOrNull()
    }

    /** Searches Open-Meteo Geocoding API off the UI thread (used from SettingsActivity). */
    fun geocodeAsync(query: String, onDone: (Result<Triple<String, Double, Double>>) -> Unit) {
        worker.execute {
            try {
                val enc = URLEncoder.encode(query.trim(), "UTF-8")
                val url = "https://geocoding-api.open-meteo.com/v1/search?name=$enc&count=1&language=en&format=json"
                val obj = JSONObject(httpGet(url))
                val first = obj.optJSONArray("results")?.optJSONObject(0)
                    ?: throw IllegalStateException("City not found")
                val name = first.optString("name", query.trim())
                val country = first.optString("country", "")
                val label = if (country.isNotEmpty()) "$name, $country" else name
                onDone(Result.success(Triple(label, first.getDouble("latitude"), first.getDouble("longitude"))))
            } catch (e: Exception) {
                onDone(Result.failure(e))
            }
        }
    }

    private fun fetchForecast(
        city: String,
        lat: Double,
        lon: Double,
        fahrenheit: Boolean,
        timeoutMs: Int = 5_000,
    ): WeatherSnapshot {
        val tempUnit = if (fahrenheit) "fahrenheit" else "celsius"
        val unitLabel = if (fahrenheit) "°F" else "°C"
        val url =
            "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon" +
                "&current=temperature_2m,relative_humidity_2m,apparent_temperature,weather_code,wind_speed_10m" +
                "&hourly=temperature_2m,weather_code&forecast_hours=10" +
                "&daily=weather_code,temperature_2m_max,temperature_2m_min&forecast_days=4&timezone=auto&temperature_unit=$tempUnit"
        val root = JSONObject(httpGet(url, timeoutMs))
        val cur = root.getJSONObject("current")
        val code = cur.optInt("weather_code", 0)
        val (cond, sym) = wmo(code)
        val hourly = root.optJSONObject("hourly")
        val hours = ArrayList<HourPoint>()
        if (hourly != null) {
            val hTimes = hourly.optJSONArray("time")
            val hTemps = hourly.optJSONArray("temperature_2m")
            val hCodes = hourly.optJSONArray("weather_code")
            val count = minOf(hTimes?.length() ?: 0, 10)
            for (i in 0 until count) {
                val ts = hTimes?.optString(i).orEmpty()
                val hr = ts.substringAfter('T', "").substringBefore(':').toIntOrNull()
                val lbl =
                    if (hr == null) "+${i}h"
                    else when {
                        hr == 0 -> "12A"
                        hr < 12 -> "${hr}A"
                        hr == 12 -> "12P"
                        else -> "${hr - 12}P"
                    }
                val (_, hSym) = wmo(hCodes?.optInt(i, 0) ?: 0)
                hours += HourPoint(lbl, (hTemps?.optDouble(i, 0.0) ?: 0.0).roundToInt(), hSym)
            }
        }
        val daily = root.optJSONObject("daily")
        val days = ArrayList<DayForecast>()
        if (daily != null) {
            val times = daily.optJSONArray("time")
            val codes = daily.optJSONArray("weather_code")
            val highs = daily.optJSONArray("temperature_2m_max")
            val lows = daily.optJSONArray("temperature_2m_min")
            val inFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val outFmt = SimpleDateFormat("EEE", Locale.getDefault())
            val count = minOf(times?.length() ?: 0, 4)
            for (i in 0 until count) {
                val dateStr = times?.optString(i) ?: continue
                val label =
                    if (i == 0) "Today"
                    else runCatching { outFmt.format(inFmt.parse(dateStr)!!) }.getOrDefault(dateStr)
                val (dCond, dSym) = wmo(codes?.optInt(i, 0) ?: 0)
                days +=
                    DayForecast(
                        day = label,
                        condition = dCond,
                        symbol = dSym,
                        high = (highs?.optDouble(i, 0.0) ?: 0.0).roundToInt(),
                        low = (lows?.optDouble(i, 0.0) ?: 0.0).roundToInt(),
                    )
            }
        }
        return WeatherSnapshot(
            city = city,
            temp = cur.optDouble("temperature_2m", 0.0).roundToInt(),
            feelsLike = cur.optDouble("apparent_temperature", 0.0).roundToInt(),
            humidity = cur.optInt("relative_humidity_2m", 0),
            windKmh = cur.optDouble("wind_speed_10m", 0.0).roundToInt(),
            condition = cond,
            symbol = sym,
            unit = unitLabel,
            days = days,
            hours = hours,
            updatedAtMs = System.currentTimeMillis(),
        )
    }

    private fun httpGet(url: String, timeoutMs: Int = 5_000): String {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = timeoutMs
            readTimeout = timeoutMs
            setRequestProperty("User-Agent", "VulcanWeatherExtension/0.1")
        }
        return try {
            if (conn.responseCode !in 200..299) throw IllegalStateException("HTTP ${conn.responseCode}")
            conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    private fun wmo(code: Int): Pair<String, String> =
        when (code) {
            0 -> "Clear" to "sun"
            1, 2 -> "Partly cloudy" to "partly_cloudy"
            3 -> "Overcast" to "cloud"
            45, 48 -> "Fog" to "cloud"
            51, 53, 55, 56, 57 -> "Drizzle" to "rain"
            61, 63, 65, 66, 67, 80, 81, 82 -> "Rain" to "rain"
            71, 73, 75, 77, 85, 86 -> "Snow" to "snow"
            95, 96, 99 -> "Thunderstorm" to "storm"
            else -> "Weather" to "sun"
        }

    private fun toJson(s: WeatherSnapshot): JSONObject =
        JSONObject().apply {
            put("city", s.city)
            put("temp", s.temp)
            put("feelsLike", s.feelsLike)
            put("humidity", s.humidity)
            put("windKmh", s.windKmh)
            put("condition", s.condition)
            put("symbol", s.symbol)
            put("unit", s.unit)
            put("updatedAtMs", s.updatedAtMs)
            put(
                "days",
                JSONArray().apply {
                    for (d in s.days) {
                        put(
                            JSONObject().apply {
                                put("day", d.day)
                                put("condition", d.condition)
                                put("symbol", d.symbol)
                                put("high", d.high)
                                put("low", d.low)
                            },
                        )
                    }
                },
            )
            put(
                "hours",
                JSONArray().apply {
                    for (h in s.hours) {
                        put(JSONObject().put("label", h.label).put("temp", h.temp).put("symbol", h.symbol))
                    }
                },
            )
        }

    private fun fromJson(o: JSONObject): WeatherSnapshot {
        val arr = o.optJSONArray("days")
        val days = ArrayList<DayForecast>()
        if (arr != null) {
            for (i in 0 until arr.length()) {
                val d = arr.optJSONObject(i) ?: continue
                days +=
                    DayForecast(
                        day = d.optString("day", ""),
                        condition = d.optString("condition", ""),
                        symbol = d.optString("symbol", "sun"),
                        high = d.optInt("high", 0),
                        low = d.optInt("low", 0),
                    )
            }
        }
        val hArr = o.optJSONArray("hours")
        val hours = ArrayList<HourPoint>()
        if (hArr != null) {
            for (i in 0 until hArr.length()) {
                val h = hArr.optJSONObject(i) ?: continue
                hours += HourPoint(h.optString("label", ""), h.optInt("temp", 0), h.optString("symbol", "sun"))
            }
        }
        return WeatherSnapshot(
            city = o.optString("city", "Bengaluru"),
            temp = o.optInt("temp", 0),
            feelsLike = o.optInt("feelsLike", 0),
            humidity = o.optInt("humidity", 0),
            windKmh = o.optInt("windKmh", 0),
            condition = o.optString("condition", "Clear"),
            symbol = o.optString("symbol", "sun"),
            unit = o.optString("unit", "°C"),
            days = days,
            hours = hours,
            updatedAtMs = o.optLong("updatedAtMs", 0L),
        )
    }
}
