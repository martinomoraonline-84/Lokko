package com.lokko.applock

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * Método principal de desbloqueo. Son los 3 niveles de seguridad que ofrece Lokko.
 */
enum class LockMethod(val label: String, val subtitle: String) {
    PIN("Clave de 6 números", "Teclado numérico del teléfono"),
    PATTERN("Patrón de dibujo", "Une al menos 4 puntos en una cuadrícula 3×3"),
    BIOMETRIC("Huella del teléfono", "Usa la huella registrada en el sistema")
}

/** Pregunta de seguridad ya guardada (solo se conserva el hash de la respuesta). */
data class SecurityQuestion(val question: String)

/** Resultado de clasificar una clave en cualquier puerta de Lokko. */
enum class PinAuthResult { MASTER, DECOY, INVALID }

/**
 * Dedo preferido para el desbloqueo. Android no expone el dedo concreto
 * por API pública: Lokko guarda la preferencia y se la recuerda al usuario,
 * pero BiometricPrompt acepta cualquiera de las huellas registradas.
 */
enum class DedicatedFinger(val id: String, val label: String) {
    PHONE("phone", "El mismo del móvil"),
    LEFT_THUMB("left_thumb", "Pulgar izquierdo"),
    LEFT_INDEX("left_index", "Índice izquierdo"),
    LEFT_MIDDLE("left_middle", "Corazón izquierdo"),
    LEFT_RING("left_ring", "Anular izquierdo"),
    LEFT_PINKY("left_pinky", "Meñique izquierdo"),
    RIGHT_THUMB("right_thumb", "Pulgar derecho"),
    RIGHT_INDEX("right_index", "Índice derecho"),
    RIGHT_MIDDLE("right_middle", "Corazón derecho"),
    RIGHT_RING("right_ring", "Anular derecho"),
    RIGHT_PINKY("right_pinky", "Meñique derecho");

    companion object {
        fun fromId(id: String): DedicatedFinger =
            entries.firstOrNull { it.id == id } ?: PHONE
    }
}

/** Chips de intereses del perfil (selección múltiple, listos para el primer acceso). */
object LokkoInterests {
    val ALL = listOf(
        "Privacidad", "Familia", "Trabajo", "Redes",
        "Banca", "Fotos", "Mensajes", "Juegos",
        "Citas", "Salud", "Estudios", "Viajes"
    )
}

/**
 * Bóveda cifrada de Lokko.
 *
 * Guarda con AES-256 (EncryptedSharedPreferences):
 *  - Clave de 6 números (hash SHA-256 con sal).
 *  - Patrón de dibujo (hash de la secuencia de puntos).
 *  - Huella: solo se guarda si está activada (la validación la hace el sistema).
 *  - 2 preguntas de seguridad personalizables.
 *  - Correo de recuperación verificado con un código de 6 dígitos.
 *  - Apps bloqueadas, camuflaje y modo noche.
 */
class SecurityVault(context: Context) {

    private val prefs: SharedPreferences = buildPrefs(context)

    private fun buildPrefs(context: Context): SharedPreferences {
        return try {
            val masterKey = MasterKey.Builder(context)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()
            EncryptedSharedPreferences.create(
                context,
                "lokko_secure_vault_v3",
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
        } catch (t: Throwable) {
            // Si el keystore del dispositivo falla, Lokko sigue funcionando con prefs privadas.
            context.getSharedPreferences("lokko_secure_vault_v3_fallback", Context.MODE_PRIVATE)
        }
    }

    // ---------------------------------------------------------------- hash
    private fun sha256(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-256")
            .digest(("lokko_salt::" + input.trim().lowercase()).toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    private fun randomDigits(length: Int): String {
        val rnd = SecureRandom()
        return (1..length).map { rnd.nextInt(10) }.joinToString("")
    }

    // -------------------------------------------------------- configuración
    var onboarded: Boolean
        get() = prefs.getBoolean(KEY_ONBOARDED, false)
        set(value) = prefs.edit().putBoolean(KEY_ONBOARDED, value).apply()

    fun isConfigured(): Boolean = onboarded && (hasPin() || hasPattern())

    // ---------------------------------------------------- método principal
    fun primaryMethod(): LockMethod = LockMethod.entries
        .firstOrNull { it.name == prefs.getString(KEY_PRIMARY_METHOD, null) }
        ?: LockMethod.PIN

    fun setPrimaryMethod(method: LockMethod) {
        prefs.edit().putString(KEY_PRIMARY_METHOD, method.name).apply()
    }

    // ------------------------------------------------------------- PIN 6
    fun hasPin(): Boolean = !prefs.getString(KEY_PIN_HASH, null).isNullOrBlank()

    fun savePin(pin: String) {
        require(pin.length == PIN_LENGTH) { "La clave debe tener $PIN_LENGTH números" }
        prefs.edit().putString(KEY_PIN_HASH, sha256(pin)).apply()
    }

    fun verifyPin(pin: String): Boolean =
        hasPin() && prefs.getString(KEY_PIN_HASH, "") == sha256(pin)

    // ----------------------------------------------------------- PATRÓN
    fun hasPattern(): Boolean = !prefs.getString(KEY_PATTERN_HASH, null).isNullOrBlank()

    /** [dots] es la secuencia de índices 0..8 de la cuadrícula 3×3. */
    fun savePattern(dots: List<Int>) {
        require(dots.size >= MIN_PATTERN_DOTS) { "El patrón necesita al menos $MIN_PATTERN_DOTS puntos" }
        prefs.edit().putString(KEY_PATTERN_HASH, sha256(patternKey(dots))).apply()
    }

    fun verifyPattern(dots: List<Int>): Boolean =
        hasPattern() && prefs.getString(KEY_PATTERN_HASH, "") == sha256(patternKey(dots))

    fun patternKey(dots: List<Int>): String = dots.joinToString("-")

    // ----------------------------------------------------------- HUELLA
    var biometricEnabled: Boolean
        get() = prefs.getBoolean(KEY_BIOMETRIC, false)
        set(value) = prefs.edit().putBoolean(KEY_BIOMETRIC, value).apply()

    /** Preferencia de dedo: "phone" (el mismo del móvil) o un dedo concreto. */
    fun getDedicatedFingerId(): String =
        prefs.getString(KEY_DEDICATED_FINGER_ID, DedicatedFinger.PHONE.id)
            ?: DedicatedFinger.PHONE.id

    fun setDedicatedFingerId(id: String) {
        val finger = DedicatedFinger.fromId(id)
        prefs.edit()
            .putString(KEY_DEDICATED_FINGER_ID, finger.id)
            .putBoolean(KEY_DEDICATED_FINGER, finger != DedicatedFinger.PHONE)
            .apply()
    }

    fun dedicatedFinger(): DedicatedFinger = DedicatedFinger.fromId(getDedicatedFingerId())

    /** Compat: true si el usuario eligió un dedo concreto (Android no lo verifica). */
    var dedicatedFingerMode: Boolean
        get() = dedicatedFinger() != DedicatedFinger.PHONE
        set(value) {
            if (!value) setDedicatedFingerId(DedicatedFinger.PHONE.id)
        }

    // ---------------------------------------------------- PERFIL (primer acceso)
    var nickname: String
        get() = prefs.getString(KEY_NICKNAME, "") ?: ""
        set(value) = prefs.edit().putString(KEY_NICKNAME, value.trim()).apply()

    fun getInterests(): Set<String> =
        prefs.getStringSet(KEY_INTERESTS, emptySet())?.toSet() ?: emptySet()

    fun setInterests(values: Set<String>) {
        prefs.edit().putStringSet(KEY_INTERESTS, values).apply()
    }

    // ------------------------------------------------ PREGUNTAS SEGURIDAD
    /** Exactamente 2 preguntas (elegidas de la lista o creadas por el usuario). */
    fun getQuestions(): List<SecurityQuestion> = (0 until QUESTIONS_COUNT).mapNotNull { i ->
        prefs.getString("sec_q_$i", null)?.takeIf { it.isNotBlank() }?.let { SecurityQuestion(it) }
    }

    fun saveQuestions(items: List<Pair<String, String>>) {
        require(items.size == QUESTIONS_COUNT) { "Lokko pide exactamente $QUESTIONS_COUNT preguntas" }
        prefs.edit().apply {
            items.forEachIndexed { i, (q, a) ->
                putString("sec_q_$i", q.trim())
                putString("sec_a_$i", sha256(a))
            }
        }.apply()
    }

    fun verifyAnswers(answers: List<String>): Boolean {
        val stored = (0 until QUESTIONS_COUNT).map { prefs.getString("sec_a_$it", "") ?: "" }
        if (stored.any { it.isBlank() }) return false
        if (answers.size != QUESTIONS_COUNT) return false
        return (0 until QUESTIONS_COUNT).all { i -> stored[i] == sha256(answers[i]) }
    }

    // ------------------------------------------------------------- CORREO
    fun getRecoveryEmail(): String = prefs.getString(KEY_EMAIL, "") ?: ""

    fun setRecoveryEmail(email: String) {
        prefs.edit().putString(KEY_EMAIL, email.trim().lowercase()).apply()
    }

    var emailVerified: Boolean
        get() = prefs.getBoolean(KEY_EMAIL_VERIFIED, false)
        set(value) = prefs.edit().putBoolean(KEY_EMAIL_VERIFIED, value).apply()

    /**
     * Genera un código de 6 dígitos para confirmar el correo.
     * Devuelve el código en claro para mostrarlo en la "vista previa del correo"
     * (modo local sin servidor). En producción se enviaría por [RecoveryMailer].
     */
    fun generateEmailCode(): String {
        val code = randomDigits(6)
        prefs.edit()
            .putString(KEY_EMAIL_CODE, sha256(code))
            .putLong(KEY_EMAIL_CODE_TS, System.currentTimeMillis())
            .apply()
        return code
    }

    fun verifyEmailCode(code: String): Boolean {
        val stored = prefs.getString(KEY_EMAIL_CODE, "") ?: return false
        val ts = prefs.getLong(KEY_EMAIL_CODE_TS, 0L)
        if (System.currentTimeMillis() - ts > EMAIL_CODE_TTL_MS) return false
        if (stored != sha256(code)) return false
        prefs.edit()
            .putBoolean(KEY_EMAIL_VERIFIED, true)
            .remove(KEY_EMAIL_CODE)
            .apply()
        return true
    }

    // -------------------------------------------------------------- APPS
    fun getLockedPackages(): Set<String> =
        prefs.getStringSet(KEY_LOCKED_PACKAGES, emptySet())?.toSet() ?: emptySet()

    fun togglePackageLock(pkg: String, lock: Boolean) {
        val current = getLockedPackages().toMutableSet()
        if (lock) current.add(pkg) else current.remove(pkg)
        prefs.edit().putStringSet(KEY_LOCKED_PACKAGES, current).apply()
    }

    // --------------------------------------------------------- CAMUFLAJE
    fun getDisguiseMode(): String =
        prefs.getString(KEY_DISGUISE, DisguiseMode.CROC.name) ?: DisguiseMode.CROC.name

    fun setDisguiseMode(mode: String) {
        prefs.edit().putString(KEY_DISGUISE, mode).apply()
    }

    // --------------------------------------------------------- MODO NOCHE
    var nightMode: Boolean
        get() = prefs.getBoolean(KEY_NIGHT, false)
        set(value) = prefs.edit().putBoolean(KEY_NIGHT, value).apply()

    // ------------------------------------------------- INTENTOS FALLIDOS
    /** Devuelve los segundos de bloqueo restantes, o 0 si puede volver a intentar. */
    fun registerFailure(): Int {
        val fails = prefs.getInt(KEY_FAILS, 0) + 1
        prefs.edit().putInt(KEY_FAILS, fails).apply()
        if (fails >= MAX_ATTEMPTS) {
            val until = System.currentTimeMillis() + LOCKOUT_MS
            prefs.edit().putInt(KEY_FAILS, 0).putLong(KEY_LOCKOUT_UNTIL, until).apply()
            return (LOCKOUT_MS / 1000).toInt()
        }
        return 0
    }

    fun lockoutRemainingSeconds(): Int {
        val until = prefs.getLong(KEY_LOCKOUT_UNTIL, 0L)
        val remaining = until - System.currentTimeMillis()
        return if (remaining > 0) (remaining / 1000).toInt() else 0
    }

    fun clearFailures() {
        prefs.edit().remove(KEY_FAILS).remove(KEY_LOCKOUT_UNTIL).apply()
    }

    // ===================== Modo Señuelo (PIN Fantasma) =====================
    // La sesión señuelo NO se persiste: vive solo en DecoySession (memoria).

    private fun sha256Salted(input: String, salt: String): String {
        val bytes = MessageDigest.getInstance("SHA-256")
            .digest((salt + input.trim().lowercase()).toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    private fun randomSalt(): String {
        val bytes = ByteArray(16)
        SecureRandom().nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }

    fun hasDecoyPin(): Boolean = prefs.contains(KEY_DECOY_PIN_HASH)

    fun isDecoyEnabled(): Boolean =
        prefs.getBoolean(KEY_DECOY_ENABLED, false) && hasDecoyPin()

    fun setDecoyEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_DECOY_ENABLED, enabled).apply()
    }

    fun setDecoyPin(pin: String) {
        val salt = randomSalt()
        prefs.edit()
            .putString(KEY_DECOY_PIN_HASH, sha256Salted(pin, salt))
            .putString(KEY_DECOY_PIN_SALT, salt)
            .apply()
    }

    fun verifyDecoyPin(pin: String): Boolean {
        if (!isDecoyEnabled()) return false
        val salt = prefs.getString(KEY_DECOY_PIN_SALT, null) ?: return false
        return prefs.getString(KEY_DECOY_PIN_HASH, "") == sha256Salted(pin, salt)
    }

    fun clearDecoyPin() {
        prefs.edit()
            .remove(KEY_DECOY_PIN_HASH)
            .remove(KEY_DECOY_PIN_SALT)
            .putBoolean(KEY_DECOY_ENABLED, false)
            .apply()
    }

    /**
     * Valida un candidato a PIN Señuelo (6 dígitos, como el maestro). Requiere
     * el PIN Maestro en claro para descartar que sean el mismo; el desbloqueo
     * se evalúa al llegar a 6 dígitos y clasifica maestro primero, así que con
     * longitudes iguales basta la comprobación de igualdad.
     * Devuelve mensaje de error o null si es válido.
     */
    /**
     * @param masterPinPlain si no es null, se comprueba contra el hash.
     *   En la bóveda maestra ya abierta se pasa null: la sesión vale como prueba.
     */
    fun validateDecoyPin(pin: String, masterPinPlain: String?): String? {
        if (masterPinPlain != null && !verifyPin(masterPinPlain)) {
            return "La clave maestra no es correcta"
        }
        if (pin.length != PIN_LENGTH || !pin.all { it.isDigit() }) {
            return "La clave fantasma debe tener $PIN_LENGTH dígitos numéricos"
        }
        if (pin == SECRET_DIAL_CODE) return "No puede coincidir con el código de marcación secreta"
        if (masterPinPlain != null && pin == masterPinPlain) {
            return "Debe ser distinta de la clave maestra"
        }
        if (masterPinPlain == null && verifyPin(pin)) {
            return "Debe ser distinta de la clave maestra"
        }
        return null
    }

    fun getDecoyLockedPackages(): Set<String> =
        prefs.getStringSet(KEY_DECOY_LOCKED_PACKAGES, emptySet())?.toSet() ?: emptySet()

    fun setDecoyLockedPackages(packages: Set<String>) {
        prefs.edit().putStringSet(KEY_DECOY_LOCKED_PACKAGES, packages).apply()
    }

    fun toggleDecoyPackageLock(pkg: String, lock: Boolean) {
        val current = getDecoyLockedPackages().toMutableSet()
        if (lock) current.add(pkg) else current.remove(pkg)
        setDecoyLockedPackages(current)
    }

    fun getDecoyScope(): String =
        prefs.getString(KEY_DECOY_SCOPE, DECOY_SCOPE_LOKKO_ONLY) ?: DECOY_SCOPE_LOKKO_ONLY

    fun setDecoyScope(scope: String) {
        prefs.edit().putString(KEY_DECOY_SCOPE, scope).apply()
    }

    fun getDecoyFakeStyle(): String =
        prefs.getString(KEY_DECOY_FAKE_STYLE, DECOY_FAKE_ERROR) ?: DECOY_FAKE_ERROR

    fun setDecoyFakeStyle(style: String) {
        prefs.edit().putString(KEY_DECOY_FAKE_STYLE, style).apply()
    }

    fun isDisableBiometricOnDecoy(): Boolean =
        prefs.getBoolean(KEY_DECOY_DISABLES_BIOMETRIC, false)

    fun setDisableBiometricOnDecoy(disable: Boolean) {
        prefs.edit().putBoolean(KEY_DECOY_DISABLES_BIOMETRIC, disable).apply()
    }

    fun setBiometricDecoyLockout(locked: Boolean) {
        prefs.edit().putBoolean(KEY_BIOMETRIC_DECOY_LOCKOUT, locked).apply()
    }

    /** Huella usable ahora mismo: activada y sin el bloqueo que deja una sesión señuelo. */
    fun isBiometricUsable(): Boolean =
        biometricEnabled && !prefs.getBoolean(KEY_BIOMETRIC_DECOY_LOCKOUT, false)

    /** Clasifica una clave tecleada: maestra, señuelo o inválida. Maestro manda. */
    fun classifyPin(pin: String): PinAuthResult = when {
        pin.length != PIN_LENGTH -> PinAuthResult.INVALID
        verifyPin(pin) -> PinAuthResult.MASTER
        verifyDecoyPin(pin) -> PinAuthResult.DECOY
        else -> PinAuthResult.INVALID
    }

    // ===================== Frecuencia de bloqueo (sesiones) =====================

    fun getLockMode(): String =
        prefs.getString(KEY_LOCK_MODE, LOCK_MODE_UNTIL_SCREEN_OFF) ?: LOCK_MODE_UNTIL_SCREEN_OFF

    fun setLockMode(mode: String) {
        prefs.edit().putString(KEY_LOCK_MODE, mode).apply()
    }

    fun getGraceMinutes(): Int = prefs.getInt(KEY_GRACE_MINUTES, 5)

    fun setGraceMinutes(minutes: Int) {
        val clamped = minutes.coerceIn(GRACE_MINUTES_MIN, GRACE_MINUTES_MAX)
        prefs.edit().putInt(KEY_GRACE_MINUTES, clamped).apply()
    }

    fun isUnlockAllApps(): Boolean = prefs.getBoolean(KEY_UNLOCK_ALL_APPS, false)

    fun setUnlockAllApps(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_UNLOCK_ALL_APPS, enabled).apply()
    }

    /** Respaldo cifrado de timestamps de sesión (no guarda estados sensibles). */
    fun saveSessionBackup(serialized: String) {
        prefs.edit().putString(KEY_SESSION_BACKUP, serialized).apply()
    }

    fun getSessionBackup(): String = prefs.getString(KEY_SESSION_BACKUP, "") ?: ""

    // ---------------------------------------------------------- RESET
    fun resetCredentialsOnly() {
        prefs.edit()
            .remove(KEY_PIN_HASH)
            .remove(KEY_PATTERN_HASH)
            .remove(KEY_PRIMARY_METHOD)
            .apply()
    }

    fun wipeEverything() {
        prefs.edit().clear().apply()
    }

    companion object {
        const val PIN_LENGTH = 6
        const val QUESTIONS_COUNT = 2
        const val MIN_PATTERN_DOTS = 4
        private const val MAX_ATTEMPTS = 5
        private const val LOCKOUT_MS = 30_000L
        private const val EMAIL_CODE_TTL_MS = 10 * 60 * 1000L

        // Modo Señuelo
        const val DECOY_SCOPE_LOKKO_ONLY = "lokko_only"
        const val DECOY_SCOPE_AND_APPS = "lokko_and_apps"
        const val DECOY_FAKE_ERROR = "error"
        const val DECOY_FAKE_BLANK = "blank"
        private const val SECRET_DIAL_CODE = "1234"

        // Frecuencia de bloqueo
        const val LOCK_MODE_IMMEDIATE = "immediate"
        const val LOCK_MODE_UNTIL_APP_CLOSED = "until_app_closed"
        const val LOCK_MODE_UNTIL_SCREEN_OFF = "until_screen_off"
        const val LOCK_MODE_GRACE_TIME = "grace_time"
        val GRACE_OPTIONS_MINUTES = listOf(1, 5, 15, 30)
        const val GRACE_MINUTES_MIN = 1
        const val GRACE_MINUTES_MAX = 60

        private const val KEY_ONBOARDED = "onboarded"
        private const val KEY_PRIMARY_METHOD = "primary_method"
        private const val KEY_PIN_HASH = "pin_hash"
        private const val KEY_PATTERN_HASH = "pattern_hash"
        private const val KEY_BIOMETRIC = "biometric_enabled"
        private const val KEY_DEDICATED_FINGER = "dedicated_finger_mode"
        private const val KEY_DEDICATED_FINGER_ID = "dedicated_finger_id"
        private const val KEY_NICKNAME = "profile_nickname"
        private const val KEY_INTERESTS = "profile_interests"
        private const val KEY_EMAIL = "recovery_email"
        private const val KEY_EMAIL_VERIFIED = "recovery_email_verified"
        private const val KEY_EMAIL_CODE = "recovery_email_code"
        private const val KEY_EMAIL_CODE_TS = "recovery_email_code_ts"
        private const val KEY_LOCKED_PACKAGES = "locked_packages"
        private const val KEY_DISGUISE = "disguise_mode"
        private const val KEY_NIGHT = "night_mode"
        private const val KEY_FAILS = "failed_attempts"
        private const val KEY_LOCKOUT_UNTIL = "lockout_until"
        private const val KEY_DECOY_PIN_HASH = "decoy_pin_hash"
        private const val KEY_DECOY_PIN_SALT = "decoy_pin_salt"
        private const val KEY_DECOY_ENABLED = "decoy_enabled"
        private const val KEY_DECOY_LOCKED_PACKAGES = "decoy_locked_packages"
        private const val KEY_DECOY_SCOPE = "decoy_scope"
        private const val KEY_DECOY_FAKE_STYLE = "decoy_fake_style"
        private const val KEY_DECOY_DISABLES_BIOMETRIC = "decoy_disables_biometric"
        private const val KEY_BIOMETRIC_DECOY_LOCKOUT = "biometric_decoy_lockout"
        private const val KEY_LOCK_MODE = "lock_mode"
        private const val KEY_GRACE_MINUTES = "grace_minutes"
        private const val KEY_UNLOCK_ALL_APPS = "unlock_all_apps"
        private const val KEY_SESSION_BACKUP = "session_timestamps_backup"

        /** Preguntas sugeridas que el usuario puede elegir o reemplazar por las suyas. */
        val SUGGESTED_QUESTIONS = listOf(
            "¿Cómo se llamaba tu primera mascota?",
            "¿En qué ciudad naciste?",
            "¿Cuál es el nombre de tu mejor amigo/a de la infancia?",
            "¿Cuál fue tu primer coche o bicicleta?",
            "¿Cuál es tu comida favorita de la infancia?",
            "¿Cómo se llamaba tu primer colegio?",
            "¿Cuál es el nombre de tu película favorita?",
            "¿En qué calle vivías de niño/a?"
        )
    }
}
