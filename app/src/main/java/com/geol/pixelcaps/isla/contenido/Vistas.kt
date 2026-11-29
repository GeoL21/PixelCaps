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
