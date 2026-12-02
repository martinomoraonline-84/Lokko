package com.lokko.applock

/**
 * Configuración del servicio de correo.
 *
 * Lokko NO puede enviar correo por sí solo (Android no tiene SMTP). El correo real lo manda
 * un pequeño backend (Firebase Cloud Functions, Cloudflare Worker, etc.).
 *
 * ┌──────────────────────────────────────────────────────────────────────────┐
 * │ 1. Despliega el backend de la guía: docs/FIREBASE_EMAIL_SETUP.md        │
 * │ 2. Pega aquí la URL que te devuelve el despliegue                       │
 * │ 3. Recompila el APK                                                     │
 * └──────────────────────────────────────────────────────────────────────────┘
 *
 * Si [BASE_URL] está vacío, Lokko funciona en MODO LOCAL de pruebas: genera el código
 * y lo muestra en pantalla (no envía nada). Sirve para probar la app, NO como
 * verificación real.
 */
object MailerConfig {

    /**
     * URL base del backend, sin barra final.
     * Ejemplos:
     *  - Firebase Functions: "https://us-central1-lokko-12345.cloudfunctions.net"
     *  - Cloudflare Worker:  "https://lokko-mail.tu-cuenta.workers.dev"
     */
    const val BASE_URL = ""

    /** Clave opcional para que tu backend solo acepte peticiones de tu app. */
    const val API_KEY = ""

    fun isConfigured(): Boolean = BASE_URL.isNotBlank()
}
