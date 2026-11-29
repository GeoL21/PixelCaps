package com.geol.pixelcaps.isla

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.Drawable

/**
 * Dibuja la píldora (relleno + borde fino). Todo está preparado de antemano:
 * draw() no crea objetos, solo usa los RectF y Paint ya existentes.
 */
class FormaPildora : Drawable() {

    private val relleno = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = 0xFF000000.toInt()
    }
    private val borde = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = 0xFF1F1F1F.toInt()
        strokeWidth = 1f
    }
    val rect = RectF()
    private val rectBorde = RectF()
    var radio = 0f
        private set

    fun contiene(x: Float, y: Float) = rect.contains(x, y)

    fun colores(fondo: Int, colorBorde: Int, grosorBorde: Float) {
        relleno.color = fondo
        borde.color = colorBorde
        borde.strokeWidth = grosorBorde
        invalidateSelf()
    }

    /** Coloca la forma: centro horizontal, borde superior, ancho, alto y radio de esquina. */
    fun fijar(centroX: Float, arriba: Float, ancho: Float, alto: Float, radio: Float) {
        val mitad = ancho * 0.5f
        rect.set(centroX - mitad, arriba, centroX + mitad, arriba + alto)
        this.radio = radio
        invalidateSelf()
    }

    override fun draw(canvas: Canvas) {
        canvas.drawRoundRect(rect, radio, radio, relleno)
        val g = borde.strokeWidth
        if (g > 0f) {
            val m = g * 0.5f
            rectBorde.set(rect.left + m, rect.top + m, rect.right - m, rect.bottom - m)
            val r = (radio - m).coerceAtLeast(0f)
            canvas.drawRoundRect(rectBorde, r, r, borde)
        }
    }

    override fun setAlpha(alpha: Int) {
        relleno.alpha = alpha
        borde.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        relleno.colorFilter = colorFilter
        borde.colorFilter = colorFilter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}
