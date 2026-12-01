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
        // Las notificaciones que ya están en la cortina también cuentan para la lista de chats con ventana.
        runCatching { val rm = currentRanking; activeNotifications?.forEach { Ventanas.revisar(this, it, rm) } }
    }

    override fun onListenerDisconnected() = Centro.desconectarLector()

    override fun onNotificationPosted(sbn: StatusBarNotification) = Centro.publicada(sbn)

    override fun onNotificationPosted(sbn: StatusBarNotification, rm: RankingMap?) {
        Centro.publicada(sbn)
        // Chats que aún sacan la ventana de Android (para avisarlo en Estados).
        runCatching { Ventanas.revisar(this, sbn, rm) }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) = Centro.quitada(sbn)
}
