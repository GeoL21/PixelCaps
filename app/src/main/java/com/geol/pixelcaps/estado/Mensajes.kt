package com.geol.pixelcaps.estado

import android.app.Notification
import android.app.PendingIntent
import android.graphics.drawable.Icon
import com.geol.pixelcaps.config.AppIsla

/**
 * Un mensaje recibido. Vive SOLO en memoria mientras se muestra: el texto, el nombre y la foto
 * nunca se guardan en disco ni en registros.
 */
class Mensaje(
    /** Clave de la notificación (una por conversación). */
    val clave: String,
    val paquete: String,
    val app: AppIsla,
    /** Contacto o grupo. */
    val quien: String,
    /** Texto (en grupos, "Remitente: texto"). */
    val texto: String,
    val foto: Icon?,
    /** Acción de responder de la notificación (con su RemoteInput), si la trae. */
    val responder: Notification.Action?,
    /** Acción "Marcar como leído" de la notificación, si la trae. */
    val leido: Notification.Action?,
    /** Abrir el chat. */
    val abrir: PendingIntent?,
    /** Respuestas sugeridas (de la notificación o las inteligentes del sistema). */
    val sugerencias: List<CharSequence>,
)

/** Mensajes sin leer (en orden de llegada). [nuevos] cambia con cada mensaje que llega. */
class Mensajes(val lista: List<Mensaje>, val nuevos: Int) : Actividad {
    override val tipo get() = TipoEstado.MENSAJES
    val ultimo: Mensaje get() = lista.last()
}

/** Bandeja en memoria de los mensajes sin leer. Se usa solo desde el hilo principal. */
object Bandeja {
    private val lista = ArrayList<Mensaje>()
    private var llegados = 0

    val vacia get() = lista.isEmpty()

    fun agregar(m: List<Mensaje>, a: Arbitro) {
        if (m.isEmpty()) return
        lista.addAll(m)
        // Sin acumular sin fin si nadie los lee (solo memoria; se ven los últimos).
        while (lista.size > MAX) lista.removeAt(0)
        llegados++
        publicar(a)
    }

    /** Ya no hay mensajes de esta conversación (se leyeron, se respondió o se quitó la notificación). */
    fun quitarConversacion(clave: String, a: Arbitro) {
        if (lista.removeAll { it.clave == clave }) publicar(a)
    }

    fun vaciar(a: Arbitro) {
        lista.clear()
        a.quitar(TipoEstado.MENSAJES)
    }

    /** Claves de las conversaciones con mensajes sin leer. */
    fun conversaciones(): List<Mensaje> = lista.distinctBy { it.clave }

    private fun publicar(a: Arbitro) {
        if (lista.isEmpty()) { a.quitar(TipoEstado.MENSAJES); return }
        a.fijar(Mensajes(ArrayList(lista), llegados))
    }

    private const val MAX = 99
}
