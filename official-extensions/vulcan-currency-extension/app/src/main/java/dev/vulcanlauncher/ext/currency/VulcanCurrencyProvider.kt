package dev.vulcanlauncher.ext.currency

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

class VulcanCurrencyProvider : ContentProvider() {
    override fun onCreate(): Boolean = true

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
        if (callingPackage != "dev.vulcanlauncher") return null
        val ctx = context ?: return null
        val snap = CurrencyStore.cached(ctx)
        CurrencyStore.refreshAsync(ctx)
        val openPi =
            PendingIntent.getActivity(
                ctx,
                1,
                Intent(ctx, CurrencySettingsActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

        return when (method) {
            "action" -> {
                when (arg) {
                    "swap" -> CurrencyStore.swapPair(ctx)
                    "refresh" -> CurrencyStore.refreshAsync(ctx, force = true)
                }
                runCatching {
                    ctx.contentResolver.notifyChange(
                        Uri.parse("content://dev.vulcanlauncher.ext.currency.provider/vulcan"),
                        null,
                    )
                }
                Bundle().apply { putString("json", """{"ok":true}""") }
            }
            "glance" -> {
                val base = CurrencyStore.base(ctx)
                val quote = CurrencyStore.quote(ctx)
                val rate = snap?.let { CurrencyStore.convert(it, 1.0, base, quote) }
                val text = if (rate != null) "1 $base = ${CurrencyStore.formatAmount(rate)} $quote" else ""
                Bundle().apply {
                    putString(
                        "json",
                        JSONObject()
                            .put("text", text)
                            .put("expiresAt", (snap?.updatedAtMs ?: 0L) + CurrencyStore.EXPIRY_MS)
                            .toString(),
                    )
                    putParcelable("tap", openPi)
                }
            }
            "card",
            "now_card" -> {
                val cardId = arg.orEmpty().ifEmpty { "rates" }
                val base = CurrencyStore.base(ctx)
                val quote = CurrencyStore.quote(ctx)
                val blocks = JSONArray()

                if (snap == null) {
                    blocks.put(
                        JSONObject()
                            .put("type", "hero")
                            .put("label", "$base → $quote")
                            .put("value", "—")
                            .put("detail", "Fetching ECB exchange rates…")
                            .put("tone", "neutral")
                            .put("symbol", "globe"),
                    )
                } else {
                    val primary = CurrencyStore.convert(snap, 1.0, base, quote)
                    blocks.put(
                        JSONObject()
                            .put("type", "hero")
                            .put("label", "1 $base TO $quote")
                            .put("value", if (primary != null) "${CurrencyStore.formatAmount(primary)} $quote" else "—")
                            .put("detail", "ECB reference · ${snap.date}")
                            .put("badge", "FX")
                            .put("tone", "accent")
                            .put("symbol", "globe"),
                    )
                    if (cardId != "pair") {
                        val watch = listOf("EUR", "GBP", "JPY", "INR", "USD").filter { it != base && it != quote }.take(3)
                        val cols = JSONArray()
                        for (code in watch) {
                            val v = CurrencyStore.convert(snap, 1.0, base, code) ?: continue
                            cols.put(JSONObject().put("label", code).put("value", CurrencyStore.formatAmount(v)))
                        }
                        if (cols.length() >= 2) {
                            blocks.put(JSONObject().put("type", "columns").put("items", cols))
                        }
                        val chips =
                            JSONArray().apply {
                                put(JSONObject().put("label", "Swap $quote/$base").put("symbol", "refresh").put("actionId", "swap").put("inline", true))
                                put(JSONObject().put("label", "Refresh").put("symbol", "globe").put("actionId", "refresh").put("inline", true))
                            }
                        blocks.put(JSONObject().put("type", "chips").put("items", chips))
                    }
                }
                val json =
                    JSONObject()
                        .put("title", "Currency")
                        .put("blocks", blocks)
                        .put("footer", "Frankfurter · ECB daily rates")
                        .put("expiresAt", (snap?.updatedAtMs ?: System.currentTimeMillis()) + CurrencyStore.EXPIRY_MS)
                Bundle().apply {
                    putString("json", json.toString())
                    putParcelable("tap", openPi)
                }
            }
            "search" -> {
                val results = JSONArray()
                if (snap != null) {
                    val q = arg?.trim().orEmpty()
                    val m = Regex("""^(\d+(?:\.\d+)?)\s*([a-zA-Z]{3})(?:\s+(?:to|in)?\s*([a-zA-Z]{3}))?$""").matchEntire(q)
                    if (m != null) {
                        val amt = m.groupValues[1].toDoubleOrNull() ?: 1.0
                        val from = m.groupValues[2].uppercase(Locale.US)
                        val to = m.groupValues[3].ifEmpty { CurrencyStore.quote(ctx) }.uppercase(Locale.US)
                        val out = CurrencyStore.convert(snap, amt, from, to)
                        if (out != null) {
                            val formatted = "${CurrencyStore.formatAmount(out)} $to"
                            results.put(
                                JSONObject()
                                    .put("title", "${CurrencyStore.formatAmount(amt)} $from = $formatted")
                                    .put("subtitle", "ECB rate · ${snap.date} · tap to copy")
                                    .put("value", formatted)
                                    .put("symbol", "globe")
                                    .put("copyText", formatted),
                            )
                        }
                    } else {
                        val base = CurrencyStore.base(ctx)
                        for (code in listOf(CurrencyStore.quote(ctx), "EUR", "GBP", "JPY").distinct().filter { it != base }.take(3)) {
                            val v = CurrencyStore.convert(snap, 1.0, base, code) ?: continue
                            val formatted = "${CurrencyStore.formatAmount(v)} $code"
                            results.put(
                                JSONObject()
                                    .put("title", "1 $base → $code")
                                    .put("subtitle", "Try: fx 100 $base $code")
                                    .put("value", formatted)
                                    .put("symbol", "globe")
                                    .put("copyText", formatted),
                            )
                        }
                    }
                }
                Bundle().apply { putString("json", JSONObject().put("results", results).toString()) }
            }
            else -> null
        }
    }

    override fun query(u: Uri, p: Array<out String>?, s: String?, a: Array<out String>?, o: String?): Cursor? = null
    override fun getType(u: Uri): String? = null
    override fun insert(u: Uri, v: ContentValues?): Uri? = null
    override fun delete(u: Uri, s: String?, a: Array<out String>?): Int = 0
    override fun update(u: Uri, v: ContentValues?, s: String?, a: Array<out String>?): Int = 0
}
