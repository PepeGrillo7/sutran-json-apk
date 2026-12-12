package com.sutran.jsoninterceptor

import android.annotation.SuppressLint
import android.content.Context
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
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private lateinit var etUrl: EditText
    private lateinit var btnLoad: Button
    private lateinit var btnSettings: Button
    private lateinit var panelSettings: LinearLayout
    private lateinit var cbAutoSend: CheckBox
    private lateinit var etUrlFilter: EditText
    private lateinit var etTelegramToken: EditText
    private lateinit var etTelegramChatId: EditText
    private lateinit var etWebhookUrl: EditText
    private lateinit var btnSaveSettings: Button
    private lateinit var tvStatus: TextView
    private lateinit var btnSendLast: Button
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
        cbAutoSend = findViewById(R.id.cbAutoSend)
        etUrlFilter = findViewById(R.id.etUrlFilter)
        etTelegramToken = findViewById(R.id.etTelegramToken)
        etTelegramChatId = findViewById(R.id.etTelegramChatId)
        etWebhookUrl = findViewById(R.id.etWebhookUrl)
        btnSaveSettings = findViewById(R.id.btnSaveSettings)
        tvStatus = findViewById(R.id.tvStatus)
        btnSendLast = findViewById(R.id.btnSendLast)
        btnClear = findViewById(R.id.btnClear)
        webView = findViewById(R.id.webView)
        tvLog = findViewById(R.id.tvLog)
    }

    private fun loadSavedSettings() {
        etUrl.setText(prefs.getString("url", DEFAULT_URL))
        cbAutoSend.isChecked = prefs.getBoolean("auto_send", true)
        etUrlFilter.setText(prefs.getString("url_filter", DEFAULT_URL_FILTER))
        etTelegramToken.setText(prefs.getString("tg_token", ""))
        etTelegramChatId.setText(prefs.getString("tg_chat_id", ""))
        etWebhookUrl.setText(prefs.getString("webhook_url", ""))
    }

    private fun saveSettings() {
        prefs.edit()
            .putString("url", etUrl.text.toString().trim())
            .putBoolean("auto_send", cbAutoSend.isChecked)
            .putString("url_filter", etUrlFilter.text.toString().trim())
            .putString("tg_token", etTelegramToken.text.toString().trim())
            .putString("tg_chat_id", etTelegramChatId.text.toString().trim())
            .putString("webhook_url", etWebhookUrl.text.toString().trim())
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

        btnSendLast.setOnClickListener {
            val url = lastUrl
            val body = lastJson
            if (url != null && body != null) {
                dispatchJson(url, body)
            } else {
                Toast.makeText(this, "Aún no hay JSON capturado", Toast.LENGTH_SHORT).show()
            }
        }

        btnClear.setOnClickListener {
            capturedCount = 0
            lastUrl = null
            lastJson = null
            tvStatus.text = "JSON capturados: 0"
            tvLog.text = "Registro limpiado. Esperando respuestas JSON..."
        }
    }

    private fun dispatchJson(sourceUrl: String, jsonBody: String) {
        val tgToken = prefs.getString("tg_token", "")?.trim().orEmpty()
        val tgChatId = prefs.getString("tg_chat_id", "")?.trim().orEmpty()
        val webhookUrl = prefs.getString("webhook_url", "")?.trim().orEmpty()

        if (tgToken.isNotEmpty() && tgChatId.isNotEmpty()) {
            JsonSender.sendToTelegram(tgToken, tgChatId, sourceUrl, jsonBody) { _, msg ->
                runOnUiThread { appendLog("-> $msg") }
            }
        }

        if (webhookUrl.isNotEmpty()) {
            JsonSender.sendToWebhook(webhookUrl, sourceUrl, jsonBody) { _, msg ->
                runOnUiThread { appendLog("-> $msg") }
            }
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
        tvLog.text = updated.take(15000)
    }

    inner class AndroidBridge {
        @JavascriptInterface
        fun onJsonCaptured(url: String, body: String) {
            runOnUiThread {
                capturedCount++
                lastUrl = url
                lastJson = body
                tvStatus.text = "JSON capturados: $capturedCount"
                val preview = body.replace("\n", " ").take(280)
                appendLog("CAPTURA #$capturedCount\nURL: $url\nJSON (${body.length} bytes): $preview...")

                if (cbAutoSend.isChecked) {
                    dispatchJson(url, body)
                }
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

                // Interceptar fetch() — ignora URLs fuera del filtro antes de leer el body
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

                // Interceptar XMLHttpRequest — ignora URLs fuera del filtro antes de leer responseText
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
