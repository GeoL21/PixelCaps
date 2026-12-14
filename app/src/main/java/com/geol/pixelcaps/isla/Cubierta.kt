package com.geol.pixelcaps.isla

import android.content.Context
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.HardwareBuffer
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.WindowManager.LayoutParams as LP
import android.widget.ImageView

/**
 * Cubre la pantalla con una captura de sí misma mientras PixelCaps toca un interruptor en un panel
 * de Android (Wi‑Fi, datos, NFC…): así el panel no se ve y solo cambia el botón de la isla.
 *
 * Es una ventana de accesibilidad que se agrega ANTES que las de la isla (las del mismo tipo se
 * apilan en el orden en que se agregan): queda debajo de la isla y encima de todo lo demás. No
 * recibe toques. En reposo mide 1×1 y no tiene imagen. La captura solo vive en memoria mientras
 * se muestra; nunca se guarda ni sale del teléfono.
 */
class Cubierta(private val ctx: Context) {
    private val wm = ctx.getSystemService(WindowManager::class.java)
    // Tema oscuro: si no, el "tema oscuro ampliado" invertiría los colores de la captura.
    private val imagen = ImageView(contextoOscuro(ctx)).apply { scaleType = ImageView.ScaleType.FIT_XY; visibility = View.GONE }
    private var agregada = false
    private var buffer: HardwareBuffer? = null
    private var mapa: Bitmap? = null

    private val params = LP(
        1, 1, LP.TYPE_ACCESSIBILITY_OVERLAY,
        LP.FLAG_NOT_FOCUSABLE or LP.FLAG_NOT_TOUCHABLE or LP.FLAG_LAYOUT_IN_SCREEN or LP.FLAG_LAYOUT_NO_LIMITS,
        PixelFormat.TRANSLUCENT,
    ).apply {
        @Suppress("RtlHardcoded")
        gravity = Gravity.TOP or Gravity.LEFT
        layoutInDisplayCutoutMode = LP.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        setFitInsetsTypes(0)
        title = "PixelCaps cubierta"
    }

    /** ¿Se está mostrando una captura? */
    val visible get() = mapa != null

    fun agregar() {
        if (agregada) return
        imagen.isForceDarkAllowed = false
        wm.addView(imagen, params)
        agregada = true
        actual = this
    }

    fun quitar() {
        if (!agregada) return
        ocultar()
        wm.removeViewImmediate(imagen)
        agregada = false
        if (actual === this) actual = null
    }

    /** Muestra la captura a pantalla completa; [listo] corre cuando ya está dibujada. */
    fun mostrar(b: HardwareBuffer, color: android.graphics.ColorSpace?, listo: () -> Unit) {
        if (!agregada) { b.close(); listo(); return }
        val bm = Bitmap.wrapHardwareBuffer(b, color)
        if (bm == null) { b.close(); listo(); return }
        liberar()
        buffer = b; mapa = bm
        imagen.setImageBitmap(bm)
        imagen.visibility = View.VISIBLE
        val tam = wm.maximumWindowMetrics.bounds
        params.width = tam.width(); params.height = tam.height()
        wm.updateViewLayout(imagen, params)
        // Se espera a que la imagen ya esté en pantalla antes de abrir el panel debajo.
        imagen.viewTreeObserver.addOnPreDrawListener(object : android.view.ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean {
                imagen.viewTreeObserver.removeOnPreDrawListener(this)
                android.view.Choreographer.getInstance().postFrameCallback { listo() }
                return true
            }
        })
        imagen.invalidate()
    }

    /** Quita la captura (la pantalla real vuelve a verse) y libera la memoria. */
    fun ocultar() {
        if (mapa == null) return
        imagen.visibility = View.GONE
        imagen.setImageDrawable(null)
        params.width = 1; params.height = 1
        if (agregada) wm.updateViewLayout(imagen, params)
        liberar()
    }

    private fun liberar() {
        mapa?.recycle(); mapa = null
        buffer?.close(); buffer = null
    }

    companion object {
        /** La cubierta de la isla que está en pantalla (la usa el que toca los interruptores). */
        var actual: Cubierta? = null
            private set
    }
}

/**
 * Contexto con tema oscuro para las ventanas que PixelCaps agrega sobre la pantalla. Android solo
 * aplica el "tema oscuro ampliado" (invertir colores) a ventanas de tema claro.
 */
fun contextoOscuro(ctx: Context): Context =
    android.view.ContextThemeWrapper(ctx, android.R.style.Theme_DeviceDefault_NoActionBar)
