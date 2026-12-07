package dev.vulcanlauncher.ext.currency

import android.content.Context
import android.net.Uri
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import org.json.JSONObject

data class RatesSnapshot(
    val base: String,
    val quote: String,
    val date: String,
    val updatedAtMs: Long,
    val rates: Map<String, Double>,
)

object CurrencyStore {
    private const val PREFS = "vulcan_currency"
    private const val KEY_BASE = "base"
    private const val KEY_QUOTE = "quote"
    private const val KEY_SNAP = "snap_json"
    private const val REFRESH_MS = 6L * 3_600_000L
    const val EXPIRY_MS = 24L * 3_600_000L

    val SUPPORTED = listOf("USD", "EUR", "GBP", "INR", "JPY", "CAD", "AUD", "CHF", "SGD")

    private val io = Executors.newSingleThreadExecutor()
    private val refreshing = AtomicBoolean(false)

    fun base(ctx: Context): String =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_BASE, "USD") ?: "USD"

    fun quote(ctx: Context): String =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_QUOTE, "INR") ?: "INR"

    fun setPair(ctx: Context, newBase: String, newQuote: String) {
        val b = newBase.trim().uppercase(Locale.US).take(3)
        val q = newQuote.trim().uppercase(Locale.US).take(3)
        if (b.length == 3 && q.length == 3 && b != q) {
            ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_BASE, b)
                .putString(KEY_QUOTE, q)
                .apply()
            refreshAsync(ctx, force = true)
        }
    }

    fun swapPair(ctx: Context) {
        setPair(ctx, quote(ctx), base(ctx))
    }

    fun cached(ctx: Context): RatesSnapshot? {
        val raw = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_SNAP, null) ?: return null
        return runCatching {
            val o = JSONObject(raw)
            val rObj = o.optJSONObject("rates") ?: return null
            val map = LinkedHashMap<String, Double>()
            val keys = rObj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val v = rObj.optDouble(k, Double.NaN)
                if (v.isFinite() && v > 0.0) map[k] = v
            }
            if (map.isEmpty()) return null
            RatesSnapshot(
                base = o.optString("base", "USD"),
                quote = quote(ctx),
                date = o.optString("date", ""),
                updatedAtMs = o.optLong("updatedAtMs", 0L),
                rates = map,
            )
        }.getOrNull()
    }

    fun convert(snap: RatesSnapshot, amount: Double, from: String, to: String): Double? {
        val f = from.uppercase(Locale.US)
        val t = to.uppercase(Locale.US)
        if (f == t) return amount
        val fromRate = if (f == snap.base) 1.0 else snap.rates[f] ?: return null
        val toRate = if (t == snap.base) 1.0 else snap.rates[t] ?: return null
        return (amount / fromRate) * toRate
    }

    fun formatAmount(v: Double): String =
        when {
            v >= 1000.0 -> String.format(Locale.US, "%,.2f", v)
            v >= 1.0 -> String.format(Locale.US, "%.2f", v)
            else -> String.format(Locale.US, "%.4f", v)
        }

    fun refreshAsync(ctx: Context, force: Boolean = false) {
        val appCtx = ctx.applicationContext
        val snap = cached(appCtx)
        val curBase = base(appCtx)
        val stale = snap == null || snap.base != curBase || System.currentTimeMillis() - snap.updatedAtMs > REFRESH_MS
        if (!force && !stale) return
        if (!refreshing.compareAndSet(false, true)) return
        io.execute {
            try {
                val url = URL("https://api.frankfurter.app/latest?from=$curBase")
                val conn =
                    (url.openConnection() as HttpURLConnection).apply {
                        connectTimeout = 6000
                        readTimeout = 6000
                        setRequestProperty("Accept", "application/json")
                    }
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                conn.disconnect()
                val obj = JSONObject(body)
                val ratesObj = obj.getJSONObject("rates")
                val out =
                    JSONObject()
                        .put("base", obj.optString("base", curBase))
                        .put("date", obj.optString("date", ""))
                        .put("updatedAtMs", System.currentTimeMillis())
                        .put("rates", ratesObj)
                appCtx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_SNAP, out.toString()).apply()
                runCatching {
                    appCtx.contentResolver.notifyChange(
                        Uri.parse("content://dev.vulcanlauncher.ext.currency.provider/vulcan"),
                        null,
                    )
                }
            } catch (_: Throwable) {
                // Keep cached snapshot on network failure
            } finally {
                refreshing.set(false)
            }
        }
    }
}
