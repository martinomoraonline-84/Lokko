package com.lokko.applock

import android.content.Context
import android.content.Intent

/**
 * Estado de sesión de la clave fantasma. Vive SOLO en memoria (proceso): nunca se
 * escribe en disco, así que al reiniciar la app toda sesión arranca como
 * maestra hasta que se introduzca una clave.
 */
object DecoySession {
    @Volatile
    var isDecoyActive: Boolean = false
        private set

    /**
     * Vista de paquetes bloqueados durante la sesión señuelo. Arranca como
     * copia de `decoy_locked_packages` y los cambios que haga el usuario desde
     * la lista de apps en modo señuelo se quedan aquí (nunca tocan el disco ni
     * la lista real `locked_packages`).
     */
    @Volatile
    var sessionLockedPackages: Set<String>? = null
        private set

    fun activateDecoy(decoyPackages: Set<String>) {
        sessionLockedPackages = decoyPackages
        isDecoyActive = true
    }

    fun activateMaster() {
        isDecoyActive = false
        sessionLockedPackages = null
        // Las sesiones de desbloqueo del señuelo mueren con la sesión señuelo:
        // no heredan ni alteran las maestras, y una nueva sesión señuelo
        // arranca con todas sus apps pidiendo clave otra vez.
        LockSessionManager.clearDecoySessions()
    }

    fun updateSessionLocked(packages: Set<String>) {
        if (isDecoyActive) sessionLockedPackages = packages
    }
}

/** Efectos de sesión tras teclear una clave válida en cualquier puerta (app, overlay, calculadora). */
fun applyPinAuthResult(vault: SecurityVault, result: PinAuthResult) {
    when (result) {
        PinAuthResult.MASTER -> {
            DecoySession.activateMaster()
            vault.setBiometricDecoyLockout(false)
        }
        PinAuthResult.DECOY -> {
            DecoySession.activateDecoy(vault.getDecoyLockedPackages())
            if (vault.isDisableBiometricOnDecoy()) vault.setBiometricDecoyLockout(true)
        }
        PinAuthResult.INVALID -> Unit
    }
}

/** La huella siempre abre sesión maestra. */
fun applyBiometricAuthSuccess(vault: SecurityVault) {
    DecoySession.activateMaster()
    vault.setBiometricDecoyLockout(false)
}

/** Abre la app elegida para la clave fantasma (la primera de la lista). */
object GhostPinLauncher {
    fun launchGhostApp(context: Context, vault: SecurityVault): Boolean {
        val pkg = vault.getDecoyLockedPackages().sorted().firstOrNull() ?: return false
        return launchPackage(context, pkg)
    }

    fun launchPackage(context: Context, pkg: String): Boolean {
        val intent = context.packageManager.getLaunchIntentForPackage(pkg) ?: return false
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }
}
