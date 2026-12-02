package com.lokko.applock

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.annotation.DrawableRes

/**
 * Camuflaje del acceso directo.
 *
 * IMPORTANTE: el paquete (`com.lokko.applock`) y el nombre interno de Lokko
 * NUNCA cambian. Solo se activa uno de los alias de lanzador declarados en el
 * AndroidManifest, cada uno con su propio icono y nombre visible.
 */
enum class DisguiseMode(
    val aliasClass: String,
    @DrawableRes val iconRes: Int,
    val label: String,
    val subtitle: String
) {
    CROC(".LauncherDefault", R.drawable.ic_lokko_croc, "Lokko", "Cocodrilo (icono original)"),
    CALCULATOR(".LauncherCalculator", R.drawable.ic_disguise_calc, "Calculadora", "Calculadora real: tu clave + = abre la bóveda"),
    NOTES(".LauncherNotes", R.drawable.ic_disguise_notes, "Notas", "Bloc de notas discreto"),
    WEATHER(".LauncherWeather", R.drawable.ic_disguise_weather, "Clima", "App del tiempo"),
    MUSIC(".LauncherMusic", R.drawable.ic_disguise_music, "Música", "Reproductor de música"),
    CALENDAR(".LauncherCalendar", R.drawable.ic_disguise_calendar, "Calendario", "Calendario del mes"),
    GALLERY(".LauncherGallery", R.drawable.ic_disguise_gallery, "Galería", "Álbum de fotos"),
    CLOCK(".LauncherClock", R.drawable.ic_disguise_clock, "Reloj", "Reloj y despertador"),
    SIGNATURE(".LauncherSignature", R.drawable.ic_disguise_signature, "Rúbrica", "Firma y documentos"),
    HIDDEN(".LauncherHidden", R.drawable.ic_disguise_hidden, "Sin icono", "Oculto del launcher: abre con *#*#1234#*#*")
}

object CamouflageManager {

    /** Activa el alias elegido y desactiva el resto. */
    fun applyDisguise(context: Context, mode: DisguiseMode) {
        val pm = context.packageManager
        val pkg = context.packageName
        SecurityVault(context).setDisguiseMode(mode.name)

        DisguiseMode.entries.forEach { entry ->
            val state = if (entry == mode) {
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            } else {
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            }
            runCatching {
                pm.setComponentEnabledSetting(
                    ComponentName(pkg, pkg + entry.aliasClass),
                    state,
                    PackageManager.DONT_KILL_APP
                )
            }
        }
    }

    /** Reaplica el camuflaje guardado (por ejemplo tras reiniciar). */
    fun restore(context: Context) {
        val saved = SecurityVault(context).getDisguiseMode()
        val mode = DisguiseMode.entries.firstOrNull { it.name == saved } ?: DisguiseMode.CROC
        applyDisguise(context, mode)
    }

    fun current(context: Context): DisguiseMode {
        val saved = SecurityVault(context).getDisguiseMode()
        return DisguiseMode.entries.firstOrNull { it.name == saved } ?: DisguiseMode.CROC
    }
}
