package com.lokko.applock

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.net.HttpURLConnection
import java.net.URL

/** Resultado de una llamada al servicio de correo. */
data class MailResult(val ok: Boolean, val message: String? = null)

/**
 * Cliente HTTPS del backend de correo. No necesita el SDK de Firebase:
 * hace POST JSON a dos endpoints:
 *
 *   POST {BASE_URL}/sendCode    { "email": "..." }              -> { "ok": true }
 *   POST {BASE_URL}/verifyCode  { "email": "...", "code": "..." } -> { "ok": true }
 *
 * El código lo genera el SERVIDOR y se guarda hasheado en Firestore con caducidad.
 * La app nunca lo ve, así que la verificación sí es real.
 */
object MailGateway {

    suspend fun sendCode(email: String): MailResult =
        post("/sendCode", JSONObject().put("email", email.trim().lowercase()))

    suspend fun verifyCode(email: String, code: String): MailResult =
        post(
            "/verifyCode",
            JSONObject()
                .put("email", email.trim().lowercase())
                .put("code", code.trim())
        )

    private suspend fun post(path: String, body: JSONObject): MailResult = withContext(Dispatchers.IO) {
        var connection: HttpURLConnection? = null
        try {
            val base = MailerConfig.BASE_URL.trimEnd('/')
            val url = URL(base + path)
            connection = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 15_000
                readTimeout = 15_000
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                setRequestProperty("Accept", "application/json")
                if (MailerConfig.API_KEY.isNotBlank()) {
                    setRequestProperty("x-api-key", MailerConfig.API_KEY)
                }
            }

            connection.outputStream.use { out ->
                out.write(body.toString().toByteArray(Charsets.UTF_8))
            }

            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val raw = stream?.bufferedReader()?.use(BufferedReader::readText).orEmpty()
            val json = runCatching { JSONObject(raw) }.getOrNull()

            if (status in 200..299) {
                val ok = json?.optBoolean("ok", true) ?: true
                MailResult(ok, json?.optString("message")?.takeIf { it.isNotBlank() })
            } else {
                val serverMessage = json?.optString("error")?.takeIf { it.isNotBlank() }
                MailResult(false, serverMessage ?: "El servidor de correo respondió $status")
            }
        } catch (e: Exception) {
            MailResult(false, "No se pudo conectar con el servidor de correo. Revisa tu conexión.")
        } finally {
            connection?.disconnect()
        }
    }
}

/** Validación y detección de erratas frecuentes en el correo. */
object EmailUtils {

    private val EMAIL_REGEX = Regex("^[A-Za-z0-9._%+\\-]+@[A-Za-z0-9.\\-]+\\.[A-Za-z]{2,}$")

    fun isValid(email: String): Boolean = EMAIL_REGEX.matches(email.trim())

    /**
     * Detecta erratas típicas (por ejemplo "gmail.comm") y devuelve una sugerencia.
     * Con un correo mal escrito el código nunca llegaría.
     */
    fun typoSuggestion(email: String): String? {
        val value = email.trim()
        if (!isValid(value)) return null
        val user = value.substringBefore("@")
        val domain = value.substringAfter("@").lowercase()

        val fixedDomain = when {
            domain.endsWith(".comm") -> domain.dropLast(1)
            domain.endsWith(".con") || domain.endsWith(".cpm") || domain.endsWith(".coom") -> domain.dropLast(1) + "m"
            domain == "gmail.co" || domain == "gmail.cm" || domain == "gmail.om" -> "gmail.com"
            domain == "hotmail.co" || domain == "homail.com" -> "hotmail.com"
            domain.startsWith("gmial") -> domain.replaceFirst("gmial", "gmail")
            domain.startsWith("gmal") -> domain.replaceFirst("gmal", "gmail")
            domain.startsWith("hotmial") -> domain.replaceFirst("hotmial", "hotmail")
            domain.startsWith("outlok") -> domain.replaceFirst("outlok", "outlook")
            domain.startsWith("yaho") -> "yahoo.com"
            domain.startsWith("protonmial") -> "protonmail.com"
            else -> null
        }

        return if (fixedDomain != null && fixedDomain != domain) "$user@$fixedDomain" else null
    }

    /** Texto de ayuda para mostrar bajo el campo. */
    fun friendlyError(email: String): String = when {
        email.isBlank() -> "Escribe tu correo de recuperación."
        !isValid(email) -> "El correo no tiene un formato válido (ejemplo@dominio.com)."
        else -> typoSuggestion(email)?.let { "¿Quisiste escribir $it? Así no llegará el código." }
            ?: "Revisa que el correo esté bien escrito."
    }
}
