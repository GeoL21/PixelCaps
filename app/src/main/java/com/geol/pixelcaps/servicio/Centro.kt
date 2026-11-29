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
    }

    fun quitada(sbn: StatusBarNotification) {
        arbitro?.let { seguro { LectorNotificaciones.quitar(sbn, it) } }
    }

    /** Una notificación mal formada de otra app nunca debe tumbar los servicios: se ignora. */
    private inline fun seguro(f: () -> Unit) {
        try { f() } catch (e: Exception) { Log.w("PixelCaps", "Notificación ignorada: ${e.javaClass.simpleName}") }
    }
}
