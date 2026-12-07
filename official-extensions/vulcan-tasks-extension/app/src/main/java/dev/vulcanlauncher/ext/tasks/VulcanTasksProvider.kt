package dev.vulcanlauncher.ext.tasks

import android.app.PendingIntent
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Intent
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import org.json.JSONArray
import org.json.JSONObject

class VulcanTasksProvider : ContentProvider() {
    override fun onCreate(): Boolean = true

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
        if (callingPackage != "dev.vulcanlauncher") return null
        val ctx = context ?: return null
        val openPi =
            PendingIntent.getActivity(
                ctx,
                1,
                Intent(ctx, TasksSettingsActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

        return when (method) {
            "action" -> {
                val a = arg.orEmpty()
                when {
                    a.startsWith("toggle:") -> TasksStore.toggle(ctx, a.removePrefix("toggle:"))
                    a == "clear_done" -> TasksStore.clearCompleted(ctx)
                    a == "reset_done" -> TasksStore.resetDone(ctx)
                }
                runCatching {
                    ctx.contentResolver.notifyChange(Uri.parse("content://dev.vulcanlauncher.ext.tasks.provider/vulcan"), null)
                }
                Bundle().apply { putString("json", """{"ok":true}""") }
            }
            "glance" -> {
                val items = TasksStore.list(ctx)
                val open = items.filter { !it.done }
                val text =
                    when {
                        items.isEmpty() -> ""
                        open.isEmpty() -> "All ${items.size} tasks done"
                        else -> "${open.size} left · ${open.first().title}"
                    }
                Bundle().apply {
                    putString("json", JSONObject().put("text", text).toString())
                    putParcelable("tap", openPi)
                }
            }
            "card",
            "now_card" -> {
                val cardId = arg.orEmpty().ifEmpty { "today" }
                val items = TasksStore.list(ctx)
                val doneCount = items.count { it.done }
                val total = items.size
                val pct = if (total == 0) 100 else (doneCount * 100 / total).coerceIn(0, 100)
                val blocks = JSONArray()

                if (cardId == "ring") {
                    blocks.put(
                        JSONObject()
                            .put("type", "ring")
                            .put("value", pct)
                            .put("label", "TASKS")
                            .put("text", "$doneCount/$total")
                            .put("subtext", if (total - doneCount == 0) "All done" else "${total - doneCount} left")
                            .put("tone", if (pct == 100) "ok" else "accent"),
                    )
                } else {
                    blocks.put(
                        JSONObject()
                            .put("type", "hero")
                            .put("label", "TODAY'S TASKS")
                            .put("value", "$doneCount / $total")
                            .put("detail", if (total - doneCount == 0) "Everything checked off" else "Tap any item to check it off")
                            .put("badge", "$pct%")
                            .put("tone", if (pct == 100) "ok" else "accent")
                            .put("symbol", "check")
                            .put("progress", pct),
                    )
                    val sorted = items.sortedBy { it.done }.take(4)
                    if (sorted.isNotEmpty()) {
                        val rows = JSONArray()
                        for (t in sorted) {
                            rows.put(
                                JSONObject()
                                    .put("title", if (t.done) "✓ ${t.title}" else t.title)
                                    .put("value", if (t.done) "Done" else "Open")
                                    .put("symbol", if (t.done) "check" else "sparkle")
                                    .put("actionId", "toggle:${t.id}")
                                    .put("inline", true),
                            )
                        }
                        blocks.put(JSONObject().put("type", "rows").put("items", rows))
                    }
                    val chips =
                        JSONArray().apply {
                            if (doneCount > 0) {
                                put(JSONObject().put("label", "Clear done").put("symbol", "check").put("actionId", "clear_done").put("inline", true))
                                put(JSONObject().put("label", "Reset").put("symbol", "refresh").put("actionId", "reset_done").put("inline", true))
                            }
                        }
                    if (chips.length() > 0) {
                        blocks.put(JSONObject().put("type", "chips").put("items", chips))
                    }
                }

                val json =
                    JSONObject()
                        .put("title", "Tasks")
                        .put("blocks", blocks)
                        .put("footer", "0 permissions · tap card to edit list")
                Bundle().apply {
                    putString("json", json.toString())
                    putParcelable("tap", openPi)
                }
            }
            "search" -> {
                val q = arg?.trim().orEmpty().lowercase()
                val results = JSONArray()
                for (t in TasksStore.list(ctx)) {
                    if (q.isEmpty() || t.title.lowercase().contains(q)) {
                        results.put(
                            JSONObject()
                                .put("title", t.title)
                                .put("subtitle", if (t.done) "Completed" else "Open task")
                                .put("value", if (t.done) "Done" else "Open")
                                .put("symbol", if (t.done) "check" else "edit")
                                .put("copyText", t.title),
                        )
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
