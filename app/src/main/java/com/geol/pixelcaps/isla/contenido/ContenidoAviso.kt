package com.geol.pixelcaps.isla.contenido

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.Gravity
import android.view.View
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.geol.pixelcaps.R
import com.geol.pixelcaps.config.Recursos
import com.geol.pixelcaps.estado.Aviso
import com.geol.pixelcaps.isla.Disposicion
import com.geol.pixelcaps.isla.Forma
import com.geol.pixelcaps.isla.Geometria

/** Anillo de batería (como el de los AirPods): pista gris y arco de color. Sin objetos por cuadro. */
class AnilloBateria(ctx: Context) : View(ctx) {
    private val grosor = ctx.dp(2.6f).toFloat()
    private val pista = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = grosor; color = 0x40FFFFFF }
    private val arco = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = grosor; strokeCap = Paint.Cap.ROUND }
    private val r = RectF()
    private var nivel = 0

    fun fijar(nivel: Int, color: Int) { this.nivel = nivel; arco.color = color; invalidate() }

    override fun onDraw(c: Canvas) {
        val m = grosor / 2f
        r.set(m, m, width - m, height - m)
        c.drawOval(r, pista)
        c.drawArc(r, -90f, 360f * nivel / 100f, false, arco)
    }
}

/**
 * Aviso breve en forma B (alargada): contenido a la izquierda y a la derecha de la cámara.
 * El texto de la derecha entra deslizándose desde la derecha, como en el catálogo.
 */
class ContenidoAviso(ctx: Context, private val geo: Geometria, private val factor: Float, private val elastico: Boolean) : Contenido() {

    private val disp = geo.larga(factor, elastico)
    override val forma = Forma(disp.ancho, disp.alto)
    override fun disposicion(g: Geometria): Disposicion = disp

    private val lado = (geo.altoPildora * 0.52f).toInt()
    private val icono = ImageView(ctx).apply { scaleType = ImageView.ScaleType.FIT_CENTER }
    private val textoIzq = texto(ctx, 14f, 0xFFFFFFFF.toInt(), true)
    private val textoDer = texto(ctx, 14f, 0xFFFFFFFF.toInt(), true)
    private val iconoDer = ImageView(ctx).apply { scaleType = ImageView.ScaleType.FIT_CENTER }
    private val anillo = AnilloBateria(ctx)
    private val derecha: LinearLayout

    private val borde = (geo.altoPildora * 0.34f).toInt()

    override val vista: View = FrameLayout(ctx).apply {
        addView(fila(ctx).apply {
            addView(icono, LinearLayout.LayoutParams(lado, lado))
            addView(textoIzq, LinearLayout.LayoutParams(-2, -2).apply { marginStart = ctx.dp(6f) })
        }, FrameLayout.LayoutParams(-2, -1, Gravity.START).apply { marginStart = borde })
        derecha = fila(ctx).apply {
            addView(textoDer, LinearLayout.LayoutParams(-2, -2))
            val chico = (lado * 0.82f).toInt()
            addView(anillo, LinearLayout.LayoutParams(chico, chico).apply { marginStart = ctx.dp(7f) })
            addView(iconoDer, LinearLayout.LayoutParams(lado, lado).apply { marginStart = ctx.dp(4f) })
        }
        addView(derecha, FrameLayout.LayoutParams(-2, -1, Gravity.END).apply { marginEnd = borde })
    }

    fun mostrar(a: Aviso) {
        poner(icono, a.icono, a.colorIcono)
        poner(iconoDer, a.iconoDer, a.colorIconoDer)
        textoIzq.text = a.textoIzq; textoIzq.visibility = if (a.textoIzq != null) View.VISIBLE else View.GONE
        (textoIzq.layoutParams as LinearLayout.LayoutParams).marginStart = if (a.icono != 0) vista.context.dp(6f) else 0
        textoDer.text = a.textoDer; textoDer.visibility = if (a.textoDer != null) View.VISIBLE else View.GONE
        textoDer.setTextColor(a.colorTexto)
        anillo.visibility = if (a.nivel >= 0) View.VISIBLE else View.GONE
        if (a.nivel >= 0) anillo.fijar(a.nivel, a.colorTexto)
        // Ancho del texto de la izquierda: que nunca tape la cámara.
        val conIcono = if (a.icono != 0) lado + vista.context.dp(6f) else 0
        textoIzq.maxWidth = ((forma.ancho - geo.huecoCamara) / 2f - borde - conIcono).toInt().coerceAtLeast(0)
    }

    private fun poner(v: ImageView, res: Int, color: Int) {
        if (res == 0) { v.visibility = View.GONE; return }
        v.visibility = View.VISIBLE
        v.setImageResource(res)
        v.imageTintList = ColorStateList.valueOf(color)
    }

    override fun aplicar(r: Recursos) {
        super.aplicar(r)
        textoIzq.typeface = r.tipoPrincipal; textoDer.typeface = r.tipoPrincipal
        textoIzq.textSize = r.ajustes.tamPrincipal - 1f; textoDer.textSize = r.ajustes.tamPrincipal - 1f
    }

    override fun visible(si: Boolean) {
        if (!si) { derecha.animate().cancel(); derecha.translationX = 0f; return }
        derecha.translationX = vista.context.dp(16f).toFloat()
        derecha.animate().translationX(0f).setDuration(260).setInterpolator(OvershootInterpolator(1.2f)).start()
    }
}

/**
 * Desbloqueo: la isla crece hacia abajo hasta un cuadrado y el candado se abre con un rebote.
 * (Android no avisa de un desbloqueo fallido, así que no hay sacudida.)
 */
class ContenidoDesbloqueo(ctx: Context, private val geo: Geometria) : Contenido() {

    private val lado = geo.altoPildora * 2.5f
    private val disp = Disposicion(geo.centroX - lado / 2f, geo.centroX + lado / 2f, lado)
    override val forma = Forma(lado, lado)
    override fun disposicion(g: Geometria): Disposicion = disp

    private val candado = ImageView(ctx).apply {
        setImageResource(R.drawable.tb_lock)
        imageTintList = ColorStateList.valueOf(0xFFFFFFFF.toInt())
    }
    override val vista: View = FrameLayout(ctx).apply {
        val t = ctx.dp(34f)
        // Centrado en la parte de la tarjeta que queda debajo de la cámara.
        val arriba = geo.despejeCamara + (lado - geo.despejeCamara - t) / 2f
        addView(candado, FrameLayout.LayoutParams(t, t, Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply { topMargin = arriba.toInt() })
    }

    private val abrir = Runnable {
        candado.setImageResource(R.drawable.tb_lock_open)
        candado.scaleX = 0.8f; candado.scaleY = 0.8f
        candado.animate().scaleX(1f).scaleY(1f).setDuration(320).setInterpolator(OvershootInterpolator(3f)).start()
    }

    override fun visible(si: Boolean) {
        vista.removeCallbacks(abrir)
        candado.animate().cancel()
        candado.setImageResource(R.drawable.tb_lock)
        candado.scaleX = 1f; candado.scaleY = 1f
        if (si) vista.postDelayed(abrir, 260)
    }
}
