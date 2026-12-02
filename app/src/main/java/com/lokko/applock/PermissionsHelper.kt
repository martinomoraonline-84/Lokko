package com.lokko.applock

import android.accessibilityservice.AccessibilityServiceInfo
import android.app.Activity
import android.app.AppOpsManager
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import androidx.core.app.NotificationManagerCompat

/**
 * Estado real de todos los permisos que Lokko necesita en Android 17 (API 37).
 * Cada comprobación se hace en vivo (no se guarda nada en caché).
 */
object LokkoPermissions {

    enum class Kind { OVERLAY, ACCESSIBILITY, USAGE, NOTIFICATIONS, BATTERY, DEVICE_ADMIN, BIOMETRIC, INTERNET }

    data class Item(
        val kind: Kind,
        val title: String,
        val description: String,
        val granted: Boolean,
        val critical: Boolean
    )

    fun canDrawOverlays(context: Context): Boolean = Settings.canDrawOverlays(context)

    fun isAccessibilityEnabled(context: Context): Boolean {
        val manager = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager
        val enabled = manager.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
        val expected = ComponentName(context, AppLockAccessibilityService::class.java)
        if (enabled.any { info ->
                val infoId = info.id ?: ""
                infoId.startsWith(context.packageName) &&
                    infoId.contains(AppLockAccessibilityService::class.java.simpleName)
            }
        ) return true
        if (!manager.isEnabled) return false
        val flat = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        return flat.split(':').any { it.equals(expected.flattenToString(), ignoreCase = true) }
    }

    fun hasUsageAccess(context: Context): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                android.os.Process.myUid(),
                context.packageName
            )
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                android.os.Process.myUid(),
                context.packageName
            )
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun notificationsEnabled(context: Context): Boolean =
        NotificationManagerCompat.from(context).areNotificationsEnabled()

    fun isIgnoringBatteryOptimizations(context: Context): Boolean {
        val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        return pm.isIgnoringBatteryOptimizations(context.packageName)
    }

    fun isDeviceAdminActive(context: Context): Boolean {
        val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        return dpm.isAdminActive(ComponentName(context, LokkoDeviceAdminReceiver::class.java))
    }

    fun hasBiometrics(context: Context): Boolean = BiometricHelper.isAvailable(context)

    /** Lista completa para pintar la pestaña "Permisos". */
    fun snapshot(context: Context): List<Item> = listOf(
        Item(
            Kind.OVERLAY,
            "Superposición de pantalla",
            "Muestra la pantalla de bloqueo de Lokko encima de la app protegida.",
            canDrawOverlays(context),
            critical = true
        ),
        Item(
            Kind.ACCESSIBILITY,
            "Servicio de accesibilidad",
            "Detecta qué app se abre para bloquearla. Es el motor del bloqueo.",
            isAccessibilityEnabled(context),
            critical = true
        ),
        Item(
            Kind.USAGE,
            "Acceso de uso",
            "Refuerza la detección de apps en Android 17 y evita huecos del bloqueo.",
            hasUsageAccess(context),
            critical = false
        ),
        Item(
            Kind.NOTIFICATIONS,
            "Notificaciones",
            "Necesario para el aviso permanente del servicio de bloqueo.",
            notificationsEnabled(context),
            critical = false
        ),
        Item(
            Kind.BATTERY,
            "Batería sin restricciones",
            "Evita que Android duerma el servicio y deje de bloquear apps.",
            isIgnoringBatteryOptimizations(context),
            critical = false
        ),
        Item(
            Kind.BIOMETRIC,
            "Huella del teléfono",
            "Necesaria si eliges la huella como método de desbloqueo.",
            hasBiometrics(context),
            critical = false
        ),
        Item(
            Kind.DEVICE_ADMIN,
            "Administrador del dispositivo",
            "Opcional: impide desinstalar Lokko sin pasar por la bóveda.",
            isDeviceAdminActive(context),
            critical = false
        )
    )

    // --------------------------------------------------------- abrir ajustes
    fun openOverlaySettings(activity: Activity) {
        runCatching {
            activity.startActivity(
                Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:${activity.packageName}")
                )
            )
        }.onFailure {
            activity.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION))
        }
    }

    fun openAccessibilitySettings(activity: Activity) {
        runCatching {
            activity.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
    }

    fun openUsageSettings(activity: Activity) {
        runCatching {
            activity.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
        }.onFailure {
            activity.startActivity(Intent(Settings.ACTION_SETTINGS))
        }
    }

    fun openNotificationSettings(activity: Activity) {
        runCatching {
            activity.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, activity.packageName))
        }.onFailure {
            activity.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                .setData(Uri.parse("package:${activity.packageName}")))
        }
    }

    fun requestBatteryExemption(activity: Activity) {
        runCatching {
            activity.startActivity(
                Intent(
                    Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    Uri.parse("package:${activity.packageName}")
                )
            )
        }.onFailure {
            activity.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        }
    }

    fun openDeviceAdmin(activity: Activity) {
        runCatching {
            val component = ComponentName(activity, LokkoDeviceAdminReceiver::class.java)
            activity.startActivity(
                Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
                    .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, component)
                    .putExtra(
                        DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                        "Lokko usa el administrador solo para evitar que se desinstale por accidente."
                    )
            )
        }
    }

    fun openAppDetails(activity: Activity) {
        runCatching {
            activity.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                    .setData(Uri.parse("package:${activity.packageName}"))
            )
        }
    }

    fun openBatterySettings(activity: Activity) {
        runCatching {
            activity.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        }
    }

    fun removeDeviceAdmin(activity: Activity) {
        runCatching {
            val dpm = activity.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
            val component = ComponentName(activity, LokkoDeviceAdminReceiver::class.java)
            if (dpm.isAdminActive(component)) dpm.removeActiveAdmin(component)
        }
    }

    /**
     * Activa o desactiva: Android no deja revocar overlay/accesibilidad desde
     * la app, así que se abre Ajustes. Administrador sí se quita aquí.
     */
    fun toggle(activity: Activity, item: Item) {
        when (item.kind) {
            Kind.OVERLAY -> openOverlaySettings(activity)
            Kind.ACCESSIBILITY -> openAccessibilitySettings(activity)
            Kind.USAGE -> openUsageSettings(activity)
            Kind.NOTIFICATIONS -> openNotificationSettings(activity)
            Kind.BATTERY -> if (item.granted) openBatterySettings(activity) else requestBatteryExemption(activity)
            Kind.DEVICE_ADMIN -> if (item.granted) removeDeviceAdmin(activity) else openDeviceAdmin(activity)
            Kind.BIOMETRIC -> runCatching {
                activity.startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS))
            }
            Kind.INTERNET -> Unit
        }
    }

    /** ¿Están los permisos imprescindibles para bloquear apps? */
    fun coreReady(context: Context): Boolean =
        canDrawOverlays(context) && isAccessibilityEnabled(context)
}
