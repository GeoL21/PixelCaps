package com.geol.pixelcaps.estado

import android.app.Notification
import android.app.PendingIntent
import android.graphics.Bitmap
import android.graphics.drawable.Icon
import android.media.session.MediaController
import android.os.SystemClock
import com.geol.pixelcaps.isla.barras.ProveedorProgreso

/** Lo que la isla puede mostrar. Objetos inmutables: se crean por evento, nunca por cuadro. */
sealed interface Actividad {
    val tipo: TipoEstado
}

class Musica(
    val paquete: String,
    val titulo: String,
    val artista: String,
    val arte: Bitmap?,
    val sonando: Boolean,
    private val posicionMs: Long,
    val duracionMs: Long,
    private val velocidad: Float,
    /** elapsedRealtime de la última posición conocida (como PlaybackState). */
    private val actualizadoEn: Long,
    val controlador: MediaController?,
    /** Color dominante de la carátula (para el ecualizador); 0 = usar el acento. */
    val colorArte: Int = 0,
) : Actividad, ProveedorProgreso {
    override val tipo get() = TipoEstado.MUSICA

    fun progreso(): Float = progreso(SystemClock.elapsedRealtime())

    /** Identifica la canción para saber si cambió. */
    val clave: String get() = "$paquete|$titulo|$artista"

    /** Progreso 0..1 extrapolado a [ahora] (elapsedRealtime). Sin crear objetos. */
    override fun progreso(ahora: Long): Float {
        if (duracionMs <= 0L) return 0f
        var pos = posicionMs
        if (sonando) pos += ((ahora - actualizadoEn) * velocidad).toLong()
        return (pos.toFloat() / duracionMs).coerceIn(0f, 1f)
    }
}

class Mensaje(
    override val tipo: TipoEstado,
    val clave: String,
    val nombre: String,
    val texto: String,
    /** Ícono pequeño de la notificación (se pinta en blanco sobre [color]). */
    val icono: Icon?,
    /** Color de marca: el de la app (Telegram, WhatsApp) o el que trae la notificación; 0 = acento. */
    val color: Int,
    val paquete: String,
    val abrir: PendingIntent?,
    /** Foto del contacto (si la notificación la trae). */
    val foto: Icon? = null,
    /** Hora del mensaje (System.currentTimeMillis). */
    val cuando: Long = System.currentTimeMillis(),
    /** Acción de respuesta rápida (trae RemoteInput), si la notificación la tiene. */
    val responder: Notification.Action? = null,
    /** Acción "Marcar como leído", si la notificación la tiene. */
    val leido: Notification.Action? = null,
) : Actividad {
    val conAcciones get() = responder != null || leido != null
}

class Llamada(
    val clave: String,
    val nombre: String,
    /** Hora de reloj (ms) en que empezó; 0 si el tiempo no corre (por ejemplo, entrante). */
    val inicio: Long,
    val entrante: Boolean,
    val colgar: PendingIntent?,
    val abrir: PendingIntent?,
    /** Contestar (solo entrante, si la notificación lo trae). */
    val aceptar: PendingIntent? = null,
    val foto: android.graphics.drawable.Icon? = null,
    /** App de la llamada (teléfono, WhatsApp, Telegram…). */
    val paquete: String = "",
) : Actividad {
    override val tipo get() = TipoEstado.LLAMADA
}

/** Navegación de Google Maps: flecha del giro, distancia y calle. */
class Navegacion(
    val clave: String,
    val flecha: android.graphics.drawable.Icon?,
    val distancia: String,
    val calle: String,
    val abrir: PendingIntent?,
) : Actividad {
    override val tipo get() = TipoEstado.NAVEGACION
}

/** Grabación de pantalla del sistema: punto rojo y tiempo. */
class Grabacion(
    val clave: String,
    /** Hora de reloj (ms) en que empezó. */
    val inicio: Long,
    val detener: PendingIntent?,
    val abrir: PendingIntent?,
) : Actividad {
    override val tipo get() = TipoEstado.GRABACION
}

/** Alguna app está grabando audio con el micrófono (fuera de una llamada). */
class Microfono(val desde: Long) : Actividad {
    override val tipo get() = TipoEstado.MICROFONO
}

/** Alguna app está usando una cámara. */
object Camara : Actividad {
    override val tipo get() = TipoEstado.CAMARA
}

class Tiempo(
    val clave: String,
    /** Hora de reloj (ms): fin del temporizador o inicio del cronómetro. */
    val base: Long,
    val regresiva: Boolean,
    val corriendo: Boolean,
    /** Texto a mostrar si el tiempo no corre (en pausa). */
    val textoFijo: String,
    val abrir: PendingIntent?,
) : Actividad {
    override val tipo get() = TipoEstado.TEMPORIZADOR
}

class Carga(val porcentaje: Int, val cargando: Boolean) : Actividad {
    override val tipo get() = TipoEstado.CARGA
}

/**
 * Aviso breve del sistema (forma alargada): ícono y texto a la izquierda, texto e ícono o
 * anillo de batería a la derecha. Los colores son semánticos (verde, rojo, morado…).
 */
class Aviso(
    override val tipo: TipoEstado,
    @param:androidx.annotation.DrawableRes val icono: Int,
    val colorIcono: Int,
    val textoIzq: String?,
    val textoDer: String?,
    val colorTexto: Int,
    @param:androidx.annotation.DrawableRes val iconoDer: Int = 0,
    val colorIconoDer: Int = 0,
    /** Batería 0..100 para el anillo; -1 = sin anillo. */
    val nivel: Int = -1,
    /** Rebote más elástico y forma más ancha (interruptor de sonido). */
    val elastico: Boolean = false,
) : Actividad
