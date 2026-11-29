package com.geol.pixelcaps.estado

import android.os.SystemClock
import com.geol.pixelcaps.config.Colores

/** Actividades de ejemplo: para la vista previa de la configuración y las pruebas por adb. */
object Ejemplos {
    fun musica(sonando: Boolean = true) = Musica(
        "com.geol.pixelcaps", "Canción de ejemplo con un título largo", "Artista de ejemplo", null,
        sonando, 75_000L, 210_000L, 1f, SystemClock.elapsedRealtime(), null,
    )
    fun telegram() = Mensaje(TipoEstado.TELEGRAM, "e1", "Ana", "Hola, ¿cómo vas? Te escribo por lo de mañana", null, Colores.TELEGRAM, "org.telegram.messenger", null)
    fun whatsapp() = Mensaje(TipoEstado.WHATSAPP, "e2", "Familia · Mamá", "¿Vienes a comer el domingo?", null, Colores.WHATSAPP, "com.whatsapp", null)
    fun otras() = Mensaje(TipoEstado.OTRAS, "e5", "Calendario", "Reunión en 10 minutos", null, 0, "com.google.android.calendar", null)
    fun llamada() = Llamada("e3", "Ana", System.currentTimeMillis() - 83_000L, false, null, null)
    fun tiempo() = Tiempo("e4", System.currentTimeMillis() + 5 * 60_000L, true, true, "", null)
    fun carga() = Carga(64, true)
}
