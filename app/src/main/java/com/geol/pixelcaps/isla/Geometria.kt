package com.geol.pixelcaps.isla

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
    /** Ajuste fino del usuario (dp) y tamaño de la isla: ancho (0,4–1) y grosor (0,7–1). */
    desplazX: Float = 0f,
    desplazY: Float = 0f,
    anchoEscala: Float = 1f,
    grosorEscala: Float = 1f,
    /** Pantalla girada: no hay cámara en medio de la isla. */
    val horizontal: Boolean = false,
    /** Alto de la barra de estado (px): la isla expandida con accesos empieza debajo, sin tapar los íconos. */
    val barraEstado: Float = 0f,
    /** Ancho elegido (dp) de la notificación desplegada y de la tarjeta de música. */
    anchoNotifDp: Float = 372f,
    anchoMusicaDp: Float = 372f,
) {
    private fun dp(v: Float) = v * densidad

    /** Centro horizontal de la isla (la cámara, más el ajuste fino). */
    val centroX = camaraX + dp(desplazX)
    /** Alto normal (100 %): la cámara con un margen. */
    private val altoNormal = diametroCamara + dp(8f)
    /**
     * Alto de la isla: el grosor elegido, pero nunca menos que la cámara más 4 dp (no puede
     * dejar la cámara al descubierto ni verse como "solo la cámara").
     */
    val altoPildora = max(altoNormal * grosorEscala, diametroCamara + dp(4f))
    /** Ancho mínimo útil: la cámara y 26 dp a cada lado (ícono a la izquierda, indicador a la derecha). */
    val anchoMinimo = diametroCamara + dp(26f) * 2
    private val anchoEscala = anchoEscala
    /** Borde superior fijo: la isla crece hacia abajo desde aquí. */
    val arriba = camaraY - altoPildora * 0.5f + dp(desplazY)
    /** Radio máximo de las esquinas de las tarjetas (forma D), muy redondeadas como en iOS. */
    val radioTarjeta = dp(40f)
    /** Margen extra de la ventana para que el rebote del resorte no se recorte. */
    val margen = dp(16f)

    /**
     * En las tarjetas el contenido empieza debajo de la cámara (si no, el texto queda tapado
     * por el agujero). Distancia desde el borde superior de la isla.
     */
    val despejeCamara = (camaraY + diametroCamara / 2f) - arriba + dp(8f)
    /** Solo la tarjeta del mensaje: el nombre empieza 2 dp debajo de la cámara (más arriba que las demás). */
    val despejeMensaje = (camaraY + diametroCamara / 2f) - arriba + dp(2f)
    /** Espacio libre a cada lado de la cámara en las píldoras. */
    val huecoCamara = if (horizontal) dp(10f) else diametroCamara + dp(10f)

    private val anchoTarjeta = anchoPantalla - dp(20f)

    val oculta = Forma(altoPildora, altoPildora)
    val pildora = Forma(max(dp(196f) * anchoEscala, anchoMinimo), altoPildora)
    /** Píldora de llamada: cabe el botón de colgar. */
    val pildoraAncha = Forma(max(dp(244f) * anchoEscala, anchoMinimo), altoPildora)
    val carga = Forma(anchoTarjeta, despejeCamara + dp(74f))
    val tarjeta = Forma(anchoTarjeta, despejeCamara + dp(104f))

    /** Lo más ancha que puede ser la isla: la pantalla menos 4 dp por lado (nunca toca los bordes). */
    val anchoTope = anchoPantalla - dp(8f)
    /** Notificación desplegada (mensaje, llamada en curso, aviso doble): ancho elegido, centrada. */
    val anchoNotif = minOf(dp(anchoNotifDp), anchoTope)
    fun notificacion(alto: Float) = Disposicion(anchoPantalla / 2f - anchoNotif / 2f, anchoPantalla / 2f + anchoNotif / 2f, alto)
    /** Tarjeta de música con el ancho elegido. */
    val tarjetaMusica = Forma(minOf(dp(anchoMusicaDp), anchoTope), tarjeta.alto)

    // ---- Formas de la isla (catálogo): A reposo, B alargada, C dividida, D tarjeta ----

    /** A. Reposo: pastilla negra que cubre la cámara, sin contenido. */
    val anchoReposo = altoNormal * 2.4f
    val reposo = Disposicion(centroX - anchoReposo / 2f, centroX + anchoReposo / 2f, altoPildora)
    /** Sin nada que mostrar: la isla se encoge al tamaño de la cámara y desaparece. */
    val enCamara = Disposicion(centroX - altoPildora / 2f, centroX + altoPildora / 2f, altoPildora)
    /**
     * Destino al ocultarse: un círculo del tamaño exacto del agujero de la cámara, sin rebote.
     * Así, al desaparecer en el último cuadro no queda ningún anillo negro que "parpadee".
     */
    val ocultaEnCamara = Disposicion(
        centroX - diametroCamara / 2f, centroX + diametroCamara / 2f, diametroCamara,
        arriba = arriba + (altoPildora - diametroCamara) / 2f, sinRebote = true,
    )

    /** B. Alargada a lo ancho, mismo alto: [factor] veces el ancho en reposo (2,5–3,5 en iOS). */
    fun larga(factor: Float, elastico: Boolean = false): Disposicion {
        val w = minOf(max(anchoReposo * factor * anchoEscala, anchoMinimo), anchoPantalla - dp(24f))
        return Disposicion(centroX - w / 2f, centroX + w / 2f, altoPildora, elastico = elastico)
    }

    /** Ancho de la forma B al 100 % (el máximo al que puede crecer para mostrar su texto). */
    fun anchoNormal(factor: Float) = minOf(max(anchoReposo * factor, anchoMinimo), anchoPantalla - dp(24f))

    /** Una forma centrada de un tamaño dado (para los contenidos que ya tienen su medida). */
    fun centrada(f: Forma) = Disposicion(centroX - f.ancho / 2f, centroX + f.ancho / 2f, f.alto)

    /** C. Dividida: la pastilla cubre la cámara y se alarga a la izquierda; la burbuja va a la derecha. */
    val diametroBurbuja = altoPildora
    val separacionBurbuja = dp(7f)
    fun dividida(): Disposicion {
        val der = centroX + anchoReposo * 0.5f
        val w = max(anchoReposo * 1.9f * anchoEscala, anchoMinimo)
        return Disposicion(der - w, der, altoPildora, burbuja = true, elastico = true)
    }

    /** D. Tarjeta: crece hacia abajo hasta una tarjeta casi del ancho de la pantalla. */
    fun tarjetaDe(alto: Float) = Disposicion(dp(10f), anchoPantalla - dp(10f), alto)

    /** La ventana de dibujo ocupa todo el ancho de la pantalla (las formas C y D no van centradas). */
    val anchoMaximo = anchoPantalla.toFloat()
    /** Alto de las tarjetas (lo que muestra la vista previa normal). */
    val altoTarjetas = maxOf(tarjeta.alto, carga.alto)
    /** Lo más alto que puede ser la isla: las tarjetas o la isla expandida con accesos. */
    val altoMaximo = maxOf(altoTarjetas, despejeCamara + dp(170f), arribaAccesos - arriba + dp(180f))

    /** Borde superior de la isla expandida con accesos: justo debajo de la barra de estado. */
    val arribaAccesos get() = maxOf(arriba, barraEstado + dp(4f))

    /** Ancho de la isla expandida con accesos (dp elegidos, sin pasarse de la pantalla). */
    fun anchoAccesos(anchoDp: Float) = minOf(dp(anchoDp), anchoPantalla - dp(8f))

    companion object {
        fun medir(ctx: Context, a: com.geol.pixelcaps.config.Ajustes = com.geol.pixelcaps.config.Ajustes.POR_DEFECTO): Geometria {
            val wm = ctx.getSystemService(WindowManager::class.java)
            val metricas = wm.maximumWindowMetrics
            val ancho = metricas.bounds.width()
            val densidad = ctx.resources.displayMetrics.density
            val cutout = metricas.windowInsets.displayCutout

            var cx = ancho / 2f
            var cy = 24f * densidad
            var diametro = 30f * densidad

            val horizontal = metricas.bounds.width() > metricas.bounds.height()
            if (horizontal) {
                // En horizontal la cámara queda a un costado: la isla (solo llamadas entrantes)
                // flota arriba al centro.
                val b = RectF()
                cutout?.cutoutPath?.takeIf { !it.isEmpty }?.computeBounds(b, true)
                if (!b.isEmpty) diametro = minOf(b.width(), b.height())
                return Geometria(ancho / 2f, 14f * densidad + diametro / 2f, diametro, ancho, densidad, 0f, 0f, a.anchoReposo, a.grosorReposo, horizontal = true)
            }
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
                Log.i("PixelCaps", "Cámara: centro=($cx, $cy) diámetro=$diametro rect=$rect")
            }
            // Barra de estado: la de las inserciones del sistema, o al menos lo que ocupa el recorte.
            val barra = maxOf(
                metricas.windowInsets.getInsets(android.view.WindowInsets.Type.statusBars()).top,
                cutout?.boundingRectTop?.takeIf { !it.isEmpty }?.bottom ?: 0,
            ).toFloat()
            return Geometria(
                cx, cy, diametro, ancho, densidad, a.desplazX, a.desplazY, a.anchoReposo, a.grosorReposo, barraEstado = barra,
                anchoNotifDp = a.anchoNotificacion, anchoMusicaDp = a.anchoMusica,
            )
        }
    }
}
