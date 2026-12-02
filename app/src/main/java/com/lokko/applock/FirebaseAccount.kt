package com.lokko.applock

import android.content.Context
import android.util.Log
import com.google.android.gms.tasks.Task
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Datos de la cuenta para pintarlos en la interfaz. */
data class AccountInfo(
    val uid: String,
    val email: String,
    val isAnonymous: Boolean
)

data class AccountProfile(
    val nickname: String = "",
    val interests: Set<String> = emptySet()
)

/**
 * Registro e inicio de sesión con Firebase Auth (Email/Contraseña + Anónimo)
 * y guardado del perfil en Firestore: `users/{uid}` con UID y fecha de registro.
 */
object FirebaseAccount {

    private const val TAG = "LokkoFirebase"
    private const val COLLECTION_USERS = "users"

    fun isAvailable(context: Context): Boolean =
        runCatching { FirebaseApp.getApps(context).isNotEmpty() }.getOrDefault(false)

    private fun auth(): FirebaseAuth = FirebaseAuth.getInstance()
    private fun db(): FirebaseFirestore = FirebaseFirestore.getInstance()

    fun currentUser(): FirebaseUser? = runCatching { auth().currentUser }.getOrNull()

    fun currentAccount(): AccountInfo? {
        val user = currentUser() ?: return null
        return AccountInfo(
            uid = user.uid,
            email = user.email?.trim()?.lowercase().orEmpty(),
            isAnonymous = user.isAnonymous
        )
    }

    fun normalizeEmail(email: String): String = email.trim().lowercase()

    // ------------------------------------------------------------ Auth
    suspend fun signInAnonymously(): Result<FirebaseUser> = runCatching {
        val result = auth().signInAnonymously().awaitTask()
        val user = result.user ?: error("No se pudo crear el usuario anónimo")
        saveUser(user, provider = "anonymous")
        user
    }

    suspend fun registerWithEmail(email: String, password: String): Result<FirebaseUser> = runCatching {
        val normalized = normalizeEmail(email)
        Log.i(TAG, "registerWithEmail email='$normalized'")
        val result = auth().createUserWithEmailAndPassword(normalized, password).awaitTask()
        val user = result.user ?: error("No se pudo crear la cuenta")
        saveUser(user, provider = "password")
        user
    }

    suspend fun signInWithEmail(email: String, password: String): Result<FirebaseUser> = runCatching {
        val normalized = normalizeEmail(email)
        Log.i(TAG, "signInWithEmail email='$normalized'")
        val result = auth().signInWithEmailAndPassword(normalized, password).awaitTask()
        val user = result.user ?: error("No se pudo iniciar sesión")
        saveUser(user, provider = "password")
        user
    }

    /** Cambia el ID token de Google por una sesión de Firebase. */
    suspend fun signInWithGoogleIdToken(idToken: String): FirebaseUser {
        val credential = com.google.firebase.auth.GoogleAuthProvider.getCredential(idToken, null)
        val result = auth().signInWithCredential(credential).awaitTask()
        val user = result.user ?: error("No se pudo iniciar sesión con Google")
        saveUser(user, provider = "google")
        return user
    }

    /**
     * Envía el correo de restablecimiento de contraseña (plantilla Firebase).
     * Sin ActionCodeSettings: igual que «enviar correo» en la consola.
     * handleCodeInApp=true sin Dynamic Links hace que Firebase rechace el envío.
     */
    suspend fun sendPasswordReset(email: String): Result<Unit> = runCatching {
        val normalized = normalizeEmail(email)
        val apps = runCatching { FirebaseApp.getInstance().options.applicationId }.getOrNull()
        Log.i(
            TAG,
            "sendPasswordReset START email='$normalized' len=${normalized.length} " +
                "appId=$apps currentUser=${currentUser()?.email}"
        )
        auth().sendPasswordResetEmail(normalized).awaitDone()
        Log.i(TAG, "sendPasswordReset OK email='$normalized'")
        Unit
    }.onFailure {
        Log.e(TAG, "sendPasswordReset FAIL email='${normalizeEmail(email)}'", it)
    }

    /** Envía el correo de VERIFICACIÓN de la cuenta actual. Correo REAL de Firebase. */
    suspend fun sendEmailVerification(): Result<Unit> = runCatching {
        val user = auth().currentUser ?: error("No hay sesión iniciada")
        val email = user.email?.trim().orEmpty()
        Log.i(
            TAG,
            "sendEmailVerification START uid=${user.uid} email='$email' " +
                "verified=${user.isEmailVerified} anonymous=${user.isAnonymous} provider=${user.providerId}"
        )
        if (email.isBlank()) error("Esta cuenta no tiene correo (invitado o Google sin email)")
        if (user.isEmailVerified) {
            Log.i(TAG, "sendEmailVerification SKIP already verified email='$email'")
            return@runCatching Unit
        }
        user.sendEmailVerification().awaitDone()
        Log.i(TAG, "sendEmailVerification OK email='$email'")
        Unit
    }.onFailure {
        Log.e(TAG, "sendEmailVerification FAIL", it)
    }

    /** Recarga la sesión y devuelve si el correo ya está verificado. */
    suspend fun reloadAndIsVerified(): Boolean = runCatching {
        val user = auth().currentUser ?: return false
        user.reload().awaitDone()
        val verified = auth().currentUser?.isEmailVerified ?: false
        Log.i(TAG, "reloadAndIsVerified=$verified email='${auth().currentUser?.email}'")
        verified
    }.getOrDefault(false)

    fun isEmailVerified(): Boolean = auth().currentUser?.isEmailVerified ?: false

    fun signOut() {
        runCatching { auth().signOut() }
    }

    // -------------------------------------------------------- Firestore
    /**
     * Crea o actualiza `users/{uid}` con:
     *  - uid
     *  - email
     *  - provider ("password" | "anonymous")
     *  - createdAt  (solo la primera vez → fecha de registro)
     *  - lastLoginAt (se actualiza en cada acceso)
     */
    suspend fun saveUser(user: FirebaseUser, provider: String) {
        runCatching {
            val doc = db().collection(COLLECTION_USERS).document(user.uid)
            val snapshot = doc.get().awaitTask()

            val data = mutableMapOf<String, Any>(
                "uid" to user.uid,
                "email" to (user.email ?: ""),
                "provider" to provider,
                "isAnonymous" to user.isAnonymous,
                "lastLoginAt" to FieldValue.serverTimestamp()
            )
            if (!snapshot.exists()) {
                data["createdAt"] = FieldValue.serverTimestamp()
            }
            doc.set(data, SetOptions.merge()).awaitDone()
            Log.i(TAG, "Perfil guardado en users/${user.uid}")
        }.onFailure {
            Log.w(TAG, "No se pudo guardar el perfil en Firestore", it)
        }
    }

    suspend fun saveProfile(nickname: String, interests: Set<String>) {
        val user = currentUser() ?: return
        runCatching {
            val data = mapOf(
                "nickname" to nickname.trim(),
                "interests" to interests.toList(),
                "profileUpdatedAt" to FieldValue.serverTimestamp()
            )
            db().collection(COLLECTION_USERS).document(user.uid)
                .set(data, SetOptions.merge())
                .awaitDone()
            Log.i(TAG, "saveProfile uid=${user.uid} nicknameLen=${nickname.trim().length} interests=${interests.size}")
        }.onFailure {
            Log.w(TAG, "No se pudo guardar nickname/intereses", it)
        }
    }

    suspend fun fetchProfile(uid: String): AccountProfile? = runCatching {
        val snapshot = db().collection(COLLECTION_USERS).document(uid).get().awaitTask()
        if (!snapshot.exists()) return@runCatching null
        val nickname = snapshot.getString("nickname").orEmpty()
        @Suppress("UNCHECKED_CAST")
        val interests = (snapshot.get("interests") as? List<*>)
            ?.mapNotNull { it as? String }
            ?.toSet()
            ?: emptySet()
        AccountProfile(nickname = nickname, interests = interests)
    }.getOrNull()

    /** Lee `createdAt` (fecha de registro) del documento users/{uid}. */
    suspend fun fetchCreatedAt(uid: String): Long? = runCatching {
        val snapshot = db().collection(COLLECTION_USERS).document(uid).get().awaitTask()
        snapshot.getTimestamp("createdAt")?.toDate()?.time
    }.getOrNull()

    /** Mensajes de error de Firebase Auth en español. */
    fun friendlyError(error: Throwable): String = when (error) {
        is com.google.firebase.auth.FirebaseAuthWeakPasswordException ->
            "La contraseña es demasiado débil (mínimo 6 caracteres)"

        is com.google.firebase.auth.FirebaseAuthUserCollisionException ->
            "Ese correo ya tiene una cuenta. Inicia sesión."

        is com.google.firebase.auth.FirebaseAuthInvalidCredentialsException ->
            "Correo o contraseña incorrectos"

        is com.google.firebase.auth.FirebaseAuthInvalidUserException ->
            "No existe ninguna cuenta con ese correo"

        is com.google.firebase.FirebaseNetworkException ->
            "Sin conexión a internet"

        is androidx.credentials.exceptions.NoCredentialException ->
            "No hay ninguna cuenta de Google en este dispositivo"

        is androidx.credentials.exceptions.GetCredentialCancellationException ->
            "Has cancelado el inicio de sesión con Google"

        else -> error.localizedMessage ?: error.message ?: "Error de Firebase (${error.javaClass.simpleName})"
    }
}

/** Convierte un Task de Google Play Services en una llamada suspendida. */
suspend fun <T> Task<T>.awaitTask(): T = suspendCancellableCoroutine { continuation ->
    addOnSuccessListener { result ->
        if (continuation.isActive) continuation.resume(result)
    }
    addOnFailureListener { error ->
        if (continuation.isActive) continuation.resumeWithException(error)
    }
    addOnCanceledListener {
        continuation.cancel()
    }
}

/**
 * Task<Void> de Play Services entrega `null` al completar. resume(null) como Void
 * no nulo lanza NPE *después* de que Firebase ya haya aceptado el envío: la UI
 * muestra error y el usuario cree que no se mandó.
 */
suspend fun Task<*>.awaitDone() {
    suspendCancellableCoroutine<Unit> { continuation ->
        addOnSuccessListener {
            if (continuation.isActive) continuation.resume(Unit)
        }
        addOnFailureListener { error ->
            if (continuation.isActive) continuation.resumeWithException(error)
        }
        addOnCanceledListener {
            continuation.cancel()
        }
    }
}
