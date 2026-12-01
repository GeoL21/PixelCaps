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
