package dev.vulcanlauncher.ext.quotes

import android.content.Context
import java.util.Calendar
import org.json.JSONArray
import org.json.JSONObject

data class Quote(val text: String, val author: String)

object QuotesStore {
    private const val PREFS = "vulcan_quotes"
    private const val KEY_OFFSET = "offset"
    private const val KEY_CUSTOM = "custom_json"

    private val BUILTIN =
        listOf(
            Quote("Good design is as little design as possible.", "Dieter Rams"),
            Quote("Less, but better.", "Dieter Rams"),
            Quote("Waste no more time arguing what a good person should be. Be one.", "Marcus Aurelius"),
            Quote("Simplicity is prerequisite for reliability.", "Edsger Dijkstra"),
            Quote("We suffer more often in imagination than in reality.", "Seneca"),
            Quote("Make things as simple as possible, but no simpler.", "Albert Einstein"),
            Quote("Details are not the details. They make the design.", "Charles Eames"),
            Quote("Perfection is achieved when there is nothing left to take away.", "Antoine de Saint-Exupery"),
            Quote("How we spend our days is, of course, how we spend our lives.", "Annie Dillard"),
            Quote("Slow is smooth, and smooth is fast.", "Proverb"),
            Quote("The obstacle is the way.", "Marcus Aurelius"),
            Quote("A wealth of information creates a poverty of attention.", "Herbert Simon"),
            Quote("First, solve the problem. Then, write the code.", "John Johnson"),
            Quote("Clarity is kindness.", "Proverb"),
            Quote("Do one thing and do it well.", "Doug McIlroy"),
        )

    fun all(ctx: Context): List<Quote> {
        val raw = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_CUSTOM, null)
        val custom =
            if (raw == null) emptyList()
            else
                runCatching {
                    val arr = JSONArray(raw)
                    (0 until arr.length()).mapNotNull { i ->
                        val o = arr.optJSONObject(i) ?: return@mapNotNull null
                        val t = o.optString("text").trim()
                        val a = o.optString("author").trim().ifEmpty { "Note" }
                        if (t.isNotEmpty()) Quote(t, a) else null
                    }
                }.getOrDefault(emptyList())
        return custom + BUILTIN
    }

    fun current(ctx: Context): Pair<Int, Quote> {
        val list = all(ctx)
        val day = Calendar.getInstance().get(Calendar.DAY_OF_YEAR)
        val offset = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(KEY_OFFSET, 0)
        val idx = ((day + offset) % list.size + list.size) % list.size
        return idx to list[idx]
    }

    fun step(ctx: Context, delta: Int) {
        val prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val cur = prefs.getInt(KEY_OFFSET, 0)
        prefs.edit().putInt(KEY_OFFSET, cur + delta).apply()
    }

    fun addCustom(ctx: Context, text: String, author: String) {
        val cleanText = text.trim().take(120)
        val cleanAuthor = author.trim().take(40).ifEmpty { "Personal" }
        if (cleanText.isEmpty()) return
        val prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val arr = runCatching { JSONArray(prefs.getString(KEY_CUSTOM, "[]")) }.getOrDefault(JSONArray())
        arr.put(JSONObject().put("text", cleanText).put("author", cleanAuthor))
        prefs.edit().putString(KEY_CUSTOM, arr.toString()).putInt(KEY_OFFSET, 0).apply()
    }
}
