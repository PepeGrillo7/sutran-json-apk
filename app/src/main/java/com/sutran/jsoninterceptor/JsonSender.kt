package com.sutran.jsoninterceptor

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.Properties
import java.util.concurrent.Executors
import javax.activation.DataHandler
import javax.mail.Authenticator
import javax.mail.Message
import javax.mail.PasswordAuthentication
import javax.mail.Session
import javax.mail.Transport
import javax.mail.internet.InternetAddress
import javax.mail.internet.MimeBodyPart
import javax.mail.internet.MimeMessage
import javax.mail.internet.MimeMultipart
import javax.mail.util.ByteArrayDataSource

object JsonSender {
    private val executor = Executors.newSingleThreadExecutor()

    fun sendByEmail(
        fromEmail: String,
        appPassword: String,
        toEmail: String,
        sourceUrl: String,
        jsonBody: String,
        onResult: (Boolean, String) -> Unit
    ) {
        executor.execute {
            try {
                val props = Properties().apply {
                    put("mail.smtp.auth", "true")
                    put("mail.smtp.starttls.enable", "true")
                    put("mail.smtp.host", "smtp.gmail.com")
                    put("mail.smtp.port", "587")
                    put("mail.smtp.connectiontimeout", "15000")
                    put("mail.smtp.timeout", "15000")
                }

                val session = Session.getInstance(props, object : Authenticator() {
                    override fun getPasswordAuthentication(): PasswordAuthentication {
                        return PasswordAuthentication(fromEmail, appPassword)
                    }
                })

                val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
                val fileName = "sutran_alerts_$timestamp.json"
                val target = toEmail.ifBlank { fromEmail }

                val message = MimeMessage(session).apply {
                    setFrom(InternetAddress(fromEmail))
                    setRecipients(Message.RecipientType.TO, InternetAddress.parse(target))
                    subject = "Sutran JSON capturado ($timestamp)"
                }

                val textPart = MimeBodyPart().apply {
                    setText(
                        "JSON interceptado automáticamente.\n\n" +
                            "URL: $sourceUrl\n" +
                            "Tamaño: ${jsonBody.length} bytes\n" +
                            "Archivo adjunto: $fileName"
                    )
                }

                val attachmentPart = MimeBodyPart().apply {
                    val dataSource = ByteArrayDataSource(
                        jsonBody.toByteArray(Charsets.UTF_8),
                        "application/json"
                    )
                    dataHandler = DataHandler(dataSource)
                    this.fileName = fileName
                }

                val multipart = MimeMultipart().apply {
                    addBodyPart(textPart)
                    addBodyPart(attachmentPart)
                }

                message.setContent(multipart)
                Transport.send(message)
                onResult(true, "Correo enviado a $target ($fileName)")
            } catch (e: Exception) {
                onResult(false, "Error al enviar correo: ${e.message}")
            }
        }
    }
}
