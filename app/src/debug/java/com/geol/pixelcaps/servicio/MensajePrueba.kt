package com.geol.pixelcaps.servicio

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Person
import android.app.RemoteInput
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log

/**
 * SOLO EN LA VERSIÓN DE PRUEBA: publica un mensaje con el estilo de WhatsApp (MessagingStyle,
 * Responder con RemoteInput y Marcar como leído) para probar la isla sin otra persona. En la
 * prueba, las notificaciones de la propia app cuentan como WhatsApp (ver AppIsla.mensajesDe).
 */
object MensajePrueba {
    private const val CANAL = "mensajes_prueba"
    const val CLAVE = "respuesta"
    private val conversaciones = HashMap<String, MutableList<Notification.MessagingStyle.Message>>()

    fun publicar(c: Context, dato: String) {
        val (nombre, texto) = dato.split("|", limit = 2).let { it[0] to it.getOrElse(1) { "Hola" } }
        val nm = c.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CANAL, "Mensajes de prueba", NotificationManager.IMPORTANCE_HIGH))
        val persona = Person.Builder().setName(nombre).setKey(nombre).build()
        val lista = conversaciones.getOrPut(nombre) { ArrayList() }
        lista.add(Notification.MessagingStyle.Message(texto, System.currentTimeMillis(), persona))
        val id = nombre.hashCode()
        val estilo = Notification.MessagingStyle(Person.Builder().setName("Yo").setKey("yo").build())
        for (m in lista) estilo.addMessage(m)
        fun pi(accion: String, mutable: Boolean) = PendingIntent.getBroadcast(
            c, id * 3 + accion.length, Intent(c, RespuestaPrueba::class.java).setAction(accion).putExtra("id", id).putExtra("nombre", nombre),
            PendingIntent.FLAG_UPDATE_CURRENT or (if (mutable) PendingIntent.FLAG_MUTABLE else PendingIntent.FLAG_IMMUTABLE),
        )
        val responder = Notification.Action.Builder(null, "Responder", pi("responder", true))
            .addRemoteInput(RemoteInput.Builder(CLAVE).setLabel("Responder").build())
            .setSemanticAction(Notification.Action.SEMANTIC_ACTION_REPLY).build()
        val leido = Notification.Action.Builder(null, "Marcar como leído", pi("leido", false))
            .setSemanticAction(Notification.Action.SEMANTIC_ACTION_MARK_AS_READ).build()
        val n = Notification.Builder(c, CANAL)
            .setSmallIcon(com.geol.pixelcaps.R.drawable.tb_messages)
            .setStyle(estilo).setCategory(Notification.CATEGORY_MESSAGE)
            .addAction(responder).addAction(leido)
            .setContentIntent(c.packageManager.getLaunchIntentForPackage(c.packageName)?.let {
                PendingIntent.getActivity(c, id, it, PendingIntent.FLAG_IMMUTABLE)
            })
            .build()
        nm.notify(id, n)
    }

    fun olvidar(nombre: String) { conversaciones.remove(nombre) }
}

/** Recibe la respuesta o "leído" del mensaje de prueba. Solo registra el largo (nunca el texto). */
class RespuestaPrueba : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val id = i.getIntExtra("id", 0)
        if (i.action == "responder") {
            val largo = RemoteInput.getResultsFromIntent(i)?.getCharSequence(MensajePrueba.CLAVE)?.length ?: -1
            Log.i("PixelCaps", "Prueba: respuesta recibida ($largo caracteres)")
        } else Log.i("PixelCaps", "Prueba: marcado como leído")
        MensajePrueba.olvidar(i.getStringExtra("nombre") ?: "")
        c.getSystemService(android.app.NotificationManager::class.java).cancel(id)
    }
}
