package com.geol.pixelcaps.isla

import android.graphics.drawable.GradientDrawable

/**
 * Bordes de los botones y campos dentro de la isla expandida (decisión del usuario): TODAS las
 * cápsulas son redondas en ambos extremos (radio = mitad del alto) y van separadas por
 * [SEPARACION_DP], nunca pegadas.
 */
object BordesIsla {
    const val SEPARACION_DP = 8f
    /** Margen interior de las tarjetas de mensajes y llamadas (borde de la isla → botones). */
    const val MARGEN_INTERIOR_DP = 18f

    /** Cápsula de [color], redonda en ambos extremos, para un elemento de [alto] px. */
    fun capsula(color: Int, alto: Float) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = alto / 2f
    }
}
