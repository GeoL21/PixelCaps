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
    }

    override fun onListenerDisconnected() = Centro.desconectarLector()

    override fun onNotificationPosted(sbn: StatusBarNotification) = Centro.publicada(sbn)


    override fun onNotificationRemoved(sbn: StatusBarNotification) = Centro.quitada(sbn)
}
