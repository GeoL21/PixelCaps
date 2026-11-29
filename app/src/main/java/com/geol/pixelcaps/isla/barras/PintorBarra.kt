package com.geol.pixelcaps.isla.barras

import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/**
 * Dibuja una barra estilo Material 3 Expressive (Android 16):
 *
 *   ∿∿∿∿∿∿∿∿∿ ▌ ───────────── •
 *   recorrido  indicador  restante  punto final
 *
 * - La onda es un Path precalculado UNA vez (curvas de Bézier que siguen un seno) para todo el
 *   ancho más dos ondas de sobra. Para moverla se traslada el Canvas (fase) y para aplanarla
 *   se transforma con una Matrix a un Path ya existente. [dibujar] no crea objetos.
 * - Sirve igual para Views (isla) y para Compose (configuración, vía nativeCanvas).
 */
class PintorBarra(private val densidad: Float) {

    private val pOnda = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.BUTT }
    private val pRecta = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val pInactiva = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val pTapa = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val pIndicador = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val pPunto = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

    private val base = Path()
    private val onda = Path()
    private val matriz = Matrix()
    private val rectIndicador = RectF()

    // Medidas en píxeles
    private var grosorActivo = 0f
    private var grosorInactivo = 0f
    private var amplitud = 0f
    var largo = 1f
        private set
    var velocidad = 0f
        private set
    private var anchoIndicador = 0f
    private var altoIndicador = 0f
    private var hueco = 0f
    private var radioPunto = 0f

    private var ancho = 0
    private var alto = 0
    private var factorAplicado = Float.NaN

    init { aplicar(EstiloBarra.NORMAL) }

    fun aplicar(e: EstiloBarra) {
        grosorActivo = e.grosorActivo * densidad
        grosorInactivo = e.grosorInactivo * densidad
        amplitud = e.alturaOnda * densidad
        largo = max(e.largoOnda * densidad, 4f)
        velocidad = e.velocidadOnda * densidad
        anchoIndicador = e.anchoIndicador * densidad
        altoIndicador = e.altoIndicador * densidad
        hueco = e.hueco * densidad
        radioPunto = e.radioPunto * densidad
        pOnda.strokeWidth = grosorActivo; pOnda.color = e.colorActivo
        pRecta.strokeWidth = grosorActivo; pRecta.color = e.colorActivo
        pTapa.color = e.colorActivo
        pInactiva.strokeWidth = grosorInactivo; pInactiva.color = e.colorInactivo
        pIndicador.color = e.colorIndicador
        pPunto.color = e.colorPunto
        construir()
    }

    /** Fracción (0..1) que corresponde a la coordenada [x]: para los deslizadores. */
    fun fraccionEn(x: Float): Float {
        val margen = max(grosorActivo, anchoIndicador) / 2f
        val x0 = margen
        val x1 = ancho - max(margen, radioPunto)
        return if (x1 <= x0) 0f else ((x - x0) / (x1 - x0)).coerceIn(0f, 1f)
    }

    /** Alto mínimo que necesita la barra (onda o indicador, lo que sea mayor). */
    fun altoNecesario(): Int = (max(altoIndicador, 2 * amplitud + grosorActivo) + 2 * densidad).toInt()

    fun medir(w: Int, h: Int) {
        if (w == ancho && h == alto) return
        ancho = w; alto = h
        construir()
    }

    /** Precalcula la onda a amplitud completa, centrada en el alto. Solo al cambiar tamaño o estilo. */
    private fun construir() {
        base.rewind()
        factorAplicado = Float.NaN
        if (ancho <= 0) return
        val cy = alto / 2f
        val k = (2 * PI / largo).toFloat()
        val paso = largo / 4f
        var x = -largo
        val fin = ancho + 2 * largo
        base.moveTo(x, cy + amplitud * sin(k * x))
        // Cada cuarto de onda es una cúbica de Hermite (x lineal): extremos y pendientes exactos.
        while (x < fin) {
            val x1 = x + paso
            val y0 = cy + amplitud * sin(k * x)
            val y1 = cy + amplitud * sin(k * x1)
            val m0 = amplitud * k * cos(k * x)
            val m1 = amplitud * k * cos(k * x1)
            val d = paso / 3f
            base.cubicTo(x + d, y0 + d * m0, x1 - d, y1 - d * m1, x1, y1)
            x = x1
        }
    }

    /**
     * @param progreso 0..1
     * @param fase desplazamiento de la onda en px (0..largo)
     * @param factor 0 = recta, 1 = onda completa
     * @param escalaIndicador ancho del indicador (1 = normal; <1 más delgado al arrastrar)
     */
    fun dibujar(c: Canvas, progreso: Float, fase: Float, factor: Float, escalaIndicador: Float = 1f) {
        if (ancho <= 0) return
        val cy = alto / 2f
        val margen = max(grosorActivo, anchoIndicador) / 2f
        val x0 = margen
        val x1 = ancho - max(margen, radioPunto)
        val p = progreso.coerceIn(0f, 1f)
        val px = x0 + p * (x1 - x0)
        val mitadInd = anchoIndicador * escalaIndicador / 2f
        val finActivo = px - mitadInd - hueco
        val inicioInactivo = px + mitadInd + hueco
        val r = grosorActivo / 2f

        // Parte recorrida
        if (finActivo > x0) {
            val amp = amplitud * factor
            if (amp < 0.3f) {
                c.drawLine(x0, cy, finActivo, cy, pRecta)
            } else {
                if (factor != factorAplicado) {
                    matriz.setScale(1f, factor, 0f, cy)
                    base.transform(matriz, onda)
                    factorAplicado = factor
                }
                val guardado = c.save()
                c.clipRect(x0, 0f, finActivo, alto.toFloat())
                c.translate(-fase, 0f)
                c.drawPath(onda, pOnda)
                c.restoreToCount(guardado)
                // Extremos redondeados (el recorte deja la onda cortada en recto).
                val k = (2 * PI / largo).toFloat()
                c.drawCircle(x0, cy + amp * sin(k * (x0 + fase)), r, pTapa)
                c.drawCircle(finActivo, cy + amp * sin(k * (finActivo + fase)), r, pTapa)
            }
        }

        // Parte restante (recta, más delgada) y punto final
        if (inicioInactivo < x1) c.drawLine(inicioInactivo, cy, x1, cy, pInactiva)
        c.drawCircle(x1, cy, radioPunto, pPunto)

        // Indicador: píldora vertical
        val mh = altoIndicador / 2f
        rectIndicador.set(px - mitadInd, cy - mh, px + mitadInd, cy + mh)
        c.drawRoundRect(rectIndicador, mitadInd, mitadInd, pIndicador)
    }
}
