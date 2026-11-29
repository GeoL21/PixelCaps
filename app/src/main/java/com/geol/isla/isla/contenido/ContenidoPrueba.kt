package com.geol.isla.isla.contenido

import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView

/** Contenidos de prueba de la etapa 2 (se reemplazan por los estados reales en la etapa 4). */
object ContenidoPrueba {
    private const val ACENTO = 0xFFE8A0B4.toInt()
    private const val FONDO_ICONO = 0xFF3A1622.toInt()
    private const val TEXTO = 0xFFFFFFFF.toInt()
    private const val TEXTO_2 = 0xFFB8B8B8.toInt()

    private fun Context.dp(v: Float) = (v * resources.displayMetrics.density).toInt()

    private fun icono(ctx: Context, lado: Int, redondo: Boolean) = View(ctx).apply {
        background = GradientDrawable().apply {
            setColor(FONDO_ICONO)
            if (redondo) shape = GradientDrawable.OVAL else cornerRadius = lado * 0.28f
            setStroke(ctx.dp(3f), ACENTO)
        }
        layoutParams = LinearLayout.LayoutParams(lado, lado)
    }

    private fun texto(ctx: Context, t: String, sp: Float, color: Int, grueso: Boolean) = TextView(ctx).apply {
        text = t
        textSize = sp
        setTextColor(color)
        typeface = Typeface.create(Typeface.DEFAULT, if (grueso) 700 else 500, false)
        isSingleLine = true
        fontFeatureSettings = "tnum"
    }

    fun pildora(ctx: Context): View = LinearLayout(ctx).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(ctx.dp(12f), 0, ctx.dp(16f), 0)
        addView(icono(ctx, ctx.dp(22f), redondo = true))
        addView(View(ctx), LinearLayout.LayoutParams(0, 1, 1f))
        addView(texto(ctx, "0:42", 15f, ACENTO, grueso = true))
    }

    fun mensaje(ctx: Context): View = LinearLayout(ctx).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(ctx.dp(18f), ctx.dp(10f), ctx.dp(18f), ctx.dp(10f))
        addView(icono(ctx, ctx.dp(44f), redondo = true))
        addView(LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(ctx.dp(12f), 0, 0, 0)
            addView(texto(ctx, "Ana", 16f, TEXTO, grueso = true))
            addView(texto(ctx, "Hola, ¿cómo vas? Te escribo para…", 14f, TEXTO_2, grueso = false))
        })
    }

    fun tarjeta(ctx: Context): View = LinearLayout(ctx).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(ctx.dp(20f), ctx.dp(18f), ctx.dp(20f), ctx.dp(18f))
        addView(LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(icono(ctx, ctx.dp(56f), redondo = false))
            addView(LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(ctx.dp(14f), 0, 0, 0)
                addView(texto(ctx, "Canción de prueba", 17f, TEXTO, grueso = true))
                addView(texto(ctx, "Artista de prueba", 14f, TEXTO_2, grueso = false))
            })
        })
        addView(View(ctx).apply {
            background = GradientDrawable().apply { setColor(ACENTO); cornerRadius = ctx.dp(3f).toFloat() }
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, ctx.dp(5f)).apply { topMargin = ctx.dp(22f) })
    }
}
