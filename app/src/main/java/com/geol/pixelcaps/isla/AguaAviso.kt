package com.geol.pixelcaps.isla

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader

/**
 * Gota de agua: la isla compacta es una superficie de agua de verdad (ecuación de onda en una
 * malla de 1 dp). Antes de cada gota se enciende un brillo sobre la cámara; la gota cae, las ondas
 * se abren, rebotan en los bordes redondeados y se cruzan, con brillo y sombra del color de la app.
 *
 * La física corre a [PASOS_SEG] pasos por segundo (÷ k según la velocidad elegida) y la imagen se
 * interpola entre los dos últimos pasos en cada cuadro: se ve fluida a 120 Hz sin simular de más.
 * Todo se reserva al cambiar de tamaño; en cada cuadro no se crea ningún objeto.
 */
internal class AguaAviso(private val d: Float, private val vibra: VibraAviso) {
    private val malla = MallaAgua(d)
    private var px = IntArray(0)
    private var bmp: Bitmap? = null

    private val pintura = Paint(Paint.FILTER_BITMAP_FLAG)
    private val destello = Paint(Paint.ANTI_ALIAS_FLAG)
    private var gradiente: RadialGradient? = null
    private val matriz = Matrix()
    private val dst = RectF()

    private var cr = 0; private var cg = 0; private var cb = 0
    private var color = 0

    private var gotasCaidas = 0
    private var k = 1f

    /**
     * Choques de la última gota contra los lados largos y contra las puntas: desde qué momento
     * (s) puede llegar su onda. Se vibra cuando el agua del borde de verdad sube (la onda chocó);
     * con varias gotas, así cada toque espera a la onda de la suya y no salen juntos.
     */
    private var desdeLado = Float.MAX_VALUE
    private var desdePunta = Float.MAX_VALUE

    // ---- Tiempos (s), escalados por k ----
    fun caida(i: Int) = (PREVIO + i * ENTRE_GOTAS) * k
    val inicioBorde get() = total - DESVANECER * k
    val total get() = caida(GOTAS - 1) + DESPUES * k

    fun reiniciar(color: Int, k: Float) {
        this.k = k
        malla.ritmo = PASOS_SEG / k
        if (this.color != color || gradiente == null) {
            this.color = color
            cr = color shr 16 and 255; cg = color shr 8 and 255; cb = color and 255
            gradiente = RadialGradient(
                0f, 0f, 1f,
                intArrayOf(0xE6FFFFFF.toInt(), (0xD9 shl 24) or (color and 0xFFFFFF), color and 0xFFFFFF),
                floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP,
            )
            destello.shader = gradiente
        }
        malla.reiniciar()
        gotasCaidas = 0
        desdeLado = Float.MAX_VALUE; desdePunta = Float.MAX_VALUE
    }

    /** Avanza la física hasta [t] s y dibuja el agua recortada a la forma (con [alfa] 0..1). */
    fun dibujar(c: Canvas, t: Float, rect: RectF, radio: Float, alfa: Float) {
        if (malla.medir(rect, radio) || bmp == null || bmp!!.width != malla.w || bmp!!.height != malla.h) {
            bmp?.recycle()
            bmp = Bitmap.createBitmap(malla.w, malla.h, Bitmap.Config.ARGB_8888)
            px = IntArray(malla.w * malla.h)
        }
        val bm = bmp ?: return
        val gx = malla.w / 2; val gy = malla.h / 2
        // Gotas que ya tocaba soltar (sobre la cámara, al centro).
        while (gotasCaidas < GOTAS && t >= caida(gotasCaidas)) {
            malla.gota(gx, gy); gotasCaidas++
            // La onda avanza ~ritmo/√2 celdas por segundo: llega primero arriba y abajo, luego a las puntas.
            val celdasSeg = malla.ritmo * 0.7071f
            desdeLado = t + (malla.h / 2f - RADIO_HUELLA) / celdasSeg * LLEGADA
            desdePunta = t + (malla.w / 2f - RADIO_HUELLA) / celdasSeg * LLEGADA
        }
        malla.avanzar(t)
        // Las ondas chocan con la isla: un toque suave (solo mientras el agua se ve entera).
        if (alfa >= 1f) {
            if (t >= desdeLado && malla.choqueLado > UMBRAL_CHOQUE && vibra.toque()) desdeLado = Float.MAX_VALUE
            else if (t >= desdePunta && malla.choquePunta > UMBRAL_CHOQUE && vibra.toque()) desdePunta = Float.MAX_VALUE
        }
        pintar()
        bm.setPixels(px, 0, malla.w, 0, 0, malla.w, malla.h)
        pintura.alpha = (255 * alfa).toInt().coerceIn(0, 255)
        dst.set(rect.left, rect.top, rect.left + malla.w * d, rect.top + malla.h * d)
        c.drawBitmap(bm, null, dst, pintura)
        // Brillo sobre la cámara antes de cada gota.
        val g = gotasCaidas
        if (g < GOTAS) {
            val tc = caida(g); val pre = PREVIO * k
            if (t > tc - pre) {
                val fl = 1f - (tc - t) / pre
                val cx = rect.left + (gx + 0.5f) * d; val cy = rect.top + (gy + 0.5f) * d
                val radioFl = (3f + 5f * fl) * d
                matriz.setScale(radioFl, radioFl); matriz.postTranslate(cx, cy)
                gradiente?.setLocalMatrix(matriz)
                destello.alpha = (255 * fl * alfa).toInt().coerceIn(0, 255)
                c.drawCircle(cx, cy, radioFl, destello)
            }
        }
    }

    /** Luz desde arriba a la izquierda: la pendiente da brillo o sombra; la altura, un tinte. */
    private fun pintar() {
        val base = (0xFF shl 24) or ((cr * 0.06f).toInt() shl 16) or ((cg * 0.06f).toInt() shl 8) or (cb * 0.06f).toInt()
        val n = malla.w; val v = malla.v; val m = malla.m
        for (y in 0 until malla.h) {
            var i = y * n
            for (x in 0 until n) {
                if (!m[i]) { px[i] = base; i++; continue }
                val s = (v[i - 1] - v[i + 1]) + (v[i - n] - v[i + n]) * 1.1f
                val l = s * 3.6f
                val k1 = if (l > 0f) (if (l > 1f) 1f else l) else 0f
                val k2 = if (l > 0.75f) (l - 0.75f) * 0.9f else 0f
                var sh = if (l < 0f) 1f + l * 0.55f else 1f
                if (sh < 0.3f) sh = 0.3f
                val tinte = 0.05f + (-v[i] * 0.35f).coerceIn(0f, 0.35f)
                val luz = k1 * 0.7f + tinte
                val r = ((cr * 0.06f + cr * luz + 255f * k2) * sh).toInt().coerceAtMost(255)
                val gg = ((cg * 0.06f + cg * luz + 255f * k2) * sh).toInt().coerceAtMost(255)
                val bb = ((cb * 0.06f + cb * luz + 255f * k2) * sh).toInt().coerceAtMost(255)
                px[i] = (0xFF shl 24) or (r shl 16) or (gg shl 8) or bb
                i++
            }
        }
    }

    private companion object {
        /** Pasos de física por segundo a velocidad media (ondas de ~35 dp/s). */
        const val PASOS_SEG = 50f
        const val GOTAS = 3
        /** Brillo previo a cada gota y separación entre gotas (s, a velocidad media). */
        const val PREVIO = 0.5f
        const val ENTRE_GOTAS = 2.6f
        /** Tras la última gota, el agua sigue un rato y se desvanece mientras se enciende el borde. */
        const val DESPUES = 2.8f
        const val DESVANECER = 1.2f
        /** Altura del agua en el borde que cuenta como choque. */
        const val UMBRAL_CHOQUE = 0.06f
        /** Radio de la huella de la gota (celdas) y margen para no adelantar el choque (fracción del viaje). */
        const val RADIO_HUELLA = 3f
        const val LLEGADA = 0.85f
    }
}
