package com.geol.pixelcaps.isla

import android.animation.ArgbEvaluator
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Shader
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.Drawable
import kotlin.math.min

/**
 * Dibuja la isla: la pastilla principal, la burbuja de la derecha y, mientras la burbuja
 * brota o se recoge, un "cuello" que las une (efecto elástico, como gotas que se separan).
 * draw() no crea objetos: solo reutiliza el RectF, el Path y los Paint ya existentes.
 */
class FormaIsla : Drawable() {

    private val relleno = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = 0xFF000000.toInt() }
    private val borde = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = 0xFF1F1F1F.toInt(); strokeWidth = 1f }
    val rect = RectF()
    private val rectBorde = RectF()
    private val cuello = Path()
    var radio = 0f
        private set
    var burbujaX = 0f
        private set
    var burbujaY = 0f
        private set
    var burbujaR = 0f
        private set
    private var union = 0f

    /** Color de relleno de la isla (los puntitos del carrusel van sobre una cápsula de este color). */
    val colorFondo: Int get() = relleno.color

    // ---- Vidrio esmerilado: el relleno pasa de [base] a la capa oscura translúcida ----
    private var base = 0xFF000000.toInt()
    private var colorVidrio = 0xFF000000.toInt()
    private var degradado = false
    private var negroHasta = 0f
    private var capaDesde = 0f
    private var mezcla = 0f
    private val evaluador = ArgbEvaluator()
    /** Borde interior blanco tenue (solo con el vidrio). */
    private val bordeVidrio = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = 0x40FFFFFF }
    private var conBordeVidrio = false

    fun colores(fondo: Int, colorBorde: Int, grosorBorde: Float) {
        base = fondo
        borde.color = colorBorde
        borde.strokeWidth = grosorBorde
        aplicarRelleno()
        invalidateSelf()
    }

    /**
     * Cómo se ve con vidrio: [color] (capa oscura con su transparencia), [degradado] (negro hasta
     * [negroHastaPx] desde arriba y la capa desde [capaDesdePx]) y [bordeBlanco] de [grosorBordePx].
     */
    fun vidrio(color: Int, degradado: Boolean, negroHastaPx: Float, capaDesdePx: Float, bordeBlanco: Boolean, grosorBordePx: Float) {
        colorVidrio = color; this.degradado = degradado
        negroHasta = negroHastaPx; capaDesde = capaDesdePx
        conBordeVidrio = bordeBlanco; bordeVidrio.strokeWidth = grosorBordePx
        aplicarRelleno()
        invalidateSelf()
    }

    /** 0 = relleno normal (negro), 1 = vidrio. Solo cambia con la forma quieta. */
    fun mezcla(f: Float) {
        if (f == mezcla) return
        mezcla = f
        aplicarRelleno()
        invalidateSelf()
    }

    /** Se calcula al cambiar la mezcla (no en draw): el degradado necesita un Shader nuevo. */
    private fun aplicarRelleno() {
        val c = if (mezcla <= 0f) base else evaluador.evaluate(mezcla, base, colorVidrio) as Int
        if (degradado && mezcla > 0f && capaDesde > negroHasta) {
            // Con Shader, la transparencia del color del Paint también se aplica: va opaco.
            relleno.color = 0xFF000000.toInt()
            relleno.shader = LinearGradient(
                0f, rect.top, 0f, rect.top + capaDesde,
                intArrayOf(base, base, c), floatArrayOf(0f, negroHasta / capaDesde, 1f), Shader.TileMode.CLAMP,
            )
        } else {
            relleno.shader = null
            relleno.color = c
        }
    }

    /**
     * @param union 0..1: cuánto se une la burbuja a la pastilla (1 = recién brotando, 0 = separada).
     */
    fun fijar(izq: Float, arriba: Float, der: Float, alto: Float, radio: Float, bx: Float, by: Float, br: Float, union: Float) {
        rect.set(izq, arriba, der, arriba + alto)
        this.radio = radio
        burbujaX = bx; burbujaY = by; burbujaR = br
        this.union = union
        invalidateSelf()
    }

    fun contiene(x: Float, y: Float) = rect.contains(x, y)

    override fun draw(canvas: Canvas) {
        canvas.drawRoundRect(rect, radio, radio, relleno)
        val hayBurbuja = burbujaR > 0.5f
        if (hayBurbuja) {
            if (union > 0.01f) {
                // Cuello: une el borde derecho de la pastilla con la burbuja y se adelgaza al separarse.
                val cy = burbujaY
                val a = min(rect.height() / 2f, radio) * 0.92f
                val b = burbujaR * 0.92f
                val p = min(a, b) * (0.25f + 0.75f * union)
                val x0 = rect.right - radio * 0.6f
                val x1 = burbujaX
                val xm = (x0 + x1) / 2f
                cuello.rewind()
                cuello.moveTo(x0, cy - a)
                cuello.cubicTo(xm, cy - a, xm, cy - p, x1, cy - b)
                cuello.lineTo(x1, cy + b)
                cuello.cubicTo(xm, cy + p, xm, cy + a, x0, cy + a)
                cuello.close()
                canvas.drawPath(cuello, relleno)
            }
            canvas.drawCircle(burbujaX, burbujaY, burbujaR, relleno)
        }
        val g = borde.strokeWidth
        if (g > 0f) {
            val m = g * 0.5f
            rectBorde.set(rect.left + m, rect.top + m, rect.right - m, rect.bottom - m)
            val r = (radio - m).coerceAtLeast(0f)
            // Con vidrio el borde oscuro se desvanece: sobre lo difuminado se vería como un marco.
            val alfa = borde.alpha
            if (conBordeVidrio && mezcla > 0f) borde.alpha = (alfa * (1f - mezcla)).toInt()
            canvas.drawRoundRect(rectBorde, r, r, borde)
            if (hayBurbuja && union < 0.05f) canvas.drawCircle(burbujaX, burbujaY, burbujaR - m, borde)
            borde.alpha = alfa
        }
        // Con vidrio: borde interior blanco tenue (ahora apagado), solo para separar la isla del fondo.
        if (conBordeVidrio && mezcla > 0f && ALFA_BORDE_VIDRIO > 0) {
            val m = bordeVidrio.strokeWidth * 0.5f
            rectBorde.set(rect.left + m, rect.top + m, rect.right - m, rect.bottom - m)
            val r = (radio - m).coerceAtLeast(0f)
            bordeVidrio.alpha = (ALFA_BORDE_VIDRIO * mezcla).toInt()
            canvas.drawRoundRect(rectBorde, r, r, bordeVidrio)
        }
    }

    override fun setAlpha(alpha: Int) { relleno.alpha = alpha; borde.alpha = alpha }
    override fun setColorFilter(colorFilter: ColorFilter?) { relleno.colorFilter = colorFilter; borde.colorFilter = colorFilter }
    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT

    private companion object {
        /** Opacidad del borde blanco del vidrio: 0 = sin borde (antes 25 %, 10 % y 5 %; se notaba como marco). */
        const val ALFA_BORDE_VIDRIO = 0
    }
}
