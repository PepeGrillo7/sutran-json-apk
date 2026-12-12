package com.sutran.jsoninterceptor

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Bundle
import android.view.View
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.FileProvider
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private lateinit var etUrl: EditText
    private lateinit var btnLoad: Button
    private lateinit var btnSettings: Button
    private lateinit var panelSettings: LinearLayout
    private lateinit var etUrlFilter: EditText
    private lateinit var etEmailTo: EditText
    private lateinit var btnSaveSettings: Button
    private lateinit var tvStatus: TextView
    private lateinit var btnCopy: Button
    private lateinit var btnShare: Button
    private lateinit var btnClear: Button
    private lateinit var webView: WebView
    private lateinit var tvLog: TextView

    private var capturedCount = 0
    private var lastUrl: String? = null
    private var lastJson: String? = null

    private val prefs by lazy {
        getSharedPreferences("sutran_interceptor_prefs", Context.MODE_PRIVATE)
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        bindViews()
        loadSavedSettings()
        setupWebView()
        setupListeners()

        webView.loadUrl(etUrl.text.toString().trim())
    }

    private fun bindViews() {
        etUrl = findViewById(R.id.etUrl)
        btnLoad = findViewById(R.id.btnLoad)
        btnSettings = findViewById(R.id.btnSettings)
        panelSettings = findViewById(R.id.panelSettings)
        etUrlFilter = findViewById(R.id.etUrlFilter)
        etEmailTo = findViewById(R.id.etEmailTo)
        btnSaveSettings = findViewById(R.id.btnSaveSettings)
        tvStatus = findViewById(R.id.tvStatus)
        btnCopy = findViewById(R.id.btnCopy)
        btnShare = findViewById(R.id.btnShare)
        btnClear = findViewById(R.id.btnClear)
        webView = findViewById(R.id.webView)
        tvLog = findViewById(R.id.tvLog)
    }

    private fun loadSavedSettings() {
        etUrl.setText(prefs.getString("url", DEFAULT_URL))
        etUrlFilter.setText(prefs.getString("url_filter", DEFAULT_URL_FILTER))
        etEmailTo.setText(prefs.getString("email_to", ""))
    }

    private fun saveSettings() {
        prefs.edit()
            .putString("url", etUrl.text.toString().trim())
            .putString("url_filter", etUrlFilter.text.toString().trim())
            .putString("email_to", etEmailTo.text.toString().trim())
            .apply()
        updateJsFilter()
        Toast.makeText(this, "Configuración guardada", Toast.LENGTH_SHORT).show()
        panelSettings.visibility = View.GONE
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun setupWebView() {
        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            loadsImagesAutomatically = false
            blockNetworkImage = true
            mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
            userAgentString =
                "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
        }

        webView.addJavascriptInterface(AndroidBridge(), "AndroidBridge")
        webView.webChromeClient = WebChromeClient()
        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(
                view: WebView?,
                request: WebResourceRequest?
            ): Boolean {
                return false
            }

            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                super.onPageStarted(view, url, favicon)
                view?.evaluateJavascript(buildInterceptorJs(), null)
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                view?.evaluateJavascript(buildInterceptorJs(), null)
            }
        }
    }

    private fun setupListeners() {
        btnLoad.setOnClickListener {
            val target = etUrl.text.toString().trim()
            if (target.isNotEmpty()) {
                val finalUrl = if (target.startsWith("http")) target else "https://$target"
                etUrl.setText(finalUrl)
                prefs.edit().putString("url", finalUrl).apply()
                webView.loadUrl(finalUrl)
            }
        }

        btnSettings.setOnClickListener {
            panelSettings.visibility =
                if (panelSettings.visibility == View.VISIBLE) View.GONE else View.VISIBLE
        }

        btnSaveSettings.setOnClickListener { saveSettings() }

        btnCopy.setOnClickListener {
            val body = lastJson
            if (body != null) {
                val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("Sutran JSON", body))
                Toast.makeText(this, "JSON copiado (${body.length} bytes)", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(this, "Aún no hay JSON capturado", Toast.LENGTH_SHORT).show()
            }
        }

        btnShare.setOnClickListener {
            val url = lastUrl
            val body = lastJson
            if (url != null && body != null) {
                shareJsonFile(url, body)
            } else {
                Toast.makeText(this, "Aún no hay JSON capturado", Toast.LENGTH_SHORT).show()
            }
        }

        btnClear.setOnClickListener {
            capturedCount = 0
            lastUrl = null
            lastJson = null
            tvStatus.text = "Capturas: 0"
            tvLog.text = "Registro limpiado. Esperando JSON..."
        }
    }

    private fun shareJsonFile(sourceUrl: String, jsonBody: String) {
        try {
            val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val file = File(cacheDir, "sutran_alerts_$timestamp.json")
            file.writeText(jsonBody, Charsets.UTF_8)

            val uri = FileProvider.getUriForFile(this, "${packageName}.fileprovider", file)
            val to = prefs.getString("email_to", "")?.trim().orEmpty()

            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "application/json"
                if (to.isNotEmpty()) {
                    putExtra(Intent.EXTRA_EMAIL, arrayOf(to))
                }
                putExtra(Intent.EXTRA_SUBJECT, "Sutran JSON ($timestamp)")
                putExtra(
                    Intent.EXTRA_TEXT,
                    "JSON interceptado de $sourceUrl (${jsonBody.length} bytes)."
                )
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(intent, "Enviar JSON por correo o app"))
        } catch (e: Exception) {
            Toast.makeText(this, "Error al compartir: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun updateJsFilter() {
        val filter = prefs.getString("url_filter", DEFAULT_URL_FILTER)?.trim().orEmpty()
        val escaped = filter.replace("\\", "\\\\").replace("'", "\\'")
        webView.evaluateJavascript("window.__jsonUrlFilter = '$escaped';", null)
    }

    private fun buildInterceptorJs(): String {
        val filter = prefs.getString("url_filter", DEFAULT_URL_FILTER)?.trim().orEmpty()
        val escaped = filter.replace("\\", "\\\\").replace("'", "\\'")
        return "window.__jsonUrlFilter = '$escaped';\n$INTERCEPTOR_JS"
    }

    private fun appendLog(line: String) {
        val time = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
        val current = tvLog.text.toString()
        val updated = "[$time] $line\n\n$current"
        tvLog.text = updated.take(10000)
    }

    inner class AndroidBridge {
        @JavascriptInterface
        fun onJsonCaptured(url: String, body: String) {
            runOnUiThread {
                capturedCount++
                lastUrl = url
                lastJson = body
                tvStatus.text = "Capturas: $capturedCount"
                val preview = body.replace("\n", " ").take(260)
                appendLog("CAPTURA #$capturedCount\nURL: $url\nTamaño: ${body.length} bytes\nVista previa: $preview...")
            }
        }
    }

    companion object {
        private const val DEFAULT_URL = "https://alertasviales.sutran.gob.pe/"
        private const val DEFAULT_URL_FILTER = "/public/alerts"

        private val INTERCEPTOR_JS = """
            (function() {
                if (window.__jsonInterceptorInstalled) return;
                window.__jsonInterceptorInstalled = true;

                function matchesFilter(url) {
                    var f = (window.__jsonUrlFilter || '').trim().toLowerCase();
                    if (!f) return true;
                    return String(url || '').toLowerCase().indexOf(f) !== -1;
                }

                function isLikelyJson(contentType, text) {
                    if (!text) return false;
                    var trimmed = text.trim();
                    if (!trimmed) return false;
                    if (contentType && contentType.toLowerCase().indexOf('json') !== -1) return true;
                    return (trimmed.startsWith('{') && trimmed.endsWith('}')) ||
                           (trimmed.startsWith('[') && trimmed.endsWith(']'));
                }

                function notifyAndroid(url, text) {
                    try {
                        JSON.parse(text);
                        if (window.AndroidBridge && window.AndroidBridge.onJsonCaptured) {
                            window.AndroidBridge.onJsonCaptured(String(url || ''), String(text));
                        }
                    } catch (e) {}
                }

                var origFetch = window.fetch;
                if (origFetch) {
                    window.fetch = function() {
                        var reqUrl = (typeof arguments[0] === 'string')
                            ? arguments[0]
                            : (arguments[0] && arguments[0].url) ? arguments[0].url : '';
                        return origFetch.apply(this, arguments).then(function(response) {
                            try {
                                var finalUrl = response.url || reqUrl;
                                if (!matchesFilter(finalUrl)) return response;
                                var ct = response.headers ? (response.headers.get('content-type') || '') : '';
                                response.clone().text().then(function(text) {
                                    if (isLikelyJson(ct, text)) {
                                        notifyAndroid(finalUrl, text);
                                    }
                                }).catch(function() {});
                            } catch (e) {}
                            return response;
                        });
                    };
                }

                var origOpen = XMLHttpRequest.prototype.open;
                var origSend = XMLHttpRequest.prototype.send;

                XMLHttpRequest.prototype.open = function(method, url) {
                    this.__interceptedUrl = url;
                    return origOpen.apply(this, arguments);
                };

                XMLHttpRequest.prototype.send = function() {
                    this.addEventListener('load', function() {
                        try {
                            var finalUrl = this.responseURL || this.__interceptedUrl;
                            if (!matchesFilter(finalUrl)) return;
                            var ct = this.getResponseHeader('content-type') || '';
                            var text = this.responseText;
                            if (isLikelyJson(ct, text)) {
                                notifyAndroid(finalUrl, text);
                            }
                        } catch (e) {}
                    });
                    return origSend.apply(this, arguments);
                };
            })();
        """.trimIndent()
    }
}
