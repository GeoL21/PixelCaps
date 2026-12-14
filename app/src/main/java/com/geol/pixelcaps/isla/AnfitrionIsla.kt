package com.geol.pixelcaps.isla

import android.graphics.RectF

/**
 * Dónde vive la isla: la ventana superpuesta del sistema ([VentanaIsla]) o la vista previa de
 * la configuración ([AnfitrionPrevia]). Las coordenadas de la isla son las de la pantalla.
 */
interface AnfitrionIsla {
    val geo: Geometria
    val vista: VistaIsla
    /** Al empezar una transición (Android 13–14: pedir 120 Hz). */
    fun crecer()
    /** Al terminar: la zona de toque toma el rectángulo de la forma final (coordenadas de pantalla). */
    fun ajustar(zona: RectF, reposo: Boolean = false)
    /** Isla suspendida: no se dibuja y todos los toques pasan. */
    fun reposo()
    /**
     * Respondiendo un mensaje: la ventana de la isla recibe toques y teclado (true) o vuelve a ser
     * no enfocable (false). [alFuera]: toque fuera de la isla o botón Atrás.
     */
    fun teclado(si: Boolean, alFuera: () -> Unit = {}) {}
    /** Avisar de toques fuera de la isla (solo mientras está expandida con accesos). */
    fun vigilarFuera(si: Boolean) {}
    /** Nueva geometría (posición o tamaño). */
    fun reconfigurar(nueva: Geometria)
    /** Vidrio esmerilado detrás de la isla (solo en la ventana del sistema; null en la vista previa). */
    val vidrio: Vidrio? get() = null
}
