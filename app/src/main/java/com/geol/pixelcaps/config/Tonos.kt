package com.geol.pixelcaps.config

import android.content.Context
import androidx.core.graphics.ColorUtils

/**
 * Tonos de una paleta Material (0 = negro, 100 = blanco), al estilo de Material You.
 * - Fondo de pantalla: los tonos que Android ya calculó (system_accent1/2, system_neutral1/2).
 * - Color favorito: se generan desde ese color conservando su tono (matiz) y saturación.
 */
class Tonos(private val primario: (Int) -> Int, private val secundario: (Int) -> Int, private val neutro: (Int) -> Int) {
    fun p(t: Int) = primario(t)
    fun s(t: Int) = secundario(t)
    fun n(t: Int) = neutro(t)

    companion object {
        private val NIVELES = intArrayOf(0, 10, 50, 100, 200, 300, 400, 500, 600, 700, 800, 900, 1000)

        fun de(ctx: Context, a: Ajustes): Tonos =
            if (a.origenColor == OrigenColor.FAVORITO) desdeColor(a.colorFavorito) else delFondo(ctx)

        /** Paleta del fondo de pantalla (Android 12+): system_accent1_0 … system_accent1_1000. */
        fun delFondo(ctx: Context): Tonos {
            fun grupo(ids: IntArray): (Int) -> Int = { tono ->
                // Tono Material t ≈ nivel del sistema (1000 - t*10)
                val nivel = (1000 - tono * 10).coerceIn(0, 1000)
                val i = NIVELES.indices.minBy { kotlin.math.abs(NIVELES[it] - nivel) }
                ctx.getColor(ids[i])
            }
            return Tonos(grupo(A1), grupo(A2), grupo(N1))
        }

        /** Paleta generada desde un color: mismo matiz, luminosidad = tono. */
        fun desdeColor(color: Int): Tonos {
            val hsl = FloatArray(3)
            ColorUtils.colorToHSL(color, hsl)
            fun gen(sat: Float): (Int) -> Int = { tono -> ColorUtils.HSLToColor(floatArrayOf(hsl[0], sat, tono / 100f)) }
            // Un color casi gris (blanco, negro, gris) da una paleta neutra, sin teñir.
            val s = if (hsl[1] < 0.08f) 0f else hsl[1].coerceIn(0.35f, 0.85f)
            return Tonos(gen(s), gen(s * 0.35f), gen(0.06f))
        }

        private val A1 = intArrayOf(
            android.R.color.system_accent1_0, android.R.color.system_accent1_10, android.R.color.system_accent1_50,
            android.R.color.system_accent1_100, android.R.color.system_accent1_200, android.R.color.system_accent1_300,
            android.R.color.system_accent1_400, android.R.color.system_accent1_500, android.R.color.system_accent1_600,
            android.R.color.system_accent1_700, android.R.color.system_accent1_800, android.R.color.system_accent1_900,
            android.R.color.system_accent1_1000,
        )
        private val A2 = intArrayOf(
            android.R.color.system_accent2_0, android.R.color.system_accent2_10, android.R.color.system_accent2_50,
            android.R.color.system_accent2_100, android.R.color.system_accent2_200, android.R.color.system_accent2_300,
            android.R.color.system_accent2_400, android.R.color.system_accent2_500, android.R.color.system_accent2_600,
            android.R.color.system_accent2_700, android.R.color.system_accent2_800, android.R.color.system_accent2_900,
            android.R.color.system_accent2_1000,
        )
        private val N1 = intArrayOf(
            android.R.color.system_neutral1_0, android.R.color.system_neutral1_10, android.R.color.system_neutral1_50,
            android.R.color.system_neutral1_100, android.R.color.system_neutral1_200, android.R.color.system_neutral1_300,
            android.R.color.system_neutral1_400, android.R.color.system_neutral1_500, android.R.color.system_neutral1_600,
            android.R.color.system_neutral1_700, android.R.color.system_neutral1_800, android.R.color.system_neutral1_900,
            android.R.color.system_neutral1_1000,
        )
    }
}
