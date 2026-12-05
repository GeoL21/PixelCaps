package com.geol.pixelcaps.isla.contenido

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import com.geol.pixelcaps.config.Recursos
import com.geol.pixelcaps.estado.Avisos
import com.geol.pixelcaps.estado.ValorDato
import com.geol.pixelcaps.isla.Disposicion
import com.geol.pixelcaps.isla.Forma
import com.geol.pixelcaps.isla.Geometria
import com.geol.pixelcaps.isla.rect

/** Barra de progreso fina (batería, almacenamiento): pista y relleno redondeados. */
class BarraDato(ctx: Context) : View(ctx) {
    private val pista = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x33FFFFFF }
    private val relleno = Paint(Paint.ANTI_ALIAS_FLAG)
    private val r = RectF()
    private var valor = 0f

    fun fijar(v: Float, color: Int) { valor = v.coerceIn(0f, 1f); relleno.color = color; invalidate() }

    override fun onDraw(c: Canvas) {
        val radio = height / 2f
        r.set(0f, 0f, width.toFloat(), height.toFloat())
        c.drawRoundRect(r, radio, radio, pista)
        if (valor <= 0f) return
        r.right = maxOf(height.toFloat(), width * valor)
        c.drawRoundRect(r, radio, radio, relleno)
    }
}

/**
 * Dato del carrusel expandido (forma D, tarjeta): ícono, valor grande y detalle; debajo una barra
 * o la lista de dispositivos. El alto se ajusta a lo que haya (la vista se coloca con el máximo).
 */
class ContenidoDatoGrande(private val ctx: Context, private val geo: Geometria) : Contenido() {

    private val maxLineas = 3
    private val altoFila = ctx.dp(60f)
    private val altoBarra = ctx.dp(20f)
    private val altoLinea = ctx.dp(28f)
    private val margen = ctx.dp(14f)

    private val altoMaximo = geo.despejeCamara + margen + altoFila + altoLinea * maxLineas + margen
    override val forma = Forma(geo.anchoPantalla - ctx.dp(20f).toFloat(), altoMaximo)
    private var alto = altoMaximo
    override fun disposicion(g: Geometria): Disposicion = g.tarjetaDe(alto)
    override fun registro(g: Geometria) = g.rect(g.tarjetaDe(altoMaximo))

    private val icono = ImageView(ctx).apply { scaleType = ImageView.ScaleType.FIT_CENTER }
    private val titulo = texto(ctx, 22f, Avisos.BLANCO, true).rol(Rol.PRINCIPAL, 6f)
    private val detalle = texto(ctx, 14f, 0xFFB3B3B3.toInt(), false).rol(Rol.SECUNDARIO)
    private val barra = BarraDato(ctx)
    private val lineas = List(maxLineas) { Linea(ctx) }

    private inner class Linea(ctx: Context) {
        val icono = ImageView(ctx).apply { scaleType = ImageView.ScaleType.FIT_CENTER }
        val nombre = texto(ctx, 15f, Avisos.BLANCO, false).rol(Rol.PRINCIPAL, -1f)
        val valor = texto(ctx, 14f, 0xFFB3B3B3.toInt(), false).rol(Rol.SECUNDARIO)
        val fila = fila(ctx).apply {
            val l = ctx.dp(20f)
            addView(icono, LinearLayout.LayoutParams(l, l))
            addView(nombre, pesoUno().apply { marginStart = ctx.dp(10f) })
            addView(valor, LinearLayout.LayoutParams(-2, -2).apply { marginStart = ctx.dp(8f) })
        }
    }

    override val vista: View = FrameLayout(ctx).apply {
        val col = columna(ctx).apply {
            val h = ctx.dp(22f)
            setPadding(h, geo.despejeCamara.toInt() + margen, h, 0)
            val cabecera = fila(ctx).apply {
                val l = ctx.dp(38f)
                addView(icono, LinearLayout.LayoutParams(l, l))
                val textos = columna(ctx).apply {
                    addView(titulo, LinearLayout.LayoutParams(-1, -2))
                    addView(detalle, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ctx.dp(3f) })
                }
                addView(textos, pesoUno().apply { marginStart = ctx.dp(14f) })
            }
            addView(cabecera, LinearLayout.LayoutParams(-1, altoFila))
            addView(barra, LinearLayout.LayoutParams(-1, ctx.dp(6f)).apply { topMargin = ctx.dp(14f) })
            for (l in lineas) addView(l.fila, LinearLayout.LayoutParams(-1, altoLinea))
        }
        addView(col, FrameLayout.LayoutParams(-1, -1))
    }

    private var ultimo: ValorDato? = null

    fun mostrar(v: ValorDato) {
        ultimo = v
        val c = recursos?.colores
        val color = if (v.color != 0) v.color else c?.acento ?: Avisos.BLANCO
        icono.setImageResource(v.icono)
        icono.imageTintList = ColorStateList.valueOf(color)
        titulo.text = v.titulo
        detalle.text = v.detalle
        detalle.visibility = if (v.detalle.isNullOrEmpty()) View.GONE else View.VISIBLE
        val conBarra = v.progreso >= 0f && v.lineas.isEmpty()
        barra.visibility = if (conBarra) View.VISIBLE else View.GONE
        if (conBarra) barra.fijar(v.progreso, color)
        for ((i, l) in lineas.withIndex()) {
            val d = v.lineas.getOrNull(i)
            l.fila.visibility = if (d != null) View.VISIBLE else View.GONE
            if (d == null) continue
            l.icono.setImageResource(d.icono)
            l.icono.imageTintList = ColorStateList.valueOf(c?.texto ?: Avisos.BLANCO)
            l.nombre.text = d.nombre
            l.valor.text = d.valor
            l.fila.alpha = if (d.apagada) 0.5f else 1f
        }
        val n = minOf(v.lineas.size, maxLineas)
        alto = geo.despejeCamara + margen + altoFila + (if (conBarra) altoBarra else 0) + altoLinea * n + margen
    }

    override fun aplicar(r: Recursos) {
        super.aplicar(r)
        ultimo?.let { mostrar(it) }
    }
}
