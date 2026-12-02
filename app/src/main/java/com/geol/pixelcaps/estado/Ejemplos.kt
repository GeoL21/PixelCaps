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
}
