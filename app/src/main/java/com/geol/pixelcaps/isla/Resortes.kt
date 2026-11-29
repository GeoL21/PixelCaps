package com.geol.pixelcaps.isla

import androidx.dynamicanimation.animation.SpringForce

/**
 * Ajustes de resorte. Amortiguación < 1 da el rebote suave tipo iPhone.
 * Ninguno baja la frecuencia: los resortes se calculan en cada cuadro del Choreographer (120 Hz).
 */
enum class Resortes(val rigidez: Float, val amortiguacion: Float) {
    SUAVE(rigidez = 260f, amortiguacion = 0.78f),
    NORMAL(rigidez = 420f, amortiguacion = 0.72f),
    RAPIDO(rigidez = 700f, amortiguacion = 0.74f);

    fun aplicar(f: SpringForce) {
        f.stiffness = rigidez
        f.dampingRatio = amortiguacion
    }
}
