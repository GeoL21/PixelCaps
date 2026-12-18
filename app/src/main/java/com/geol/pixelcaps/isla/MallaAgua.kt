package com.geol.pixelcaps.isla

import android.graphics.RectF
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.sin

/**
 * Física del agua de la isla (ecuación de onda en una malla), compartida por la gota de los
 * avisos y la del reproductor. Las ondas rebotan en el borde redondeado de la isla y se cruzan.
 *
 * Corre a [ritmo] pasos por segundo y deja en [v] el estado interpolado entre los dos últimos
 * pasos: se ve fluida a 120 Hz sin simular de más. Solo reserva memoria al cambiar de tamaño.
 *
 * @param celda tamaño de cada celda en px (1 dp para la isla compacta; 2 dp para la tarjeta).
 */
internal class MallaAgua(private val celda: Float) {
    var w = 0; private set
    var h = 0; private set
    private var a = FloatArray(0)    // estado actual
    private var b = FloatArray(0)    // estado anterior (luego, el siguiente)
    /** Estado interpolado para dibujar. */
    var v = FloatArray(0); private set
    /** Dentro de la forma. */
    var m = BooleanArray(0); private set
    private var radioMalla = -1f

    /** Gotas activas: huella (índices y pesos) y pasos desde que cayeron (para el latido). */
    private val huellas = Array(MAX_GOTAS) { IntArray(0) }
    private val pesos = Array(MAX_GOTAS) { FloatArray(0) }
    private val latido = IntArray(MAX_GOTAS) { -1 }
    private var siguienteGota = 0
    private val idxTmp = IntArray(HUELLA_MAX)
    private val pesoTmp = FloatArray(HUELLA_MAX)

    var ritmo = 50f
    private var pasos = 0

    /** Celdas del agua pegadas al borde de la isla: a lo largo (arriba y abajo) y en las puntas redondeadas. */
    private var bordeLado = IntArray(0)
    private var bordePunta = IntArray(0)
    /** Mayor altura del agua en el borde durante el último [avanzar] (para sentir el choque de las ondas). */
    var choqueLado = 0f; private set
    var choquePunta = 0f; private set

    /** Ajusta la malla a [rect] (solo si cambió de verdad). Devuelve true si se rehízo (agua quieta). */
    fun medir(rect: RectF, radio: Float): Boolean {
        val nw = ceil(rect.width() / celda).toInt().coerceAtLeast(4)
        val nh = ceil(rect.height() / celda).toInt().coerceAtLeast(4)
        if (w > 0 && abs(nw - w) < 3 && abs(nh - h) < 3 && radio == radioMalla) return false
        w = nw; h = nh; radioMalla = radio
        val n = w * h
        a = FloatArray(n); b = FloatArray(n); v = FloatArray(n); m = BooleanArray(n)
        val r = (radio / celda).coerceAtMost(h / 2f)
        for (y in 1 until h - 1) for (x in 1 until w - 1) {
            val cx = x + 0.5f; val cy = y + 0.5f
            val dx = if (cx < r) r - cx else if (cx > w - r) cx - (w - r) else 0f
            val dy = if (cy < r) r - cy else if (cy > h - r) cy - (h - r) else 0f
            m[y * w + x] = dx * dx + dy * dy <= r * r
        }
        // Celdas dentro con algún vecino fuera: el borde contra el que chocan las ondas.
        var nl = 0; var np = 0
        val lado = IntArray(n); val punta = IntArray(n)
        for (y in 1 until h - 1) for (x in 1 until w - 1) {
            val i = y * w + x
            if (!m[i] || (m[i - 1] && m[i + 1] && m[i - w] && m[i + w])) continue
            if (x + 0.5f < r || x + 0.5f > w - r) punta[np++] = i else lado[nl++] = i
        }
        bordeLado = lado.copyOf(nl); bordePunta = punta.copyOf(np)
        for (k in 0 until MAX_GOTAS) latido[k] = -1
        return true
    }

    /** Agua quieta y reloj a cero. */
    fun reiniciar() {
        a.fill(0f); b.fill(0f); v.fill(0f)
        pasos = 0
        for (k in 0 until MAX_GOTAS) latido[k] = -1
    }

    /** Cae una gota en la celda ([gx], [gy]): hunde el agua y sigue latiendo un momento. */
    fun gota(gx: Int, gy: Int) {
        val sr = RADIO_GOTA
        val alcance = (sr * 2).toInt()
        var n = 0
        for (y in -alcance..alcance) for (x in -alcance..alcance) {
            val X = gx + x; val Y = gy + y
            if (X < 1 || Y < 1 || X >= w - 1 || Y >= h - 1 || !m[Y * w + X] || n >= HUELLA_MAX) continue
            idxTmp[n] = Y * w + X; pesoTmp[n] = exp(-(x * x + y * y) / (2f * sr * sr * 0.6f)); n++
        }
        val k = siguienteGota; siguienteGota = (siguienteGota + 1) % MAX_GOTAS
        if (huellas[k].size != n) { huellas[k] = IntArray(n); pesos[k] = FloatArray(n) }
        System.arraycopy(idxTmp, 0, huellas[k], 0, n); System.arraycopy(pesoTmp, 0, pesos[k], 0, n)
        val hu = huellas[k]; val pe = pesos[k]
        for (j in hu.indices) a[hu[j]] -= 1.1f * pe[j]
        latido[k] = 0
    }

    private fun inyectar() {
        for (k in 0 until MAX_GOTAS) {
            val p = latido[k]
            if (p < 0) continue
            val tau = p / 50f
            if (tau > 1.6f) { latido[k] = -1; continue }
            latido[k] = p + 1
            val amp = 0.16f * sin(2f * PI.toFloat() * 1.7f * tau) * exp(-tau / 0.5f)
            val hu = huellas[k]; val pe = pesos[k]
            for (j in hu.indices) a[hu[j]] += amp * pe[j]
        }
    }

    private fun paso() {
        val n = w
        for (y in 1 until h - 1) {
            var i = y * n + 1
            for (x in 1 until n - 1) {
                b[i] = if (!m[i]) 0f else ((a[i - 1] + a[i + 1] + a[i - n] + a[i + n]) * 0.5f - b[i]) * AMORTIGUA
                i++
            }
        }
        val s = a; a = b; b = s
        for (i in bordeLado) { val v = abs(a[i]); if (v > choqueLado) choqueLado = v }
        for (i in bordePunta) { val v = abs(a[i]); if (v > choquePunta) choquePunta = v }
    }

    /** Avanza la física hasta [t] s y deja en [v] el estado interpolado. */
    fun avanzar(t: Float) {
        val objetivo = t * ritmo
        var hechos = 0
        choqueLado = 0f; choquePunta = 0f
        while (pasos + 1 <= objetivo && hechos < MAX_PASOS_CUADRO) { inyectar(); paso(); pasos++; hechos++ }
        if (pasos + 1 <= objetivo) pasos = objetivo.toInt() // se atrasó mucho: no intenta alcanzarlo
        val f = (objetivo - pasos).coerceIn(0f, 1f)
        val aa = a; val bb = b; val vv = v
        for (i in vv.indices) vv[i] = bb[i] + (aa[i] - bb[i]) * f
    }

    private companion object {
        /** Amortiguación por paso (la onda pierde ~20 % por segundo, como en el diseño). */
        const val AMORTIGUA = 0.9956f
        const val MAX_PASOS_CUADRO = 4
        const val MAX_GOTAS = 4
        /** Radio de la gota, en celdas. */
        const val RADIO_GOTA = 3.2f
        const val HUELLA_MAX = 256
    }
}
