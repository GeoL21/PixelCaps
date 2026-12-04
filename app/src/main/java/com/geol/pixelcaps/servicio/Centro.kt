package com.geol.pixelcaps.servicio

import android.service.notification.StatusBarNotification
import android.util.Log
import com.geol.pixelcaps.estado.Arbitro

/**
 * Une los dos servicios (mismo proceso, hilo principal): el lector de notificaciones le pasa
 * los eventos a la isla que vive en el servicio de accesibilidad.
 */
object Centro {
    private var arbitro: Arbitro? = null
    private var musica: FuenteMusica? = null
    private var lector: ServicioNotificaciones? = null

    /** App que está en primer plano (para no avisar de mensajes de la app que ya tienes abierta). */
    var paqueteFrente: String? = null

    fun conectarIsla(a: Arbitro, m: FuenteMusica) {
        arbitro = a; musica = m
        m.iniciar()
        recargar()
    }

    fun desconectarIsla() {
        musica?.detener()
        arbitro = null; musica = null
    }

    fun conectarLector(l: ServicioNotificaciones) {
        lector = l
        musica?.iniciar()
        recargar()
    }

    fun desconectarLector() { lector = null }

    /** Reconstruye llamadas y temporizadores en curso (sin repetir mensajes viejos). */
    private fun recargar() {
        val l = lector ?: return
        val a = arbitro ?: return
        val activas = try { l.activeNotifications } catch (e: Exception) { Log.w("PixelCaps", "No se pudieron leer las notificaciones", e); null }
        activas?.forEach { seguro { LectorNotificaciones.procesar(it, a, inicial = true, paqueteFrente) } }
    }

    fun publicada(sbn: StatusBarNotification) {
        arbitro?.let { seguro { LectorNotificaciones.procesar(sbn, it, inicial = false, paqueteFrente) } }
        // El reproductor actualizó su notificación (a veces trae la carátula antes que la sesión).
        if (sbn.notification.extras.containsKey(android.app.Notification.EXTRA_MEDIA_SESSION)) musica?.reevaluar()
    }

    /**
     * Imagen grande de la notificación del reproductor [paquete], solo si es de la canción
     * [titulo] (si no, podría ser la carátula de la canción anterior).
     */
    fun iconoDeMusica(paquete: String, titulo: String): android.graphics.drawable.Icon? {
        val activas = runCatching { lector?.activeNotifications }.getOrNull() ?: return null
        return activas.firstOrNull { s ->
            val x = s.notification.extras
            s.packageName == paquete && x.containsKey(android.app.Notification.EXTRA_MEDIA_SESSION) &&
                x.getCharSequence(android.app.Notification.EXTRA_TITLE)?.toString() == titulo
        }?.notification?.getLargeIcon()
    }

    fun quitada(sbn: StatusBarNotification) {
        arbitro?.let { seguro { LectorNotificaciones.quitar(sbn, it) } }
    }

    /** Una notificación mal formada de otra app nunca debe tumbar los servicios: se ignora. */
    private inline fun seguro(f: () -> Unit) {
        try { f() } catch (e: Exception) { Log.w("PixelCaps", "Notificación ignorada: ${e.javaClass.simpleName}") }
    }
}
