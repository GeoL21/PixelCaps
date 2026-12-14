package com.geol.pixelcaps.isla

import android.annotation.SuppressLint
import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.GradientDrawable
import android.view.Choreographer
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.View
import android.view.ViewTreeObserver
import android.view.Window
import android.view.WindowManager
import android.view.WindowManager.LayoutParams as LP
import java.util.function.Consumer
import kotlin.math.ceil
import kotlin.math.floor

/**
 * Vidrio esmerilado detrás de la isla: una ventana propia (TYPE_ACCESSIBILITY_OVERLAY, sin toques)
 * DEBAJO de la ventana de dibujo, con el desenfoque entre ventanas de Android 12+
 * ([Window.setBackgroundBlurRadius]). Ese desenfoque difumina lo que hay detrás de la ventana
 * (otras apps, el fondo de pantalla) dentro de sus bordes, con las esquinas del fondo de la ventana.
 *
 * Por qué no sigue la forma mientras se anima: Android no tiene una forma pública de difuminar
 * una región que cambie en cada cuadro; el área es la de la ventana, y mover o cambiar de tamaño
 * una ventana tarda ~14 ms (relayout), más que un cuadro a 120 Hz (8,3 ms). Por eso la isla se
 * anima en negro y el vidrio aparece cuando la forma ya está quieta (ver [VistaIsla]).
 *
 * Mientras no se usa, el radio de desenfoque es 0: no hay desenfoque ni costo de GPU.
 */
class Vidrio(private val ctx: Context) {

    private val wm = ctx.getSystemService(WindowManager::class.java)

    /** El sistema permite el desenfoque (se apaga con el ahorro de batería, rendimiento o calor). */
    var disponible: Boolean = wm.isCrossWindowBlurEnabled
        private set

    /** Cambió [disponible] (en el hilo principal). */
    var alCambiarDisponible: (() -> Unit)? = null

    private val oyente = Consumer<Boolean> { si ->
        if (si != disponible) { disponible = si; alCambiarDisponible?.invoke() }
    }

    /** Fondo transparente: solo da las esquinas redondeadas al área del desenfoque. */
    private val fondo = GradientDrawable().apply { setColor(Color.TRANSPARENT) }
    private var dialogo: Dialog? = null
    private var radioActual = -1
    private val r = android.graphics.Rect(-1, -1, -1, -1)
    private var esquina = -1f
    private var esperando: ViewTreeObserver.OnPreDrawListener? = null
    private var turno = 0

    /** Antes que la ventana de dibujo: así queda debajo de ella. */
    fun agregar() {
        if (dialogo != null) return
        val d = Dialog(ContextThemeWrapper(ctx, android.R.style.Theme_Translucent_NoTitleBar))
        d.setCancelable(false)
        d.setContentView(View(ctx))
        val w = d.window ?: return
        w.setType(LP.TYPE_ACCESSIBILITY_OVERLAY)
        w.setFormat(PixelFormat.TRANSLUCENT)
        w.setBackgroundDrawable(fondo)
        w.setDecorFitsSystemWindows(false)
        w.clearFlags(LP.FLAG_DIM_BEHIND)
        w.addFlags(
            LP.FLAG_NOT_FOCUSABLE or LP.FLAG_NOT_TOUCHABLE or LP.FLAG_LAYOUT_IN_SCREEN or
                LP.FLAG_LAYOUT_NO_LIMITS or LP.FLAG_HARDWARE_ACCELERATED,
        )
        w.attributes = w.attributes.apply {
            @SuppressLint("RtlHardcoded")
            gravity = Gravity.TOP or Gravity.LEFT
            title = "PixelCaps vidrio"
            width = 1; height = 1; x = 0; y = 0
            layoutInDisplayCutoutMode = LP.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            fitInsetsTypes = 0
            windowAnimations = 0
            dimAmount = 0f
            if (android.os.Build.VERSION.SDK_INT >= 34) setCanPlayMoveAnimation(false)
        }
        w.decorView.setPadding(0, 0, 0, 0)
        runCatching { d.show() }.onFailure { return }
        dialogo = d
        mostrarVentana(false)
        radioActual = 0
        w.setBackgroundBlurRadius(0)
        wm.addCrossWindowBlurEnabledListener(ctx.mainExecutor, oyente)
        disponible = wm.isCrossWindowBlurEnabled
    }

    fun quitar() {
        val d = dialogo ?: return
        cancelarEspera()
        runCatching { wm.removeCrossWindowBlurEnabledListener(oyente) }
        runCatching { d.dismiss() }
        dialogo = null
        r.set(-1, -1, -1, -1); esquina = -1f; radioActual = -1
    }

    /**
     * Coloca el vidrio sobre [forma] (coordenadas de pantalla) con esquinas de [radio] y llama a
     * [listo] cuando la ventana ya está ahí (sin desenfoque todavía). Se mete 1 px hacia adentro:
     * el desenfoque nunca asoma por fuera del borde de la isla.
     */
    fun colocar(forma: RectF, radio: Float, listo: () -> Unit) {
        val d = dialogo ?: return
        val w = d.window ?: return
        cancelarEspera()
        val t = ++turno
        val izq = ceil(forma.left).toInt() + 1
        val arr = ceil(forma.top).toInt() + 1
        val der = floor(forma.right).toInt() - 1
        val aba = floor(forma.bottom).toInt() - 1
        val esq = (radio - 1f).coerceAtLeast(0f)
        if (der <= izq || aba <= arr) return
        mostrarVentana(true)
        if (esq != esquina) { esquina = esq; fondo.cornerRadius = esq }
        if (r.left == izq && r.top == arr && r.right == der && r.bottom == aba) { listo(); return }
        r.set(izq, arr, der, aba)
        w.attributes = w.attributes.apply { x = izq; y = arr; width = der - izq; height = aba - arr }
        // Listo cuando la ventana ya tiene su tamaño nuevo, y un cuadro más (la posición la aplica el sistema).
        val decor = w.decorView
        val l = object : ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean {
                if (decor.width != der - izq || decor.height != aba - arr) return true
                decor.viewTreeObserver.removeOnPreDrawListener(this)
                esperando = null
                Choreographer.getInstance().postFrameCallback { if (t == turno) listo() }
                return true
            }
        }
        esperando = l
        decor.viewTreeObserver.addOnPreDrawListener(l)
        decor.invalidate()
    }

    /** Radio del desenfoque en px (0 = sin desenfoque). */
    /**
     * Sin vidrio, la ventana se oculta: si no, Android la sigue componiendo en cada cuadro de la
     * pantalla aunque sea de 1×1 y transparente (también con el estilo AMOLED).
     */
    fun ocultar() {
        cancelarEspera()
        mostrarVentana(false)
    }

    private fun mostrarVentana(si: Boolean) {
        val decor = dialogo?.window?.decorView ?: return
        val v = if (si) android.view.View.VISIBLE else android.view.View.GONE
        if (decor.visibility != v) decor.visibility = v
    }

    fun radio(px: Int) {
        val w = dialogo?.window ?: return
        val v = if (disponible) px.coerceAtLeast(0) else 0
        if (v == radioActual) return
        radioActual = v
        w.setBackgroundBlurRadius(v)
    }

    /** Deja de esperar una colocación pendiente (la isla se volvió a mover). */
    fun cancelarEspera() {
        turno++
        val l = esperando ?: return
        dialogo?.window?.decorView?.viewTreeObserver?.removeOnPreDrawListener(l)
        esperando = null
    }
}
