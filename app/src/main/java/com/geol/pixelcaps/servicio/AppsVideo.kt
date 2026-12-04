package com.geol.pixelcaps.servicio

/**
 * Apps de video (YouTube y sus variantes). Su sesión multimedia también suena en vistas previas,
 * Shorts y reproducción automática DENTRO de la app, donde la isla sobra porque la app ya tiene sus
 * controles. Para ellas la isla solo aparece si el video está en ventana flotante (PiP) o si la
 * app ya no está en pantalla y sigue sonando (por ejemplo, en segundo plano con Premium). Si el
 * video se detiene o se pausa (al cerrar la ventana flotante), la isla se va enseguida, sin la
 * espera que tiene la música para reanudar.
 *
 * Las apps de música (YouTube Music, Spotify…) NO están aquí y siguen igual que siempre.
 * Para sumar otra app de video basta con agregar su paquete a [PAQUETES].
 */
object AppsVideo {
    val PAQUETES = setOf(
        "com.google.android.youtube",   // YouTube oficial
        "app.morphe.android.youtube",   // YouTube Morphe
    )

    enum class Estado {
        /** Tiene una ventana normal en pantalla (abierta, normal o a pantalla completa). */
        AL_FRENTE,
        /** Solo su ventana flotante (Picture-in-Picture). */
        FLOTANTE,
        /** No está en pantalla (en segundo plano). */
        FUERA,
    }

    /**
     * Lo calcula el servicio de accesibilidad con la lista real de ventanas en ese momento (la
     * misma que usa para detectar la pantalla completa). Sin el servicio, null.
     */
    @Volatile var consultar: ((String) -> Estado)? = null

    fun esVideo(paquete: String?) = paquete != null && paquete in PAQUETES

    /** ¿Puede verse la isla de esta app de video ahora? Solo si no está al frente. */
    fun puedeMostrar(paquete: String): Boolean {
        val estado = consultar?.invoke(paquete) ?: return paquete != Centro.paqueteFrente
        return estado != Estado.AL_FRENTE
    }
}
