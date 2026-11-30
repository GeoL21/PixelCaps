package com.geol.pixelcaps.estado

import android.content.Context
import com.geol.pixelcaps.R

/** Crea los avisos breves con sus colores semánticos (catálogo de la Isla Dinámica). */
object Avisos {
    const val VERDE = 0xFF34C759.toInt()
    const val ROJO = 0xFFFF453A.toInt()
    const val MORADO = 0xFFBF5AF2.toInt()
    const val NARANJA = 0xFFFF9F0A.toInt()
    const val AZUL = 0xFF0A84FF.toInt()
    const val BLANCO = 0xFFFFFFFF.toInt()

    /** Modo de sonido: 0 silencio, 1 vibración, 2 timbre (como AudioManager.RINGER_MODE_*). */
    fun sonido(ctx: Context, modo: Int) = when (modo) {
        0 -> Aviso(TipoEstado.SONIDO, R.drawable.tb_bell_off, ROJO, null, ctx.getString(R.string.aviso_silencio), ROJO, elastico = true)
        1 -> Aviso(TipoEstado.SONIDO, R.drawable.tb_device_mobile_vibration, NARANJA, null, ctx.getString(R.string.aviso_vibracion), NARANJA, elastico = true)
        else -> Aviso(TipoEstado.SONIDO, R.drawable.tb_bell, BLANCO, null, ctx.getString(R.string.aviso_timbre), BLANCO, elastico = true)
    }

    fun noMolestar(ctx: Context, activo: Boolean) = Aviso(
        TipoEstado.NO_MOLESTAR, R.drawable.tb_moon, MORADO, null,
        ctx.getString(if (activo) R.string.aviso_activado else R.string.aviso_desactivado), MORADO,
    )

    /** @param nivel batería 0..100, o -1 si el auricular no la informa. */
    fun auriculares(ctx: Context, nivel: Int) = if (nivel in 0..100) {
        Aviso(TipoEstado.AURICULARES, R.drawable.tb_headphones, BLANCO, null, "$nivel %", if (nivel <= 20) ROJO else VERDE,
            nivel = nivel)
    } else {
        Aviso(TipoEstado.AURICULARES, R.drawable.tb_headphones, BLANCO, null, ctx.getString(R.string.aviso_conectados), VERDE)
    }

    fun carga(ctx: Context, pct: Int) = Aviso(
        TipoEstado.CARGA, 0, 0, ctx.getString(R.string.aviso_cargando), "$pct %", VERDE, R.drawable.tb_bolt, VERDE,
    )

    fun desbloqueo() = Aviso(TipoEstado.DESBLOQUEO, R.drawable.tb_lock, BLANCO, null, null, BLANCO)

    fun archivo(nombre: String?) = Aviso(
        TipoEstado.ARCHIVOS, R.drawable.tb_file_download, BLANCO, nombre, null, BLANCO, R.drawable.tb_circle_check, AZUL,
    )
}
