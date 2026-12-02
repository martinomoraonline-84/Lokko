package com.lokko.applock

import android.accessibilityservice.AccessibilityService
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat

/**
 * Motor de bloqueo: detecta qué app pasa a primer plano y, si está protegida,
 * lanza la pantalla de bloqueo de Lokko encima de ella.
 */
class AppLockAccessibilityService : AccessibilityService() {

    private lateinit var vault: SecurityVault
    private var lastTriggerPackage: String? = null
    private var lastTriggerAt: Long = 0L
    private var homePackages: Set<String> = emptySet()

    companion object {
        private const val TAG = "LokkoAccess"
        private const val NOTIFICATION_ID = 7001
        private const val CHANNEL_ID = "lokko_service"

        /**
         * Paquetes cuyos eventos NO representan un cambio real de primer plano:
         * sistema, barra de estado, diálogos de permisos/instalación. Los
         * teclados se detectan aparte por nombre (cada fabricante tiene el suyo).
         */
        private val TRANSIENT_PACKAGES = setOf(
            "android",
            "com.android.systemui",
            "com.android.permissioncontroller",
            "com.google.android.permissioncontroller",
            "com.android.packageinstaller",
            "com.google.android.packageinstaller"
        )

        fun isTransientEvent(pkg: String, className: String): Boolean {
            if (isHomeOrRecents(pkg, className, emptySet())) return false
            if (pkg in TRANSIENT_PACKAGES || pkg.startsWith("com.android.permissioncontroller")) return true
            val p = pkg.lowercase()
            val c = className.lowercase()
            // Teclados (IME) de cualquier fabricante y ventanas de autocompletado
            if ("inputmethod" in p || "inputmethod" in c || ".ime." in p || "keyboard" in p) return true
            return false
        }

        /** Home o pantalla de Recientes: el usuario salió de la app. */
        fun isHomeOrRecents(pkg: String, className: String, homes: Set<String>): Boolean {
            if (pkg in homes) return true
            val c = className.lowercase()
            return "recents" in c || "recentapps" in c ||
                (c.contains("overview") && ("systemui" in pkg || "launcher" in pkg.lowercase()))
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        vault = SecurityVault(this)
        homePackages = resolveHomePackages()
        LockSessionManager.onServiceReady(this, vault)
        postActiveNotification()
        Log.i(TAG, "Servicio de accesibilidad conectado. Apps bloqueadas: ${vault.getLockedPackages().size}")
    }

    override fun onDestroy() {
        LockSessionManager.onServiceGone(this)
        NotificationManagerCompat.from(this).cancel(NOTIFICATION_ID)
        super.onDestroy()
    }

    override fun onInterrupt() {
        Log.w(TAG, "Servicio interrumpido")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val type = event?.eventType ?: return
        if (type != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED &&
            type != AccessibilityEvent.TYPE_WINDOWS_CHANGED
        ) return

        // packageName puede ser null en TYPE_WINDOWS_CHANGED: se usa el source como respaldo.
        val pkg = event.packageName?.toString()?.takeIf { it.isNotBlank() }
            ?: event.source?.packageName?.toString()
            ?: return
        val className = event.className?.toString() ?: ""

        if (pkg == packageName) return                 // nuestras propias pantallas
        val homeOrRecents = isHomeOrRecents(pkg, className, homePackages)
        // Filtro de transitorios: teclado, diálogos, barra de estado.
        // Home y Recientes NO son transitorios: marcan que se salió de la app.
        if (!homeOrRecents && isTransientEvent(pkg, className)) return
        if (!::vault.isInitialized) vault = SecurityVault(this)

        LockSessionManager.onForegroundPackage(this, vault, pkg)
        if (homeOrRecents) return

        // La lista real (locked_packages) nunca se filtra ni se toca: en sesión
        // señuelo solo cambia QUÉ conjunto se consulta al decidir el bloqueo.
        val realLocked = vault.getLockedPackages()
        val wantsOverlay: Boolean
        val wantsDecoyFake: Boolean
        if (DecoySession.isDecoyActive) {
            val effective = DecoySession.sessionLockedPackages ?: vault.getDecoyLockedPackages()
            wantsOverlay = effective.contains(pkg) && !LockSessionManager.isUnlocked(this, vault, pkg)
            wantsDecoyFake = !wantsOverlay &&
                realLocked.contains(pkg) &&
                vault.getDecoyScope() == SecurityVault.DECOY_SCOPE_AND_APPS
            // App real protegida con alcance "solo Lokko": se deja pasar,
            // coherente con que en la vista señuelo aparece desbloqueada.
        } else {
            wantsOverlay = realLocked.contains(pkg) && !LockSessionManager.isUnlocked(this, vault, pkg)
            wantsDecoyFake = false
        }
        if (!wantsOverlay && !wantsDecoyFake) return

        // Seguridad: si la pantalla de bloqueo se quedó "mostrándose" más de 6 s,
        // se resetea para no bloquear futuros intentos.
        if (LockSessionManager.overlayShowing) {
            if (SystemClock.elapsedRealtime() - LockSessionManager.overlayStartedAt > 6000L) {
                LockSessionManager.overlayShowing = false
            } else {
                return
            }
        }

        val now = SystemClock.elapsedRealtime()
        if (pkg == lastTriggerPackage && now - lastTriggerAt < 900) return

        lastTriggerPackage = pkg
        lastTriggerAt = now
        LockSessionManager.overlayStartedAt = now
        LockSessionManager.overlayShowing = true

        if (wantsDecoyFake) {
            Log.i(TAG, "App protegida durante sesión señuelo: simulando fallo de $pkg")
            val fake = Intent(this, DecoyFakeActivity::class.java).apply {
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS
                )
                putExtra(DecoyFakeActivity.EXTRA_FAKE_STYLE, vault.getDecoyFakeStyle())
            }
            runCatching { startActivity(fake) }
                .onFailure { e ->
                    Log.e(TAG, "No se pudo abrir la pantalla falsa", e)
                    LockSessionManager.overlayShowing = false
                }
            return
        }

        Log.i(TAG, "Bloqueando app: $pkg")

        val intent = Intent(this, LockOverlayActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS
            )
            putExtra(LockOverlayActivity.EXTRA_TARGET_PACKAGE, pkg)
        }
        runCatching { startActivity(intent) }
            .onFailure { e ->
                Log.e(TAG, "No se pudo abrir la pantalla de bloqueo", e)
                LockSessionManager.overlayShowing = false
            }
    }

    /** Notificación persistente: mantiene visible que Lokko está activo y ayuda a que
     *  Samsung / One UI no cierre el servicio. */
    private fun postActiveNotification() {
        runCatching {
            if (!NotificationManagerCompat.from(this).areNotificationsEnabled()) return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "Lokko · bloqueo activo",
                    NotificationManager.IMPORTANCE_LOW
                ).apply { description = "Indica que el bloqueo de aplicaciones está funcionando" }
                (getSystemService(NOTIFICATION_SERVICE) as NotificationManager)
                    .createNotificationChannel(channel)
            }
            val notification = NotificationCompat.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_lokko_croc)
                .setContentTitle("Lokko está activo")
                .setContentText("Protege tus apps. Toca para abrir Lokko.")
                .setOngoing(true)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setContentIntent(
                    android.app.PendingIntent.getActivity(
                        this,
                        0,
                        Intent(this, MainActivity::class.java),
                        android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT
                    )
                )
                .build()
            NotificationManagerCompat.from(this).notify(NOTIFICATION_ID, notification)
        }.onFailure { e -> Log.w(TAG, "No se pudo mostrar la notificación", e) }
    }

    private fun resolveHomePackages(): Set<String> {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val results = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packageManager.queryIntentActivities(
                intent,
                PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_ALL.toLong())
            )
        } else {
            @Suppress("DEPRECATION")
            packageManager.queryIntentActivities(intent, PackageManager.MATCH_ALL)
        }
        return results.mapNotNull { it.activityInfo?.packageName }.toSet()
    }
}

// Las sesiones de desbloqueo viven en LockSessionManager (motor con 4 modos
// de frecuencia, "desbloquear todas" y aislamiento maestro/señuelo).
