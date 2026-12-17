package com.geol.pixelcaps.estado

import android.content.Context
import android.os.SystemClock
import com.geol.pixelcaps.R

/**
 * Actividades de ejemplo: para la vista previa de la configuración y las pruebas por adb.
 */
object Ejemplos {
    fun musica(ctx: Context, sonando: Boolean = true) = Musica(
        "com.geol.pixelcaps", ctx.getString(R.string.ejemplo_cancion), ctx.getString(R.string.ejemplo_artista), null,
        sonando, 75_000L, 210_000L, 1f, SystemClock.elapsedRealtime(), null,
    )

    fun llamada(ctx: Context) = Llamada("e3", ctx.getString(R.string.ejemplo_ana), System.currentTimeMillis() - 83_000L, false, null, null)
    fun tiempo() = Tiempo("e4", System.currentTimeMillis() + 5 * 60_000L, true, true, "", null)
    fun carga() = Carga(64, true)

    /** Mensaje de ejemplo (solo en la isla: no crea ninguna notificación del sistema). */
    fun mensaje(ctx: Context, app: com.geol.pixelcaps.config.AppIsla): Mensaje {
        val tg = app == com.geol.pixelcaps.config.AppIsla.TELEGRAM
        return Mensaje(
            CLAVE_EJEMPLO + app.name, app.paquetes.first(), app,
            ctx.getString(if (tg) R.string.ejemplo_tg_quien else R.string.ejemplo_wa_quien),
            ctx.getString(if (tg) R.string.ejemplo_tg_texto else R.string.ejemplo_wa_texto),
            null, null, null, null, emptyList(),
        )
    }

    /** Ejemplo de una app agregada (Otra app): su nombre y un texto de muestra. */
    fun mensajeExtra(ctx: Context, paquete: String) = Mensaje(
        CLAVE_EJEMPLO + paquete, paquete, com.geol.pixelcaps.config.AppIsla.OTRA,
        com.geol.pixelcaps.config.AppsExtra.nombre(ctx, paquete), ctx.getString(R.string.ejemplo_otra_texto),
        null, null, null, null, emptyList(),
    )

    const val CLAVE_EJEMPLO = "pixelcaps.ejemplo."
}
