package com.geol.pixelcaps.isla.contenido

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Outline
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.geol.pixelcaps.config.Colores

/** Piezas comunes de los contenidos. Se usan al crear las vistas, nunca durante el dibujo. */
internal fun Context.dp(v: Float) = (v * resources.displayMetrics.density).toInt()

internal fun texto(ctx: Context, sp: Float, color: Int, grueso: Boolean) = TextView(ctx).apply {
    textSize = sp
    setTextColor(color)
    typeface = Typeface.create(Typeface.DEFAULT, if (grueso) 700 else 500, false)
    isSingleLine = true
    ellipsize = TextUtils.TruncateAt.END
    includeFontPadding = false
    fontFeatureSettings = "tnum"
}

/** Ícono en un círculo de color. */
internal fun iconoCirculo(ctx: Context, res: Int, lado: Int, fondo: Int, tinte: Int, relleno: Float = 0.22f) =
    ImageView(ctx).apply {
        setImageResource(res)
        imageTintList = ColorStateList.valueOf(tinte)
        background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(fondo) }
        val p = (lado * relleno).toInt()
        setPadding(p, p, p, p)
        layoutParams = LinearLayout.LayoutParams(lado, lado)
    }

internal fun ImageView.circulo(color: Int) {
    (background as? GradientDrawable)?.setColor(color)
}

/** Imagen con esquinas redondeadas (recorte por contorno, sin bitmaps nuevos). */
internal fun imagenRedondeada(ctx: Context, lado: Int, radio: Float) = ImageView(ctx).apply {
    scaleType = ImageView.ScaleType.CENTER_CROP
    layoutParams = LinearLayout.LayoutParams(lado, lado)
    clipToOutline = true
    outlineProvider = object : ViewOutlineProvider() {
        override fun getOutline(v: View, o: Outline) = o.setRoundRect(0, 0, v.width, v.height, radio)
    }
    background = GradientDrawable().apply { setColor(Colores.VINO); cornerRadius = radio }
}

internal fun fila(ctx: Context) = LinearLayout(ctx).apply {
    orientation = LinearLayout.HORIZONTAL
    gravity = Gravity.CENTER_VERTICAL
}

internal fun columna(ctx: Context) = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }

internal fun pesoUno() = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)

/** ¿El punto (x, y), relativo a [raiz], cae dentro de [v] (con margen extra)? */
internal fun dentro(v: View, raiz: View, x: Float, y: Float, extra: Int = 0): Boolean {
    var l = 0; var t = 0
    var actual: View = v
    while (actual !== raiz) {
        l += actual.left; t += actual.top
        actual = actual.parent as? View ?: return false
    }
    return x >= l - extra && x <= l + v.width + extra && y >= t - extra && y <= t + v.height + extra
}

/** Textos que se achicaron u ocultaron para caber (se recuerdan para volver a mostrarlos si hay sitio). */
private val ocultosPorEncajar = java.util.WeakHashMap<View, Boolean>()

/**
 * La isla puede ser más angosta (ajuste "Ancho"): el texto de un lado se achica hasta [spMin] y,
 * si aun así no cabe, se oculta; quedan el ícono a la izquierda y el indicador a la derecha.
 */
internal fun encajarFila(fila: LinearLayout, disponible: Int, spBase: Float, spMin: Float = 9f) {
    val textos = ArrayList<View>()
    var fijo = 0
    for (i in 0 until fila.childCount) {
        val v = fila.getChildAt(i)
        val lp = v.layoutParams as LinearLayout.LayoutParams
        val esTexto = v is TextView || v is TextoTiempo
        if (v.visibility == View.GONE && ocultosPorEncajar[v] != true) continue
        if (esTexto) { textos.add(v); fijo += lp.marginStart + lp.marginEnd }
        else fijo += (if (lp.width > 0) lp.width else v.measuredWidth) + lp.marginStart + lp.marginEnd
    }
    val libre = disponible - fijo
    for (t in textos) {
        var sp = spBase
        while (sp > spMin && anchoTexto(t, sp) > libre) sp -= 0.5f
        val cabe = anchoTexto(t, sp) <= libre
        if (t is TextView) t.textSize = sp else (t as TextoTiempo).tamano(sp)
        if (cabe) { if (ocultosPorEncajar.remove(t) == true) t.visibility = View.VISIBLE }
        else { ocultosPorEncajar[t] = true; t.visibility = View.GONE }
    }
}

private fun anchoTexto(v: View, sp: Float): Float = when (v) {
    is TextView -> android.graphics.Paint(v.paint).apply {
        textSize = android.util.TypedValue.applyDimension(android.util.TypedValue.COMPLEX_UNIT_SP, sp, v.resources.displayMetrics)
    }.measureText(v.text?.toString() ?: "")
    is TextoTiempo -> v.anchoCon(sp)
    else -> 0f
}

/** Ancho natural de una fila con el texto a [spBase] (incluye lo que se ocultó por no caber). */
internal fun anchoNatural(fila: LinearLayout, spBase: Float): Int {
    var total = 0f
    for (i in 0 until fila.childCount) {
        val v = fila.getChildAt(i)
        if (v.visibility == View.GONE && ocultosPorEncajar[v] != true) continue
        val lp = v.layoutParams as LinearLayout.LayoutParams
        total += lp.marginStart + lp.marginEnd
        total += if (v is TextView || v is TextoTiempo) anchoTexto(v, spBase)
        else (if (lp.width > 0) lp.width else v.measuredWidth).toFloat()
    }
    return kotlin.math.ceil(total).toInt()
}

/**
 * Isla que crece lo justo para que el texto se lea entero, como en el iPhone: parte del ancho
 * elegido en Posición y se ensancha solo lo necesario, sin pasar del ancho normal (100 %). Si
 * aun así no cabe, el texto se achica (hasta 9 sp) o se oculta.
 *
 * La vista del contenido mide siempre el máximo (se coloca una sola vez); lo que cambia son los
 * márgenes de los dos grupos, solo cuando cambia el contenido (nunca durante una animación).
 */
internal class AnchoElastico(
    private val geo: com.geol.pixelcaps.isla.Geometria,
    factor: Float,
    elastico: Boolean,
    private val izquierda: LinearLayout,
    private val derecha: LinearLayout,
    private val borde: Int,
) {
    private val base = geo.larga(factor, elastico)
    val maximo: Float = maxOf(base.ancho, geo.anchoNormal(factor))
    val alto get() = base.alto
    /** Destino actual de la isla (centrado en la cámara). */
    var actual: com.geol.pixelcaps.isla.Disposicion = base; private set
    /** Ancho disponible a cada lado de la cámara con el ancho actual. */
    var lado: Int = ((base.ancho - geo.huecoCamara) / 2f - borde).toInt(); private set

    /** Coloca los grupos para el ancho elegido (al crear la vista). */
    // Márgenes absolutos (izquierdo/derecho), no relativos: Android traduce marginStart/End una
    // sola vez y luego ignora los cambios. La isla va siempre de izquierda a derecha.
    @android.annotation.SuppressLint("RtlHardcoded")
    fun parametros(izq: Boolean) = android.widget.FrameLayout.LayoutParams(
        lado, -1, if (izq) Gravity.LEFT or Gravity.CENTER_VERTICAL else Gravity.RIGHT or Gravity.CENTER_VERTICAL,
    ).apply { val m = ((maximo - base.ancho) / 2f).toInt() + borde; if (izq) leftMargin = m else rightMargin = m }

    /** Recalcula el ancho para el contenido actual y encaja el texto. Devuelve si el ancho cambió. */
    fun ajustar(spBase: Float): Boolean {
        val necesario = geo.huecoCamara + 2f * (borde + maxOf(anchoNatural(izquierda, spBase), anchoNatural(derecha, spBase)))
        val ancho = necesario.coerceIn(base.ancho, maximo)
        val cambio = kotlin.math.abs(ancho - actual.ancho) > 0.5f
        if (cambio) {
            actual = com.geol.pixelcaps.isla.Disposicion(geo.centroX - ancho / 2f, geo.centroX + ancho / 2f, base.alto, elastico = base.elastico, radioMax = base.radioMax)
            lado = ((ancho - geo.huecoCamara) / 2f - borde).toInt()
            val m = ((maximo - ancho) / 2f).toInt() + borde
            (izquierda.layoutParams as? android.widget.FrameLayout.LayoutParams)?.apply { width = lado; leftMargin = m }
            (derecha.layoutParams as? android.widget.FrameLayout.LayoutParams)?.apply { width = lado; rightMargin = m }
            izquierda.requestLayout(); derecha.requestLayout()
        }
        encajarFila(izquierda, lado, spBase)
        encajarFila(derecha, lado, spBase)
        return cambio
    }
}

/**
 * Cambio de carátula sin parpadeo. Solo se desvanece la imagen (el cuadro de fondo queda quieto):
 * la anterior sale rápido y la nueva entra con un fundido. Si la nueva tarda (más de medio
 * segundo), recién entonces aparece la nota musical neutra. Nunca se ve la carátula vieja.
 */
internal class CambioCaratula(
    private val img: ImageView,
    private val ponerNota: () -> Unit,
    private val ponerImagen: (android.graphics.Bitmap) -> Unit,
) {
    private var anim: android.animation.ValueAnimator? = null
    private var pedido = 0
    private val mostrarNota = Runnable { ponerNota(); fundir(0, 255, ENTRA_MS) {} }

    /** [inicial]: primera vez (sin animación). */
    fun cambiar(arte: android.graphics.Bitmap?, inicial: Boolean) {
        val este = ++pedido
        img.removeCallbacks(mostrarNota)
        anim?.cancel()
        if (inicial) {
            if (arte != null) ponerImagen(arte) else ponerNota()
            img.imageAlpha = 255
            return
        }
        val desde = img.imageAlpha
        fundir(desde, 0, if (desde == 0) 0 else SALE_MS) {
            if (este != pedido) return@fundir
            if (arte != null) { ponerImagen(arte); fundir(0, 255, ENTRA_MS) {} }
            else img.postDelayed(mostrarNota, ESPERA_NOTA_MS)
        }
    }

    private fun fundir(de: Int, a: Int, ms: Long, fin: () -> Unit) {
        if (ms <= 0L || de == a) { img.imageAlpha = a; fin(); return }
        anim = android.animation.ValueAnimator.ofInt(de, a).apply {
            duration = ms
            addUpdateListener { img.imageAlpha = it.animatedValue as Int }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                private var cancelada = false
                override fun onAnimationCancel(animation: android.animation.Animator) { cancelada = true }
                override fun onAnimationEnd(animation: android.animation.Animator) { if (!cancelada) fin() }
            })
            start()
        }
    }

    private companion object {
        val SALE_MS = com.geol.pixelcaps.movimiento.Movimiento.SALIDA_MS
        val ENTRA_MS = com.geol.pixelcaps.movimiento.Movimiento.FUNDIDO_MS
        const val ESPERA_NOTA_MS = 500L
    }
}
