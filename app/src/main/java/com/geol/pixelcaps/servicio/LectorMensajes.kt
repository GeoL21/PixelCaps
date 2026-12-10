package com.geol.pixelcaps.servicio

import android.app.Notification
import android.app.Person
import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.geol.pixelcaps.config.AppIsla
import com.geol.pixelcaps.config.Config
import com.geol.pixelcaps.estado.Arbitro
import com.geol.pixelcaps.estado.Bandeja
import com.geol.pixelcaps.estado.Mensaje

/**
 * Mensajes de WhatsApp y Telegram para la isla (solo en el modo "Todo en la isla" y de las apps
 * marcadas). Nada de lo que se lee aquí se guarda ni se escribe en registros.
 */
object LectorMensajes {

    /** Hora del último mensaje ya contado de cada conversación (para no contar dos veces). */
    private val vistoHasta = object : LinkedHashMap<String, Long>(32, 0.75f, true) {
        override fun removeEldestEntry(e: MutableMap.MutableEntry<String, Long>?) = size > 200
    }
    /** Conversaciones sin estilo de mensajes: huella del último texto. */
    private val huellas = HashMap<String, Int>()

    /** @return true si la notificación era de una app de mensajes (aunque no se haya mostrado). */
    fun procesar(
        sbn: StatusBarNotification, a: Arbitro, inicial: Boolean, paqueteFrente: String?,
        ranking: NotificationListenerService.RankingMap?,
    ): Boolean {
        val app = AppIsla.mensajesDe(sbn.packageName) ?: return false
        if (!Config.actual.enIsla(app)) return true
        val n = sbn.notification
        if ((n.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return true
        if ((n.flags and Notification.FLAG_ONGOING_EVENT) != 0 || (n.flags and Notification.FLAG_FOREGROUND_SERVICE) != 0) return true
        val x = n.extras
        val nuevos = nuevosMensajes(sbn, x)
        // Al conectar se marca lo que ya había (sin mostrarlo); con la app abierta, tampoco se muestra.
        if (inicial || nuevos.isEmpty() || sbn.packageName == paqueteFrente) return true

        val grupo = x.getBoolean(Notification.EXTRA_IS_GROUP_CONVERSATION) ||
            x.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE) != null
        val titulo = (x.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE) ?: x.getCharSequence(Notification.EXTRA_TITLE))?.toString() ?: ""
        val acciones = n.actions.orEmpty()
        val responder = acciones.firstOrNull { it.semanticAction == Notification.Action.SEMANTIC_ACTION_REPLY && !it.remoteInputs.isNullOrEmpty() }
            ?: acciones.firstOrNull { ac -> ac.remoteInputs?.any { it.allowFreeFormInput } == true }
        val leido = acciones.firstOrNull { it.semanticAction == Notification.Action.SEMANTIC_ACTION_MARK_AS_READ }
            ?: acciones.firstOrNull { ac ->
                val t = ac.title?.toString()?.lowercase() ?: ""
                ac.remoteInputs.isNullOrEmpty() && listOf("leído", "leido", "read").any { it in t }
            }
        val sugerencias = sugerencias(sbn, responder, ranking)
        val lista = nuevos.map { (quien, texto, foto) ->
            Mensaje(
                clave = sbn.key, paquete = sbn.packageName, app = app,
                quien = if (grupo) titulo.ifEmpty { quien } else quien.ifEmpty { titulo },
                texto = if (grupo && quien.isNotEmpty() && quien != titulo) "$quien: $texto" else texto,
                foto = foto ?: n.getLargeIcon(),
                responder = responder, leido = leido, abrir = n.contentIntent, sugerencias = sugerencias,
            )
        }
        Bandeja.agregar(lista, a)
        return true
    }

    /** Mensajes que aún no se contaron: (remitente, texto, foto). Los propios se ignoran. */
    private fun nuevosMensajes(sbn: StatusBarNotification, x: Bundle): List<Triple<String, String, android.graphics.drawable.Icon?>> {
        val estilo = x.getParcelableArray(Notification.EXTRA_MESSAGES, android.os.Parcelable::class.java)
        if (estilo != null && estilo.isNotEmpty()) {
            val mensajes = Notification.MessagingStyle.Message.getMessagesFromBundleArray(estilo)
            val yo = x.getParcelable(Notification.EXTRA_MESSAGING_PERSON, Person::class.java)
            val conocida = vistoHasta[sbn.key]
            val desde = conocida ?: Long.MIN_VALUE
            vistoHasta[sbn.key] = maxOf(desde, mensajes.maxOfOrNull { it.timestamp } ?: desde)
            fun propio(p: Person?): Boolean = p == null || (yo != null &&
                ((p.key != null && p.key == yo.key) || (p.key == null && p.name?.toString() == yo.name?.toString())))
            val ajenos = mensajes.filter { m -> m.timestamp > desde && !propio(m.senderPerson) && !m.text.isNullOrBlank() }
            // Conversación que no se conocía (por ejemplo, recién pasado a "Todo en la isla"): solo el último.
            return (if (conocida == null) ajenos.takeLast(1) else ajenos)
                .map { m -> Triple(m.senderPerson?.name?.toString() ?: "", m.text.toString(), m.senderPerson?.icon) }
        }
        // Sin estilo de mensajes: un mensaje nuevo si cambió el texto.
        val titulo = x.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: return emptyList()
        val texto = x.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.takeIf { it.isNotBlank() } ?: return emptyList()
        val huella = (titulo + "\u0000" + texto).hashCode()
        if (huellas[sbn.key] == huella) return emptyList()
        huellas[sbn.key] = huella
        return listOf(Triple(titulo, texto, null))
    }

    /** Respuestas sugeridas: las de la propia notificación o, si no, las inteligentes del sistema. */
    private fun sugerencias(
        sbn: StatusBarNotification, responder: Notification.Action?, ranking: NotificationListenerService.RankingMap?,
    ): List<CharSequence> {
        val propias = responder?.remoteInputs?.flatMap { it.choices?.toList().orEmpty() }.orEmpty()
        if (propias.isNotEmpty()) return propias
        val r = NotificationListenerService.Ranking()
        if (ranking != null && ranking.getRanking(sbn.key, r)) return r.smartReplies.orEmpty()
        return emptyList()
    }

    /** Se quitó la notificación (se leyó en el teléfono, se respondió…): fuera de la bandeja. */
    fun quitar(sbn: StatusBarNotification, a: Arbitro) {
        huellas.remove(sbn.key)
        Bandeja.quitarConversacion(sbn.key, a)
    }

    /**
     * Intent con la respuesta para la acción [ac]. [eleccion]: la tocó entre las sugeridas.
     * El texto solo vive en este Intent (no se guarda).
     */
    fun intentRespuesta(ac: Notification.Action, texto: CharSequence, eleccion: Boolean): Intent? {
        val entradas = ac.remoteInputs ?: return null
        val i = Intent()
        val datos = Bundle()
        for (e in entradas) datos.putCharSequence(e.resultKey, texto)
        RemoteInput.addResultsToIntent(entradas, i, datos)
        RemoteInput.setResultsSource(i, if (eleccion) RemoteInput.SOURCE_CHOICE else RemoteInput.SOURCE_FREE_FORM_INPUT)
        return i
    }

    /** ¿Hace falta desbloquear para responder? (entonces se abre el chat y el sistema lo pide). */
    fun pideDesbloqueo(ctx: Context, ac: Notification.Action): Boolean {
        val bloqueado = ctx.getSystemService(android.app.KeyguardManager::class.java)?.isKeyguardLocked == true
        return bloqueado && ac.isAuthenticationRequired
    }
}
