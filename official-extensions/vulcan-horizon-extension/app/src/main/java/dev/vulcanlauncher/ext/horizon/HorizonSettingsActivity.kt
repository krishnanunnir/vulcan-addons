package dev.vulcanlauncher.ext.horizon

import android.app.Activity
import android.net.Uri
import android.os.Bundle
import android.text.InputType
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.util.Locale

class HorizonSettingsActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val dp = resources.displayMetrics.density
        val pad = (20 * dp).toInt()
        val s = HorizonStore.snapshot(this)

        val nameInput =
            EditText(this).apply {
                hint = "Countdown title (e.g. Launch Day)"
                setText(s.countdownTitle)
            }
        val daysInput =
            EditText(this).apply {
                hint = "Days from today"
                inputType = InputType.TYPE_CLASS_NUMBER
                setText(s.countdownDaysLeft.toString())
            }

        val summary =
            TextView(this).apply {
                textSize = 14f
                setPadding(0, (12 * dp).toInt(), 0, (14 * dp).toInt())
                text =
                    String.format(
                        Locale.US,
                        "%d is %.1f%% complete (Day %d / %d, %d days left)\nCurrent countdown: %s (%dd · %s)",
                        s.year,
                        s.yearPctFloat,
                        s.dayOfYear,
                        s.daysInYear,
                        s.daysLeft,
                        s.countdownTitle,
                        s.countdownDaysLeft,
                        s.countdownDateText,
                    )
            }

        val saveBtn =
            Button(this).apply {
                text = "Save countdown & refresh Vulcan"
                setOnClickListener {
                    val days = daysInput.text.toString().toIntOrNull()?.coerceIn(1, 3650) ?: 30
                    val title = nameInput.text.toString().trim().ifEmpty { "Milestone" }
                    HorizonStore.setCountdown(this@HorizonSettingsActivity, title, System.currentTimeMillis() + days * 86_400_000L)
                    notifyVulcan()
                    Toast.makeText(this@HorizonSettingsActivity, "Updated countdown: $title (${days}d)", Toast.LENGTH_SHORT).show()
                }
            }

        val resetBtn =
            Button(this).apply {
                text = "Reset to New Year"
                setOnClickListener {
                    HorizonStore.clearCountdown(this@HorizonSettingsActivity)
                    notifyVulcan()
                    Toast.makeText(this@HorizonSettingsActivity, "Reset to New Year", Toast.LENGTH_SHORT).show()
                }
            }

        val root =
            LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(pad, pad, pad, pad)
                addView(
                    TextView(context).apply {
                        text = "Vulcan Horizon"
                        textSize = 22f
                    },
                )
                addView(
                    TextView(context).apply {
                        text = "Zero-permission Year Progress, 12-Month Dot Matrix, World Clocks & Countdown."
                        textSize = 13f
                        setPadding(0, (4 * dp).toInt(), 0, (8 * dp).toInt())
                    },
                )
                addView(summary)
                addView(nameInput)
                addView(daysInput)
                addView(saveBtn)
                addView(resetBtn)
            }
        setContentView(ScrollView(this).apply { addView(root) })
    }

    private fun notifyVulcan() {
        runCatching {
            contentResolver.notifyChange(Uri.parse("content://dev.vulcanlauncher.ext.horizon.provider/vulcan"), null)
        }
    }
}
