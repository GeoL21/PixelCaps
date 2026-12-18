package com.geol.pixelcaps.servicio

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log

/**
 * Lector de notificaciones. Su componente también da permiso para
 * MediaSessionManager.getActiveSessions(). Los eventos llegan al hilo principal.
 */
class ServicioNotificaciones : NotificationListenerService() {

    override fun onListenerConnected() {
        Log.i("PixelCaps", "Acceso a notificaciones conectado")
        Centro.conectarLector(this)
        AvisoSeguridad.revisar(this)
    }

    override fun onListenerDisconnected() {
        Log.i("PixelCaps", "Acceso a notificaciones desconectado: se pide reconectar")
        Centro.desconectarLector()
        AvisoSeguridad.revisar(this, lectorCaido = true)
        // Android a veces suelta el lector (tras actualizar o por memoria) y no lo vuelve a unir solo:
        // sin él no llegan los mensajes a la isla. Se pide que lo reconecte.
        reconectar(this)
    }

    companion object {
        /** Pide a Android que vuelva a unir el lector (si el permiso sigue dado). */
        fun reconectar(ctx: android.content.Context) {
            runCatching { requestRebind(android.content.ComponentName(ctx, ServicioNotificaciones::class.java)) }
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification, ranking: RankingMap?) = Centro.publicada(sbn, ranking)


    override fun onNotificationRankingUpdate(ranking: RankingMap?) = Centro.rankingCambio(ranking)

    override fun onNotificationRemoved(sbn: StatusBarNotification) = Centro.quitada(sbn)
}
