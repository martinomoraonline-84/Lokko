package com.lokko.applock

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

/**
 * Envoltorio de la huella del teléfono (BiometricPrompt + Keystore dedicado).
 * No guarda la huella: Android valida el sensor y Lokko solo recibe el "sí/no".
 */
class BiometricHelper(private val activity: FragmentActivity) {

    private val keyName = "lokko_dedicated_biometric_key"

    companion object {
        /** ¿El teléfono tiene sensor y al menos una huella registrada? */
        fun isAvailable(context: android.content.Context): Boolean {
            val manager = BiometricManager.from(context)
            val authenticators =
                BiometricManager.Authenticators.BIOMETRIC_STRONG or
                    BiometricManager.Authenticators.BIOMETRIC_WEAK
            return manager.canAuthenticate(authenticators) == BiometricManager.BIOMETRIC_SUCCESS
        }

        fun statusLabel(context: android.content.Context): String =
            when (BiometricManager.from(context).canAuthenticate(
                BiometricManager.Authenticators.BIOMETRIC_STRONG or
                    BiometricManager.Authenticators.BIOMETRIC_WEAK
            )) {
                BiometricManager.BIOMETRIC_SUCCESS -> "Huella lista"
                BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> "Sin huellas registradas"
                BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE -> "Este teléfono no tiene sensor"
                BiometricManager.BIOMETRIC_ERROR_HW_UNAVAILABLE -> "Sensor no disponible ahora"
                else -> "Huella no disponible"
            }
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (keyStore.getKey(keyName, null) as? SecretKey)?.let { return it }

        val keyGen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        val spec = KeyGenParameterSpec.Builder(
            keyName,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_CBC)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_PKCS7)
            .setUserAuthenticationRequired(true)
            .setInvalidatedByBiometricEnrollment(true)
            .build()
        keyGen.init(spec)
        return keyGen.generateKey()
    }

    fun authenticate(
        title: String = "Lokko · Bóveda protegida",
        subtitle: String = "Confirma tu huella para desbloquear",
        onSuccess: () -> Unit,
        onError: (String) -> Unit,
        onFallback: (() -> Unit)? = null
    ) {
        if (!isAvailable(activity)) {
            onError("La huella no está disponible en este teléfono")
            return
        }

        val executor = ContextCompat.getMainExecutor(activity)
        val prompt = BiometricPrompt(activity, executor, object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                super.onAuthenticationSucceeded(result)
                onSuccess()
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                super.onAuthenticationError(errorCode, errString)
                onError(errString.toString())
            }

            override fun onAuthenticationFailed() {
                super.onAuthenticationFailed()
                onError("Huella no reconocida")
            }
        })

        val builder = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG)
            // Android no identifica el dedo concreto: cualquier huella enrolada vale.

        if (onFallback != null) {
            builder.setNegativeButtonText("Usar clave")
        } else {
            builder.setNegativeButtonText("Cancelar")
        }

        val promptInfo = builder.build()

        try {
            val cipher = Cipher.getInstance(
                "${KeyProperties.KEY_ALGORITHM_AES}/${KeyProperties.BLOCK_MODE_CBC}/${KeyProperties.ENCRYPTION_PADDING_PKCS7}"
            )
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
            prompt.authenticate(promptInfo, BiometricPrompt.CryptoObject(cipher))
        } catch (t: Throwable) {
            // Algunos fabricantes rechazan claves con autenticación obligatoria: se usa el prompt simple.
            prompt.authenticate(promptInfo)
        }
    }
}
