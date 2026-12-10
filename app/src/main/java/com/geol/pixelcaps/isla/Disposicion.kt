package com.geol.pixelcaps.isla

import android.graphics.RectF

/**
 * Destino de la isla: una sola forma que cambia de bordes, alto y radio, más una burbuja
 * opcional a la derecha (isla dividida). Todo en píxeles, en coordenadas de la ventana.
 *
 * @param elastico rebote más marcado (interruptor de sonido, burbuja que brota).
 */
class Disposicion(
    val izq: Float,
    val der: Float,
    val alto: Float,
    val burbuja: Boolean = false,
    val elastico: Boolean = false,
    /** Borde superior (px); null = el de siempre, a la altura de la cámara. */
    val arriba: Float? = null,
    /** Sin rebote (amortiguación crítica): para el final al ocultarse sobre la cámara. */
    val sinRebote: Boolean = false,
    /**
     * Radio máximo de las esquinas (px); null = el de las tarjetas. Sirve para que el borde sea
     * concéntrico con lo de adentro: radio = margen interior + radio de los elementos de la orilla.
     */
    val radioMax: Float? = null,
) {
    val ancho get() = der - izq
}

/** Rectángulo de una disposición (sin la burbuja). */
fun Geometria.rect(d: Disposicion): RectF {
    val y = d.arriba ?: arriba
    return RectF(d.izq, y, d.der, y + d.alto)
}

/** Rectángulo de la burbuja de una disposición dividida. */
fun Geometria.rectBurbuja(d: Disposicion): RectF {
    val cx = d.der + separacionBurbuja + diametroBurbuja / 2f
    val cy = arriba + altoPildora / 2f
    val r = diametroBurbuja / 2f
    return RectF(cx - r, cy - r, cx + r, cy + r)
}
