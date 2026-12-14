package com.geol.pixelcaps.config

import androidx.annotation.StringRes
import com.geol.pixelcaps.R

/** Fondo de la isla: negro AMOLED o vidrio esmerilado (desenfoque de lo que hay detrás). */
enum class EstiloIsla(@StringRes val nombre: Int, @StringRes val detalle: Int) {
    /** Negro sólido en todos los estados (como siempre). */
    AMOLED(R.string.estilo_amoled, R.string.estilo_amoled_det),
    /** Negro en la compacta (se funde con la cámara); difuminada solo al expandirse. */
    EXPANDIDA(R.string.estilo_expandida, R.string.estilo_expandida_det),
    /** Como la anterior, pero negra arriba (alrededor de la cámara) y translúcida hacia abajo. */
    DEGRADADO(R.string.estilo_degradado, R.string.estilo_degradado_det),
    /** Difuminada también en la compacta. */
    TODO(R.string.estilo_todo, R.string.estilo_todo_det),
}
