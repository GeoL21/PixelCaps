package com.geol.pixelcaps.isla

import android.graphics.drawable.GradientDrawable

/**
 * Bordes de los botones y campos dentro de la isla expandida (decisión del usuario): TODAS las
 * cápsulas son redondas en ambos extremos (radio = mitad del alto) y van separadas por
 * [SEPARACION_DP], nunca pegadas.
 */
object BordesIsla {
    const val SEPARACION_DP = 8f

    /** Botón inactivo sobre el vidrio esmerilado: blanco al 15 %. */
    const val INACTIVO_VIDRIO = 0x26FFFFFF

    /** ¿La isla usa vidrio esmerilado (cualquier estilo que no sea AMOLED)? */
    fun conVidrio(r: com.geol.pixelcaps.config.Recursos) = r.ajustes.estiloIsla != com.geol.pixelcaps.config.EstiloIsla.AMOLED

    /** Color de un botón inactivo: [normal] en AMOLED, blanco al 15 % con vidrio. */
    fun inactivo(r: com.geol.pixelcaps.config.Recursos, normal: Int) = if (conVidrio(r)) INACTIVO_VIDRIO else normal
    /** Margen interior de las tarjetas de mensajes y llamadas (borde de la isla → botones). */
    const val MARGEN_INTERIOR_DP = 18f

    /** Cápsula de [color], redonda en ambos extremos, para un elemento de [alto] px. */
    fun capsula(color: Int, alto: Float) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = alto / 2f
    }
}
