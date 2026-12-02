package com.lokko.applock

import android.content.Context
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.auth.FirebaseUser

/**
 * "Continuar con Google" usando Credential Manager + Firebase Auth.
 *
 * Flujo:
 *  1. Credential Manager muestra las cuentas de Google del teléfono.
 *  2. Devuelve un ID token de Google (serverClientId = Web client de Firebase).
 *  3. Se cambia ese token por una sesión de Firebase con GoogleAuthProvider.
 *  4. Se guarda el perfil en Firestore (users/{uid}).
 */
object GoogleAuth {

    /** oauth_client de tipo 3 (Web) del proyecto Firebase lokko-a1bc0 */
    const val WEB_CLIENT_ID =
        "694295102882-mf0lkb52pqhjteo9hsp9udjaf4ibs2jj.apps.googleusercontent.com"

    suspend fun signIn(context: Context): Result<FirebaseUser> = runCatching {
        val credentialManager = CredentialManager.create(context)

        val credential = try {
            requestCredential(credentialManager, context, filterByAuthorized = true)
        } catch (e: NoCredentialException) {
            // No hay cuentas ya autorizadas: mostramos el selector completo
            requestCredential(credentialManager, context, filterByAuthorized = false)
        }

        if (credential is CustomCredential &&
            credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
        ) {
            val googleIdToken = GoogleIdTokenCredential.createFrom(credential.data)
            FirebaseAccount.signInWithGoogleIdToken(googleIdToken.idToken)
        } else {
            error("No se recibió un token de Google válido")
        }
    }

    private suspend fun requestCredential(
        credentialManager: CredentialManager,
        context: Context,
        filterByAuthorized: Boolean
    ): androidx.credentials.Credential {
        val googleIdOption = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(filterByAuthorized)
            .setServerClientId(WEB_CLIENT_ID)
            .setAutoSelectEnabled(false)
            .build()

        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleIdOption)
            .build()

        return credentialManager.getCredential(context = context, request = request).credential
    }
}
