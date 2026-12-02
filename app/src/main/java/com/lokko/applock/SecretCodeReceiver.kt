package com.lokko.applock

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Código secreto *#*#1234#*#*: abre Lokko aunque el icono esté oculto.
 * No cambia el nombre del paquete ni el nombre del sistema.
 */
class SecretCodeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != "android.provider.Telephony.SECRET_CODE") return
        val launch = Intent(context, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            putExtra(MainActivity.EXTRA_BYPASS_DISGUISE, true)
        }
        runCatching { context.startActivity(launch) }
    }
}
