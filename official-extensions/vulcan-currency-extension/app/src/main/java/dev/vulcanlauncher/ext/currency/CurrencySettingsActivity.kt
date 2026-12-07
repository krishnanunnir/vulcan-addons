package dev.vulcanlauncher.ext.currency

import android.app.Activity
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

class CurrencySettingsActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val dp = resources.displayMetrics.density
        val pad = (20 * dp).toInt()
        val baseIn = EditText(this).apply { setText(CurrencyStore.base(this@CurrencySettingsActivity)); hint = "Base (e.g. USD)"; setSingleLine() }
        val quoteIn = EditText(this).apply { setText(CurrencyStore.quote(this@CurrencySettingsActivity)); hint = "Quote (e.g. INR)"; setSingleLine() }
        val status = TextView(this).apply { textSize = 14f; setPadding(0, pad, 0, 0) }

        fun showStatus() {
            val s = CurrencyStore.cached(this)
            status.text =
                if (s == null) "Pair: ${CurrencyStore.base(this)} → ${CurrencyStore.quote(this)}\nFetching latest ECB rates…"
                else "Pair: ${CurrencyStore.base(this)} → ${CurrencyStore.quote(this)}\nECB date: ${s.date}\nSupported: ${CurrencyStore.SUPPORTED.joinToString(", ")}"
        }
        showStatus()

        val root =
            LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(pad, pad, pad, pad)
                addView(TextView(context).apply { text = "Vulcan Currency"; textSize = 22f })
                addView(
                    TextView(context).apply {
                        text = "Free ECB reference rates via Frankfurter (no API key). In Vulcan Search type: fx 100 usd inr"
                        setPadding(0, (8 * dp).toInt(), 0, pad)
                    },
                )
                addView(baseIn)
                addView(quoteIn)
                addView(
                    Button(context).apply {
                        text = "Save pair & refresh"
                        setOnClickListener {
                            CurrencyStore.setPair(this@CurrencySettingsActivity, baseIn.text.toString(), quoteIn.text.toString())
                            showStatus()
                        }
                    },
                )
                addView(status)
            }
        setContentView(ScrollView(this).apply { addView(root) })
    }
}
