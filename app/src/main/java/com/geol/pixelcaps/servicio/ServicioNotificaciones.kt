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
        Centro.desconectarLector()
        AvisoSeguridad.revisar(this, lectorCaido = true)
    }

    override fun onNotificationPosted(sbn: StatusBarNotification, ranking: RankingMap?) = Centro.publicada(sbn, ranking)


    override fun onNotificationRankingUpdate(ranking: RankingMap?) = Centro.rankingCambio(ranking)

    override fun onNotificationRemoved(sbn: StatusBarNotification) = Centro.quitada(sbn)
}
