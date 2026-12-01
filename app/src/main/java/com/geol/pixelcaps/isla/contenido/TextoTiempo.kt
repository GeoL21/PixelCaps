package com.geol.pixelcaps.isla.contenido

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.os.Build
import android.util.TypedValue
import android.view.View

/**
 * Reloj en números tabulares. Dibuja directo desde un CharArray: cambiar de segundo no crea
 * texto nuevo ni pide layout (el ancho es fijo). Solo late (una vez por segundo, alineado al
 * cambio de segundo) mientras se ve.
 */
class TextoTiempo(ctx: Context, sp: Float, color: Int, private val alFinal: Boolean) : View(ctx) {

    private val pintura = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sp, ctx.resources.displayMetrics)
        typeface = Typeface.create(Typeface.DEFAULT, 700, false)
        fontFeatureSettings = "tnum"
        this.color = color
    }
    private val buf = CharArray(16)
    private var largo = 0
    private var base = 0L
    private var regresiva = false
    private var corriendo = false

    var activo = false
        set(v) {
            field = v
            removeCallbacks(latido)
            if (v) latir()
        }

    private val latido = Runnable { latir() }

    init {
        if (Build.VERSION.SDK_INT >= 35) setRequestedFrameRate(REQUESTED_FRAME_RATE_CATEGORY_LOW)
    }

    /** Fuente, tamaño (sp) y color. Solo al cambiar la configuración. */
    fun estilo(tf: Typeface, sp: Float, c: Int) {
        val px = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sp, resources.displayMetrics)
        // Solo se vuelve a medir si cambia el tamaño del texto; un color nuevo solo redibuja.
        val medir = pintura.typeface != tf || pintura.textSize != px
        pintura.typeface = tf
        pintura.textSize = px
        pintura.color = c
        if (medir) requestLayout()
        invalidate()
    }

    /** Solo el tamaño (para que quepa en una isla angosta). */
    fun tamano(sp: Float) {
        val px = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sp, resources.displayMetrics)
        if (pintura.textSize == px) return
        pintura.textSize = px
        requestLayout(); invalidate()
    }

    /** Ancho que ocuparía con [sp] (el tiempo actual, o al menos "00:00"). */
    fun anchoCon(sp: Float): Float {
        val p = Paint(pintura).apply { textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sp, resources.displayMetrics) }
        return maxOf(p.measureText(buf, 0, largo), p.measureText("00:00"))
    }

    fun cronometro(base: Long, regresiva: Boolean) {
        this.base = base; this.regresiva = regresiva; corriendo = true
        removeCallbacks(latido)
        if (activo) latir() else actualizar(System.currentTimeMillis())
    }

    fun fijo(t: CharSequence) {
        corriendo = false
        removeCallbacks(latido)
        largo = minOf(t.length, buf.size)
        for (i in 0 until largo) buf[i] = t[i]
        invalidate()
    }

    private fun latir() {
        if (!corriendo) return
        val ahora = System.currentTimeMillis()
        actualizar(ahora)
        val ms = if (regresiva) base - ahora else ahora - base
        var espera = if (regresiva) Math.floorMod(ms, 1000L) else 1000L - Math.floorMod(ms, 1000L)
        if (espera <= 0L) espera = 1000L
        postDelayed(latido, espera + 2)
    }

    private fun actualizar(ahora: Long) {
        val ms = if (regresiva) base - ahora else ahora - base
        // Se redondea hacia abajo, igual que el chip del sistema (si no, los dos relojes
        // muestran un segundo distinto). Pasado el fin, cuenta en negativo.
        var seg = Math.floorDiv(ms, 1000L)
        var i = 0
        if (seg < 0) { buf[i++] = '-'; seg = -seg }
        val h = seg / 3600; val m = (seg / 60) % 60; val s = seg % 60
        if (h > 0) {
            i = escribir(h, i, 1); buf[i++] = ':'; i = escribir(m, i, 2)
        } else {
            i = escribir(m, i, 1)
        }
        buf[i++] = ':'; i = escribir(s, i, 2)
        largo = i
        invalidate()
    }

    private fun escribir(n: Long, desde: Int, minimo: Int): Int {
        var digitos = 1; var t = n
        while (t >= 10) { t /= 10; digitos++ }
        if (digitos < minimo) digitos = minimo
        var v = n
        for (k in digitos - 1 downTo 0) { buf[desde + k] = ('0' + (v % 10).toInt()); v /= 10 }
        return desde + digitos
    }

    override fun onMeasure(wSpec: Int, hSpec: Int) {
        val fm = pintura.fontMetricsInt
        val w = pintura.measureText("-00:00:00").toInt() + 2
        setMeasuredDimension(resolveSize(w, wSpec), resolveSize(fm.descent - fm.ascent, hSpec))
    }

    override fun onDraw(c: Canvas) {
        val fm = pintura.fontMetrics
        val y = (height - (fm.descent + fm.ascent)) / 2f
        val ancho = pintura.measureText(buf, 0, largo)
        val x = if (alFinal) width - ancho else 0f
        c.drawText(buf, 0, largo, x, y, pintura)
    }
}
