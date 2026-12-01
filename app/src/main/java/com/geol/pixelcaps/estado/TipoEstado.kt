package com.geol.pixelcaps.estado

/** Los estados de la isla. El orden de la lista de prioridad lo decide el usuario. */
enum class TipoEstado(@androidx.annotation.StringRes val nombre: Int, val temporal: Boolean) {
    LLAMADA(com.geol.pixelcaps.R.string.estado_llamadas, temporal = false),
    TEMPORIZADOR(com.geol.pixelcaps.R.string.estado_temporizador, temporal = false),
    MUSICA(com.geol.pixelcaps.R.string.estado_musica, temporal = false),
    NAVEGACION(com.geol.pixelcaps.R.string.estado_navegacion, temporal = false),
    GRABACION(com.geol.pixelcaps.R.string.estado_grabacion, temporal = false),
    MICROFONO(com.geol.pixelcaps.R.string.estado_microfono, temporal = false),
    CAMARA(com.geol.pixelcaps.R.string.estado_camara, temporal = false),
    TELEGRAM(com.geol.pixelcaps.R.string.estado_telegram, temporal = true),
    WHATSAPP(com.geol.pixelcaps.R.string.estado_whatsapp, temporal = true),
    /** Apps elegidas por el usuario en la configuración. */
    OTRAS(com.geol.pixelcaps.R.string.estado_otras, temporal = true),
    CARGA(com.geol.pixelcaps.R.string.estado_carga, temporal = true),
    // Avisos breves del sistema (~2 s, forma alargada).
    SONIDO(com.geol.pixelcaps.R.string.estado_sonido, temporal = true),
    NO_MOLESTAR(com.geol.pixelcaps.R.string.estado_no_molestar, temporal = true),
    AURICULARES(com.geol.pixelcaps.R.string.estado_auriculares, temporal = true),
    DESBLOQUEO(com.geol.pixelcaps.R.string.estado_desbloqueo, temporal = true),
    ARCHIVOS(com.geol.pixelcaps.R.string.estado_archivos, temporal = true);

    companion object {
        val ORDEN_POR_DEFECTO = listOf(
            LLAMADA, NAVEGACION, GRABACION, TEMPORIZADOR, MUSICA, MICROFONO, CAMARA, TELEGRAM, WHATSAPP, OTRAS, CARGA,
            SONIDO, NO_MOLESTAR, AURICULARES, DESBLOQUEO, ARCHIVOS,
        )
        /** Avisos breves que usan el tiempo común de avisos. */
        val AVISOS = setOf(SONIDO, NO_MOLESTAR, AURICULARES, ARCHIVOS)
    }
}
