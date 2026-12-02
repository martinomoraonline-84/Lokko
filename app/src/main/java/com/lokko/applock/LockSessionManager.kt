package com.lokko.applock

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build

/**
 * Motor de sesiones de desbloqueo: decide cuándo una app ya desbloqueada vuelve
 * a pedir clave según el modo elegido en Ajustes ("Frecuencia de Bloqueo").
 *
 * - Sesiones en memoria (paquete → timestamp de salida/desbloqueo), con mapas
 *   SEPARADOS para sesión maestra y sesión señuelo: el señuelo no hereda ni
 *   altera las sesiones maestras.
 * - Respaldo en EncryptedSharedPreferences SOLO de timestamps (vía SecurityVault),
 *   útil para que el modo "tiempo de gracia" sobreviva a un reinicio del proceso;
 *   al restaurar se revalidan contra el modo vigente y se descartan las inválidas.
 * - Receiver de ACTION_SCREEN_OFF: limpia sesiones solo si el modo es
 *   "hasta apagar la pantalla".
 *
 * También concentra los flags que comparten el servicio de accesibilidad y la
 * pantalla de bloqueo (antes en el objeto LockSession).
 */
object LockSessionManager {

    private val masterSessions = mutableMapOf<String, Long>()
    private val decoySessions = mutableMapOf<String, Long>()

    @Volatile
    private var currentForeground: String? = null

    private var screenOffReceiver: BroadcastReceiver? = null

    // -------------------- flags servicio/overlay --------------------

    @Volatile
    var overlayShowing: Boolean = false

    @Volatile
    var overlayStartedAt: Long = 0L

    @Volatile
    var serviceConnected: Boolean = false

    private fun sessions(): MutableMap<String, Long> =
        if (DecoySession.isDecoyActive) decoySessions else masterSessions

    fun clearDecoySessions() = decoySessions.clear()

    // -------------------- ciclo de vida del servicio --------------------

    fun onServiceReady(context: Context, vault: SecurityVault) {
        serviceConnected = true
        overlayShowing = false
        restoreBackup(context, vault)
        registerScreenOffReceiver(context, vault)
    }

    fun onServiceGone(context: Context) {
        serviceConnected = false
        sessions().clear()
        overlayShowing = false
        screenOffReceiver?.let {
            try { context.unregisterReceiver(it) } catch (_: Exception) {}
        }
        screenOffReceiver = null
    }

    private fun registerScreenOffReceiver(context: Context, vault: SecurityVault) {
        if (screenOffReceiver != null) return
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                if (intent?.action == Intent.ACTION_SCREEN_OFF &&
                    vault.getLockMode() == SecurityVault.LOCK_MODE_UNTIL_SCREEN_OFF
                ) {
                    masterSessions.clear()
                    decoySessions.clear()
                    persist(context, vault)
                }
            }
        }
        val filter = IntentFilter(Intent.ACTION_SCREEN_OFF)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("UnspecifiedRegisterReceiverFlag")
            context.registerReceiver(receiver, filter)
        }
        screenOffReceiver = receiver
    }

    // -------------------- eventos de primer plano --------------------

    /**
     * Llamar solo con paquetes reales de primer plano (ya filtrados los
     * transitorios: teclados, diálogos del sistema, barra de estado, la propia
     * app Lokko y cambios internos de actividad de la misma app).
     */
    fun onForegroundPackage(context: Context, vault: SecurityVault, pkg: String) {
        val previous = currentForeground
        if (previous == pkg) return
        currentForeground = pkg
        if (previous != null) onAppLeft(context, vault, previous)
    }

    private fun onAppLeft(context: Context, vault: SecurityVault, pkg: String) {
        when (vault.getLockMode()) {
            SecurityVault.LOCK_MODE_IMMEDIATE -> {
                if (vault.isUnlockAllApps()) sessions().clear() else sessions().remove(pkg)
                persist(context, vault)
            }
            SecurityVault.LOCK_MODE_GRACE_TIME -> {
                // Marca de salida: la gracia corre desde que se sale de la app.
                val map = sessions()
                if (map.containsKey(pkg)) {
                    map[pkg] = System.currentTimeMillis()
                    persist(context, vault)
                }
            }
            // UNTIL_APP_CLOSED: manda la comprobación de proceso vivo.
            // UNTIL_SCREEN_OFF: manda el receiver de pantalla apagada.
            else -> Unit
        }
    }

    // -------------------- desbloqueo y consulta --------------------

    /** Registrar un desbloqueo correcto (overlay). Respeta "desbloquear todas a la vez". */
    fun onUnlocked(context: Context, vault: SecurityVault, pkg: String) {
        if (pkg.isBlank()) return
        val now = System.currentTimeMillis()
        val map = sessions()
        map[pkg] = now
        if (vault.isUnlockAllApps()) {
            val all = if (DecoySession.isDecoyActive) {
                DecoySession.sessionLockedPackages ?: vault.getDecoyLockedPackages()
            } else {
                vault.getLockedPackages()
            }
            all.forEach { map[it] = now }
        }
        currentForeground = pkg
        persist(context, vault)
    }

    /** ¿La app puede abrirse sin pedir clave ahora mismo? */
    fun isUnlocked(context: Context, vault: SecurityVault, pkg: String): Boolean {
        val map = sessions()
        if (!map.containsKey(pkg)) return false
        return when (vault.getLockMode()) {
            SecurityVault.LOCK_MODE_IMMEDIATE -> pkg == currentForeground
            SecurityVault.LOCK_MODE_UNTIL_SCREEN_OFF -> true
            SecurityVault.LOCK_MODE_GRACE_TIME -> {
                pkg == currentForeground ||
                    System.currentTimeMillis() - (map[pkg] ?: 0L) <= vault.getGraceMinutes() * 60_000L
            }
            SecurityVault.LOCK_MODE_UNTIL_APP_CLOSED -> isAppAlive(context, pkg)
            else -> false
        }
    }

    /** Forzar el re-bloqueo inmediato de una app. */
    fun lockNow(pkg: String) {
        sessions().remove(pkg)
    }

    /**
     * ¿Sigue en Recientes (Home) o la han cerrado de verdad (swipe)?
     * `runningAppProcesses` en Android 8+ no ve otras apps. Se usa UsageEvents:
     * STOPPED = cerrada; PAUSED/BACKGROUND o RESUMED = sigue viva.
     */
    fun isAppAlive(context: Context, pkg: String): Boolean {
        if (pkg == currentForeground) return true
        if (!LokkoPermissions.hasUsageAccess(context)) {
            // Sin acceso de uso no sabemos si la han matado: Home cuenta como
            // "sigue en Recientes" (no re-bloquea). El swipe sí se ve con el permiso.
            return true
        }
        return try {
            val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
            val now = System.currentTimeMillis()
            val events = usm.queryEvents(now - 15 * 60_000L, now)
            val ev = UsageEvents.Event()
            var lastType = -1
            while (events.hasNextEvent()) {
                events.getNextEvent(ev)
                if (ev.packageName == pkg) lastType = ev.eventType
            }
            when (lastType) {
                -1 -> false
                UsageEvents.Event.ACTIVITY_STOPPED -> false
                UsageEvents.Event.MOVE_TO_FOREGROUND,
                UsageEvents.Event.ACTIVITY_RESUMED,
                UsageEvents.Event.MOVE_TO_BACKGROUND,
                UsageEvents.Event.ACTIVITY_PAUSED -> true
                else -> lastType != UsageEvents.Event.ACTIVITY_STOPPED
            }
        } catch (_: Exception) {
            true
        }
    }

    // -------------------- respaldo de timestamps --------------------

    private fun persist(context: Context, vault: SecurityVault) {
        // Solo se respalda la sesión maestra: la señuelo es efímera por diseño.
        if (DecoySession.isDecoyActive) return
        vault.saveSessionBackup(
            masterSessions.entries.joinToString(";") { "${it.key}=${it.value}" }
        )
    }

    private fun restoreBackup(context: Context, vault: SecurityVault) {
        masterSessions.clear()
        val raw = vault.getSessionBackup()
        if (raw.isBlank()) return
        val now = System.currentTimeMillis()
        raw.split(";").forEach { entry ->
            val parts = entry.split("=")
            if (parts.size != 2) return@forEach
            val pkg = parts[0]
            val ts = parts[1].toLongOrNull() ?: return@forEach
            val stillValid = when (vault.getLockMode()) {
                // Gracia: respeta los minutos restantes aunque el proceso muriera.
                SecurityVault.LOCK_MODE_GRACE_TIME -> now - ts <= vault.getGraceMinutes() * 60_000L
                // Solo si la app sigue viva de verdad.
                SecurityVault.LOCK_MODE_UNTIL_APP_CLOSED -> isAppAlive(context, pkg)
                // Inmediato y "hasta apagar la pantalla": tras un reinicio del
                // proceso no se puede garantizar nada; se descarta (conservador).
                else -> false
            }
            if (stillValid) masterSessions[pkg] = ts
        }
        vault.saveSessionBackup(
            masterSessions.entries.joinToString(";") { "${it.key}=${it.value}" }
        )
    }
}
