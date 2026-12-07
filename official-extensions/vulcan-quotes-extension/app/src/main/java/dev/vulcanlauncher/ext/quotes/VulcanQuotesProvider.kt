package dev.vulcanlauncher.ext.quotes

import android.app.PendingIntent
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Intent
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import org.json.JSONArray
import org.json.JSONObject

class VulcanQuotesProvider : ContentProvider() {
    override fun onCreate(): Boolean = true

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
        if (callingPackage != "dev.vulcanlauncher") return null
        val ctx = context ?: return null
        val openPi =
            PendingIntent.getActivity(
                ctx,
                1,
                Intent(ctx, QuotesSettingsActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

        return when (method) {
            "action" -> {
                when (arg) {
                    "next" -> QuotesStore.step(ctx, 1)
                    "prev" -> QuotesStore.step(ctx, -1)
                }
                runCatching {
                    ctx.contentResolver.notifyChange(Uri.parse("content://dev.vulcanlauncher.ext.quotes.provider/vulcan"), null)
                }
                Bundle().apply { putString("json", """{"ok":true}""") }
            }
            "glance" -> {
                val (_, q) = QuotesStore.current(ctx)
                val short = if (q.text.length > 48) q.text.take(45) + "…" else q.text
                Bundle().apply {
                    putString("json", JSONObject().put("text", "“$short”").toString())
                    putParcelable("tap", openPi)
                }
            }
            "card",
            "now_card" -> {
                val cardId = arg.orEmpty().ifEmpty { "daily" }
                val (idx, q) = QuotesStore.current(ctx)
                val total = QuotesStore.all(ctx).size
                val blocks = JSONArray()

                if (cardId == "compact") {
                    val rows = JSONArray()
                    rows.put(
                        JSONObject()
                            .put("title", "“${q.text}”")
                            .put("subtitle", "— ${q.author}")
                            .put("symbol", "sparkle")
                            .put("lines", 2)
                            .put("copyText", "“${q.text}” — ${q.author}"),
                    )
                    blocks.put(JSONObject().put("type", "rows").put("items", rows))
                } else {
                    blocks.put(
                        JSONObject()
                            .put("type", "hero")
                            .put("label", "DAILY QUOTE · ${idx + 1}/$total")
                            .put("value", q.author)
                            .put("detail", "“${q.text}”")
                            .put("badge", "OFFLINE")
                            .put("tone", "accent")
                            .put("symbol", "sparkle"),
                    )
                    val chips =
                        JSONArray().apply {
                            put(JSONObject().put("label", "Prev").put("symbol", "prev").put("actionId", "prev").put("inline", true))
                            put(JSONObject().put("label", "Next").put("symbol", "next").put("actionId", "next").put("inline", true))
                            put(JSONObject().put("label", "Copy").put("symbol", "edit").put("copyText", "“${q.text}” — ${q.author}").put("inline", true))
                        }
                    blocks.put(JSONObject().put("type", "chips").put("items", chips))
                }

                val json =
                    JSONObject()
                        .put("title", "Quotes")
                        .put("blocks", blocks)
                        .put("footer", "0 permissions · tap card to add yours")
                Bundle().apply {
                    putString("json", json.toString())
                    putParcelable("tap", openPi)
                }
            }
            "search" -> {
                val query = arg?.trim().orEmpty().lowercase()
                val results = JSONArray()
                for (q in QuotesStore.all(ctx)) {
                    if (query.isEmpty() || q.text.lowercase().contains(query) || q.author.lowercase().contains(query)) {
                        results.put(
                            JSONObject()
                                .put("title", q.author)
                                .put("subtitle", q.text)
                                .put("value", "Copy")
                                .put("symbol", "sparkle")
                                .put("copyText", "“${q.text}” — ${q.author}"),
                        )
                        if (results.length() >= 5) break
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
