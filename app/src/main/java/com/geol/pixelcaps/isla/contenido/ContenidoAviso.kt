package com.geol.pixelcaps.isla.contenido

import com.geol.pixelcaps.isla.rect
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.Gravity
import android.view.View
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
class ContenidoAviso(
    ctx: Context, private val geo: Geometria, private val factor: Float, private val elastico: Boolean,
    /** El texto de la derecha entra deslizándose (avisos). En el carrusel entra todo junto, de lado. */
    private val deslizarTexto: Boolean = true,
) : Contenido() {

    private val izquierda = fila(ctx)
    private val derecha: LinearLayout = fila(ctx).apply { gravity = Gravity.CENTER_VERTICAL or Gravity.END }
    private val borde = (geo.altoPildora * 0.34f).toInt()
    /** Crece lo justo para que la palabra se lea entera ("Silencio", "Cargando"), sin pasar del 100 %. */
    private val elastica = AnchoElastico(geo, factor, elastico, izquierda, derecha, borde)
    override val forma = Forma(elastica.maximo, elastica.alto)
    override fun disposicion(g: Geometria): Disposicion = elastica.actual
    override fun registro(g: Geometria) = g.rect(g.centrada(forma))

    /** Los íconos escalan con el grosor de la isla, con un mínimo de 12 dp. */
    private val lado = maxOf(geo.altoPildora * 0.52f, ctx.dp(12f).toFloat()).toInt()
    private val icono = ImageView(ctx).apply { scaleType = ImageView.ScaleType.FIT_CENTER }
    private val textoIzq = texto(ctx, 14f, 0xFFFFFFFF.toInt(), true)
    private val textoDer = texto(ctx, 14f, 0xFFFFFFFF.toInt(), true)
    private val iconoDer = ImageView(ctx).apply { scaleType = ImageView.ScaleType.FIT_CENTER }
    private val anillo = AnilloBateria(ctx)

    override val vista: View = FrameLayout(ctx).apply {
        izquierda.addView(icono, LinearLayout.LayoutParams(lado, lado))
        izquierda.addView(textoIzq, LinearLayout.LayoutParams(-2, -2).apply { marginStart = ctx.dp(6f) })
        addView(izquierda, elastica.parametros(izq = true))
        derecha.addView(textoDer, LinearLayout.LayoutParams(-2, -2))
        val chico = (lado * 0.82f).toInt()
        derecha.addView(anillo, LinearLayout.LayoutParams(chico, chico).apply { marginStart = ctx.dp(7f) })
        derecha.addView(iconoDer, LinearLayout.LayoutParams(lado, lado).apply { marginStart = ctx.dp(4f) })
        addView(derecha, elastica.parametros(izq = false))
    }

    /** Último aviso o dato mostrado: al cambiar la fuente o el tamaño se vuelve a medir. */
    private var ultimo: (() -> Unit)? = null

    fun mostrar(a: Aviso) {
        ultimo = { mostrar(a) }
        pintar(a.icono, a.colorIcono, a.textoIzq, a.textoDer, a.colorTexto, a.iconoDer, a.colorIconoDer, a.nivel)
    }

    /** Dato del carrusel (compacto): ícono a la izquierda de la cámara y el valor a la derecha. */
    fun mostrarDato(v: com.geol.pixelcaps.estado.ValorDato) {
        ultimo = { mostrarDato(v) }
        val c = recursos?.colores
        val color = if (v.color != 0) v.color else c?.acento ?: com.geol.pixelcaps.estado.Avisos.BLANCO
        pintar(v.icono, color, null, v.corto, c?.texto ?: com.geol.pixelcaps.estado.Avisos.BLANCO, 0, 0, v.nivel, colorAnillo = color)
    }

    private fun pintar(
        iconoRes: Int, colorIcono: Int, izq: String?, der: String?, colorTexto: Int, iconoDerRes: Int, colorIconoDer: Int,
        nivel: Int, colorAnillo: Int = colorTexto,
    ) {
        poner(icono, iconoRes, colorIcono)
        poner(iconoDer, iconoDerRes, colorIconoDer)
        textoIzq.text = izq; textoIzq.visibility = if (izq != null) View.VISIBLE else View.GONE
        (textoIzq.layoutParams as LinearLayout.LayoutParams).marginStart = if (iconoRes != 0) vista.context.dp(6f) else 0
        textoDer.text = der; textoDer.visibility = if (der != null) View.VISIBLE else View.GONE
        textoDer.setTextColor(colorTexto)
        anillo.visibility = if (nivel >= 0) View.VISIBLE else View.GONE
        if (nivel >= 0) anillo.fijar(nivel, colorAnillo)
        // Ancho justo para que se lea entero; si ni al 100 % cabe, el texto se achica u oculta.
        // (El nombre de un archivo largo, además, se corta con "…" como último recurso.)
        textoIzq.maxWidth = Int.MAX_VALUE
        elastica.ajustar((recursos?.ajustes?.tamPrincipal ?: 16f) - 1f)
        val conIcono = if (iconoRes != 0) lado + vista.context.dp(6f) else 0
        textoIzq.maxWidth = (elastica.lado - conIcono).coerceAtLeast(0)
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
        // Con la fuente nueva el texto mide distinto: se recalcula el ancho de la isla.
        ultimo?.invoke()
    }

    /** El texto de la derecha entra de lado con el resorte de microinteracción (creado una vez). */
    private val entradaDerecha by lazy {
        androidx.dynamicanimation.animation.SpringAnimation(derecha, androidx.dynamicanimation.animation.DynamicAnimation.TRANSLATION_X, 0f).apply {
            com.geol.pixelcaps.movimiento.Movimiento.aplicar(spring, com.geol.pixelcaps.movimiento.Movimiento.MICRO_K, com.geol.pixelcaps.movimiento.Movimiento.MICRO_Z)
            setMinimumVisibleChange(com.geol.pixelcaps.movimiento.Movimiento.UMBRAL_PX)
        }
    }

    override fun visible(si: Boolean) {
        if (!si || !deslizarTexto) { entradaDerecha.cancel(); derecha.animate().cancel(); derecha.translationX = 0f; return }
        derecha.translationX = vista.context.dp(16f).toFloat()
        entradaDerecha.cancel()
        entradaDerecha.animateToFinalPosition(0f)
    }
}
