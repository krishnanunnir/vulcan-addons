package dev.vulcanlauncher.ext.pulse

import android.app.Activity
import android.net.Uri
import android.os.Bundle
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView

class PulseSettingsActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val dp = resources.displayMetrics.density
        val pad = (20 * dp).toInt()
        val s = PulseStore.read(this, recordSample = true)

        val status =
            TextView(this).apply {
                textSize = 14f
                setPadding(0, (12 * dp).toInt(), 0, (16 * dp).toInt())
                text =
                    "Battery: ${s.batteryPct}% (${s.chargeLabel}, ${s.tempC}°C, ${s.voltageV}V)\n" +
                        "RAM: ${s.ramUsedGb} / ${s.ramTotalGb} GB (${s.ramPct}%)\n" +
                        "Storage: ${s.storageFreeGb} GB free / ${s.storageTotalGb} GB (${s.storagePct}% used)\n" +
                        "Uptime: ${s.uptimeShort}\n" +
                        "Device: ${s.deviceSummary}"
            }

        val lowOnly =
            Switch(this).apply {
                text = "Show in Glance only while charging or ≤ 25%"
                isChecked = PulseStore.glanceLowOnly(this@PulseSettingsActivity)
                setOnCheckedChangeListener { _, checked ->
                    PulseStore.setGlanceLowOnly(this@PulseSettingsActivity, checked)
                    notifyVulcan()
                }
            }

        val refreshBtn =
            Button(this).apply {
                text = "Sample & refresh Vulcan"
                setOnClickListener {
                    val fresh = PulseStore.read(this@PulseSettingsActivity, recordSample = true)
                    status.text =
                        "Battery: ${fresh.batteryPct}% (${fresh.chargeLabel}, ${fresh.tempC}°C, ${fresh.voltageV}V)\n" +
                            "RAM: ${fresh.ramUsedGb} / ${fresh.ramTotalGb} GB (${fresh.ramPct}%)\n" +
                            "Storage: ${fresh.storageFreeGb} GB free / ${fresh.storageTotalGb} GB (${fresh.storagePct}% used)\n" +
                            "Uptime: ${fresh.uptimeShort}\n" +
                            "Device: ${fresh.deviceSummary}"
                    notifyVulcan()
                }
            }

        val root =
            LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(pad, pad, pad, pad)
                addView(
                    TextView(context).apply {
                        text = "Vulcan Pulse"
                        textSize = 22f
                    },
                )
                addView(
                    TextView(context).apply {
                        text = "Zero-permission system telemetry for Vulcan Home cards, Glance, Now, and `sys` search."
                        textSize = 13f
                        setPadding(0, (4 * dp).toInt(), 0, (8 * dp).toInt())
                    },
                )
                addView(status)
                addView(lowOnly)
                addView(refreshBtn)
            }
        setContentView(ScrollView(this).apply { addView(root) })
    }

    private fun notifyVulcan() {
        runCatching {
            contentResolver.notifyChange(Uri.parse("content://dev.vulcanlauncher.ext.pulse.provider/vulcan"), null)
        }
    }
}
