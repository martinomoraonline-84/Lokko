package com.lokko.applock

import android.content.Context
import android.content.Intent
import android.net.Uri

/**
 * Servicio de códigos de confirmación del correo.
 *
 * Dos modos:
 *
 *  - **REAL (recomendado)**: si [MailerConfig.BASE_URL] tiene una URL, el código lo genera
 *    el servidor y se envía por correo. La app nunca ve el código → verificación de verdad.
 *
 *  - **LOCAL (pruebas)**: sin URL, el código se genera en el dispositivo y se muestra en
 *    pantalla. Sirve para probar la app, pero NO es una verificación real.
 */
object RecoveryMailer {

    @Volatile
    var lastGeneratedCode: String = ""
        private set

    /** ¿Hay backend de correo configurado? */
    fun isBackendConfigured(): Boolean = MailerConfig.isConfigured()

    // ------------------------------------------------------------------ REAL
    /** Pide al servidor que envíe el código al correo. */
    suspend fun sendCode(email: String): MailResult {
        if (!isBackendConfigured()) {
            return MailResult(false, "No hay servidor de correo configurado")
        }
        return MailGateway.sendCode(email)
    }

    /** Comprueba el código contra el servidor. */
    suspend fun verifyCode(email: String, code: String): MailResult {
        if (!isBackendConfigured()) {
            return MailResult(false, "No hay servidor de correo configurado")
        }
        return MailGateway.verifyCode(email, code)
    }

    // ------------------------------------------------------ LOCAL (pruebas)
    /** Registra el código para mostrarlo en la vista previa del correo (modo local). */
    fun showLocalDelivery(email: String, code: String) {
        lastGeneratedCode = code
    }

    // ------------------------------------------------------------- utilidades
    /** Prepara un correo con el código (por si el usuario quiere reenviarlo). */
    fun mailtoIntent(email: String, code: String): Intent {
        val subject = Uri.encode("Lokko · confirma tu correo")
        val body = Uri.encode(
            "Tu código de confirmación de Lokko es: $code\n\nCaduca en 10 minutos."
        )
        return Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:")).apply {
            putExtra(Intent.EXTRA_EMAIL, arrayOf(email))
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, body)
        }
    }

    fun tryOpenMailApp(context: Context, email: String, code: String): Boolean =
        runCatching { context.startActivity(mailtoIntent(email, code)) }.isSuccess
}
