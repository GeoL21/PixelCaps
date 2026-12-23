package com.geol.pixelcaps.servicio

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.content.edit
import com.geol.pixelcaps.config.AppIsla
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject

/**
 * Notificación doble: si el canal de una app elegida tiene importancia alta, la app también muestra
 * su ventana emergente (sale en la isla y arriba de la pantalla). Se detecta con el Ranking del
 * lector y se guarda SOLO paquete, ID y nombre del canal (nunca textos ni contactos).
 * La notificación original nunca se cancela ni se oculta.
 */
object RevisionDoble {

    /**
     * [conv]: si es el canal propio de una conversación (contacto prioritario o personalizado), su ID
     * de conversación; entonces [id] es el canal padre. Ese canal ignora el ajuste del padre, así
     * que "Arreglar" debe abrir la conversación, no el canal general.
     */
    class Canal(
        val app: AppIsla, val paquete: String, val id: String, val nombre: String, val alta: Boolean, val conv: String = "",
        /** Última vez que se vio una notificación en este canal (ms). */
        val visto: Long = System.currentTimeMillis(),
    ) {
        /**
         * Telegram y WhatsApp borran su canal y crean otro con un número nuevo al final cada vez
         * que se cambia un ajuste (por ejemplo `..._private_b9fad_-47…` → `..._b9fad_50…`). Con la
         * base sin ese número, el canal nuevo reemplaza al viejo en vez de quedar "doble" para siempre.
         */
        val clave get() = "$paquete|${base(id)}|$conv"
    }

    /** ID del canal sin el número de versión del final. */
    internal fun base(id: String): String = id.replace(Regex("[_-]+-?\\d+$"), "")

    /**
     * Canal que Telegram usa solo con Telegram abierto ("Por defecto en la app", `..._ia_...`). La isla
     * no muestra esos mensajes, así que nunca salen doble.
     */
    private fun soloAppAbierta(id: String) = "_ia_" in id

    /** Apps cuyo último mensaje llegó por un canal que sale doble (solo en memoria). */
    private val ultimoDoble = HashSet<AppIsla>()

    /** Un canal que no da señales en este tiempo probablemente ya no existe: se olvida. */
    private const val OLVIDAR_MS = 14L * 24 * 60 * 60 * 1000

    /** Estado de una app en la lista de revisión. */
    sealed interface Estado {
        /** Comprobado con una notificación real: sale solo en la isla. */
        object Listo : Estado
        /** Comprobado: el canal [canal] todavía muestra su ventana. */
        class Doble(val canal: String) : Estado
        /**
         * El usuario tocó "Arreglar" y aún no llega otra notificación para confirmarlo (Android no
         * deja leer los ajustes de otra app: solo se ve con cada notificación).
         */
        object Revisado : Estado
        /** Aún no llegó ninguna notificación de esta app desde que se instaló PixelCaps. */
        object SinComprobar : Estado
    }

    private const val PREFS = "doble"
    private var cargado = false
    private val canales = LinkedHashMap<String, Canal>()
    private val ahoraNo = HashSet<AppIsla>()
    /** Apps en las que se tocó "Arreglar" y falta que una notificación lo confirme. */
    private val revisados = HashSet<AppIsla>()
    /** Canales que el usuario abrió con "Arreglar" (para reactivarlos al volver a Stock). */
    private val cambiados = LinkedHashMap<String, Canal>()

    private val _version = MutableStateFlow(0)
    /** Cambia cada vez que cambia algo (la pantalla de Ajustes se redibuja sola). */
    val version: StateFlow<Int> = _version

    private fun cargar(ctx: Context) {
        if (cargado) return
        cargado = true
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        fun lista(k: String, destino: MutableMap<String, Canal>) {
            val a = runCatching { JSONArray(p.getString(k, "[]")) }.getOrNull() ?: return
            for (i in 0 until a.length()) {
                val o = a.optJSONObject(i) ?: continue
                val app = AppIsla.entries.firstOrNull { it.name == o.optString("app") } ?: continue
                val c = Canal(
                    app, o.optString("paquete"), o.optString("id"), o.optString("nombre"), o.optBoolean("alta"), o.optString("conv"),
                    o.optLong("visto", System.currentTimeMillis()),
                )
                // Con la clave por base, de dos versiones del mismo canal queda la vista más tarde.
                val antes = destino[c.clave]
                if (antes == null || c.visto >= antes.visto) destino[c.clave] = c
            }
        }
        // Versión 2: las conversaciones se guardan con su canal padre + ID de conversación. Lo visto
        // antes (con el ID suelto de la conversación) se descarta y se vuelve a ver con cada notificación.
        // 2.5.0: lo guardado antes podía ser un canal que la app ya borró (Telegram cambia el número
        // del canal al tocar un ajuste) y quedaba "doble" para siempre. Se olvida una vez: los canales
        // se vuelven a aprender de las próximas notificaciones, con su importancia real. (Versión 4:
        // también se olvida el canal "en la app" de Telegram, que ya no cuenta.)
        if (p.getInt("version", 1) >= 4) lista("canales", canales)
        // 2.3.0: las llamadas entrantes ya no salen en la isla; su ventana emergente debe quedar
        // encendida (es la que prende la pantalla al timbrar). Se olvida lo visto de llamadas;
        // lo ya "arreglado" sigue en la lista de Stock para poder reactivarlo.
        canales.values.removeAll { it.app == AppIsla.LLAMADAS }
        canales.values.removeAll { soloAppAbierta(it.id) }
        val ahora = System.currentTimeMillis()
        canales.values.removeAll { ahora - it.visto > OLVIDAR_MS }
        lista("cambiados", cambiados)
        fun apps(k: String) = p.getString(k, "")?.split(',')?.mapNotNull { n -> AppIsla.entries.firstOrNull { it.name == n } }.orEmpty()
        ahoraNo.addAll(apps("ahoraNo"))
        revisados.addAll(apps("revisados"))
    }

    private fun guardar(ctx: Context) {
        fun json(m: Map<String, Canal>) = JSONArray(m.values.map { c ->
            JSONObject().put("app", c.app.name).put("paquete", c.paquete).put("id", c.id).put("nombre", c.nombre).put("alta", c.alta).put("conv", c.conv).put("visto", c.visto)
        }).toString()
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit {
            putInt("version", 4)
            putString("canales", json(canales))
            putString("cambiados", json(cambiados))
            putString("ahoraNo", ahoraNo.joinToString(",") { it.name })
            putString("revisados", revisados.joinToString(",") { it.name })
        }
        _version.value++
    }

    /**
     * Mira el canal de [sbn] (de [app]) en el Ranking. Devuelve true si sale doble (importancia alta).
     * También se llama cuando cambia el Ranking (por ejemplo, al volver de "Arreglar").
     */
    fun observar(ctx: Context, app: AppIsla, sbn: StatusBarNotification, ranking: NotificationListenerService.RankingMap?, nueva: Boolean = false): Boolean {
        cargar(ctx)
        val r = NotificationListenerService.Ranking()
        if (ranking == null || !ranking.getRanking(sbn.key, r)) return doble(ctx, app)
        val ch = r.channel ?: return doble(ctx, app)
        if (soloAppAbierta(ch.id)) { if (nueva) ultimoDoble.remove(app); return false }
        val alta = ch.importance >= NotificationManager.IMPORTANCE_HIGH
        if (nueva) { if (alta) ultimoDoble.add(app) else ultimoDoble.remove(app) }
        val conv = ch.conversationId
        val c = if (conv != null && ch.parentChannelId != null) {
            Canal(app, sbn.packageName, ch.parentChannelId!!, ch.name?.toString() ?: ch.id, alta, conv)
        } else Canal(app, sbn.packageName, ch.id, ch.name?.toString() ?: ch.id, alta)
        val antes = canales[c.clave]
        // Al revisar la cortina solo se ponen al día los canales ya conocidos (vistos con un mensaje de la isla).
        if (!nueva && antes == null) return alta
        // Llegó una notificación real: ya no hace falta el "Revisado" provisional.
        val confirma = revisados.remove(app)
        // También se guarda si cambió el ID (canal nuevo de la misma base) o pasó un día (para "visto").
        if (confirma || antes == null || antes.alta != alta || antes.nombre != c.nombre || antes.id != c.id ||
            c.visto - antes.visto > 24L * 60 * 60 * 1000
        ) {
            canales[c.clave] = c
            // Arreglado: ya puede volver a avisar si algún día vuelve a salir doble.
            if (!alta && canales.values.none { it.app == app && it.alta }) ahoraNo.remove(app)
            guardar(ctx)
        }
        return alta
    }

    /** ¿Algún canal conocido de [app] sale doble? */
    fun doble(ctx: Context, app: AppIsla): Boolean {
        cargar(ctx)
        return canales.values.any { it.app == app && it.alta }
    }

    /**
     * ¿Hay que mostrar el aviso en la isla? Solo si el mensaje que acaba de llegar salió doble (no
     * por lo guardado de otro canal) y sin "Ahora no".
     */
    fun avisar(ctx: Context, app: AppIsla): Boolean = app in ultimoDoble && doble(ctx, app) && app !in ahoraNo

    fun ahoraNo(ctx: Context, app: AppIsla) {
        cargar(ctx)
        if (ahoraNo.add(app)) guardar(ctx)
    }

    fun estado(ctx: Context, app: AppIsla): Estado {
        cargar(ctx)
        val de = canales.values.filter { it.app == app }
        val alta = de.firstOrNull { it.alta }
        return when {
            app in revisados -> Estado.Revisado
            alta != null -> Estado.Doble(alta.nombre)
            de.isEmpty() -> Estado.SinComprobar
            else -> Estado.Listo
        }
    }

    /**
     * "Arreglar": abre directo el canal que sale doble para apagar "Mostrar en pantalla" (si no se
     * conoce el canal, los ajustes de notificaciones de la app).
     */
    fun arreglar(ctx: Context, app: AppIsla) {
        cargar(ctx)
        val c = canales.values.firstOrNull { it.app == app && it.alta }
        val paquete = c?.paquete ?: instalado(ctx, app) ?: return
        // Canal desconocido: se recuerda la app entera (id vacío) para la lista de Stock.
        val cambio = c ?: Canal(app, paquete, "", "", false)
        cambiados[cambio.clave] = cambio
        // Se da por arreglado: si sigue saliendo doble, el próximo mensaje de ese canal lo vuelve a marcar.
        if (c != null) canales[c.clave] = Canal(c.app, c.paquete, c.id, c.nombre, false, c.conv)
        ultimoDoble.remove(app)
        revisados.add(app)
        guardar(ctx)
        abrirCanal(ctx, paquete, c?.id, c?.conv)
    }

    /** Paquete instalado de [app] (para abrir sus ajustes cuando aún no se vio ningún canal). */
    private fun instalado(ctx: Context, app: AppIsla): String? {
        val candidatos = if (app == AppIsla.LLAMADAS) listOf("com.google.android.dialer", "com.android.dialer") else app.paquetes.toList()
        return candidatos.firstOrNull { runCatching { ctx.packageManager.getPackageInfo(it, 0) }.isSuccess }
    }

    fun abrirCanal(ctx: Context, paquete: String, canal: String?, conv: String? = null) {
        val i = if (!canal.isNullOrEmpty()) Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, paquete).putExtra(Settings.EXTRA_CHANNEL_ID, canal)
            .apply { if (!conv.isNullOrEmpty()) putExtra(Settings.EXTRA_CONVERSATION_ID, conv) }
        else Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, paquete)
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { ctx.startActivity(i) }
    }

    /** Canales que se cambiaron con "Arreglar" (para la lista de Stock). */
    fun cambiados(ctx: Context): List<Canal> { cargar(ctx); return cambiados.values.toList() }

    /** Reactivar en Stock: abre el canal y lo quita de la lista. */
    fun reactivar(ctx: Context, c: Canal) {
        cargar(ctx)
        cambiados.remove(c.clave)
        guardar(ctx)
        abrirCanal(ctx, c.paquete, c.id, c.conv)
    }
}
