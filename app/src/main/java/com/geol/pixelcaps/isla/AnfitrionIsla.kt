package com.geol.pixelcaps.isla

/**
 * Dónde vive la isla: la ventana superpuesta del sistema ([VentanaIsla]) o la vista previa de
 * la configuración ([AnfitrionPrevia]). La isla solo necesita esto de su anfitrión.
 */
interface AnfitrionIsla {
    val geo: Geometria
    val vista: VistaIsla
    /** Al empezar una transición (Android 13–14: pedir 120 Hz). */
    fun crecer(anchoForma: Float, altoForma: Float)
    /** Al terminar: la zona de toque toma el tamaño de la forma final. */
    fun ajustar(anchoForma: Float, altoForma: Float)
    /** Isla oculta. */
    fun reposo()
    /** Nueva geometría (posición o tamaño). */
    fun reconfigurar(nueva: Geometria)
}
