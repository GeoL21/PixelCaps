package com.geol.pixelcaps.isla

import android.animation.ValueAnimator
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import android.graphics.RectF
import android.graphics.Shader
import android.view.View
import android.view.animation.LinearInterpolator
import android.view.animation.PathInterpolator
import androidx.core.graphics.ColorUtils
import com.geol.pixelcaps.config.EstiloAviso
import kotlin.math.min

/**
 * Animación de aviso de la isla compacta (modo "Al tocar"): se reproduce UNA vez con el estilo
 * elegido y termina en un borde encendido del color de la app, que queda quieto (sin cuadros)
 * hasta que el usuario abre el mensaje. Cada mensaje nuevo la vuelve a reproducir.
 *
 * Todo se dibuja en la ventana de la isla: [dibujarDentro] antes del contenido (recortado a la
 * forma) y [dibujarFuera] después. Sin asignar memoria en cada cuadro.
 */
class EfectoAviso(private val vista: View) {
    private val d = vista.resources.displayMetrics.density

    /** Hay algo que dibujar (animación o borde final). */
    var activo = false
        private set
    private var estilo = EstiloAviso.PISTA
    private var color = 0
    private var k = 1f
    private var vuelta = 2.4f
    /** Segundos transcurridos de la animación; ≥ [total] = solo el borde final. */
    private var t = 0f
    private var total = 0f
    /** Cuándo empieza a encenderse el borde final. */
    private var inicioBorde = 0f

    private val vibra = VibraAviso(vista.context)
    private val agua = AguaAviso(d, vibra)
    private val rayos = RayosAviso(d, vibra)

    private val reloj = ValueAnimator.ofFloat(0f, 1f).apply {
        interpolator = LinearInterpolator()
        addUpdateListener { t = it.animatedFraction * total; vista.invalidate() }
    }

    private val easeOut = PathInterpolator(0f, 0f, 0.58f, 1f)
    private val easeInOut = PathInterpolator(0.42f, 0f, 0.58f, 1f)

    private val trazo = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val banda = Paint(Paint.ANTI_ALIAS_FLAG)
    private var degradado: LinearGradient? = null
    private val matriz = Matrix()

    // Contorno de la pista y del borde (sobre el borde de la isla), medido solo cuando cambia la forma.
    private val camino = Path()
    private val tramo = Path()
    private val medida = PathMeasure()
    private var largo = 0f
    private val rectMedido = RectF()
    private var radioMedido = -1f
    private val r1 = RectF()
    private val r2 = RectF()
    private val recorte = Path()

    /**
     * Empieza el aviso. [animar] = false deja directamente el borde final (por ejemplo, al volver
     * de los accesos con el aviso aún pendiente).
     */
    fun iniciar(estilo: EstiloAviso, color: Int, velocidad: Int, animar: Boolean) {
        this.estilo = estilo
        if (this.color != color || degradado == null) {
            this.color = color
            degradado = LinearGradient(
                0f, 0f, ANCHO_BANDA * d, 0f,
                intArrayOf(0, ColorUtils.setAlphaComponent(color, 140), 0), null, Shader.TileMode.CLAMP,
            )
            banda.shader = degradado
        }
        vuelta = EstiloAviso.segundosVuelta(velocidad)
        k = EstiloAviso.k(velocidad)
        // Se repite [VECES] veces; el borde fijo se enciende durante la última.
        val n = VECES - 1
        when (estilo) {
            EstiloAviso.PISTA -> { inicioBorde = n * vuelta + vuelta * 0.65f; total = VECES * vuelta + 0.45f * k }
            EstiloAviso.BARRIDO -> { inicioBorde = n * 2f * k + 0.96f * k; total = n * 2f * k + 1.7f * k }
            EstiloAviso.DESTELLO -> { inicioBorde = VECES * 1.6f * k; total = (2 * VECES + 1) * 0.8f * k }
            EstiloAviso.ONDA -> { inicioBorde = VECES * 1.8f * k; total = (2 * VECES + 1) * 0.9f * k }
            EstiloAviso.GOTA -> { agua.reiniciar(color, k); inicioBorde = agua.inicioBorde; total = agua.total }
            EstiloAviso.RELAMPAGOS -> { rayos.reiniciar(color, k); inicioBorde = rayos.finRayos; total = inicioBorde + 0.45f * k }
        }
        activo = true
        reloj.cancel()
        if (animar) {
            t = 0f
            reloj.duration = (total * 1000).toLong()
            reloj.start()
        } else t = total
        vista.invalidate()
    }

    /** Se abrió el mensaje, se cambió de estado o la isla se ocultó: nada más que dibujar. */
    fun detener() {
        if (!activo) return
        activo = false
        reloj.cancel()
        vista.invalidate()
    }

    /** Barrido de brillo y gota de agua: por dentro, detrás del logo y el contador. */
    fun dibujarDentro(c: Canvas, rect: RectF, radio: Float) {
        if (!activo) return
        if (estilo == EstiloAviso.GOTA) { gota(c, rect, radio); return }
        if (estilo == EstiloAviso.RELAMPAGOS) { relampagos(c, rect, radio); return }
        if (estilo != EstiloAviso.BARRIDO) return
        // Cada barrido: cruza en 1,2 s × k y espera 0,8 s × k.
        val vez = (t / (2f * k)).toInt()
        val tt = t - vez * 2f * k
        if (vez >= VECES || tt >= 1.2f * k) return
        val p = easeInOut.getInterpolation((tt / (1.2f * k)).coerceIn(0f, 1f))
        val ancho = ANCHO_BANDA * d
        val x = rect.left - ancho - 10f * d + (rect.width() + ancho + 20f * d) * p
        recorte.rewind()
        recorte.addRoundRect(rect, radio, radio, Path.Direction.CW)
        c.save()
        c.clipPath(recorte)
        matriz.setTranslate(x, 0f)
        degradado?.setLocalMatrix(matriz)
        c.drawRect(x, rect.top, x + ancho, rect.bottom, banda)
        c.restore()
    }

    /** El agua llena la isla y, al final, se desvanece al negro mientras se enciende el borde. */
    private fun gota(c: Canvas, rect: RectF, radio: Float) {
        if (t >= total) return
        val alfa = if (t <= inicioBorde) 1f else 1f - easeInOut.getInterpolation(((t - inicioBorde) / (total - inicioBorde)).coerceIn(0f, 1f))
        recorte.rewind()
        recorte.addRoundRect(rect, radio, radio, Path.Direction.CW)
        val n = c.save()
        c.clipPath(recorte)
        agua.dibujar(c, t, rect, radio, alfa)
        c.restoreToCount(n)
    }

    /** Los relámpagos cruzan por dentro de la isla, recortados a su forma. */
    private fun relampagos(c: Canvas, rect: RectF, radio: Float) {
        if (t >= inicioBorde) return
        recorte.rewind()
        recorte.addRoundRect(rect, radio, radio, Path.Direction.CW)
        val n = c.save()
        c.clipPath(recorte)
        rayos.dibujar(c, t, rect)
        c.restoreToCount(n)
    }

    /** Pista, onda, destello y el borde final: por fuera (o encima) de la isla. */
    fun dibujarFuera(c: Canvas, rect: RectF, radio: Float) {
        if (!activo) return
        medir(rect, radio)
        when (estilo) {
            EstiloAviso.PISTA -> if (t < VECES * vuelta) pista(c)
            EstiloAviso.ONDA -> anillos(c, 1.8f * k) { f -> onda(c, rect, radio, f) }
            EstiloAviso.DESTELLO -> anillos(c, 1.6f * k) { f -> destello(c, rect, f) }
            EstiloAviso.BARRIDO, EstiloAviso.GOTA, EstiloAviso.RELAMPAGOS -> Unit
        }
        // Borde final: se enciende suave y queda quieto.
        val b = if (total <= inicioBorde) 1f else ((t - inicioBorde) / (total - inicioBorde)).coerceIn(0f, 1f)
        if (b > 0f) borde(c, easeOut.getInterpolation(b))
    }

    private fun medir(rect: RectF, radio: Float) {
        if (rect == rectMedido && radio == radioMedido) return
        rectMedido.set(rect); radioMedido = radio
        val m = FUERA * d
        r1.set(rect.left - m, rect.top - m, rect.right + m, rect.bottom + m)
        val rr = min(radio + m, min(r1.width(), r1.height()) / 2f)
        camino.rewind()
        camino.addRoundRect(r1, rr, rr, Path.Direction.CW)
        medida.setPath(camino, true)
        largo = medida.length
    }

    /** Un tramo sólido del color de la app (22 % del contorno, sin resplandor) a velocidad constante; al final de la vuelta crece y cierra el borde. */
    private fun pista(c: Canvas) {
        if (largo <= 0f) return
        val f = t / vuelta
        val inicio = 0f
        // Solo en la última vuelta el tramo crece hasta cerrar el borde.
        val crece = ((f - (VECES - 1) - 0.65f) / 0.35f).coerceIn(0f, 1f)
        val fraccion = 0.22f + 0.78f * easeInOut.getInterpolation(crece)
        val cabeza = inicio + largo * f
        segmento(cabeza - largo * fraccion, cabeza)
        trazo.color = color; trazo.alpha = 255; trazo.strokeWidth = GROSOR * d
        c.drawPath(tramo, trazo)
    }

    /** Tramo [desde, hasta] del contorno (puede dar la vuelta). */
    private fun segmento(desde: Float, hasta: Float) {
        tramo.rewind()
        var a = desde % largo; if (a < 0) a += largo
        val l = (hasta - desde).coerceAtMost(largo)
        val b = a + l
        if (b <= largo) medida.getSegment(a, b, tramo, true)
        else { medida.getSegment(a, largo, tramo, true); medida.getSegment(0f, b - largo, tramo, true) }
    }

    /** Dos anillos por ciclo de [ciclo] s: el segundo sale a la mitad. Una sola tanda. */
    private inline fun anillos(c: Canvas, ciclo: Float, dibujar: (Float) -> Unit) {
        for (i in 0 until 2 * VECES) {
            val f = (t - i * ciclo / 2f) / ciclo
            if (f in 0f..1f) dibujar(easeOut.getInterpolation(f))
        }
    }

    private fun onda(c: Canvas, rect: RectF, radio: Float, f: Float) {
        val sx = 1f + 0.28f * f
        val sy = 1f + 0.9f * f
        val cx = rect.centerX(); val cy = rect.centerY()
        val w = rect.width() * sx / 2f; val h = rect.height() * sy / 2f
        r2.set(cx - w, cy - h, cx + w, cy + h)
        trazo.color = color; trazo.alpha = (255 * 0.9f * (1f - f)).toInt(); trazo.strokeWidth = 1.4f * d
        c.drawRoundRect(r2, min(radio * sx, w), min(radio * sy, h), trazo)
    }

    private fun destello(c: Canvas, rect: RectF, f: Float) {
        // El logo (24 dp) está centrado a media altura de la izquierda (márgenes concéntricos).
        val cx = rect.left + rect.height() / 2f
        val cy = rect.centerY()
        trazo.color = color; trazo.alpha = (255 * 0.9f * (1f - f)).toInt(); trazo.strokeWidth = 1.4f * d
        c.drawCircle(cx, cy, 12f * d * (1f + 1.4f * f) - 1f * d, trazo)
    }

    /** Borde encendido: trazo fino y sólido del color de la app, sin resplandor. */
    private fun borde(c: Canvas, b: Float) {
        trazo.color = color; trazo.alpha = (255 * b).toInt(); trazo.strokeWidth = GROSOR * d
        c.drawPath(camino, trazo)
    }

    private companion object {
        /** Grosor (dp) de la pista y del borde final: el mismo, para que no cambie al encenderse. */
        const val GROSOR = 1.8f
        /**
         * La pista y el borde van pegados a la isla, por dentro de su orilla: un solo contorno
         * sólido, sin hueco (sobre pantallas claras el hueco se veía como un anillo blanco).
         */
        const val FUERA = -GROSOR / 2f
        const val ANCHO_BANDA = 60f
        /** Veces que se repite la animación antes de quedar el borde fijo. */
        const val VECES = 3
    }
}
