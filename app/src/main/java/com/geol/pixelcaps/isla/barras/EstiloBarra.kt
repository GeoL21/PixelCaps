package com.geol.pixelcaps.isla.barras

/**
 * Medidas (en dp) y colores de una barra expresiva. Se convierten a píxeles una sola vez
 * en [PintorBarra.aplicar]; nada de esto se lee durante el dibujo.
 */
data class EstiloBarra(
    val grosorActivo: Float = 5f,
    val grosorInactivo: Float = 3.5f,
    /** Altura de la onda (amplitud, de la línea central a la cresta). */
    val alturaOnda: Float = 3f,
    /** Largo de una onda completa. */
    val largoOnda: Float = 34f,
    /** Velocidad de desplazamiento de la onda, en dp por segundo. */
    val velocidadOnda: Float = 28f,
    val anchoIndicador: Float = 4f,
    val altoIndicador: Float = 18f,
    /** Espacio a cada lado del indicador. */
    val hueco: Float = 4f,
    val radioPunto: Float = 2f,
    val colorActivo: Int = 0xFFE8A0B4.toInt(),
    val colorInactivo: Int = 0x52E8A0B4,
    val colorIndicador: Int = 0xFFE8A0B4.toInt(),
    val colorPunto: Int = 0xFFE8A0B4.toInt(),
) {
    companion object {
        val NORMAL = EstiloBarra()
        /** Versión mini para la píldora pequeña. */
        val MINI = EstiloBarra(
            grosorActivo = 3f, grosorInactivo = 2.5f, alturaOnda = 1.5f, largoOnda = 20f,
            velocidadOnda = 18f, anchoIndicador = 3f, altoIndicador = 10f, hueco = 2.5f, radioPunto = 1.25f,
        )
    }
}
