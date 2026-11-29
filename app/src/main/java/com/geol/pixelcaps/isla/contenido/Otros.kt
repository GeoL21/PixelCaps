package com.geol.pixelcaps.isla.contenido

import android.content.Context
import android.content.res.ColorStateList
import android.view.View
import android.widget.LinearLayout
import com.geol.pixelcaps.R
import com.geol.pixelcaps.config.Colores
import com.geol.pixelcaps.config.Recursos
import com.geol.pixelcaps.estado.TipoEstado
import com.geol.pixelcaps.estado.Carga
import com.geol.pixelcaps.estado.Llamada
import com.geol.pixelcaps.estado.Mensaje
import com.geol.pixelcaps.estado.Tiempo
import com.geol.pixelcaps.isla.Forma
import com.geol.pixelcaps.isla.Geometria
import com.geol.pixelcaps.isla.barras.BarraOndulada

/** Mensaje (Telegram, WhatsApp u otra app): ícono con color de marca, nombre y una línea. */
class ContenidoMensaje(private val ctx: Context, geo: Geometria, private val acc: Acciones) : Contenido() {
    override val forma: Forma = geo.mensaje

    private val icono = iconoCirculo(ctx, R.drawable.ic_chat, ctx.dp(42f), Colores.TELEGRAM, 0xFFFFFFFF.toInt(), 0.24f)
    private val nombre = texto(ctx, 16f, Colores.ROSA, grueso = true).rol(Rol.PRINCIPAL)
    private val linea = texto(ctx, 14f, Colores.ROSA, grueso = false).rol(Rol.SECUNDARIO)
    private var mensaje: Mensaje? = null

    override val vista: View = columna(ctx).apply {
        setPadding(ctx.dp(18f), geo.despejeCamara.toInt(), ctx.dp(18f), ctx.dp(12f))
        addView(fila(ctx).apply {
            addView(icono)
            addView(columna(ctx).apply {
                setPadding(ctx.dp(12f), 0, 0, 0)
                addView(nombre)
                addView(linea, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ctx.dp(3f) })
            }, pesoUno())
        }, LinearLayout.LayoutParams(-1, -2))
    }

    fun mostrar(m: Mensaje) {
        mensaje = m
        val d = m.icono?.let { runCatching { it.loadDrawable(ctx) }.getOrNull() }
        if (d != null) icono.setImageDrawable(d) else icono.setImageResource(R.drawable.ic_chat)
        pintarIcono()
        nombre.text = m.nombre
        linea.text = m.texto
    }

    /** "Usar color de marca": círculo del color de la app y dibujo blanco; si no, los colores elegidos. */
    private fun pintarIcono() {
        val m = mensaje ?: return
        val ci = recursos?.colores?.icono(m.tipo) ?: return
        if (ci.marca) {
            icono.circulo(if (m.color != 0) m.color else recursos!!.colores.acento)
            icono.imageTintList = ColorStateList.valueOf(0xFFFFFFFF.toInt())
        } else {
            icono.circulo(ci.fondo)
            icono.imageTintList = ColorStateList.valueOf(ci.icono)
        }
    }

    override fun aplicar(r: Recursos) {
        super.aplicar(r)
        pintarIcono()
    }

    override fun tocar(x: Float, y: Float) {
        val m = mensaje ?: return
        acc.vibrar(false)
        if (!acc.enviar(m.abrir)) acc.abrirApp(m.paquete)
        acc.cerrarTemporal()
    }

    override fun mantener() { mensaje?.let { acc.vibrar(true); acc.abrirApp(it.paquete); acc.cerrarTemporal() } }
}

/** Píldora de llamada: ícono, tiempo en curso y botón de colgar (si la notificación lo trae). */
class PildoraLlamada(private val ctx: Context, geo: Geometria, private val acc: Acciones) : Contenido() {
    override val forma: Forma = geo.pildoraAncha

    private val icono = iconoCirculo(ctx, R.drawable.ic_llamada, ctx.dp(28f), Colores.VINO, Colores.ROSA).iconoDe(TipoEstado.LLAMADA)
    private val reloj = TextoTiempo(ctx, 15f, Colores.ROSA, alFinal = false).registrar()
    private val colgar = iconoCirculo(ctx, R.drawable.ic_colgar, ctx.dp(32f), ROJO_COLGAR, 0xFFFFFFFF.toInt())
    private var llamada: Llamada? = null

    override val vista: View = fila(ctx).apply {
        setPadding(ctx.dp(8f), 0, ctx.dp(6f), 0)
        addView(icono)
        addView(reloj, LinearLayout.LayoutParams(ctx.dp(64f), -2).apply { marginStart = ctx.dp(8f) })
        addView(View(ctx), LinearLayout.LayoutParams(0, 1, 1f))
        addView(colgar)
    }

    fun mostrar(l: Llamada) {
        llamada = l
        if (l.inicio > 0L) reloj.cronometro(l.inicio, regresiva = false)
        else reloj.fijo(if (l.entrante) "Entra" else "…")
        colgar.visibility = if (l.colgar != null) View.VISIBLE else View.INVISIBLE
    }

    override fun tocar(x: Float, y: Float) {
        val l = llamada ?: return
        acc.vibrar(false)
        if (l.colgar != null && dentro(colgar, vista, x, y, ctx.dp(6f))) acc.enviar(l.colgar)
        else acc.enviar(l.abrir)
    }

    override fun visible(si: Boolean) { reloj.activo = si }
}

/** Píldora de temporizador o cronómetro. */
class PildoraTiempo(private val ctx: Context, geo: Geometria, private val acc: Acciones) : Contenido() {
    override val forma: Forma = geo.pildora

    private val icono = iconoCirculo(ctx, R.drawable.ic_temporizador, ctx.dp(26f), Colores.VINO, Colores.ROSA).iconoDe(TipoEstado.TEMPORIZADOR)
    private val reloj = TextoTiempo(ctx, 15f, Colores.ROSA, alFinal = true).registrar()
    private var tiempo: Tiempo? = null

    override val vista: View = fila(ctx).apply {
        setPadding(ctx.dp(8f), 0, ctx.dp(14f), 0)
        addView(icono)
        addView(View(ctx), LinearLayout.LayoutParams(0, 1, 1f))
        val lado = ((forma.ancho - geo.huecoCamara) / 2f).toInt() - ctx.dp(16f)
        addView(reloj, LinearLayout.LayoutParams(lado, -2))
    }

    fun mostrar(t: Tiempo) {
        tiempo = t
        if (t.corriendo) reloj.cronometro(t.base, t.regresiva) else reloj.fijo(t.textoFijo)
    }

    override fun tocar(x: Float, y: Float) { tiempo?.let { acc.vibrar(false); acc.enviar(it.abrir) } }

    override fun mantener() { acc.vibrar(true); acc.abrirApp("com.google.android.deskclock") }

    override fun visible(si: Boolean) { reloj.activo = si }
}

/** Carga: rayo, porcentaje y barra de batería (la onda se mueve mientras carga). */
class ContenidoCarga(private val ctx: Context, geo: Geometria, private val acc: Acciones) : Contenido() {
    override val forma: Forma = geo.carga

    private val icono = iconoCirculo(ctx, R.drawable.ic_rayo, ctx.dp(40f), Colores.VINO, Colores.ROSA).iconoDe(TipoEstado.CARGA)
    private val titulo = texto(ctx, 16f, Colores.ROSA, grueso = true).rol(Rol.PRINCIPAL)
    private val porcentaje = texto(ctx, 16f, Colores.ROSA, grueso = true).rol(Rol.ACENTO)
    private val barra = BarraOndulada(ctx).registrar()

    override val vista: View = columna(ctx).apply {
        setPadding(ctx.dp(18f), geo.despejeCamara.toInt(), ctx.dp(18f), ctx.dp(10f))
        addView(fila(ctx).apply {
            addView(icono)
            addView(titulo, pesoUno().apply { marginStart = ctx.dp(12f) })
            addView(porcentaje)
        }, LinearLayout.LayoutParams(-1, -2))
        addView(barra, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ctx.dp(8f) })
    }

    fun mostrar(c: Carga) {
        titulo.text = if (c.cargando) "Cargando" else "Batería"
        porcentaje.text = "${c.porcentaje} %"
        barra.progreso = c.porcentaje / 100f
        barra.activa = c.cargando
    }

    override fun tocar(x: Float, y: Float) { acc.vibrar(false); acc.cerrarTemporal() }

    override fun visible(si: Boolean) { barra.enPantalla = si }
}

private const val ROJO_COLGAR = 0xFFE5484D.toInt()
