package dev.vulcanlauncher.ext.desk

import android.app.Activity
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

class DeskSettingsActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Navigation-only activity: never mutate state from unverified Intent extras.
        val dp = resources.displayMetrics.density
        val pad = (20 * dp).toInt()
        val titleIn = EditText(this).apply { hint = "Note title (e.g. Gate code)"; setSingleLine() }
        val bodyIn = EditText(this).apply { hint = "Note text (tapping copies it)"; setSingleLine() }
        val notesView = TextView(this).apply { textSize = 14f; setPadding(0, pad, 0, pad) }
        fun showNotes() {
            notesView.text = DeskStore.notes(this).joinToString("\n\n") { "• ${it.title}\n  ${it.body}" }
        }
        showNotes()

        val root =
            LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(pad, pad, pad, pad)
                addView(TextView(context).apply { text = "Vulcan Desk (Offline)"; textSize = 22f })
                addView(
                    TextView(context).apply {
                        text = "Zero permissions. Adds Focus timer + Hydration card on Now page and instant notes search."
                        setPadding(0, (8 * dp).toInt(), 0, pad)
                    },
                )
                addView(titleIn)
                addView(bodyIn)
                addView(
                    Button(context).apply {
                        text = "Add quick note"
                        setOnClickListener {
                            val t = titleIn.text.toString().trim()
                            val b = bodyIn.text.toString().trim()
                            if (t.isNotEmpty() && b.isNotEmpty()) {
                                DeskStore.addNote(this@DeskSettingsActivity, t, b)
                                titleIn.setText("")
                                bodyIn.setText("")
                                showNotes()
                            }
                        }
                    },
                )
                addView(notesView)
            }
        setContentView(ScrollView(this).apply { addView(root) })
    }
}
