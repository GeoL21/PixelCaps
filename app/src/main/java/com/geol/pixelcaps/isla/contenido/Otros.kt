package com.geol.pixelcaps.isla.contenido

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.TextView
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

/**
 * Mensaje (Telegram, WhatsApp u otra app), compacto: foto del contacto (o sus iniciales en un
 * círculo tonal) con el ícono de la app como insignia; nombre en negrita con la hora a la
 * derecha y, debajo, el mensaje en una línea.
 */
class ContenidoMensaje(private val ctx: Context, geo: Geometria, private val acc: Acciones) : Contenido() {
    override val forma: Forma = geo.mensaje

    private val ladoFoto = ctx.dp(44f)
    private val ladoInsignia = ctx.dp(20f)
    private val foto = imagenRedondeada(ctx, ladoFoto, ladoFoto / 2f).apply {
        layoutParams = android.widget.FrameLayout.LayoutParams(ladoFoto, ladoFoto)
    }
    private val iniciales = TextView(ctx).apply {
        gravity = Gravity.CENTER
        textSize = 17f
        typeface = android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, 700, false)
        background = GradientDrawable().apply { shape = GradientDrawable.OVAL }
        layoutParams = android.widget.FrameLayout.LayoutParams(ladoFoto, ladoFoto)
    }
    private val insignia = ImageView(ctx).apply {
        val p = ctx.dp(3.5f); setPadding(p, p, p, p)
        background = GradientDrawable().apply { shape = GradientDrawable.OVAL }
        layoutParams = android.widget.FrameLayout.LayoutParams(ladoInsignia, ladoInsignia, Gravity.END or Gravity.BOTTOM)
    }
    private val avatar = android.widget.FrameLayout(ctx).apply {
        val extra = ctx.dp(4f)
        addView(foto); addView(iniciales); addView(insignia)
        layoutParams = LinearLayout.LayoutParams(ladoFoto + extra, ladoFoto + extra)
    }
    private val nombre = texto(ctx, 16f, Colores.ROSA, grueso = true).rol(Rol.PRINCIPAL)
    private val hora = texto(ctx, 12f, Colores.ROSA, grueso = false).rol(Rol.SECUNDARIO, -2f)
    private val linea = texto(ctx, 14f, Colores.ROSA, grueso = false).rol(Rol.SECUNDARIO)
    private var mensaje: Mensaje? = null

    override val vista: View = columna(ctx).apply {
        // 12 dp a los lados y abajo; arriba, lo justo para no tapar la cámara.
        setPadding(ctx.dp(12f), geo.despejeCamara.toInt(), ctx.dp(14f), ctx.dp(12f))
        addView(fila(ctx).apply {
            addView(avatar)
            addView(columna(ctx).apply {
                setPadding(ctx.dp(10f), 0, 0, 0)
                addView(fila(ctx).apply {
                    addView(nombre, pesoUno())
                    addView(hora, LinearLayout.LayoutParams(-2, -2).apply { marginStart = ctx.dp(8f) })
                })
                addView(linea, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ctx.dp(2f) })
            }, pesoUno())
        }, LinearLayout.LayoutParams(-1, -2))
    }

    fun mostrar(m: Mensaje) {
        mensaje = m
        nombre.text = m.nombre
        linea.text = m.texto
        hora.text = horaDe(m.cuando)
        val d = m.foto?.let { runCatching { it.loadDrawable(ctx) }.getOrNull() }
        if (d != null) {
            foto.setImageDrawable(d); foto.visibility = View.VISIBLE; iniciales.visibility = View.INVISIBLE
        } else {
            iniciales.text = inicialesDe(m.nombre); iniciales.visibility = View.VISIBLE; foto.visibility = View.INVISIBLE
        }
        // Insignia con el ícono de Tabler de cada estado (igual en todos): Telegram, WhatsApp o campana.
        insignia.setImageResource(
            when (m.tipo) {
                TipoEstado.TELEGRAM -> R.drawable.tb_brand_telegram
                TipoEstado.WHATSAPP -> R.drawable.tb_brand_whatsapp
                else -> R.drawable.tb_bell
            },
        )
        pintar()
    }

    /** Insignia: color de marca (o el de la app) con el ícono en blanco; si no, los colores elegidos. */
    private fun pintar() {
        val m = mensaje ?: return
        val r = recursos ?: return
        val ci = r.colores.icono(m.tipo)
        val (fondo, dibujo) = if (ci.marca) (if (m.color != 0) m.color else r.colores.acento) to 0xFFFFFFFF.toInt()
        else ci.fondo to ci.icono
        (insignia.background as GradientDrawable).apply { setColor(fondo); setStroke(ctx.dp(2f), r.colores.fondo) }
        insignia.imageTintList = ColorStateList.valueOf(dibujo)
        (iniciales.background as GradientDrawable).setColor(r.tonal)
        iniciales.setTextColor(r.sobreTonal)
    }

    override fun aplicar(r: Recursos) {
        super.aplicar(r)
        pintar()
    }

    override fun tocar(x: Float, y: Float) {
        val m = mensaje ?: return
        acc.vibrar(false)
        if (!acc.enviar(m.abrir)) acc.abrirApp(m.paquete)
        acc.cerrarTemporal()
    }

    override fun mantener() { mensaje?.let { acc.vibrar(true); acc.abrirApp(it.paquete); acc.cerrarTemporal() } }

    private companion object {
        fun inicialesDe(nombre: String): String {
            val partes = nombre.split(' ', '·').filter { it.isNotBlank() && it.first().isLetterOrDigit() }
            return when {
                partes.isEmpty() -> "?"
                partes.size == 1 -> partes[0].take(1).uppercase()
                else -> (partes[0].take(1) + partes[1].take(1)).uppercase()
            }
        }

        /** "ahora" si es de este minuto; si no, "hace N min" o la hora. */
        fun horaDe(cuando: Long): String {
            val seg = (System.currentTimeMillis() - cuando) / 1000
            return when {
                seg < 60 -> "ahora"
                seg < 3600 -> "hace ${seg / 60} min"
                else -> java.text.SimpleDateFormat("H:mm", java.util.Locale.forLanguageTag("es")).format(java.util.Date(cuando))
            }
        }
    }
}

/** Píldora de llamada: ícono, tiempo en curso y botón de colgar (si la notificación lo trae). */
class PildoraLlamada(private val ctx: Context, geo: Geometria, private val acc: Acciones) : Contenido() {
    override val forma: Forma = geo.pildoraAncha

    private val icono = iconoCirculo(ctx, R.drawable.tb_phone, ctx.dp(28f), Colores.VINO, Colores.ROSA).iconoDe(TipoEstado.LLAMADA)
    private val reloj = TextoTiempo(ctx, 15f, Colores.ROSA, alFinal = false).registrar()
    private val colgar = iconoCirculo(ctx, R.drawable.tb_phone_off, ctx.dp(32f), ROJO_COLGAR, 0xFFFFFFFF.toInt())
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

    private val icono = iconoCirculo(ctx, R.drawable.tb_hourglass, ctx.dp(26f), Colores.VINO, Colores.ROSA).iconoDe(TipoEstado.TEMPORIZADOR)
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

    private val icono = iconoCirculo(ctx, R.drawable.tb_bolt, ctx.dp(40f), Colores.VINO, Colores.ROSA).iconoDe(TipoEstado.CARGA)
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
