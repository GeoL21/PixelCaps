package com.geol.isla.isla

import android.content.Context
import android.graphics.RectF
import android.util.Log
import android.view.WindowManager
import kotlin.math.max

/**
 * Medidas de la isla calculadas a partir del agujero de la cámara (DisplayCutout),
 * nunca con valores fijos por modelo.
 */
class Geometria(
    /** Centro del agujero de la cámara, en píxeles de pantalla. */
    val camaraX: Float,
    val camaraY: Float,
    val diametroCamara: Float,
    val anchoPantalla: Int,
    val densidad: Float,
) {
    private fun dp(v: Float) = v * densidad

    /** Píldora en reposo: rodea la cámara con un margen. */
    val altoPildora = diametroCamara + dp(8f)
    /** Borde superior fijo: la isla crece hacia abajo desde aquí. */
    val arriba = camaraY - altoPildora * 0.5f
    /** Radio máximo de las esquinas de las tarjetas. */
    val radioTarjeta = dp(36f)
    /** Margen extra de la ventana para que el rebote del resorte no se recorte. */
    val margen = dp(16f)

    val oculta = Forma(altoPildora, altoPildora)
    val pildora = Forma(dp(196f), altoPildora)
    val mensaje = Forma(anchoPantalla - dp(20f), dp(84f))
    val tarjeta = Forma(anchoPantalla - dp(20f), dp(168f))

    /** La ventana de dibujo tiene siempre este tamaño (la forma más grande posible). */
    val anchoMaximo = tarjeta.ancho
    val altoMaximo = tarjeta.alto

    companion object {
        fun medir(ctx: Context): Geometria {
            val wm = ctx.getSystemService(WindowManager::class.java)
            val metricas = wm.maximumWindowMetrics
            val ancho = metricas.bounds.width()
            val densidad = ctx.resources.displayMetrics.density
            val cutout = metricas.windowInsets.displayCutout

            var cx = ancho / 2f
            var cy = 24f * densidad
            var diametro = 30f * densidad

            if (cutout != null) {
                val ruta = cutout.cutoutPath
                val rect = cutout.boundingRectTop
                if (ruta != null && !ruta.isEmpty) {
                    // La ruta describe el contorno real del agujero (círculo en el Pixel).
                    val b = RectF()
                    ruta.computeBounds(b, true)
                    cx = b.centerX(); cy = b.centerY(); diametro = max(b.width(), b.height())
                } else if (!rect.isEmpty) {
                    cx = rect.exactCenterX(); cy = rect.exactCenterY(); diametro = rect.width().toFloat()
                }
                Log.i("Isla", "Cámara: centro=($cx, $cy) diámetro=$diametro rect=$rect")
            }
            return Geometria(cx, cy, diametro, ancho, densidad)
        }
    }
}
