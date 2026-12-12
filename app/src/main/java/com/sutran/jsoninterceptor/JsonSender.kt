package com.sutran.jsoninterceptor

import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONObject
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object JsonSender {
    private val client = OkHttpClient()
    private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()

    fun sendToTelegram(
        botToken: String,
        chatId: String,
        sourceUrl: String,
        jsonBody: String,
        onResult: (Boolean, String) -> Unit
    ) {
        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val fileName = "captura_$timestamp.json"
        val caption = "JSON interceptado\nURL: $sourceUrl\nTamaño: ${jsonBody.length} bytes"

        val requestBody = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("chat_id", chatId)
            .addFormDataPart("caption", caption.take(1000))
            .addFormDataPart(
                "document",
                fileName,
                jsonBody.toByteArray(Charsets.UTF_8).toRequestBody(JSON_MEDIA)
            )
            .build()

        val request = Request.Builder()
            .url("https://api.telegram.org/bot$botToken/sendDocument")
            .post(requestBody)
            .build()

        client.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                onResult(false, "Telegram error: ${e.message}")
            }

            override fun onResponse(call: Call, response: Response) {
                response.use {
                    if (it.isSuccessful) {
                        onResult(true, "Enviado a Telegram ($fileName)")
                    } else {
                        onResult(false, "Telegram HTTP ${it.code}")
                    }
                }
            }
        })
    }

    fun sendToWebhook(
        webhookUrl: String,
        sourceUrl: String,
        jsonBody: String,
        onResult: (Boolean, String) -> Unit
    ) {
        val envelope = JSONObject().apply {
            put("sourceUrl", sourceUrl)
            put("capturedAt", System.currentTimeMillis())
            put("rawJson", jsonBody)
        }

        val request = Request.Builder()
            .url(webhookUrl)
            .post(envelope.toString().toRequestBody(JSON_MEDIA))
            .build()

        client.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                onResult(false, "Webhook error: ${e.message}")
            }

            override fun onResponse(call: Call, response: Response) {
                response.use {
                    if (it.isSuccessful) {
                        onResult(true, "Enviado a Webhook (HTTP ${it.code})")
                    } else {
                        onResult(false, "Webhook HTTP ${it.code}")
                    }
                }
            }
        })
    }
}
