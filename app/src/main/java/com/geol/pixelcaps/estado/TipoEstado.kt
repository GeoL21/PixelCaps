package com.geol.pixelcaps.estado

/** Los estados de la isla. El orden de la lista de prioridad lo decide el usuario. */
enum class TipoEstado(val nombre: String, val temporal: Boolean) {
    LLAMADA("Llamadas", temporal = false),
    TEMPORIZADOR("Temporizador", temporal = false),
    MUSICA("Música", temporal = false),
    TELEGRAM("Telegram", temporal = true),
    WHATSAPP("WhatsApp", temporal = true),
    /** Apps elegidas por el usuario en la configuración. */
    OTRAS("Otras apps", temporal = true),
    CARGA("Carga", temporal = true);

    companion object {
        val ORDEN_POR_DEFECTO = listOf(LLAMADA, TEMPORIZADOR, MUSICA, TELEGRAM, WHATSAPP, OTRAS, CARGA)
    }
}
