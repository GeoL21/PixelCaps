package com.geol.pixelcaps.isla

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.os.Build
import android.view.Display
import android.view.Gravity
import android.view.WindowManager
import android.view.WindowManager.LayoutParams as LP
import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * Ventanas de la isla (ambas TYPE_ACCESSIBILITY_OVERLAY, sin permiso de superposición):
 *
 *  - Dibujo: tamaño FIJO (cabe la forma más grande más el rebote) y no recibe toques.
 *    Nunca cambia de tamaño durante el uso, así ninguna animación espera al sistema.
 *  - Toque ([VentanaToque]): invisible, del tamaño de la forma actual, en su propio hilo.
 *    Fuera de la isla los toques pasan a lo que esté debajo (por ejemplo, la barra de estado).
 */
class VentanaIsla(private val ctx: Context) : AnfitrionIsla {

    private val wm = ctx.getSystemService(WindowManager::class.java)
    override var geo = Geometria.medir(ctx)
        private set

    /** Nueva geometría (cambió la posición o el tamaño en los ajustes). Solo con la isla quieta. */
    override fun reconfigurar(nueva: Geometria) {
        geo = nueva
        medidasFijas()
        if (agregada) wm.updateViewLayout(raiz, params)
        vista.reiniciarEnCamara()
    }
    override val vista = VistaIsla(ctx, this)

    /**
     * Raíz de la ventana, siempre visible y sin nada que dibujar. La isla se oculta DENTRO de
     * ella: si la raíz misma se ocultara, cada aparición sería un cambio de visibilidad de
     * ventana (relayout + sincronización con el sistema, 18–30 ms) y saltaría el primer cuadro.
     */
    private val raiz = android.widget.FrameLayout(ctx).apply {
        addView(vista, android.widget.FrameLayout.LayoutParams(-1, -1))
    }
    private val toque = VentanaToque(ctx, { x, y -> vista.alTocar?.invoke(x, y) }, { vista.alMantener?.invoke() })

    private val modo120: Int = buscarModo120()
    private var agregada = false

    private val params = LP(
        1, 1,
        LP.TYPE_ACCESSIBILITY_OVERLAY,
        LP.FLAG_NOT_FOCUSABLE or LP.FLAG_NOT_TOUCHABLE or LP.FLAG_LAYOUT_IN_SCREEN or
            LP.FLAG_LAYOUT_NO_LIMITS or LP.FLAG_HARDWARE_ACCELERATED,
        PixelFormat.TRANSLUCENT,
    ).apply {
        // LEFT a propósito: la ventana se ubica en coordenadas absolutas de pantalla (la cámara).
        @SuppressLint("RtlHardcoded")
        gravity = Gravity.TOP or Gravity.LEFT
        title = "PixelCaps"
        layoutInDisplayCutoutMode = LP.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        fitInsetsTypes = 0
        windowAnimations = 0
        if (android.os.Build.VERSION.SDK_INT >= 34) setCanPlayMoveAnimation(false) // existe desde Android 14
    }

    fun agregar() {
        if (agregada) return
        medidasFijas()
        wm.addView(raiz, params)
        toque.agregar()
        agregada = true
    }

    fun quitar() {
        if (!agregada) return
        wm.removeViewImmediate(raiz)
        toque.quitar()
        agregada = false
    }

    private fun medidasFijas() {
        val g = geo
        val w = ceil(g.anchoMaximo + 2 * g.margen).toInt()
        val h = ceil(g.arriba + g.altoMaximo + g.margen).toInt()
        params.width = w; params.height = h
        params.x = (g.centroX - w / 2f).roundToInt(); params.y = 0
        vista.centroX = g.centroX - params.x
    }

    /** Al empezar una transición. Solo en Android 13–14 hace falta tocar la ventana (frecuencia). */
    override fun crecer(anchoForma: Float, altoForma: Float) {
        if (frecuencia(true) && agregada) wm.updateViewLayout(raiz, params)
    }

    /** Al terminar: la zona de toque toma el tamaño de la forma final. */
    override fun ajustar(anchoForma: Float, altoForma: Float) {
        val g = geo
        toque.colocar(
            (g.centroX - anchoForma / 2f).roundToInt(), g.arriba.roundToInt(),
            ceil(anchoForma).toInt(), ceil(altoForma).toInt(),
        )
        if (frecuencia(false) && agregada) wm.updateViewLayout(raiz, params)
    }

    /** Isla oculta: no se dibuja nada y todos los toques pasan. */
    override fun reposo() {
        toque.ocultar()
        if (frecuencia(false) && agregada) wm.updateViewLayout(raiz, params)
    }

    /**
     * Android 13–14: sin voto por vista, se pide 120 Hz en la ventana solo mientras dura la
     * animación. En Android 15+ lo hace [VistaIsla] con setRequestedFrameRate y esto no hace nada.
     */
    private fun frecuencia(alta: Boolean): Boolean {
        if (Build.VERSION.SDK_INT >= 35) return false
        val tasa = if (alta) 120f else 0f
        val modo = if (alta) modo120 else 0
        if (params.preferredRefreshRate == tasa && params.preferredDisplayModeId == modo) return false
        params.preferredRefreshRate = tasa
        params.preferredDisplayModeId = modo
        return true
    }

    private fun buscarModo120(): Int {
        val d = ctx.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY) ?: return 0
        val act = d.mode
        return d.supportedModes.firstOrNull {
            it.physicalWidth == act.physicalWidth && it.physicalHeight == act.physicalHeight &&
                it.refreshRate in 119f..121f
        }?.modeId ?: 0
    }
}
