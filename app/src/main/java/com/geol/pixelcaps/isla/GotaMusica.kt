package com.geol.pixelcaps.isla

import android.animation.ValueAnimator
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.View
import android.view.animation.LinearInterpolator
import com.geol.pixelcaps.movimiento.Movimiento

/**
 * Gota en el reproductor: al tocar ▶/⏸, ⏭ o ⏮ cae una gota sobre el botón y la tarjeta se
 * cubre con un velo de agua hecho con los colores de la carátula (difuminada y estirada). Las
 * ondas refractan el velo y le dan brillo y sombra; después se desvanece al negro AMOLED.
 *
 * Se dibuja en la ventana de la isla, detrás de los textos y botones (siempre se leen).
 * No crea objetos por cuadro: la carátula difuminada se prepara una vez por canción y tamaño.
 */
class GotaMusica(private val vista: View) {
    private val d = vista.resources.displayMetrics.density
    private val celda = CELDA_DP * d
    private val malla = MallaAgua(celda)
    private var px = IntArray(0)
    private var fondo = IntArray(0)
    private var bmp: Bitmap? = null
    private val pintura = Paint(Paint.FILTER_BITMAP_FLAG)
    private val dst = RectF()
    private val recorte = Path()

    var activo = false
        private set
    private var t = 0f
    private var fin = DURACION
    /** Gota pedida (relativa a la forma) que cae en el próximo cuadro, cuando ya se conoce la malla. */
    private var pendX = Float.NaN
    private var pendY = 0f

    /** Carátula y color de respaldo con que se preparó [fondo]. */
    private var arteUsado: Bitmap? = null
    private var colorUsado = 0
    private var arte: Bitmap? = null
    private var color = 0
    private var fondoW = 0
    private var fondoH = 0

    private val reloj = ValueAnimator.ofFloat(0f, 1f).apply {
        interpolator = LinearInterpolator()
        duration = (RELOJ_MAX * 1000).toLong()
        addUpdateListener {
            t = it.animatedFraction * RELOJ_MAX
            if (t >= fin) { activo = false; cancel() }
            vista.invalidate()
        }
    }

    /**
     * Cae una gota en ([x], [y]) (relativos a la forma, donde se tocó). [arte] es la carátula
     * (null = sin carátula: se usa [colorRespaldo]). Si ya hay agua, la nueva gota se suma.
     */
    fun soltar(x: Float, y: Float, arte: Bitmap?, colorRespaldo: Int) {
        if (Movimiento.reducido) return
        this.arte = arte?.takeIf { !it.isRecycled }
        this.color = colorRespaldo
        pendX = x; pendY = y
        if (!activo) {
            activo = true
            malla.reiniciar()
            t = 0f
            fin = DURACION
            reloj.cancel(); reloj.start()
        } else {
            fin = t + DURACION
        }
        vista.invalidate()
    }

    fun detener() {
        if (!activo) return
        activo = false
        reloj.cancel()
        vista.invalidate()
    }

    fun dibujar(c: Canvas, rect: RectF, radio: Float) {
        if (!activo) return
        if (malla.medir(rect, radio)) {
            // La forma cambió (la tarjeta se cerró o cambió de tamaño): el agua se reinicia.
            bmp?.recycle()
            bmp = Bitmap.createBitmap(malla.w, malla.h, Bitmap.Config.ARGB_8888)
            px = IntArray(malla.w * malla.h)
            arteUsado = null
        }
        prepararFondo()
        if (!pendX.isNaN()) {
            val gx = (pendX / celda).toInt().coerceIn(2, malla.w - 3)
            val gy = (pendY / celda).toInt().coerceIn(2, malla.h - 3)
            malla.gota(gx, gy)
            pendX = Float.NaN
        }
        malla.avanzar(t)
        // Velo: entra rápido y se desvanece al final.
        val entra = (t / ENTRADA).coerceIn(0f, 1f)
        val sale = ((fin - t) / SALIDA).coerceIn(0f, 1f)
        pintar(Movimiento.easeOut.getInterpolation(entra) * Movimiento.easeOut.getInterpolation(sale))
        val bm = bmp ?: return
        bm.setPixels(px, 0, malla.w, 0, 0, malla.w, malla.h)
        dst.set(rect.left, rect.top, rect.left + malla.w * celda, rect.top + malla.h * celda)
        recorte.rewind()
        recorte.addRoundRect(rect, radio, radio, Path.Direction.CW)
        val n = c.save()
        c.clipPath(recorte)
        c.drawBitmap(bm, null, dst, pintura)
        c.restoreToCount(n)
    }

    /** Carátula difuminada (reducida y vuelta a estirar) al tamaño de la malla; una vez por canción. */
    private fun prepararFondo() {
        val a = arte
        if (a === arteUsado && color == colorUsado && fondoW == malla.w && fondoH == malla.h && fondo.size == malla.w * malla.h) return
        arteUsado = a; colorUsado = color; fondoW = malla.w; fondoH = malla.h
        if (fondo.size != malla.w * malla.h) fondo = IntArray(malla.w * malla.h)
        if (a == null) { fondo.fill(color or (0xFF shl 24)); return }
        val chica = Bitmap.createScaledBitmap(a, (malla.w / 6).coerceAtLeast(2), (malla.h / 6).coerceAtLeast(2), true)
        val grande = Bitmap.createScaledBitmap(chica, malla.w, malla.h, true)
        grande.getPixels(fondo, 0, malla.w, 0, 0, malla.w, malla.h)
        if (chica !== a) chica.recycle()
        grande.recycle()
    }

    /**
     * Velo del [VELO] % con la carátula; la pendiente del agua desvía lo que se ve (refracción),
     * aclara las crestas y oscurece los valles. [alfa] = entrada/salida del velo.
     */
    private fun pintar(alfa: Float) {
        val n = malla.w; val h = malla.h; val v = malla.v; val m = malla.m; val f = fondo
        for (y in 0 until h) {
            var i = y * n
            for (x in 0 until n) {
                if (!m[i]) { px[i] = mezcla(f[i], 0f, 1f, 0f, alfa); i++; continue }
                val gx = v[i - 1] - v[i + 1]
                val gy = v[i - n] - v[i + n]
                // Refracción: se ve la carátula un poco desplazada según la inclinación del agua.
                val sx = (x + (gx * REFRACCION).coerceIn(-DESVIO_MAX, DESVIO_MAX)).toInt().coerceIn(0, n - 1)
                val sy = (y + (gy * REFRACCION).coerceIn(-DESVIO_MAX, DESVIO_MAX)).toInt().coerceIn(0, h - 1)
                val l = (gx + gy * 1.1f) * 3.6f
                val k1 = if (l > 0f) (if (l > 1f) 1f else l) else 0f
                val k2 = if (l > 0.75f) ((l - 0.75f) * 0.9f).coerceAtMost(1f) else 0f
                var sh = if (l < 0f) 1f + l * 0.55f else 1f
                if (sh < 0.3f) sh = 0.3f
                px[i] = mezcla(f[sy * n + sx], k1, sh, k2, alfa)
                i++
            }
        }
    }

    /** Color de la carátula con luz ([k1]), sombra ([sh]) y reflejo blanco ([k2]), y su opacidad. */
    private fun mezcla(c: Int, k1: Float, sh: Float, k2: Float, alfa: Float): Int {
        val luz = 1f + k1 * 0.6f
        val r = (((c shr 16 and 255) * luz + 255f * k2) * sh).toInt().coerceIn(0, 255)
        val g = (((c shr 8 and 255) * luz + 255f * k2) * sh).toInt().coerceIn(0, 255)
        val b = (((c and 255) * luz + 255f * k2) * sh).toInt().coerceIn(0, 255)
        val a = ((VELO + 0.25f * k1 + 0.4f * k2).coerceAtMost(1f) * alfa * 255f).toInt().coerceIn(0, 255)
        return (a shl 24) or (r shl 16) or (g shl 8) or b
    }

    private companion object {
        /** Celdas de 2 dp: la tarjeta es grande y así la física sobra a 120 Hz. */
        const val CELDA_DP = 2f
        /** Opacidad del velo con el agua quieta (elegida: 45 %). */
        const val VELO = 0.45f
        /** Vida de cada gota: el velo dura esto desde el último toque. */
        const val DURACION = 2.6f
        const val ENTRADA = 0.12f
        const val SALIDA = 0.8f
        /** Tope del reloj (se reinicia al terminar). */
        const val RELOJ_MAX = 60f
        /** Celdas que se desvía la imagen por unidad de pendiente, y su tope. */
        const val REFRACCION = 14f
        const val DESVIO_MAX = 5f
    }
}
