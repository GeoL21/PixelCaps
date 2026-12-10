package com.geol.pixelcaps.isla

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.widget.FrameLayout

/**
 * Vista previa de la isla dentro de la configuración: la MISMA VistaIsla y los mismos
 * contenidos que en la ventana real, dentro de un marco que dibuja un agujero de cámara falso
 * en el mismo lugar que el real.
 */
class AnfitrionPrevia(ctx: Context, geoInicial: Geometria, private val conAccesos: Boolean = false) : FrameLayout(ctx), AnfitrionIsla {

    override var geo: Geometria = geoInicial
        private set
    override val vista = VistaIsla(ctx, this)
    private val camara = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF1A1A1A.toInt() }

    init {
        setWillNotDraw(false)
        addView(vista, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        vista.visibility = INVISIBLE
    }

    override fun onMeasure(wSpec: Int, hSpec: Int) {
        val h = (geo.arriba + (if (conAccesos) geo.altoMaximo else geo.altoTarjetas) + geo.margen).toInt()
        super.onMeasure(wSpec, MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY))
    }

    /** La isla usa coordenadas de pantalla: se corre para quedar centrada en la vista previa. */
    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        vista.translationX = w / 2f - geo.centroX
    }

    override fun onDraw(c: Canvas) {
        // Agujero de cámara de referencia (la isla lo tapa al aparecer, como en el teléfono).
        c.drawCircle(width / 2f + (geo.camaraX - geo.centroX), geo.camaraY, geo.diametroCamara / 2f, camara)
    }

    override fun crecer() = Unit
    override fun ajustar(zona: android.graphics.RectF, reposo: Boolean) = Unit
    override fun reposo() = Unit

    override fun reconfigurar(nueva: Geometria) {
        geo = nueva
        requestLayout()
        vista.translationX = width / 2f - geo.centroX
        vista.ponerEnReposo()
        invalidate()
    }
}
