package com.speednet.autoconnect

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.net.wifi.WifiConfiguration
import android.net.wifi.WifiManager
import android.net.wifi.WifiNetworkSuggestion
import android.os.Build
import android.os.Bundle
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import org.json.JSONArray

class MainActivity : AppCompatActivity() {

    private lateinit var webView: WebView
    private val TARGET_URL = "https://client-auto-conect.smartbiling1507.workers.dev"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.ACCESS_FINE_LOCATION), 101)
        }

        webView = WebView(this)
        setContentView(webView)

        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
        }

        webView.addJavascriptInterface(WifiBridge(this), "AndroidWifiBridge")

        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                val url = request?.url?.toString() ?: return false
                if (url.startsWith("https://wa.me") || url.startsWith("whatsapp:") || url.startsWith("tel:")) {
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                    return true
                }
                return false
            }
        }

        webView.loadUrl(TARGET_URL)
    }

    override fun onBackPressed() {
        if (webView.canGoBack()) webView.goBack() else super.onBackPressed()
    }

    inner class WifiBridge(private val context: Context) {
        @JavascriptInterface
        fun syncWifiList(jsonModems: String) {
            val prefs = context.getSharedPreferences("SpeedNetPrefs", Context.MODE_PRIVATE)
            val lastSyncedJson = prefs.getString("last_wifi_json", "")
            if (jsonModems == lastSyncedJson) {
                return
            }

            val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            try {
                val arr = JSONArray(jsonModems)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val suggestions = ArrayList<WifiNetworkSuggestion>()
                    for (i in 0 until arr.length()) {
                        val obj = arr.getJSONObject(i)
                        val ssid = obj.optString("ssid").trim()
                        val pass = obj.optString("password").trim()
                        if (ssid.isNotEmpty() && pass.length >= 8) {
                            val suggestion = WifiNetworkSuggestion.Builder()
                                .setSsid(ssid)
                                .setWpa2Passphrase(pass)
                                .setIsAppInteractionRequired(false)
                                .build()
                            suggestions.add(suggestion)
                        }
                    }
                    wifiManager.removeNetworkSuggestions(emptyList())
                    val status = wifiManager.addNetworkSuggestions(suggestions)
                    if (status == WifiManager.STATUS_NETWORK_SUGGESTIONS_SUCCESS) {
                        prefs.edit().putString("last_wifi_json", jsonModems).apply()
                        runOnUiThread {
                            Toast.makeText(context, "✓ ${suggestions.size} Titik WiFi Speed Net Tersinkron!", Toast.LENGTH_SHORT).show()
                        }
                    }
                } else {
                    @Suppress("DEPRECATION")
                    for (i in 0 until arr.length()) {
                        val obj = arr.getJSONObject(i)
                        val ssid = obj.optString("ssid").trim()
                        val pass = obj.optString("password").trim()
                        if (ssid.isNotEmpty()) {
                            val conf = WifiConfiguration().apply {
                                SSID = "\"$ssid\""
                                preSharedKey = "\"$pass\""
                            }
                            val netId = wifiManager.addNetwork(conf)
                            wifiManager.enableNetwork(netId, false)
                        }
                    }
                    prefs.edit().putString("last_wifi_json", jsonModems).apply()
                    runOnUiThread {
                        Toast.makeText(context, "✓ Jaringan WiFi Speed Net Ditambahkan!", Toast.LENGTH_SHORT).show()
                    }
                }
            } catch (e: Exception) {
                runOnUiThread {
                    Toast.makeText(context, "Gagal sinkron WiFi: ${e.message}", Toast.LENGTH_SHORT).show()
                }
            }
        }

        @JavascriptInterface
        fun clearWifiList() {
            val prefs = context.getSharedPreferences("SpeedNetPrefs", Context.MODE_PRIVATE)
            prefs.edit().remove("last_wifi_json").apply()

            val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                wifiManager.removeNetworkSuggestions(emptyList())
            }
            runOnUiThread {
                Toast.makeText(context, "Akses WiFi Otomatis Dicabut (Masa Aktif Habis/Isolir)", Toast.LENGTH_LONG).show()
            }
        }
    }
}
