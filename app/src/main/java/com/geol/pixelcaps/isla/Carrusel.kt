package com.geol.pixelcaps.isla

import com.geol.pixelcaps.estado.Actividad
import com.geol.pixelcaps.estado.Dato

/**
 * Una página del carrusel de la isla (deslizar ← → sobre la cámara o sobre la isla):
 * primero las actividades en curso (en el orden de prioridad del usuario) y después los datos.
 */
sealed class Pagina {
    class Act(val a: Actividad) : Pagina()
    class Dat(val d: Dato) : Pagina()

    /** Para saber si se sigue viendo la misma página tras un cambio (sin repetir la transición). */
    val clave: String get() = when (this) {
        is Act -> "a:" + a.tipo.name
        is Dat -> "d:" + d.name
    }
}

/** Tiempos del carrusel. */
object Carrusel {
    /** Sin tocar, el carrusel se esconde y vuelve el reposo (o la actividad de mayor prioridad). */
    const val ESPERA_MS = 5000L
    /** Lo que se ven los puntitos de posición después de cada cambio. */
    const val PUNTOS_MS = 1500L
}
