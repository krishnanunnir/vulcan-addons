package dev.vulcanlauncher.ext.quotes

import android.app.Activity
import android.net.Uri
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

class QuotesSettingsActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val dp = resources.displayMetrics.density
        val pad = (20 * dp).toInt()
        val textIn = EditText(this).apply { hint = "Quote text"; setSingleLine() }
        val authorIn = EditText(this).apply { hint = "Author (optional)"; setSingleLine() }
        val listView = TextView(this).apply { textSize = 14f; setPadding(0, pad, 0, pad) }

        fun refresh() {
            listView.text = QuotesStore.all(this).take(12).joinToString("\n\n") { "“${it.text}”\n— ${it.author}" }
        }
        refresh()

        val root =
            LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(pad, pad, pad, pad)
                addView(TextView(context).apply { text = "Vulcan Quotes (Offline)"; textSize = 22f })
                addView(
                    TextView(context).apply {
                        text = "Zero permissions. Adds a calm daily quote card with inline Next/Copy buttons and q search."
                        setPadding(0, (8 * dp).toInt(), 0, pad)
                    },
                )
                addView(textIn)
                addView(authorIn)
                addView(
                    Button(context).apply {
                        text = "Add custom quote"
                        setOnClickListener {
                            QuotesStore.addCustom(this@QuotesSettingsActivity, textIn.text.toString(), authorIn.text.toString())
                            textIn.setText("")
                            authorIn.setText("")
                            refresh()
                            runCatching {
                                contentResolver.notifyChange(
                                    Uri.parse("content://dev.vulcanlauncher.ext.quotes.provider/vulcan"),
                                    null,
                                )
                            }
                        }
                    },
                )
                addView(listView)
            }
        setContentView(ScrollView(this).apply { addView(root) })
    }
}
