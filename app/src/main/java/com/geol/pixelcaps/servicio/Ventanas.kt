package com.geol.pixelcaps.servicio

import android.app.NotificationManager
import android.content.Context
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.geol.pixelcaps.config.Config
import org.json.JSONArray
import org.json.JSONObject

/**
 * Chats que todavía sacan la ventana emergente de Android (importancia alta) mientras los
 * mensajes van en la isla: así se ven dos veces. Se anotan al llegar un mensaje y se borran
 * cuando un mensaje de ese chat llega sin ventana (o al abrir su ajuste desde PixelCaps).
 * Solo se guarda el nombre del canal (contacto o categoría), nunca el texto de los mensajes.
 */
object Ventanas {
    data class Chat(val paquete: String, val canal: String, val nombre: String)

    private const val ARCHIVO = "ventanas"
    private const val CLAVE = "chats"
    private val MENSAJERIA = setOf("com.whatsapp", "com.whatsapp.w4b", "org.telegram.messenger", "org.telegram.messenger.web")

    fun revisar(ctx: Context, sbn: StatusBarNotification, rm: NotificationListenerService.RankingMap?) {
        if (!Config.actual.mensajesEnIsla || rm == null) return
        val pkg = sbn.packageName
        if (pkg !in MENSAJERIA && pkg !in Config.actual.apps) return
        val n = sbn.notification
        if ((n.flags and android.app.Notification.FLAG_GROUP_SUMMARY) != 0) return
        if ((n.flags and android.app.Notification.FLAG_ONGOING_EVENT) != 0) return
        val r = NotificationListenerService.Ranking()
        if (!rm.getRanking(sbn.key, r)) return
        val canal = r.channel ?: return
        val lista = leer(ctx).toMutableList()
        val antes = lista.size
        lista.removeAll { it.paquete == pkg && it.canal == canal.id }
        if (r.importance >= NotificationManager.IMPORTANCE_HIGH) lista.add(0, Chat(pkg, canal.id, canal.name?.toString() ?: canal.id))
        if (lista.size != antes || r.importance >= NotificationManager.IMPORTANCE_HIGH) guardar(ctx, lista.take(20))
    }

    fun leer(ctx: Context): List<Chat> {
        val s = prefs(ctx).getString(CLAVE, null) ?: return emptyList()
        return runCatching {
            val a = JSONArray(s)
            (0 until a.length()).map { i -> a.getJSONObject(i).let { Chat(it.getString("p"), it.getString("c"), it.getString("n")) } }
        }.getOrDefault(emptyList())
    }

    fun quitar(ctx: Context, c: Chat) = guardar(ctx, leer(ctx).filterNot { it.paquete == c.paquete && it.canal == c.canal })

    private fun guardar(ctx: Context, l: List<Chat>) {
        val a = JSONArray()
        for (c in l) a.put(JSONObject().put("p", c.paquete).put("c", c.canal).put("n", c.nombre))
        prefs(ctx).edit().putString(CLAVE, a.toString()).apply()
    }

    fun prefs(ctx: Context) = ctx.getSharedPreferences(ARCHIVO, Context.MODE_PRIVATE)
}
