package com.geol.isla.isla.barras

import android.content.Context
import android.graphics.Canvas
import android.os.Build
import android.view.View
import androidx.dynamicanimation.animation.DynamicAnimation
import androidx.dynamicanimation.animation.FloatPropertyCompat
import androidx.dynamicanimation.animation.SpringAnimation
import androidx.dynamicanimation.animation.SpringForce

/**
 * Barra de progreso ondulada.
 *
 * Batería: la onda solo se redibuja si [activa] (suena / carga), [animada] (ajuste del
 * usuario) y [enPantalla] (la isla está expandida y visible). En cualquier otro caso no hay
 * ningún cuadro nuevo. Al pausar, la onda se detiene y se aplana con un resorte.
 */
class BarraOndulada(ctx: Context, estilo: EstiloBarra = EstiloBarra.NORMAL) : View(ctx) {

    val pintor = PintorBarra(ctx.resources.displayMetrics.density).apply { aplicar(estilo) }

    var progreso = 0f
        set(v) { if (v != field) { field = v; invalidate() } }

    /** Suena la música / está cargando. */
    var activa = false
        set(v) {
            if (v == field) return
            field = v
            resorte.animateToFinalPosition(if (v) 1f else 0f)
            reanudar()
        }

    /** Ajuste "Onda animada": apagado, la onda queda quieta (pero sigue ondulada). */
    var animada = true
        set(v) { field = v; reanudar() }

    /** La isla está expandida y visible. */
    var enPantalla = false
        set(v) { field = v; reanudar() }

    private var fase = 0f
    private var ultimoMs = 0L
    private var factor = 0f

    private val resorte = SpringAnimation(this, FACTOR, 0f).apply {
        spring = SpringForce(0f).apply {
            stiffness = SpringForce.STIFFNESS_LOW
            dampingRatio = SpringForce.DAMPING_RATIO_NO_BOUNCY
        }
        minimumVisibleChange = DynamicAnimation.MIN_VISIBLE_CHANGE_SCALE
    }

    init {
        if (Build.VERSION.SDK_INT >= 35) setRequestedFrameRate(120f)
    }

    fun estilo(e: EstiloBarra) {
        pintor.aplicar(e)
        invalidate()
    }

    /** Sin animación: pone la onda directamente en su estado (al preparar el contenido). */
    fun fijarSinAnimar(activa: Boolean) {
        resorte.cancel()
        this.activa = activa
        resorte.cancel()
        factor = if (activa) 1f else 0f
        invalidate()
    }

    private fun moviendose() = activa && animada && enPantalla && pintor.velocidad > 0f

    private fun reanudar() {
        ultimoMs = 0L
        if (moviendose()) postInvalidateOnAnimation()
    }

    override fun onMeasure(wSpec: Int, hSpec: Int) {
        val h = resolveSize(pintor.altoNecesario() + paddingTop + paddingBottom, hSpec)
        setMeasuredDimension(getDefaultSize(suggestedMinimumWidth, wSpec), h)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        pintor.medir(w, h)
    }

    override fun onDraw(canvas: Canvas) {
        val mover = moviendose()
        if (mover) {
            // Hora del cuadro (vsync): avance uniforme aunque el dibujo se retrase.
            val ahora = drawingTime
            if (ultimoMs != 0L) {
                fase = (fase + (ahora - ultimoMs) * pintor.velocidad / 1000f) % pintor.largo
            }
            ultimoMs = ahora
        }
        pintor.dibujar(canvas, progreso, fase, factor)
        if (mover) postInvalidateOnAnimation()
    }

    private companion object {
        val FACTOR = object : FloatPropertyCompat<BarraOndulada>("factor") {
            override fun getValue(v: BarraOndulada) = v.factor
            override fun setValue(v: BarraOndulada, valor: Float) { v.factor = valor; v.invalidate() }
        }
    }
}
