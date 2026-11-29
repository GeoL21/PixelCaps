package com.geol.isla.config

/**
 * Colores PixelUI AMOLED por defecto. En la etapa 6 se cargan de DataStore; aquí solo se
 * leen al preparar vistas o al cambiar la configuración, nunca durante el dibujo.
 */
object Paleta {
    var fondo = 0xFF000000.toInt()
    var borde = 0xFF1F1F1F.toInt()
    var texto = 0xFFFFFFFF.toInt()
    var texto2 = 0xFFB3B3B3.toInt()
    var acento = 0xFFE8A0B4.toInt()
    var pista = 0x52E8A0B4
    var fondoIcono = 0xFF3A1622.toInt()
    var telegram = 0xFF2AABEE.toInt()
    var whatsapp = 0xFF25D366.toInt()
    var colgar = 0xFFE5484D.toInt()
}

/** Tiempos por defecto (configurables en la etapa 6). */
object Tiempos {
    var mensajeMs = 4000L
    var otrasMs = 4000L
    var cargaMs = 3000L
    /** Cuánto dura la tarjeta de música antes de pasar a píldora. */
    var musicaTarjetaMs = 5000L
    /** Con la música en pausa, cuánto sigue visible antes de irse. */
    var musicaPausaMs = 8000L
}

/** Apps elegidas para salir en la isla con el estado "Otras apps" (se eligen en la etapa 7). */
object AppsElegidas {
    @Volatile var paquetes: Set<String> = emptySet()
}
