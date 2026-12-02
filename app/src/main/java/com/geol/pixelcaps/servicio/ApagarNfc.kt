package com.geol.pixelcaps.servicio

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.nfc.NfcAdapter
import android.os.SystemClock

/**
 * NFC encendido desde la isla (Wallet): se apaga solo 5 minutos después. Usa AlarmManager, así
 * funciona aunque la isla esté contraída o la app en segundo plano. Si el usuario lo apaga
 * antes, se cancela; si lo vuelve a encender desde la isla, empieza de nuevo.
 */
object TemporizadorNfc {
    private const val MINUTOS_MS = 5 * 60_000L
    private const val PREFS = "nfc"
    private const val ACTIVO = "apagarAuto"

    private fun intento(ctx: Context) = PendingIntent.getBroadcast(
        ctx, 0, Intent(ctx, ApagarNfc::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    fun programar(ctx: Context) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(ACTIVO, true).apply()
        // Ventana de 30 s: no hace falta el permiso de alarmas exactas y se despierta aunque el teléfono duerma.
        ctx.getSystemService(AlarmManager::class.java).setWindow(
            AlarmManager.ELAPSED_REALTIME_WAKEUP, SystemClock.elapsedRealtime() + MINUTOS_MS, 30_000L, intento(ctx),
        )
    }

    fun cancelar(ctx: Context) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(ACTIVO, false).apply()
        ctx.getSystemService(AlarmManager::class.java).cancel(intento(ctx))
    }

    fun activo(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(ACTIVO, false)
}

/** Llegó la hora: si el NFC sigue encendido, el servicio lo apaga (ahora, o al desbloquear). */
class ApagarNfc : BroadcastReceiver() {
    override fun onReceive(ctx: Context, i: Intent) {
        if (!TemporizadorNfc.activo(ctx)) return
        val encendido = runCatching { NfcAdapter.getDefaultAdapter(ctx)?.isEnabled == true }.getOrDefault(false)
        if (!encendido) { TemporizadorNfc.cancelar(ctx); return }
        val s = ServicioAccesibilidad.instancia?.get()
        if (s != null) s.apagarNfc() else Pendientes.nfc = true
    }
}

/** Trabajo que espera a que el servicio y la pantalla estén listos. */
object Pendientes {
    @Volatile var nfc = false
}
