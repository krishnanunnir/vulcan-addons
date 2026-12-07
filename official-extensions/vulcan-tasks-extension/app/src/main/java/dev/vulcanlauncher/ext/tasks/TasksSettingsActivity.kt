package dev.vulcanlauncher.ext.tasks

import android.app.Activity
import android.net.Uri
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

class TasksSettingsActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val dp = resources.displayMetrics.density
        val pad = (20 * dp).toInt()
        val input = EditText(this).apply { hint = "Add a task (e.g. Ship v1.3)"; setSingleLine() }
        val listView = TextView(this).apply { textSize = 15f; setPadding(0, pad, 0, pad) }

        fun notifyVulcan() {
            runCatching {
                contentResolver.notifyChange(Uri.parse("content://dev.vulcanlauncher.ext.tasks.provider/vulcan"), null)
            }
        }

        fun refresh() {
            val items = TasksStore.list(this)
            listView.text =
                if (items.isEmpty()) "No tasks yet. Add one above."
                else items.joinToString("\n\n") { (if (it.done) "☑ " else "☐ ") + it.title }
        }
        refresh()

        val root =
            LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(pad, pad, pad, pad)
                addView(TextView(context).apply { text = "Vulcan Tasks (Offline)"; textSize = 22f })
                addView(
                    TextView(context).apply {
                        text = "Zero permissions. Tap any task right on your Vulcan Home card to check it off."
                        setPadding(0, (8 * dp).toInt(), 0, pad)
                    },
                )
                addView(input)
                addView(
                    Button(context).apply {
                        text = "Add task"
                        setOnClickListener {
                            val t = input.text.toString().trim()
                            if (t.isNotEmpty()) {
                                TasksStore.add(this@TasksSettingsActivity, t)
                                input.setText("")
                                refresh()
                                notifyVulcan()
                            }
                        }
                    },
                )
                addView(
                    Button(context).apply {
                        text = "Clear completed"
                        setOnClickListener {
                            TasksStore.clearCompleted(this@TasksSettingsActivity)
                            refresh()
                            notifyVulcan()
                        }
                    },
                )
                addView(listView)
            }
        setContentView(ScrollView(this).apply { addView(root) })
    }
}
