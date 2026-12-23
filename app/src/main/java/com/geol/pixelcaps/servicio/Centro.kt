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

    /** ¿Está unido el lector de notificaciones? */
    val lectorConectado get() = lector != null

    /** Reconstruye llamadas y temporizadores en curso (sin repetir mensajes viejos). */
    private fun recargar() {
        val l = lector ?: return
        val a = arbitro ?: return
        val activas = try { l.activeNotifications } catch (e: Exception) { Log.w("PixelCaps", "No se pudieron leer las notificaciones", e); null }
        activas?.forEach { seguro { LectorNotificaciones.procesar(it, a, inicial = true, paqueteFrente) } }
    }

    fun publicada(sbn: StatusBarNotification, ranking: android.service.notification.NotificationListenerService.RankingMap? = null) {
        arbitro?.let { seguro { LectorNotificaciones.procesar(sbn, it, inicial = false, paqueteFrente, ranking) } }
        // Después de procesarla: solo cuenta como doble lo que de verdad salió en la isla (no los estados
        // de WhatsApp, los envíos de fotos, etc.).
        if (com.geol.pixelcaps.estado.Bandeja.conversaciones().any { it.clave == sbn.key }) revisarDoble(sbn, ranking, nueva = true)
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

    /**
     * ¿Sale doble? Solo apps elegidas en "Todo en la isla" y solo mensajes (las llamadas
     * entrantes las muestra Android). Solo se mira el canal.
     */
    private fun revisarDoble(sbn: StatusBarNotification, ranking: android.service.notification.NotificationListenerService.RankingMap?, nueva: Boolean = false) {
        val l = lector ?: return
        val a = com.geol.pixelcaps.config.Config.actual
        val n = sbn.notification
        val x = n.extras
        // Llamadas: la isla ya no muestra la entrante, así que su ventana emergente no sale doble.
        if (n.category == android.app.Notification.CATEGORY_CALL || x.containsKey("android.callType")) return
        if ((n.flags and (android.app.Notification.FLAG_GROUP_SUMMARY or android.app.Notification.FLAG_ONGOING_EVENT)) != 0) return
        val app = com.geol.pixelcaps.config.AppIsla.mensajesDe(sbn.packageName) ?: return
        if (app == com.geol.pixelcaps.config.AppIsla.OTRA) return
        if (!a.enIsla(app)) return
        // Con la app abierta la isla no muestra sus mensajes (y Telegram usa otro canal, "en la app",
        // con ventana propia): eso nunca sale doble, así que no cuenta.
        // Lo que llegó con la app abierta sigue sin contar aunque luego se revise de nuevo (al cambiar el Ranking).
        if (sbn.packageName == paqueteFrente) { conAppAbierta.add(sbn.key); return }
        if (sbn.key in conAppAbierta) return
        seguro { RevisionDoble.observar(l, app, sbn, ranking, nueva) }
    }

    /** Cambió el Ranking (por ejemplo, el usuario apagó "Mostrar en pantalla"): se revisa al momento. */
    fun rankingCambio(ranking: android.service.notification.NotificationListenerService.RankingMap?) {
        val l = lector ?: return
        val activas = runCatching { l.activeNotifications }.getOrNull() ?: return
        for (s in activas) revisarDoble(s, ranking)
    }

    /** Revisa ya las notificaciones que están en la cortina (al volver a Ajustes → Notificaciones). */
    fun revisarActivas() {
        val l = lector ?: return
        rankingCambio(runCatching { l.currentRanking }.getOrNull() ?: return)
    }

    /** Cambió el modo de notificaciones o las apps elegidas. */
    fun cambioModo() {
        val a = arbitro ?: return
        LectorNotificaciones.cambioModo(a)
        recargar()
    }

    /** Notificaciones de mensajes que llegaron con su app abierta (no cuentan para la revisión doble). */
    private val conAppAbierta = HashSet<String>()

    fun quitada(sbn: StatusBarNotification) {
        conAppAbierta.remove(sbn.key)
        arbitro?.let { seguro { LectorNotificaciones.quitar(sbn, it) } }
    }

    /** Una notificación mal formada de otra app nunca debe tumbar los servicios: se ignora. */
    private inline fun seguro(f: () -> Unit) {
        try { f() } catch (e: Exception) { Log.w("PixelCaps", "Notificación ignorada: ${e.javaClass.simpleName}") }
    }
}
