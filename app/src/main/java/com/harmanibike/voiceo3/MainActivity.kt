package com.harmanibike.voiceo3

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URLEncoder
import java.net.URL
import java.util.concurrent.Executors
import kotlin.math.roundToInt

/** A lightweight weather dashboard using Open-Meteo's free geocoding and forecast APIs. */
class MainActivity : Activity() {
    private val worker = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())
    private lateinit var cityInput: EditText
    private lateinit var status: TextView
    private lateinit var cityName: TextView
    private lateinit var temperature: TextView
    private lateinit var condition: TextView
    private lateinit var details: TextView
    private lateinit var updated: TextView
    private lateinit var refreshButton: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        createDashboard()
        loadWeather("Sukosewu")
    }

    private fun createDashboard() {
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(28), dp(22), dp(24))
            setBackgroundColor(Color.rgb(241, 246, 255))
        }
        val scroller = ScrollView(this).apply {
            addView(page, ViewGroup.LayoutParams(-1, -2))
        }
        setContentView(scroller)

        page.addView(label("WEATHER DASHBOARD", 13f, Color.rgb(70, 99, 150), true))
        page.addView(label("Cuaca di sekitar Anda", 27f, Color.rgb(20, 37, 68), true).apply {
            setPadding(0, dp(5), 0, dp(18))
        })

        val searchRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        cityInput = EditText(this).apply {
            hint = "Cari kota (contoh: Surabaya)"
            setSingleLine(true)
            setText("Sukosewu")
            setPadding(dp(12), 0, dp(12), 0)
            setBackgroundColor(Color.WHITE)
        }
        searchRow.addView(cityInput, LinearLayout.LayoutParams(0, dp(54), 1f))
        refreshButton = Button(this).apply {
            text = "Cari"
            setOnClickListener { loadWeather(cityInput.text.toString()) }
        }
        searchRow.addView(refreshButton, LinearLayout.LayoutParams(dp(88), dp(54)))
        page.addView(searchRow)

        status = label("Mengambil data cuaca…", 14f, Color.GRAY)
        page.addView(status.apply { setPadding(0, dp(12), 0, dp(8)) })

        val weatherCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(20), dp(26), dp(20), dp(26))
            setBackgroundColor(Color.WHITE)
        }
        val cardParams = LinearLayout.LayoutParams(-1, -2).apply {
            topMargin = dp(8)
            bottomMargin = dp(18)
        }
        page.addView(weatherCard, cardParams)
        cityName = label("—", 19f, Color.rgb(33, 54, 91), true).apply { gravity = Gravity.CENTER }
        temperature = label("--°", 64f, Color.rgb(29, 86, 167), true).apply { gravity = Gravity.CENTER }
        condition = label("Menunggu data cuaca", 17f, Color.rgb(64, 78, 101)).apply { gravity = Gravity.CENTER }
        weatherCard.addView(cityName)
        weatherCard.addView(temperature)
        weatherCard.addView(condition)

        details = label("Terasa seperti: —\nKelembapan: —\nAngin: —\nCurah hujan: —", 16f, Color.rgb(38, 51, 72))
        details.setLineSpacing(dp(8).toFloat(), 1f)
        page.addView(details)
        updated = label("", 12f, Color.GRAY).apply { setPadding(0, dp(18), 0, 0) }
        page.addView(updated)
        page.addView(label("Data: Open-Meteo · Gratis, tanpa API key", 12f, Color.GRAY).apply {
            setPadding(0, dp(14), 0, 0)
        })
    }

    private fun loadWeather(city: String) {
        val query = city.trim()
        if (query.isBlank()) {
            status.text = "Masukkan nama kota terlebih dahulu."
            return
        }
        refreshButton.isEnabled = false
        status.text = "Mencari cuaca untuk $query…"
        worker.execute {
            try {
                val location = geocode(query)
                val current = fetchCurrentWeather(location.latitude, location.longitude)
                mainHandler.post { showWeather(location, current) }
            } catch (error: Exception) {
                mainHandler.post {
                    status.text = "Tidak dapat memuat cuaca: ${error.message ?: "periksa koneksi internet"}"
                    refreshButton.isEnabled = true
                }
            }
        }
    }

    private fun geocode(query: String): Location {
        val encoded = URLEncoder.encode(query, Charsets.UTF_8.name())
        val json = getJson("https://geocoding-api.open-meteo.com/v1/search?name=$encoded&count=1&language=id&format=json")
        val result = json.optJSONArray("results")?.optJSONObject(0)
            ?: throw IllegalStateException("Kota '$query' tidak ditemukan.")
        return Location(
            name = result.optString("name", query),
            admin = result.optString("admin1"),
            country = result.optString("country"),
            latitude = result.getDouble("latitude"),
            longitude = result.getDouble("longitude")
        )
    }

    private fun fetchCurrentWeather(latitude: Double, longitude: Double): JSONObject {
        val json = getJson(
            "https://api.open-meteo.com/v1/forecast?latitude=$latitude&longitude=$longitude" +
                "&current=temperature_2m,relative_humidity_2m,apparent_temperature,precipitation,weather_code,wind_speed_10m" +
                "&timezone=auto"
        )
        return json.optJSONObject("current") ?: throw IllegalStateException("Respons cuaca tidak lengkap.")
    }

    private fun getJson(address: String): JSONObject {
        val connection = URL(address).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "GET"
            connection.connectTimeout = 12_000
            connection.readTimeout = 12_000
            connection.setRequestProperty("Accept", "application/json")
            val code = connection.responseCode
            if (code !in 200..299) throw IllegalStateException("server merespons HTTP $code")
            val body = connection.inputStream.bufferedReader().use { it.readText() }
            return JSONObject(body)
        } finally {
            connection.disconnect()
        }
    }

    private fun showWeather(location: Location, current: JSONObject) {
        val temp = current.optDouble("temperature_2m", Double.NaN)
        val feels = current.optDouble("apparent_temperature", Double.NaN)
        val humidity = current.optInt("relative_humidity_2m", -1)
        val wind = current.optDouble("wind_speed_10m", Double.NaN)
        val rain = current.optDouble("precipitation", Double.NaN)
        val code = current.optInt("weather_code", -1)
        val place = listOf(location.name, location.admin, location.country)
            .filter { it.isNotBlank() }.distinct().joinToString(", ")

        cityName.text = place
        temperature.text = if (temp.isFinite()) "${temp.roundToInt()}°" else "—°"
        condition.text = weatherDescription(code)
        details.text = "Terasa seperti: ${formatNumber(feels)}°C\n" +
            "Kelembapan: ${if (humidity >= 0) "$humidity%" else "—"}\n" +
            "Angin: ${formatNumber(wind)} km/j\n" +
            "Curah hujan: ${formatNumber(rain)} mm"
        status.text = "Cuaca saat ini"
        updated.text = "Diperbarui: ${current.optString("time", "—").replace('T', ' ')} (waktu lokal)"
        refreshButton.isEnabled = true
    }

    private fun weatherDescription(code: Int): String = when (code) {
        0 -> "Cerah"
        1 -> "Cerah berawan"
        2 -> "Cerah berawan sebagian"
        3 -> "Berawan"
        45, 48 -> "Berkabut"
        51, 53, 55 -> "Gerimis"
        56, 57 -> "Gerimis membeku"
        61, 63, 65 -> "Hujan"
        66, 67 -> "Hujan membeku"
        71, 73, 75, 77 -> "Salju"
        80, 81, 82 -> "Hujan lokal"
        85, 86 -> "Hujan salju lokal"
        izzle -> "Badai petir"
        else -> "Kondisi cuaca tidak diketahui"
    }

    private fun formatNumber(value: Double): String =
        if (value.isFinite()) String.format(java.util.Locale.US, "%.1f", value) else "—"

    private fun label(textValue: String, size: Float, color: Int, bold: Boolean = false) =
        TextView(this).apply {
            text = textValue
            textSize = size
            setTextColor(color)
            if (bold) setTypeface(typeface, Typeface.BOLD)
        }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).roundToInt()

    override fun onDestroy() {
        worker.shutdownNow()
        super.onDestroy()
    }

    private data class Location(
        val name: String,
        val admin: String,
        val country: String,
        val latitude: Double,
        val longitude: Double
    )
}
