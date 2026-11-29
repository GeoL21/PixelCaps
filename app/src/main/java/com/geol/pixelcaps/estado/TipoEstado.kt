package com.geol.pixelcaps.estado

/** Los estados de la isla. El orden de la lista de prioridad lo decide el usuario. */
enum class TipoEstado(@androidx.annotation.StringRes val nombre: Int, val temporal: Boolean) {
    LLAMADA(com.geol.pixelcaps.R.string.estado_llamadas, temporal = false),
    TEMPORIZADOR(com.geol.pixelcaps.R.string.estado_temporizador, temporal = false),
    MUSICA(com.geol.pixelcaps.R.string.estado_musica, temporal = false),
    TELEGRAM(com.geol.pixelcaps.R.string.estado_telegram, temporal = true),
    WHATSAPP(com.geol.pixelcaps.R.string.estado_whatsapp, temporal = true),
    /** Apps elegidas por el usuario en la configuración. */
    OTRAS(com.geol.pixelcaps.R.string.estado_otras, temporal = true),
    CARGA(com.geol.pixelcaps.R.string.estado_carga, temporal = true);

    companion object {
        val ORDEN_POR_DEFECTO = listOf(LLAMADA, TEMPORIZADOR, MUSICA, TELEGRAM, WHATSAPP, OTRAS, CARGA)
    }
}
