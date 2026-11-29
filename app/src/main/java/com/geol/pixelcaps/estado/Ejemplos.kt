package com.geol.pixelcaps.estado

import android.app.Notification
import android.app.RemoteInput
import android.content.Context
import android.os.SystemClock
import com.geol.pixelcaps.R
import com.geol.pixelcaps.config.Colores

/**
 * Actividades de ejemplo: para la vista previa de la configuración y las pruebas por adb.
 * Los mensajes de ejemplo traen acciones (sin destino) para mostrar Responder / Marcar como leído.
 */
object Ejemplos {
    fun musica(ctx: Context, sonando: Boolean = true) = Musica(
        "com.geol.pixelcaps", ctx.getString(R.string.ejemplo_cancion), ctx.getString(R.string.ejemplo_artista), null,
        sonando, 75_000L, 210_000L, 1f, SystemClock.elapsedRealtime(), null,
    )

    private fun acciones(ctx: Context): Pair<Notification.Action, Notification.Action> {
        val responder = Notification.Action.Builder(null, ctx.getString(R.string.mensaje_responder), null)
            .addRemoteInput(RemoteInput.Builder("respuesta").setLabel(ctx.getString(R.string.responder_pista)).build())
            .build()
        val leido = Notification.Action.Builder(null, ctx.getString(R.string.mensaje_leido), null)
            .setSemanticAction(Notification.Action.SEMANTIC_ACTION_MARK_AS_READ)
            .build()
        return responder to leido
    }

    fun telegram(ctx: Context): Mensaje {
        val (r, l) = acciones(ctx)
        return Mensaje(TipoEstado.TELEGRAM, "e1", ctx.getString(R.string.ejemplo_ana), ctx.getString(R.string.ejemplo_mensaje_telegram),
            null, Colores.TELEGRAM, "org.telegram.messenger", null, responder = r, leido = l)
    }

    fun whatsapp(ctx: Context): Mensaje {
        val (r, l) = acciones(ctx)
        return Mensaje(TipoEstado.WHATSAPP, "e2", ctx.getString(R.string.ejemplo_familia), ctx.getString(R.string.ejemplo_mensaje_whatsapp),
            null, Colores.WHATSAPP, "com.whatsapp", null, responder = r, leido = l)
    }

    fun otras(ctx: Context) = Mensaje(TipoEstado.OTRAS, "e5", ctx.getString(R.string.ejemplo_calendario),
        ctx.getString(R.string.ejemplo_mensaje_otras), null, 0, "com.google.android.calendar", null)

    fun llamada(ctx: Context) = Llamada("e3", ctx.getString(R.string.ejemplo_ana), System.currentTimeMillis() - 83_000L, false, null, null)
    fun tiempo() = Tiempo("e4", System.currentTimeMillis() + 5 * 60_000L, true, true, "", null)
    fun carga() = Carga(64, true)
}
