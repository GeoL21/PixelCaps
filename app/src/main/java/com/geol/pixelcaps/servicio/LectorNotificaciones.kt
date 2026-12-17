package com.geol.pixelcaps.servicio

import android.app.Notification
import android.app.PendingIntent
import android.app.Person
import android.os.Bundle
import android.service.notification.StatusBarNotification
import com.geol.pixelcaps.config.Config
import com.geol.pixelcaps.estado.Bandeja
import com.geol.pixelcaps.estado.Arbitro
import com.geol.pixelcaps.estado.Llamada
import com.geol.pixelcaps.estado.Tiempo
import com.geol.pixelcaps.estado.TipoEstado

/** Convierte notificaciones en actividades de la isla. */
object LectorNotificaciones {

    private const val RELOJ = "com.google.android.deskclock"
    private const val GMS = "com.google.android.gms"
    private const val MAPS = "com.google.android.apps.maps"
    private const val SYSTEMUI = "com.android.systemui"
    private const val CANAL_QUICK_SHARE = "nearby_sharing_file"

    /** Última versión vista de cada aviso de Quick Share (huella del título), para no repetir. */
    private val vistos = HashMap<String, Int>()
    private var claveLlamada: String? = null
    private var claveTiempo: String? = null
    private var claveNavegacion: String? = null
    private var claveGrabacion: String? = null
    /** Inicio de la grabación que el usuario detuvo desde la isla (para ignorar sus últimas actualizaciones). */
    private var grabacionDetenida = 0L

    private var grabacionActual: Long? = null

    fun olvidarGrabacion(inicio: Long, a: Arbitro) {
        grabacionDetenida = inicio
        grabacionActual = null
        claveGrabacion = null
        a.quitar(TipoEstado.GRABACION)
    }

    /** @param inicial true al reconstruir el estado al conectar: no se muestran mensajes viejos. */
    fun procesar(
        sbn: StatusBarNotification, a: Arbitro, inicial: Boolean, paqueteFrente: String?,
        ranking: android.service.notification.NotificationListenerService.RankingMap? = null,
    ) {
        val n = sbn.notification
        val x = n.extras
        val pkg = sbn.packageName

        if (n.category == Notification.CATEGORY_CALL || x.containsKey("android.callType")) {
            // En Stock la llamada sale como siempre (pantalla del teléfono), sin la isla.
            if (Config.actual.enIsla(com.geol.pixelcaps.config.AppIsla.LLAMADAS)) llamada(sbn, a)
            return
        }
        // WhatsApp y Telegram: solo en "Todo en la isla" (en Stock no se lee nada de ellos).
        if (LectorMensajes.procesar(sbn, a, inicial, paqueteFrente, ranking)) return
        if (pkg == RELOJ && (n.flags and Notification.FLAG_ONGOING_EVENT) != 0 &&
            (x.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER) || n.category == Notification.CATEGORY_STOPWATCH ||
                n.category == Notification.CATEGORY_PROGRESS || n.channelId?.contains("timer", true) == true ||
                n.channelId?.contains("stopwatch", true) == true)
        ) {
            tiempo(sbn, a); return
        }

        if (pkg == MAPS && (n.flags and Notification.FLAG_ONGOING_EVENT) != 0 &&
            (n.category == Notification.CATEGORY_NAVIGATION || n.channelId?.contains("navigation", true) == true)
        ) {
            navegacion(sbn, a); return
        }
        if (pkg == SYSTEMUI && n.channelId?.contains("screen_record", true) == true) {
            if ((n.flags and Notification.FLAG_ONGOING_EVENT) != 0) grabacion(sbn, a)
            // "Se guardó la grabación": terminó (aunque se haya detenido fuera de la isla).
            else if (!inicial) grabacionActual?.let { olvidarGrabacion(it, a) }
            return
        }
        if (pkg == GMS && n.channelId == CANAL_QUICK_SHARE) {
            archivo(sbn, a, inicial); return
        }
        // Los mensajes (WhatsApp, Telegram…) no van a la isla: salen como notificación normal de Android.
    }

    /** Google Maps navegando: la flecha del giro viene como ícono grande; la distancia, como título. */
    private fun navegacion(sbn: StatusBarNotification, a: Arbitro) {
        val n = sbn.notification
        val x = n.extras
        claveNavegacion = sbn.key
        a.fijar(
            com.geol.pixelcaps.estado.Navegacion(
                sbn.key, n.getLargeIcon(),
                x.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: "",
                x.getCharSequence(Notification.EXTRA_TEXT)?.toString() ?: "",
                n.contentIntent,
            ),
        )
    }

    /** Grabación de pantalla del sistema: el tiempo corre desde "when"; la acción es "Detener". */
    private fun grabacion(sbn: StatusBarNotification, a: Arbitro) {
        val n = sbn.notification
        // Antes de empezar, SystemUI muestra una cuenta atrás sin "when" útil: se espera a grabar.
        if (n.`when` <= 0L) return
        // Al detener, SystemUI actualiza una vez más la notificación (con el mismo inicio) antes de
        // guardar: no es una grabación nueva.
        if (n.`when` == grabacionDetenida) return
        if (com.geol.pixelcaps.BuildConfig.DEBUG) android.util.Log.d(
            "PixelCaps",
            "Grabación: when=${n.`when`} acciones=${n.actions?.joinToString { "${it.title}" }} contenido=${n.contentIntent} " +
                "extras=${n.extras.keySet().joinToString()}",
        )
        val detener = n.actions?.firstOrNull()?.actionIntent ?: n.contentIntent
        claveGrabacion = sbn.key
        grabacionActual = n.`when`
        a.fijar(com.geol.pixelcaps.estado.Grabacion(sbn.key, n.`when`, detener, n.contentIntent))
    }

    /** Quick Share: avisa cuando termina de recibir (notificación sin progreso ni "en curso"). */
    private fun archivo(sbn: StatusBarNotification, a: Arbitro, inicial: Boolean) {
        val n = sbn.notification
        val x = n.extras
        if (inicial || (n.flags and Notification.FLAG_ONGOING_EVENT) != 0) return
        if (x.getInt(Notification.EXTRA_PROGRESS_MAX, 0) > 0 || x.getBoolean(Notification.EXTRA_PROGRESS_INDETERMINATE)) return
        val titulo = x.getCharSequence(Notification.EXTRA_TITLE)?.toString()
        val firma = "qs|$titulo".hashCode()
        if (vistos[sbn.key] == firma) return
        vistos[sbn.key] = firma
        a.temporal(com.geol.pixelcaps.estado.Avisos.archivo(titulo))
    }

    fun quitar(sbn: StatusBarNotification, a: Arbitro) {
        when (sbn.key) {
            claveLlamada -> { claveLlamada = null; a.quitar(TipoEstado.LLAMADA) }
            claveTiempo -> { claveTiempo = null; a.quitar(TipoEstado.TEMPORIZADOR) }
            claveNavegacion -> { claveNavegacion = null; a.quitar(TipoEstado.NAVEGACION) }
            claveGrabacion -> { claveGrabacion = null; a.quitar(TipoEstado.GRABACION) }
            else -> {
                vistos.remove(sbn.key)
                if (com.geol.pixelcaps.config.AppIsla.mensajesDe(sbn.packageName) != null) LectorMensajes.quitar(sbn, a)
            }
        }
    }

    /** Cambió el modo o las apps elegidas: se quita de la isla lo que ya no debe estar. */
    fun cambioModo(a: Arbitro) {
        if (!Config.actual.enIsla(com.geol.pixelcaps.config.AppIsla.LLAMADAS)) { claveLlamada = null; a.quitar(TipoEstado.LLAMADA) }
        if (Config.actual.modoNotificaciones == com.geol.pixelcaps.config.ModoNotificaciones.STOCK) Bandeja.vaciar(a)
    }

    private fun llamada(sbn: StatusBarNotification, a: Arbitro) {
        val n = sbn.notification
        val x = n.extras
        val tipoLlamada = x.getInt("android.callType", 0) // 1 entrante, 2 en curso, 3 filtrada
        val nombre = x.getParcelable("android.callPerson", Person::class.java)?.name?.toString()
            ?: x.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: "" // el nombre no se muestra en la píldora
        val entrante = tipoLlamada == 1 || tipoLlamada == 3
        // 2.3.0: la llamada entrante la muestra Android (enciende la pantalla y timbra como siempre).
        // La isla solo muestra la llamada en curso.
        if (entrante) {
            if (claveLlamada == sbn.key) { claveLlamada = null; a.quitar(TipoEstado.LLAMADA) }
            return
        }
        val corre = !entrante && n.`when` > 0 &&
            (x.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER) || tipoLlamada == 2)
        val colgar = x.getParcelable("android.hangUpIntent", PendingIntent::class.java)
            ?: x.getParcelable("android.declineIntent", PendingIntent::class.java)
            ?: n.actions?.firstOrNull { ac ->
                val t = ac.title?.toString()?.lowercase() ?: ""
                listOf("colgar", "finalizar", "rechazar", "hang up", "end", "decline").any { it in t }
            }?.actionIntent
        val persona = x.getParcelable("android.callPerson", Person::class.java)
        val aceptar = x.getParcelable("android.answerIntent", PendingIntent::class.java)
            ?: n.actions?.firstOrNull { ac ->
                val t = ac.title?.toString()?.lowercase() ?: ""
                listOf("contestar", "responder", "aceptar", "answer", "accept").any { it in t }
            }?.actionIntent
        claveLlamada = sbn.key
        a.fijar(
            Llamada(
                sbn.key, nombre, if (corre) n.`when` else 0L, entrante, colgar, n.contentIntent,
                aceptar = if (entrante) aceptar else null, foto = persona?.icon ?: n.getLargeIcon(), paquete = sbn.packageName,
                altavoz = if (entrante) null else n.actions?.firstOrNull { ac ->
                    val t = ac.title?.toString()?.lowercase() ?: ""
                    "altavoz" in t || "speaker" in t
                }?.actionIntent,
            ),
        )
    }

    /**
     * Android 16+: el Reloj usa MetricStyle ("android.metrics"). Cada métrica trae un Bundle
     * "value"; para tiempos: zeroElapsedRealtime (cuándo llega a cero, en elapsedRealtime) y
     * countDown. Se convierte a hora de reloj una sola vez, aquí.
     */
    private fun metrica(sbn: StatusBarNotification, x: Bundle): Tiempo? {
        val lista = x.getParcelableArrayList("android.metrics", Bundle::class.java) ?: return null
        val m = lista.getOrNull(x.getInt("android.metrics.criticalIndex", 0)) ?: lista.firstOrNull() ?: return null
        val v = m.getBundle("value") ?: return null
        val regresiva = v.getBoolean("countDown", false)
        val cero = v.getLong("zeroElapsedRealtime", 0L)
        // En pausa no hay punto cero y el Reloj manda "pausedDuration" (ms que faltan). Por si
        // otra versión usa otro nombre, se busca cualquier duración congelada.
        val pausaMs = if (v.containsKey("pausedDuration")) v.getLong("pausedDuration") else v.keySet().firstOrNull { k ->
            k != "zeroElapsedRealtime" && k != "_type" && k != "format" &&
                (k.contains("paus", true) || k.contains("duration", true) || k.contains("remaining", true) || k.contains("elapsed", true))
        }?.let { v.getLong(it, -1L) }?.takeIf { it >= 0 }
        val n = sbn.notification
        return if (cero > 0L && pausaMs == null) {
            val base = cero - android.os.SystemClock.elapsedRealtime() + System.currentTimeMillis()
            Tiempo(sbn.key, base, regresiva, corriendo = true, textoFijo = "", abrir = n.contentIntent)
        } else {
            val seg = (pausaMs ?: 0L) / 1000
            val texto = if (seg >= 3600) "%d:%02d:%02d".format(seg / 3600, seg / 60 % 60, seg % 60)
            else "%d:%02d".format(seg / 60, seg % 60)
            Tiempo(sbn.key, 0L, regresiva, corriendo = false, textoFijo = texto, abrir = n.contentIntent)
        }
    }

    private fun tiempo(sbn: StatusBarNotification, a: Arbitro) {
        val n = sbn.notification
        val x = n.extras
        metrica(sbn, x)?.let { claveTiempo = sbn.key; a.fijar(it); return }
        val corre = x.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER) && n.`when` > 0
        val fijo = (x.getCharSequence(Notification.EXTRA_TITLE) ?: x.getCharSequence(Notification.EXTRA_TEXT))
            ?.toString()?.let { t -> Regex("-?\\d{1,2}(:\\d{2}){1,2}").find(t)?.value ?: t.take(8) } ?: ""
        claveTiempo = sbn.key
        a.fijar(
            Tiempo(
                sbn.key, n.`when`, x.getBoolean(Notification.EXTRA_CHRONOMETER_COUNT_DOWN),
                corre, fijo, n.contentIntent,
            ),
        )
    }
}
