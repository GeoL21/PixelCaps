package com.geol.isla.servicio

import android.service.notification.StatusBarNotification
import android.util.Log
import com.geol.isla.estado.Arbitro

/**
 * Une los dos servicios (mismo proceso, hilo principal): el lector de notificaciones le pasa
 * los eventos a la isla que vive en el servicio de accesibilidad.
 */
object Centro {
    private var arbitro: Arbitro? = null
    private var musica: FuenteMusica? = null
    private var lector: IslaNotificaciones? = null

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

    fun conectarLector(l: IslaNotificaciones) {
        lector = l
        musica?.iniciar()
        recargar()
    }

    fun desconectarLector() { lector = null }

    /** Reconstruye llamadas y temporizadores en curso (sin repetir mensajes viejos). */
    private fun recargar() {
        val l = lector ?: return
        val a = arbitro ?: return
        val activas = try { l.activeNotifications } catch (e: Exception) { Log.w("Isla", "No se pudieron leer las notificaciones", e); null }
        activas?.forEach { LectorNotificaciones.procesar(it, a, inicial = true, paqueteFrente) }
    }

    fun publicada(sbn: StatusBarNotification) {
        arbitro?.let { LectorNotificaciones.procesar(sbn, it, inicial = false, paqueteFrente) }
    }

    fun quitada(sbn: StatusBarNotification) {
        arbitro?.let { LectorNotificaciones.quitar(sbn, it) }
    }
}
