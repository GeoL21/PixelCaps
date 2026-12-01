package com.geol.pixelcaps.servicio

import android.app.Notification
import android.app.PendingIntent
import android.app.Person
import android.os.Bundle
import android.os.Parcelable
import android.service.notification.StatusBarNotification
import com.geol.pixelcaps.config.Colores
import com.geol.pixelcaps.config.Config
import com.geol.pixelcaps.estado.Arbitro
import com.geol.pixelcaps.estado.Llamada
import com.geol.pixelcaps.estado.Mensaje
import com.geol.pixelcaps.estado.Tiempo
import com.geol.pixelcaps.estado.TipoEstado

/** Convierte notificaciones en actividades de la isla. */
object LectorNotificaciones {

    private const val RELOJ = "com.google.android.deskclock"
    private const val GMS = "com.google.android.gms"
    private const val MAPS = "com.google.android.apps.maps"
    private const val SYSTEMUI = "com.android.systemui"
    private const val CANAL_QUICK_SHARE = "nearby_sharing_file"
    private val TELEGRAM = setOf("org.telegram.messenger", "org.telegram.messenger.web")
    private val WHATSAPP = setOf("com.whatsapp", "com.whatsapp.w4b")

    /**
     * Última versión vista de cada notificación de mensajes, para no repetir. Solo se guarda una
     * huella (hash) del remitente y el texto: el contenido de los mensajes no se conserva.
     */
    private val vistos = HashMap<String, Int>()
    private var claveLlamada: String? = null
    private var claveTiempo: String? = null
    private var claveNavegacion: String? = null
    private var claveGrabacion: String? = null

    /** @param inicial true al reconstruir el estado al conectar: no se muestran mensajes viejos. */
    fun procesar(sbn: StatusBarNotification, a: Arbitro, inicial: Boolean, paqueteFrente: String?) {
        val n = sbn.notification
        val x = n.extras
        val pkg = sbn.packageName

        if (n.category == Notification.CATEGORY_CALL || x.containsKey("android.callType")) {
            llamada(sbn, a); return
        }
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
        if (pkg == SYSTEMUI && n.channelId?.contains("screen_record", true) == true && (n.flags and Notification.FLAG_ONGOING_EVENT) != 0) {
            grabacion(sbn, a); return
        }
        if (pkg == GMS && n.channelId == CANAL_QUICK_SHARE) {
            archivo(sbn, a, inicial); return
        }

        val tipo = when (pkg) {
            in TELEGRAM -> TipoEstado.TELEGRAM
            in WHATSAPP -> TipoEstado.WHATSAPP
            in Config.actual.apps -> TipoEstado.OTRAS
            else -> return
        }
        if (inicial) { recordar(sbn); return }
        // Stock: los mensajes quedan solo como notificación normal de Android.
        if (!Config.actual.mensajesEnIsla) return
        if ((n.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return
        if ((n.flags and Notification.FLAG_ONGOING_EVENT) != 0) return
        if (n.category == Notification.CATEGORY_TRANSPORT || n.category == Notification.CATEGORY_PROGRESS) return
        if (pkg == paqueteFrente) { recordar(sbn); return } // ya estás en esa app

        val (nombre, texto) = nombreYTexto(x) ?: return
        val firma = "$nombre|$texto".hashCode()
        if (vistos[sbn.key] == firma) return // actualización sin mensaje nuevo
        vistos[sbn.key] = firma
        if (vistos.size > 200) vistos.clear()

        val color = when (tipo) {
            TipoEstado.TELEGRAM -> Colores.TELEGRAM
            TipoEstado.WHATSAPP -> Colores.WHATSAPP
            else -> n.color.takeIf { it != Notification.COLOR_DEFAULT && it != 0 }?.let { it or 0xFF000000.toInt() } ?: 0 // 0 = usar el acento
        }
        a.temporal(
            Mensaje(
                tipo, sbn.key, nombre, texto, n.smallIcon, color, pkg, n.contentIntent, fotoDe(x) ?: n.getLargeIcon(), sbn.postTime,
                responder = accionResponder(n), leido = accionLeido(n),
            ),
        )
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
        val detener = n.actions?.firstOrNull()?.actionIntent ?: n.contentIntent
        claveGrabacion = sbn.key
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
            else -> vistos.remove(sbn.key)
        }
    }

    private fun recordar(sbn: StatusBarNotification) {
        nombreYTexto(sbn.notification.extras)?.let { (n, t) -> vistos[sbn.key] = "$n|$t".hashCode() }
    }

    /** La acción de respuesta rápida: la que trae un RemoteInput de texto libre. */
    private fun accionResponder(n: Notification): Notification.Action? =
        n.actions?.firstOrNull { ac -> ac.remoteInputs?.any { it.allowFreeFormInput } == true }

    /** "Marcar como leído": por su acción semántica o, si la app no la declara, por el título. */
    private fun accionLeido(n: Notification): Notification.Action? =
        n.actions?.firstOrNull { it.semanticAction == Notification.Action.SEMANTIC_ACTION_MARK_AS_READ }
            ?: n.actions?.firstOrNull { ac ->
                val t = ac.title?.toString()?.lowercase() ?: ""
                ac.remoteInputs.isNullOrEmpty() && listOf("leído", "leido", "read").any { it in t }
            }

    /** Foto del remitente del último mensaje (MessagingStyle), si la trae. */
    private fun fotoDe(x: Bundle): android.graphics.drawable.Icon? {
        val ultimo = x.getParcelableArray(Notification.EXTRA_MESSAGES, Parcelable::class.java)?.lastOrNull() as? Bundle ?: return null
        return ultimo.getParcelable("sender_person", Person::class.java)?.icon
    }

    /** Remitente y texto del último mensaje (MessagingStyle si existe; si no, título y texto). */
    private fun nombreYTexto(x: Bundle): Pair<String, String>? {
        val mensajes = x.getParcelableArray(Notification.EXTRA_MESSAGES, Parcelable::class.java)
        val ultimo = mensajes?.lastOrNull() as? Bundle
        val conversacion = x.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)?.toString()
        if (ultimo != null) {
            val texto = ultimo.getCharSequence("text")?.toString()
            val remitente = ultimo.getParcelable("sender_person", Person::class.java)?.name?.toString()
                ?: ultimo.getCharSequence("sender")?.toString()
            if (!texto.isNullOrBlank()) {
                val nombre = when {
                    conversacion != null && remitente != null && remitente != conversacion -> "$conversacion · $remitente"
                    conversacion != null -> conversacion
                    remitente != null -> remitente
                    else -> x.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: ""
                }
                return nombre to texto
            }
        }
        val titulo = x.getCharSequence(Notification.EXTRA_TITLE)?.toString()
        val texto = (x.getCharSequence(Notification.EXTRA_TEXT) ?: x.getCharSequence(Notification.EXTRA_BIG_TEXT))?.toString()
        if (titulo.isNullOrBlank() && texto.isNullOrBlank()) return null
        return (titulo ?: "") to (texto ?: "")
    }

    private fun llamada(sbn: StatusBarNotification, a: Arbitro) {
        val n = sbn.notification
        val x = n.extras
        val tipoLlamada = x.getInt("android.callType", 0) // 1 entrante, 2 en curso, 3 filtrada
        val nombre = x.getParcelable("android.callPerson", Person::class.java)?.name?.toString()
            ?: x.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: "" // el nombre no se muestra en la píldora
        val entrante = tipoLlamada == 1 || tipoLlamada == 3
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
