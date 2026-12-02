package com.geol.pixelcaps.isla.contenido

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.os.SystemClock
import android.util.TypedValue
import android.view.View
import com.geol.pixelcaps.estado.Musica

/**
 * Tiempo transcurrido (o total) de la canción, en números tabulares. Dibuja desde un CharArray
 * (sin crear texto) y solo se redibuja una vez por segundo mientras se ve y suena la música.
 */
class TiempoMusica(ctx: Context, private val total: Boolean) : View(ctx) {

    private val pintura = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 12f, ctx.resources.displayMetrics)
        fontFeatureSettings = "tnum"
        textAlign = if (total) Paint.Align.RIGHT else Paint.Align.LEFT
    }
    private val buf = CharArray(10)
    private var musica: Musica? = null

    var activo = false
        set(v) { field = v; removeCallbacks(latido); if (v) latir() }

    private val latido = Runnable { latir() }

    /** Tiempo fijo mientras se arrastra la barra (-1 = el real). */
    private var fijoMs = -1L

    fun fijar(ms: Long) { fijoMs = ms; removeCallbacks(latido); invalidate() }

    fun mostrar(m: Musica) {
        musica = m
        fijoMs = -1L
        invalidate()
        if (activo) { removeCallbacks(latido); latir() }
    }

    fun estilo(tf: Typeface, color: Int) {
        pintura.typeface = tf
        pintura.color = color
        invalidate()
    }

    private fun latir() {
        invalidate()
        val m = musica ?: return
        if (total || !m.sonando || !activo) return
        val pos = (m.progreso(SystemClock.elapsedRealtime()) * m.duracionMs).toLong()
        postDelayed(latido, 1000L - pos % 1000L + 5)
    }

    override fun onMeasure(wSpec: Int, hSpec: Int) {
        val fm = pintura.fontMetricsInt
        val w = pintura.measureText("00:00").toInt() + 2
        setMeasuredDimension(resolveSize(w, wSpec), resolveSize(fm.descent - fm.ascent, hSpec))
    }

    override fun onDraw(c: Canvas) {
        val m = musica ?: return
        if (m.duracionMs <= 0) return
        val ms = if (total) m.duracionMs else if (fijoMs >= 0) fijoMs else (m.progreso(SystemClock.elapsedRealtime()) * m.duracionMs).toLong()
        val seg = ms / 1000
        var i = 0
        val min = seg / 60
        if (min >= 10) buf[i++] = '0' + (min / 10 % 10).toInt()
        buf[i++] = '0' + (min % 10).toInt()
        buf[i++] = ':'
        buf[i++] = '0' + (seg % 60 / 10).toInt()
        buf[i++] = '0' + (seg % 10).toInt()
        val fm = pintura.fontMetrics
        val y = (height - (fm.descent + fm.ascent)) / 2f
        c.drawText(buf, 0, i, if (total) width.toFloat() else 0f, y, pintura)
    }
}
