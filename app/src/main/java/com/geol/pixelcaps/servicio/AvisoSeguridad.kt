package com.geol.pixelcaps.servicio

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Settings
import com.geol.pixelcaps.R
import com.geol.pixelcaps.config.Config
import com.geol.pixelcaps.config.ModoNotificaciones
import com.geol.pixelcaps.ui.ActividadPrincipal
import com.geol.pixelcaps.ui.accesibilidadActiva
import com.geol.pixelcaps.ui.notificacionesActivas
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import com.geol.pixelcaps.config.Almacen

/**
 * Aviso de seguridad: en "Todo en la isla" las apps elegidas ya no muestran su ventana, así que si
 * PixelCaps se apaga (Accesibilidad o acceso a notificaciones) podrías no ver mensajes ni llamadas.
 * Entonces se publica una notificación propia de prioridad alta con "Activar" y "Volver a Stock".
 * Mientras todo funciona, no aparece (y si estaba, se quita).
 */
object AvisoSeguridad {
    private const val CANAL = "seguridad"
    private const val ID = 4242
    /** Extra para la actividad: abrir Notificaciones y volver a Stock. */
    const val EXTRA_STOCK = "volver_stock"

    /**
     * @param islaCaida el servicio de accesibilidad se está cerrando ahora.
     * @param lectorCaido el lector de notificaciones se acaba de desconectar.
     */
    fun revisar(ctx: Context, islaCaida: Boolean = false, lectorCaido: Boolean = false) {
        // Si la isla está apagada, Config.actual no se cargó en este proceso: se leen los ajustes guardados.
        if (!islaCaida && !accesibilidadActiva(ctx)) {
            val app = ctx.applicationContext
            Thread {
                val modo = runCatching { runBlocking { Almacen.flujo(app).first() }.modoNotificaciones }.getOrNull() ?: return@Thread
                publicar(app, modo, false, lectorCaido)
            }.start()
            return
        }
        publicar(ctx, Config.actual.modoNotificaciones, !islaCaida && accesibilidadActiva(ctx), lectorCaido)
    }

    private fun publicar(ctx: Context, modo: ModoNotificaciones, isla: Boolean, lectorCaido: Boolean) {
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        val lector = !lectorCaido && notificacionesActivas(ctx)
        val enIsla = modo == ModoNotificaciones.ISLA
        if (!enIsla || (isla && lector)) { nm.cancel(ID); return }
        if (!nm.areNotificationsEnabled()) return // sin permiso: nada que hacer (la app lo pide en Permisos)
        nm.createNotificationChannel(
            NotificationChannel(CANAL, ctx.getString(R.string.seg_canal), NotificationManager.IMPORTANCE_HIGH),
        )
        // "Activar" abre el ajuste que falte (primero Accesibilidad, que es la isla misma).
        val activar = (if (!isla) Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS) else Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val stock = Intent(ctx, ActividadPrincipal::class.java).putExtra(EXTRA_STOCK, true)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val fl = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        val n = Notification.Builder(ctx, CANAL)
            .setSmallIcon(R.drawable.tb_alert_triangle)
            .setContentTitle(ctx.getString(R.string.seg_titulo))
            .setContentText(ctx.getString(if (!isla) R.string.seg_texto_isla else R.string.seg_texto_lector))
            .setCategory(Notification.CATEGORY_ERROR)
            .setOnlyAlertOnce(true)
            .setContentIntent(PendingIntent.getActivity(ctx, 1, activar, fl))
            .setAutoCancel(true)
            .addAction(Notification.Action.Builder(null, ctx.getString(R.string.seg_activar), PendingIntent.getActivity(ctx, 1, activar, fl)).build())
            .addAction(Notification.Action.Builder(null, ctx.getString(R.string.seg_stock), PendingIntent.getActivity(ctx, 2, stock, fl)).build())
            .build()
        runCatching { nm.notify(ID, n) }
    }
}

/** Al encender el teléfono: si se está en "Todo en la isla" y PixelCaps no quedó activo, se avisa. */
class ArranqueSeguridad : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        if (i.action != Intent.ACTION_BOOT_COMPLETED) return
        AvisoSeguridad.revisar(c)
    }
}
