package com.geol.isla.servicio

import android.service.notification.NotificationListenerService
import android.util.Log

/**
 * Lector de notificaciones. Su componente también da permiso para
 * MediaSessionManager.getActiveSessions().
 * Etapa 1: solo confirma que el sistema lo conecta.
 */
class IslaNotificaciones : NotificationListenerService() {

    override fun onListenerConnected() {
        Log.i(TAG, "Acceso a notificaciones conectado")
    }

    private companion object {
        const val TAG = "Isla"
    }
}
