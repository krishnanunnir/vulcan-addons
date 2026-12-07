package dev.vulcanlauncher.ext.weather

import android.app.Activity
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView

/** Simple configuration & forecast screen for the reference Vulcan Weather extension. */
class WeatherSettingsActivity : Activity() {
    private lateinit var statusView: TextView
    private lateinit var cityInput: EditText

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val dp = resources.displayMetrics.density
        val pad = (20 * dp).toInt()
        val prefillCity =
            intent.getStringExtra("id")?.takeIf { it.startsWith("city:") }?.removePrefix("city:")?.trim().orEmpty()

        cityInput =
            EditText(this).apply {
                hint = "City name (e.g. Bengaluru, Tokyo)"
                setText(prefillCity.ifEmpty { WeatherStore.city(this@WeatherSettingsActivity) })
                setSingleLine()
            }
        statusView = TextView(this).apply { textSize = 15f; setPadding(0, pad, 0, pad) }
        val unitSwitch =
            Switch(this).apply {
                text = "Use Fahrenheit (°F)"
                isChecked = WeatherStore.fahrenheit(this@WeatherSettingsActivity)
                setOnCheckedChangeListener { _, checked ->
                    WeatherStore.setFahrenheit(this@WeatherSettingsActivity, checked)
                    refreshNow()
                }
            }
        val setCityBtn =
            Button(this).apply {
                text = "Set city & refresh"
                setOnClickListener {
                    val q = cityInput.text.toString().trim()
                    if (q.isEmpty()) return@setOnClickListener
                    statusView.text = "Looking up $q…"
                    WeatherStore.geocodeAsync(q) { res ->
                        runOnUiThread {
                            res
                                .onSuccess { (label, lat, lon) ->
                                    WeatherStore.setLocation(this@WeatherSettingsActivity, label, lat, lon)
                                    cityInput.setText(label)
                                    refreshNow()
                                }
                                .onFailure { statusView.text = "Could not find city: ${it.message}" }
                        }
                    }
                }
            }
        val refreshBtn =
            Button(this).apply {
                text = "Refresh forecast now"
                setOnClickListener { refreshNow() }
            }

        val root =
            LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(pad, pad, pad, pad)
                addView(TextView(context).apply { text = "Vulcan Weather Extension"; textSize = 22f })
                addView(
                    TextView(context).apply {
                        text = "Provides Glance status, Now page card and \"w …\" drawer search using Open-Meteo."
                        setPadding(0, (8 * dp).toInt(), 0, pad)
                    },
                )
                addView(cityInput)
                addView(setCityBtn)
                addView(unitSwitch)
                addView(refreshBtn)
                addView(statusView)
            }
        setContentView(ScrollView(this).apply { addView(root) })

        showCached()
        if (prefillCity.isNotEmpty()) setCityBtn.performClick() else refreshNow()
    }

    private fun showCached() {
        val s = WeatherStore.cached(this)
        statusView.text =
            if (s == null) "No forecast cached yet."
            else buildString {
                append("${s.city}\n")
                append("${s.temp}${s.unit} · ${s.condition}\n")
                append("Feels like ${s.feelsLike}${s.unit} · Humidity ${s.humidity}% · Wind ${s.windKmh} km/h\n\n")
                for (d in s.days) append("${d.day}: ${d.condition} (${d.high}° / ${d.low}°)\n")
            }
    }

    private fun refreshNow() {
        statusView.text = "Refreshing forecast…"
        WeatherStore.refreshAsync(this, force = true) { res ->
            runOnUiThread {
                res.onSuccess { showCached() }.onFailure { statusView.text = "Fetch failed: ${it.message}" }
            }
        }
    }
}
