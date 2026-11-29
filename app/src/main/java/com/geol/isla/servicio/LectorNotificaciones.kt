package com.geol.isla.servicio

import android.app.Notification
import android.app.PendingIntent
import android.app.Person
import android.os.Bundle
import android.os.Parcelable
import android.service.notification.StatusBarNotification
import com.geol.isla.config.AppsElegidas
import com.geol.isla.config.Paleta
import com.geol.isla.estado.Arbitro
import com.geol.isla.estado.Llamada
import com.geol.isla.estado.Mensaje
import com.geol.isla.estado.Tiempo
import com.geol.isla.estado.TipoEstado

/** Convierte notificaciones en actividades de la isla. */
object LectorNotificaciones {

    private const val RELOJ = "com.google.android.deskclock"
    private val TELEGRAM = setOf("org.telegram.messenger", "org.telegram.messenger.web")
    private val WHATSAPP = setOf("com.whatsapp", "com.whatsapp.w4b")

    /** Última versión vista de cada notificación de mensajes, para no repetir. */
    private val vistos = HashMap<String, String>()
    private var claveLlamada: String? = null
    private var claveTiempo: String? = null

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

        val tipo = when (pkg) {
            in TELEGRAM -> TipoEstado.TELEGRAM
            in WHATSAPP -> TipoEstado.WHATSAPP
            in AppsElegidas.paquetes -> TipoEstado.OTRAS
            else -> return
        }
        if (inicial) { recordar(sbn); return }
        if ((n.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return
        if ((n.flags and Notification.FLAG_ONGOING_EVENT) != 0) return
        if (n.category == Notification.CATEGORY_TRANSPORT || n.category == Notification.CATEGORY_PROGRESS) return
        if (pkg == paqueteFrente) { recordar(sbn); return } // ya estás en esa app

        val (nombre, texto) = nombreYTexto(x) ?: return
        val firma = "$nombre|$texto"
        if (vistos[sbn.key] == firma) return // actualización sin mensaje nuevo
        vistos[sbn.key] = firma
        if (vistos.size > 200) vistos.clear()

        val color = when (tipo) {
            TipoEstado.TELEGRAM -> Paleta.telegram
            TipoEstado.WHATSAPP -> Paleta.whatsapp
            else -> n.color.takeIf { it != Notification.COLOR_DEFAULT && it != 0 }?.let { it or 0xFF000000.toInt() } ?: Paleta.acento
        }
        a.temporal(Mensaje(tipo, sbn.key, nombre, texto, n.smallIcon, color, pkg, n.contentIntent))
    }

    fun quitar(sbn: StatusBarNotification, a: Arbitro) {
        when (sbn.key) {
            claveLlamada -> { claveLlamada = null; a.quitar(TipoEstado.LLAMADA) }
            claveTiempo -> { claveTiempo = null; a.quitar(TipoEstado.TEMPORIZADOR) }
            else -> vistos.remove(sbn.key)
        }
    }

    private fun recordar(sbn: StatusBarNotification) {
        nombreYTexto(sbn.notification.extras)?.let { (n, t) -> vistos[sbn.key] = "$n|$t" }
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
            ?: x.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: "Llamada"
        val entrante = tipoLlamada == 1 || tipoLlamada == 3
        val corre = !entrante && n.`when` > 0 &&
            (x.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER) || tipoLlamada == 2)
        val colgar = x.getParcelable("android.hangUpIntent", PendingIntent::class.java)
            ?: x.getParcelable("android.declineIntent", PendingIntent::class.java)
            ?: n.actions?.firstOrNull { ac ->
                val t = ac.title?.toString()?.lowercase() ?: ""
                listOf("colgar", "finalizar", "rechazar", "hang up", "end", "decline").any { it in t }
            }?.actionIntent
        claveLlamada = sbn.key
        a.fijar(Llamada(sbn.key, nombre, if (corre) n.`when` else 0L, entrante, colgar, n.contentIntent))
    }

    private fun tiempo(sbn: StatusBarNotification, a: Arbitro) {
        val n = sbn.notification
        val x = n.extras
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
