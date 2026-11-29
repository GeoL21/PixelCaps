package com.geol.pixelcaps.isla

import android.content.Context
import android.graphics.Outline
import android.os.Build
import android.view.Choreographer
import android.view.Gravity
import android.view.View
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import androidx.dynamicanimation.animation.DynamicAnimation
import androidx.dynamicanimation.animation.FloatPropertyCompat
import androidx.dynamicanimation.animation.SpringAnimation
import androidx.dynamicanimation.animation.SpringForce
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/**
 * Vista raíz de la isla.
 *
 * Reglas de fluidez:
 *  - Durante la animación NO hay requestLayout: el tamaño de la vista es fijo y la forma se
 *    anima solo en [FormaPildora] (un drawRoundRect) y en el contorno (invalidateOutline).
 *  - Cada contenido se registra una vez ([registrar]) y queda colocado para siempre en su
 *    lugar final, con alfa 0. Una transición solo cambia alfas: el contenido aparece con un
 *    fundido sobre una capa por hardware temporal (withLayer) y nunca se vuelve a medir.
 *  - No se crean objetos por cuadro: los Runnable, propiedades y oyentes se crean una vez.
 */
class VistaIsla(ctx: Context, private val ventana: AnfitrionIsla) : FrameLayout(ctx) {

    private val geo get() = ventana.geo

    /** Centro horizontal de la forma dentro de la ventana; lo fija [VentanaIsla]. */
    var centroX = 0f
        set(v) { field = v; actualizarForma() }

    var ancho = 0f
        private set
    var alto = 0f
        private set

    var resortes = Resortes.NORMAL

    /** Los toques llegan desde [VentanaToque], ya en el hilo principal. */
    var alTocar: ((Float, Float) -> Unit)? = null
    var alMantener: (() -> Unit)? = null

    /** Avisa cuando un contenido empieza a verse (true) o deja de verse (false). */
    var alCambiarVisible: ((View, Boolean) -> Unit)? = null

    private val forma = FormaPildora()

    private var destino: Forma? = null
    private var actual: View? = null
    private var siguiente: View? = null
    private var ocultarAlFinal = false
    private var fundidoPendiente = false
    private var inicioAncho = 0f
    private var inicioAlto = 0f

    private val iniciarMorph = Runnable { fundiendo = false; morph() }
    private val finFundido = Runnable { fundiendo = false; correrPendiente() }
    private val coreografo = Choreographer.getInstance()
    private var calentando = false
    private var fundiendo = false
    private var cuadrosCalentar = 0
    private var ultimoCuadro = 0L

    /**
     * Durante los fundidos se invalida la isla en cada cuadro: un cambio de alfa solo toca
     * propiedades del RenderNode y no activa el voto de 120 Hz; sin esto, los primeros
     * cuadros del fundido salen a 60 Hz.
     */
    private val oyenteFundido = android.animation.ValueAnimator.AnimatorUpdateListener { invalidate() }

    private val oyenteCuadro = DynamicAnimation.OnAnimationUpdateListener { _, _, _ -> revisarFundido() }
    private val oyenteFin = DynamicAnimation.OnAnimationEndListener { _, cancelada, _, _ ->
        if (!cancelada && !resorteAncho.isRunning && !resorteAlto.isRunning) alTerminar()
    }

    private val resorteAncho: SpringAnimation = crearResorte(ANCHO)
    private val resorteAlto: SpringAnimation = crearResorte(ALTO)

    init {
        background = forma
        clipToOutline = true
        outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) {
                // Redondeo hacia afuera para que el borde de 1 px nunca se recorte.
                val r = forma.rect
                outline.setRoundRect(
                    floor(r.left).toInt(), floor(r.top).toInt(),
                    ceil(r.right).toInt(), ceil(r.bottom).toInt(), forma.radio,
                )
            }
        }
        // En reposo queda INVISIBLE: no se dibuja nada y, a diferencia de GONE, reaparecer no
        // obliga a medir ni acomodar de nuevo.
        visibility = INVISIBLE
        if (Build.VERSION.SDK_INT >= 35) {
            // Android 15+: la vista vota por 120 Hz solo mientras se redibuja; en reposo la
            // pantalla puede bajar a 1–10 Hz (LTPO). En este Pixel la categoría "alta" es 90 Hz,
            // por eso se pide el número exacto.
            setRequestedFrameRate(120f)
        }
    }

    private fun crearResorte(p: FloatPropertyCompat<VistaIsla>): SpringAnimation = SpringAnimation(this, p).apply {
        spring = SpringForce()
        minimumVisibleChange = DynamicAnimation.MIN_VISIBLE_CHANGE_PIXELS
        addUpdateListener(oyenteCuadro)
        addEndListener(oyenteFin)
    }

    /**
     * Agrega [contenido] con el tamaño de [forma], en su lugar final y transparente.
     * Se mide una sola vez aquí, fuera de cualquier animación.
     */
    fun registrar(contenido: View, forma: Forma) {
        contenido.alpha = 0f
        // Los contenidos que no se ven quedan INVISIBLE: no se graban ni se dibujan (con solo
        // alfa 0 el sistema igual los recorre y sube sus imágenes, y el primer cuadro tardaba).
        // INVISIBLE, a diferencia de GONE, no pide layout al cambiar.
        contenido.visibility = INVISIBLE
        // El fundido solo cambia el alfa del contenido (no redibuja la isla), así que el contenido
        // también vota por 120 Hz; si no, Android usa la categoría "normal" = 60 Hz en este Pixel.
        if (Build.VERSION.SDK_INT >= 35) contenido.setRequestedFrameRate(120f)
        val lp = LayoutParams(forma.ancho.toInt(), forma.alto.toInt(), Gravity.TOP or Gravity.CENTER_HORIZONTAL)
        lp.topMargin = geo.arriba.toInt()
        addView(contenido, lp)
    }

    /** Empieza en la cámara (forma oculta) la próxima vez que aparezca. */
    fun reiniciarEnCamara() {
        ancho = geo.oculta.ancho
        alto = geo.oculta.alto
        actualizarForma()
    }

    /** Lleva la isla a [destino] mostrando [contenido]. Con contenido null se esconde en la cámara. */
    fun mostrar(destino: Forma, contenido: View?) {
        this.destino = destino
        siguiente = contenido
        ocultarAlFinal = contenido == null
        if (calentando) return // arrancar() usará el destino más reciente
        if (visibility != VISIBLE) {
            reiniciarEnCamara()
            visibility = VISIBLE
        }
        if (animando()) arrancar() else calentar()
    }

    private fun animando() = fundiendo || resorteAncho.isRunning || resorteAlto.isRunning

    /**
     * En reposo la pantalla LTPO baja a 60/40 Hz y tarda ~2 cuadros en volver a 120 Hz.
     * Antes de mover nada se redibuja la isla sin cambios (eso vota por 120 Hz) y se arranca
     * en cuanto los cuadros llegan cada ~8,3 ms (o tras [MAX_CUADROS_CALENTAR] cuadros).
     */
    private fun calentar() {
        calentando = true
        cuadrosCalentar = 0
        invalidate()
        coreografo.postFrameCallback(esperarFrecuencia)
    }

    private val esperarFrecuencia = object : Choreographer.FrameCallback {
        override fun doFrame(t: Long) {
            val dt = t - ultimoCuadro
            ultimoCuadro = t
            if ((cuadrosCalentar > 0 && dt < INTERVALO_120) || cuadrosCalentar >= MAX_CUADROS_CALENTAR) {
                calentando = false
                arrancar()
            } else {
                cuadrosCalentar++
                invalidate()
                coreografo.postFrameCallback(this)
            }
        }
    }

    private fun arrancar() {
        siguiente?.animate()?.cancel()
        val a = actual
        if (a != null && a.alpha > 0.01f) {
            // Primero se va el contenido, luego se mueve la forma.
            fundiendo = true
            alCambiarVisible?.invoke(a, false)
            a.animate().alpha(0f).setDuration(DURACION_SALIDA).withLayer()
                .setUpdateListener(oyenteFundido).withEndAction(iniciarMorph).start()
        } else {
            morph()
        }
    }

    fun ocultar() = mostrar(geo.oculta, null)

    /** Colores de la píldora (fondo y borde). */
    fun colores(c: com.geol.pixelcaps.config.Colores) = forma.colores(c.fondo, c.borde, c.grosorBorde)

    /** Quita todos los contenidos (antes de reconstruirlos con otra geometría). */
    fun quitarContenidos() {
        ocultarYa()
        removeAllViews()
    }

    private var pendiente: Runnable? = null

    /**
     * Ejecuta [r] cuando la isla esté quieta (sin resortes, fundidos ni precalentamiento).
     * Así un cambio de configuración nunca cae en medio de una animación.
     */
    fun cuandoQuieta(r: Runnable) {
        if (!calentando && !animando()) { pendiente = null; r.run() } else pendiente = r
    }

    private fun correrPendiente() {
        val p = pendiente ?: return
        if (calentando || animando()) return
        pendiente = null
        p.run()
    }

    /**
     * Oculta al instante, sin animación (pantalla apagada, pantalla completa, juego...).
     * Corta resortes, fundidos y el precalentamiento, y apaga la onda y los relojes.
     */
    fun ocultarYa() {
        coreografo.removeFrameCallback(esperarFrecuencia)
        calentando = false
        resorteAncho.cancel(); resorteAlto.cancel()
        actual?.let {
            it.animate().cancel()
            it.alpha = 0f
            it.visibility = INVISIBLE
            alCambiarVisible?.invoke(it, false)
        }
        actual = null; siguiente = null; destino = null
        fundiendo = false; fundidoPendiente = false
        visibility = INVISIBLE
        reiniciarEnCamara()
        ventana.reposo()
    }

    private fun morph() {
        val d = destino ?: return
        visibility = VISIBLE
        ventana.crecer(max(ancho, d.ancho), max(alto, d.alto))

        actual?.let {
            if (it !== siguiente) {
                it.animate().cancel(); it.alpha = 0f; it.visibility = INVISIBLE
                alCambiarVisible?.invoke(it, false)
            }
        }
        actual = siguiente
        actual?.let { it.alpha = 0f; it.visibility = VISIBLE }

        inicioAncho = ancho
        inicioAlto = alto
        fundidoPendiente = actual != null
        resortes.aplicar(resorteAncho.spring)
        resortes.aplicar(resorteAlto.spring)
        resorteAncho.animateToFinalPosition(d.ancho)
        resorteAlto.animateToFinalPosition(d.alto)
    }

    private fun revisarFundido() {
        if (!fundidoPendiente) return
        val d = destino ?: return
        if (falta(ancho, inicioAncho, d.ancho) < UMBRAL_FUNDIDO && falta(alto, inicioAlto, d.alto) < UMBRAL_FUNDIDO) {
            fundirEntrada()
        }
    }

    private fun fundirEntrada() {
        fundidoPendiente = false
        val a = actual ?: return
        fundiendo = true
        alCambiarVisible?.invoke(a, true)
        a.animate().alpha(1f).setDuration(DURACION_ENTRADA).withLayer()
            .setUpdateListener(oyenteFundido).withEndAction(finFundido).start()
    }

    private fun alTerminar() {
        val d = destino ?: return
        if (fundidoPendiente) fundirEntrada()
        if (ocultarAlFinal) {
            visibility = INVISIBLE
            actual?.visibility = INVISIBLE
            actual = null
            ventana.reposo()
        } else {
            ventana.ajustar(d.ancho, d.alto)
        }
        if (!fundidoPendiente) correrPendiente()
    }

    private fun actualizarForma() {
        val r = min(alto * 0.5f, geo.radioTarjeta)
        forma.fijar(centroX, geo.arriba, ancho, alto, r)
        invalidateOutline()
    }

    private companion object {
        const val DURACION_SALIDA = 90L
        const val DURACION_ENTRADA = 160L
        /** El contenido empieza a aparecer cuando falta menos del 20 % del recorrido. */
        const val UMBRAL_FUNDIDO = 0.2f
        /** Un cuadro a 120 Hz dura 8,33 ms; por debajo de 9 ms ya estamos a 120. */
        const val INTERVALO_120 = 9_000_000L
        const val MAX_CUADROS_CALENTAR = 4

        fun falta(v: Float, inicio: Float, fin: Float): Float {
            val total = abs(fin - inicio)
            return if (total < 1f) 0f else abs(v - fin) / total
        }

        val ANCHO = object : FloatPropertyCompat<VistaIsla>("ancho") {
            override fun getValue(v: VistaIsla) = v.ancho
            override fun setValue(v: VistaIsla, valor: Float) { v.ancho = valor; v.actualizarForma() }
        }
        val ALTO = object : FloatPropertyCompat<VistaIsla>("alto") {
            override fun getValue(v: VistaIsla) = v.alto
            override fun setValue(v: VistaIsla, valor: Float) { v.alto = valor; v.actualizarForma() }
        }
    }
}
