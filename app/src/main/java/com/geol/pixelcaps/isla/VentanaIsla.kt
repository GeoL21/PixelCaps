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
        vista.ponerEnReposo()
    }
    override val vista = VistaIsla(ctx, this)

    /**
     * Raíz de la ventana, siempre visible y sin nada que dibujar. La isla se oculta DENTRO de
     * ella: si la raíz misma se ocultara, cada aparición sería un cambio de visibilidad de
     * ventana (relayout + sincronización con el sistema, 18–30 ms) y saltaría el primer cuadro.
     */
    /**
     * La ventana de la isla con tema OSCURO: con el "tema oscuro ampliado" de Accesibilidad,
     * Android invierte los colores de las ventanas de tema claro (la píldora activa salía azul
     * marino y los textos oscuros). La isla ya es oscura: así Android no la toca.
     */
    private val raiz = object : android.widget.FrameLayout(contextoOscuro(ctx)) {
        /** Atrás mientras se responde: cancela. */
        override fun dispatchKeyEvent(e: android.view.KeyEvent): Boolean {
            if (conTeclado && e.keyCode == android.view.KeyEvent.KEYCODE_BACK) {
                if (e.action == android.view.KeyEvent.ACTION_UP) alFueraTeclado()
                return true
            }
            return super.dispatchKeyEvent(e)
        }
    }.apply {
        addView(vista, android.widget.FrameLayout.LayoutParams(-1, -1))
        // Solo con el teclado (la ventana recibe toques): un toque fuera de la isla cancela.
        setOnTouchListener { _, e ->
            if (!conTeclado) return@setOnTouchListener false
            val fuera = e.actionMasked == android.view.MotionEvent.ACTION_OUTSIDE ||
                (e.actionMasked == android.view.MotionEvent.ACTION_DOWN && !vista.zonaDeToque().contains(e.x, e.y))
            if (fuera) alFueraTeclado()
            fuera
        }
    }

    private var conTeclado = false
    private var alFueraTeclado: () -> Unit = {}

    /**
     * Respondiendo: la ventana de dibujo recibe toques y teclado (la de toque se aparta). Al
     * terminar vuelve a ser no enfocable ni tocable; la de toque vuelve a colocarse al terminar
     * la transición siguiente.
     */
    override fun teclado(si: Boolean, alFuera: () -> Unit) {
        if (si == conTeclado) { alFueraTeclado = alFuera; return }
        conTeclado = si
        alFueraTeclado = alFuera
        if (si) {
            toque.ocultar()
            params.flags = (params.flags and (LP.FLAG_NOT_FOCUSABLE or LP.FLAG_NOT_TOUCHABLE).inv()) or LP.FLAG_WATCH_OUTSIDE_TOUCH
            params.softInputMode = LP.SOFT_INPUT_ADJUST_NOTHING or LP.SOFT_INPUT_STATE_UNCHANGED
            // Toda la pantalla (el teclado queda encima): un toque fuera solo cierra la respuesta y
            // no llega a la app de abajo. Un solo cambio de tamaño, al empezar a responder.
            params.height = wm.maximumWindowMetrics.bounds.height()
        } else {
            params.flags = (params.flags or LP.FLAG_NOT_FOCUSABLE or LP.FLAG_NOT_TOUCHABLE) and LP.FLAG_WATCH_OUTSIDE_TOUCH.inv()
            medidasFijas()
        }
        if (agregada) wm.updateViewLayout(raiz, params)
    }
    private val toque = VentanaToque(
        // Los toques llegan relativos a la ventana de toque; los contenidos los esperan relativos a la forma.
        ctx, { x, y -> vista.alTocar?.invoke(x + vista.toqueDx, y + vista.toqueDy) },
        { x, y -> vista.alMantener?.invoke(x + vista.toqueDx, y + vista.toqueDy) }, { vista.alDeslizarArriba?.invoke() },
        { x, y, fin -> vista.alArrastrar?.invoke(x + vista.toqueDx, y + vista.toqueDy, fin) }, { d -> vista.alFuera?.invoke(d) }, { vista.alDeslizarAbajo?.invoke() },
        { dx, fin, vx -> vista.alDeslizarLado?.invoke(dx, fin, vx) },
    )

    /** 2.3.0: sin vidrio (la isla es siempre negro AMOLED): no se agrega su ventana. */
    override val vidrio: Vidrio? = null

    /** Tapa el panel de Android con una captura mientras se toca un interruptor (ver Cubierta). */
    private val cubierta = Cubierta(ctx)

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
        // La cubierta y el vidrio primero: las ventanas del mismo tipo se apilan en el orden en que se agregan.
        cubierta.agregar()
        raiz.isForceDarkAllowed = false // la isla ya es oscura: sin oscurecimiento automático
        wm.addView(raiz, params)
        toque.agregar()
        agregada = true
    }

    fun quitar() {
        if (!agregada) return
        wm.removeViewImmediate(raiz)
        cubierta.quitar()
        toque.quitar()
        agregada = false
    }

    /** Todo el ancho de la pantalla desde arriba: las coordenadas de la isla son las de la pantalla. */
    private fun medidasFijas() {
        val g = geo
        params.width = g.anchoPantalla
        params.height = ceil(g.arriba + g.altoMaximo + g.margen).toInt()
        params.x = 0; params.y = 0
    }

    /** Al empezar una transición. Solo en Android 13–14 hace falta tocar la ventana (frecuencia). */
    override fun crecer() {
        if (frecuencia(true) && agregada) wm.updateViewLayout(raiz, params)
    }

    /** Al terminar: la zona de toque toma el rectángulo de la forma final. */
    override fun ajustar(zona: android.graphics.RectF, reposo: Boolean) {
        // Respondiendo, los toques los recibe esta ventana (campo, sugerencias, enviar): la de toque, fuera.
        if (conTeclado) { if (frecuencia(false) && agregada) wm.updateViewLayout(raiz, params); return }
        toque.colocar(
            zona.left.roundToInt(), zona.top.roundToInt(),
            ceil(zona.width()).toInt(), ceil(zona.height()).toInt(), reposo,
        )
        if (frecuencia(false) && agregada) wm.updateViewLayout(raiz, params)
    }

    override fun vigilarFuera(si: Boolean) { toque.vigilarFuera(si) }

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
