package dev.vulcanlauncher.ext.tasks

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class TaskItem(val id: String, val title: String, val done: Boolean)

object TasksStore {
    private const val PREFS = "vulcan_tasks"
    private const val KEY_TASKS = "tasks_json"

    private val DEFAULTS =
        listOf(
            TaskItem("t1", "Review design specs", true),
            TaskItem("t2", "Ship Vulcan Addons update", false),
            TaskItem("t3", "30m evening walk", false),
            TaskItem("t4", "Read 20 pages", false),
        )

    fun list(ctx: Context): List<TaskItem> {
        val raw = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_TASKS, null)
            ?: return DEFAULTS
        return runCatching {
            val arr = JSONArray(raw)
            val out = ArrayList<TaskItem>(arr.length())
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val id = o.optString("id").trim()
                val title = o.optString("title").trim()
                if (id.isNotEmpty() && title.isNotEmpty()) {
                    out.add(TaskItem(id, title, o.optBoolean("done", false)))
                }
            }
            out
        }.getOrDefault(DEFAULTS)
    }

    private fun save(ctx: Context, items: List<TaskItem>) {
        val arr = JSONArray()
        for (item in items.take(24)) {
            arr.put(JSONObject().put("id", item.id).put("title", item.title).put("done", item.done))
        }
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_TASKS, arr.toString()).apply()
    }

    fun add(ctx: Context, title: String) {
        val clean = title.trim().take(80)
        if (clean.isEmpty()) return
        val cur = list(ctx).toMutableList()
        cur.add(0, TaskItem("t${System.currentTimeMillis()}", clean, false))
        save(ctx, cur)
    }

    fun toggle(ctx: Context, id: String) {
        val updated = list(ctx).map { if (it.id == id) it.copy(done = !it.done) else it }
        save(ctx, updated)
    }

    fun clearCompleted(ctx: Context) {
        save(ctx, list(ctx).filter { !it.done })
    }

    fun resetDone(ctx: Context) {
        save(ctx, list(ctx).map { it.copy(done = false) })
    }
}
