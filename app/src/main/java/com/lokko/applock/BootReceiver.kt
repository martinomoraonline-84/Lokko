package com.lokko.applock

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Tras reiniciar el teléfono: reaplica el camuflaje guardado y limpia sesiones.
 * El servicio de accesibilidad lo vuelve a arrancar Android automáticamente
 * (siempre que el usuario lo haya activado).
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_LOCKED_BOOT_COMPLETED) return
        runCatching { CamouflageManager.restore(context) }
        // Tras un reinicio no quedan sesiones vivas: el motor las revalidará
        // contra el modo vigente al arrancar el servicio (respaldo cifrado).
        runCatching { SecurityVault(context).saveSessionBackup("") }
    }
}
