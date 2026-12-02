package com.lokko.applock

import android.util.Log
import com.google.firebase.remoteconfig.FirebaseRemoteConfig
import com.google.firebase.remoteconfig.FirebaseRemoteConfigSettings

/** Promoción leída de Firebase Remote Config. */
data class Promo(
    val active: Boolean,
    val text: String
)

/**
 * Firebase Remote Config.
 *
 * Parámetros que hay que crear en la consola:
 *   - promo_activa  → Boolean  (true muestra el banner)
 *   - promo_texto   → String   (texto del banner)
 */
object PromoConfig {

    private const val TAG = "LokkoPromo"

    const val KEY_ACTIVE = "promo_activa"
    const val KEY_TEXT = "promo_texto"

    private const val DEFAULT_ACTIVE = false
    private const val DEFAULT_TEXT = ""
    private const val DEFAULT_PROMO = "Sin promociones por ahora"

    @Volatile
    var cached: Promo? = null
        private set

    /**
     * Descarga los valores desde Remote Config.
     * Nunca lanza excepción: si algo falla devuelve la promo desactivada.
     */
    suspend fun fetch(): Promo {
        return try {
            val remoteConfig = FirebaseRemoteConfig.getInstance()

            remoteConfig.setConfigSettingsAsync(
                FirebaseRemoteConfigSettings.Builder()
                    // 0 = sin caché, para ver los cambios de la consola al instante.
                    // En producción pon 3600 (1 hora).
                    .setMinimumFetchIntervalInSeconds(0)
                    .build()
            ).awaitTask()

            remoteConfig.setDefaultsAsync(
                mapOf(
                    KEY_ACTIVE to DEFAULT_ACTIVE,
                    KEY_TEXT to DEFAULT_TEXT
                )
            ).awaitTask()

            remoteConfig.fetchAndActivate().awaitTask()

            val promo = Promo(
                active = remoteConfig.getBoolean(KEY_ACTIVE),
                text = remoteConfig.getString(KEY_TEXT).ifBlank { DEFAULT_PROMO }
            )
            cached = promo
            Log.i(TAG, "promo_activa=${promo.active} · promo_texto=${promo.text}")
            promo
        } catch (e: Exception) {
            Log.w(TAG, "Remote Config no disponible", e)
            cached ?: Promo(active = false, text = DEFAULT_PROMO)
        }
    }
}
