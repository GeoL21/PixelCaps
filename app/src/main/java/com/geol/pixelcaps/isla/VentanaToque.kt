package com.geol.pixelcaps.isla

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.PixelFormat
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.WindowManager
import android.view.WindowManager.LayoutParams as LP

/**
 * Ventana invisible que recibe los toques, del tamaño exacto de la isla.
 *
 * Vive en su propio hilo: cambiar el tamaño de una ventana (relayoutWindow) tarda hasta
 * ~14 ms en el sistema y, si se hiciera en el hilo de dibujo, haría saltar cuadros.
 * Aquí solo frena a este hilo, que no dibuja nada.
 */
class VentanaToque(
    private val ctx: Context,
    /** Coordenadas relativas a la forma (la ventana de toque mide lo mismo que la isla). */
    private val alTocar: (Float, Float) -> Unit,
    /** Mantener presionado 450 ms (x, y relativos a la forma). */
    private val alMantener: (Float, Float) -> Unit,
    /** Deslizar hacia arriba (compactar la tarjeta). */
    private val alDeslizarArriba: Runnable,
    /** Arrastre (x, y, terminó): por ejemplo, la barra de la música. */
    private val alArrastrar: (Float, Float, Boolean) -> Unit = { _, _, _ -> },
    /** Toque fuera de la isla (para contraer la isla expandida). */
    /** Toque fuera de la isla, con el dispositivo que lo produjo (0 = toque sintético del sistema). */
    private val alFuera: (Int) -> Unit = {},
    /** Deslizar hacia abajo: abrir la cortina de notificaciones (la isla tapa ese gesto del sistema). */
    private val alDeslizarAbajo: Runnable = Runnable {},
    /**
     * Deslizar de lado, 1:1 con el dedo: dx (px, negativo = hacia la izquierda) medido desde que
     * pasó [Movimiento.TOUCH_SLOP_DP]; al soltar llega con fin = true y la velocidad real del dedo (px/s).
     */
    private val alDeslizarLado: (Float, Boolean, Float) -> Unit = { _, _, _ -> },
) {
    private var cortinaAbierta = false
    private var arrastrando = false
    /** Unos 24 dp hacia abajo bastan para abrir la cortina. */
    private val umbralCortina = 24f * ctx.resources.displayMetrics.density
    /** Desde aquí el dedo manda: el contenido lo sigue 1:1 (umbral de arrastre de iOS). */
    private val umbralLado = com.geol.pixelcaps.movimiento.Movimiento.TOUCH_SLOP_DP * ctx.resources.displayMetrics.density
    /** Este gesto es un deslizar de lado (y dónde empezó, para que el contenido no salte). */
    private var deLado = false
    /** Este gesto ya fue un deslizar de lado (el fling del final no cuenta otra vez). */
    private var ladoUsado = false
    private var origenLado = 0f
    private var ultimoLado = 0f
    /** Velocidad real del dedo (una sola instancia, se reinicia en cada gesto). */
    private var rastreo: VelocityTracker? = null
    /** Mantener presionado propio (450 ms, como la referencia) con las coordenadas del dedo. */
    private var bajoX = 0f
    private var bajoY = 0f
    private var mantenido = false
    private val mantener = Runnable {
        mantenido = true
        val x = bajoX; val y = bajoY
        principal.post { alMantener(x, y) }
    }
    private val wm = ctx.getSystemService(WindowManager::class.java)
    private val hilo = HandlerThread("IslaToque").apply { start() }
    private val manejador = Handler(hilo.looper)
    private val principal = Handler(Looper.getMainLooper())
    private var vista: View? = null

    private val params = LP(
        1, 1,
        LP.TYPE_ACCESSIBILITY_OVERLAY,
        LP.FLAG_NOT_FOCUSABLE or LP.FLAG_NOT_TOUCH_MODAL or LP.FLAG_LAYOUT_IN_SCREEN or
            LP.FLAG_LAYOUT_NO_LIMITS or LP.FLAG_NOT_TOUCHABLE,
        PixelFormat.TRANSLUCENT,
    ).apply {
        // LEFT a propósito: la ventana se ubica en coordenadas absolutas de pantalla (la cámara).
        @SuppressLint("RtlHardcoded")
        gravity = Gravity.TOP or Gravity.LEFT
        title = "PixelCapsToque"
        layoutInDisplayCutoutMode = LP.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        fitInsetsTypes = 0
        windowAnimations = 0
        if (android.os.Build.VERSION.SDK_INT >= 34) setCanPlayMoveAnimation(false) // existe desde Android 14
    }

    @SuppressLint("ClickableViewAccessibility")
    fun agregar() = manejador.post {
        val gestos = GestureDetector(ctx, object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent) = true
            override fun onSingleTapUp(e: MotionEvent): Boolean {
                if (mantenido) return true
                if (soloRapido && e.eventTime - e.downTime > TOQUE_MS) return true
                val x = e.x; val y = e.y
                principal.post { alTocar(x, y) }
                return true
            }
            override fun onScroll(e1: MotionEvent?, e2: MotionEvent, dx: Float, dy: Float): Boolean {
                manejador.removeCallbacks(mantener)
                // Empieza a arrastrar con un movimiento algo horizontal (los verticales son "compactar"),
                // o con cualquier movimiento si el dedo ya estaba apoyado (mantenido). Una vez
                // empezado, sigue aunque el dedo se salga de la barra o de la isla.
                val mx = kotlin.math.abs(e2.x - (e1?.x ?: e2.x)); val my = kotlin.math.abs(e2.y - (e1?.y ?: e2.y))
                // Hacia abajo y sobre todo vertical (y no arrastrando una barra): la cortina, como en la barra de estado.
                val bajada = e2.y - (e1?.y ?: e2.y)
                if (!arrastrando && !cortinaAbierta && bajada > umbralCortina && my > mx * 1.5f) {
                    cortinaAbierta = true
                    principal.post(alDeslizarAbajo)
                    return true
                }
                if (cortinaAbierta) return true
                if (!arrastrando && !mantenido && mx < my * 0.6f) return false
                arrastrando = true
                val x = e2.x; val y = e2.y
                principal.post { alArrastrar(x, y, false) }
                // Sobre todo horizontal y pasado el umbral: el contenido sigue al dedo 1:1 (el
                // presentador lo ignora si el arrastre lo está usando una barra, como la de la música).
                val dx = e2.x - (e1?.x ?: bajoX)
                if (!deLado && !mantenido && kotlin.math.abs(dx) > umbralLado && mx > my) {
                    deLado = true; ladoUsado = true
                    origenLado = (e1?.x ?: bajoX) + if (dx > 0) umbralLado else -umbralLado
                }
                if (deLado) { val d = e2.x - origenLado; ultimoLado = d; principal.post { alDeslizarLado(d, false, 0f) } }
                return true
            }
            override fun onFling(e1: MotionEvent?, e2: MotionEvent, vx: Float, vy: Float): Boolean {
                // Un movimiento rápido y corto de lado (sin llegar al umbral) también cuenta: decide su inercia.
                if (!ladoUsado && !cortinaAbierta && !mantenido && kotlin.math.abs(vx) > 600f && kotlin.math.abs(vx) > kotlin.math.abs(vy)) {
                    principal.post { alDeslizarLado(0f, true, vx) }
                    return true
                }
                if (arrastrando) return false
                if (vy > 900f && kotlin.math.abs(vy) > kotlin.math.abs(vx) && !cortinaAbierta) {
                    cortinaAbierta = true
                    principal.post(alDeslizarAbajo); return true
                }
                if (vy < -600f && kotlin.math.abs(vy) > kotlin.math.abs(vx)) { principal.post(alDeslizarArriba); return true }
                return false
            }
        }, manejador).apply { setIsLongpressEnabled(false) }
        val v = View(ctx).apply {
            setOnTouchListener { _, e ->
                if (e.actionMasked == MotionEvent.ACTION_OUTSIDE) { val d = e.deviceId; principal.post { alFuera(d) }; return@setOnTouchListener false }
                if (e.actionMasked == MotionEvent.ACTION_DOWN) {
                    mantenido = false; cortinaAbierta = false; deLado = false; ladoUsado = false; bajoX = e.x; bajoY = e.y
                    manejador.postDelayed(mantener, MANTENER_MS)
                    (rastreo ?: VelocityTracker.obtain().also { rastreo = it }).clear()
                }
                rastreo?.addMovement(e)
                if (deLado && (e.actionMasked == MotionEvent.ACTION_UP || e.actionMasked == MotionEvent.ACTION_CANCEL)) {
                    // Al soltar: la velocidad real del dedo pasa al resorte.
                    val t = rastreo
                    val vx = if (t != null && e.actionMasked == MotionEvent.ACTION_UP) { t.computeCurrentVelocity(1000); t.xVelocity } else 0f
                    val d = ultimoLado
                    deLado = false
                    principal.post { alDeslizarLado(d, true, vx) }
                }
                if (e.actionMasked == MotionEvent.ACTION_UP || e.actionMasked == MotionEvent.ACTION_CANCEL) manejador.removeCallbacks(mantener)
                val r = gestos.onTouchEvent(e)
                if (e.actionMasked == MotionEvent.ACTION_DOWN) arrastrando = false
                if (arrastrando && (e.actionMasked == MotionEvent.ACTION_UP || e.actionMasked == MotionEvent.ACTION_CANCEL)) {
                    arrastrando = false
                    val x = e.x; val y = e.y
                    principal.post { alArrastrar(x, y, true) }
                }
                r
            }
        }
        wm.addView(v, params)
        vista = v
    }

    /**
     * Isla en reposo: solo cuenta un toque corto (menos de [TOQUE_MS]); si el dedo se queda o se
     * mueve más que el umbral del sistema, no abre nada (toques accidentales arriba de la pantalla).
     */
    private var soloRapido = false

    /** Recibe toques en el rectángulo dado (coordenadas de pantalla). */
    fun colocar(x: Int, y: Int, w: Int, h: Int, reposo: Boolean = false) = manejador.post {
        val v = vista ?: return@post
        soloRapido = reposo
        // APK de prueba: la zona se pinta en rojo para medirla.
        val roja = com.geol.pixelcaps.BuildConfig.BUILD_TYPE != "release" && com.geol.pixelcaps.config.Config.actual.mostrarAreaToque
        v.setBackgroundColor(if (roja) 0x55FF0000 else 0)
        val tocable = params.flags and LP.FLAG_NOT_TOUCHABLE == 0
        if (tocable && params.x == x && params.y == y && params.width == w && params.height == h) return@post
        params.x = x; params.y = y; params.width = w; params.height = h
        params.flags = params.flags and LP.FLAG_NOT_TOUCHABLE.inv()
        wm.updateViewLayout(v, params)
    }

    /**
     * Avisar de los toques fuera de la isla (solo con la isla expandida: si no, cada toque en
     * cualquier app despertaría a PixelCaps).
     */
    fun vigilarFuera(si: Boolean) = manejador.post {
        val v = vista ?: return@post
        val antes = params.flags
        params.flags = if (si) antes or LP.FLAG_WATCH_OUTSIDE_TOUCH else antes and LP.FLAG_WATCH_OUTSIDE_TOUCH.inv()
        if (params.flags != antes) wm.updateViewLayout(v, params)
    }

    /** Deja pasar todos los toques. */
    fun ocultar() = manejador.post {
        val v = vista ?: return@post
        if (params.flags and LP.FLAG_NOT_TOUCHABLE != 0) return@post
        params.flags = params.flags or LP.FLAG_NOT_TOUCHABLE
        params.width = 1; params.height = 1
        wm.updateViewLayout(v, params)
    }

    fun quitar() {
        manejador.post {
            vista?.let { wm.removeViewImmediate(it) }
            vista = null
            rastreo?.recycle(); rastreo = null
            hilo.quitSafely()
        }
    }

    private companion object {
        const val MANTENER_MS = 450L
        const val TOQUE_MS = 300L
    }
}
