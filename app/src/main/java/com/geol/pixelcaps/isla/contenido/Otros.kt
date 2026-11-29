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
 * Mensaje (Telegram, WhatsApp u otra app) como isla, no como banner:
 *  - Primera fila a la altura de la cámara: foto (o iniciales) con la insignia del estado y el
 *    nombre a la izquierda del agujero; la hora a la derecha.
 *  - Debajo, el mensaje (una línea; hasta tres si está abierto).
 *  - Abierto (al tocarlo, si la notificación trae acciones): botones Responder y Marcar como leído.
 */
class ContenidoMensaje(private val ctx: Context, private val geo: Geometria, private val acc: Acciones, private val abierto: Boolean) : Contenido() {
    override val forma: Forma = if (abierto) geo.mensajeAbierto else geo.mensaje

    private val ladoFoto = ctx.dp(30f)
    private val ladoInsignia = ctx.dp(16f)
    private val foto = imagenRedondeada(ctx, ladoFoto, ladoFoto / 2f).apply {
        layoutParams = android.widget.FrameLayout.LayoutParams(ladoFoto, ladoFoto)
    }
    private val iniciales = TextView(ctx).apply {
        gravity = Gravity.CENTER
        textSize = 13f
        typeface = android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, 700, false)
        background = GradientDrawable().apply { shape = GradientDrawable.OVAL }
        layoutParams = android.widget.FrameLayout.LayoutParams(ladoFoto, ladoFoto)
    }
    private val insignia = ImageView(ctx).apply {
        val p = ctx.dp(2.5f); setPadding(p, p, p, p)
        background = GradientDrawable().apply { shape = GradientDrawable.OVAL }
        layoutParams = android.widget.FrameLayout.LayoutParams(ladoInsignia, ladoInsignia, Gravity.END or Gravity.BOTTOM)
    }
    private val avatar = android.widget.FrameLayout(ctx).apply {
        val extra = ctx.dp(4f)
        addView(foto); addView(iniciales); addView(insignia)
        layoutParams = LinearLayout.LayoutParams(ladoFoto + extra, ladoFoto + extra)
    }
    private val nombre = texto(ctx, 15f, Colores.ROSA, grueso = true).rol(Rol.PRINCIPAL, -1f)
    private val hora = texto(ctx, 12f, Colores.ROSA, grueso = false).rol(Rol.SECUNDARIO, -2f).apply { gravity = Gravity.END }
    private val linea = texto(ctx, 14f, Colores.ROSA, grueso = false).rol(Rol.SECUNDARIO).apply {
        if (abierto) { isSingleLine = false; maxLines = 3 }
    }
    private val botonResponder = boton(ctx, ctx.getString(R.string.mensaje_responder))
    private val botonLeido = boton(ctx, ctx.getString(R.string.mensaje_leido))
    private var mensaje: Mensaje? = null

    override val vista: View = columna(ctx).apply {
        val izq = ctx.dp(12f); val der = ctx.dp(14f)
        setPadding(izq, 0, der, ctx.dp(10f))
        // Zonas a cada lado del agujero de la cámara (la cámara queda en el centro de la isla).
        val lado = (forma.ancho / 2f - geo.huecoCamara / 2f).toInt()
        addView(fila(ctx).apply {
            addView(fila(ctx).apply {
                addView(avatar)
                addView(nombre, pesoUno().apply { marginStart = ctx.dp(8f) })
            }, LinearLayout.LayoutParams(lado - izq, -1))
            addView(View(ctx), LinearLayout.LayoutParams(geo.huecoCamara.toInt(), 1))
            addView(hora, LinearLayout.LayoutParams(lado - der, -2))
        }, LinearLayout.LayoutParams(-1, geo.altoPildora.toInt()))
        addView(linea, LinearLayout.LayoutParams(-1, -2))
        if (abierto) {
            addView(fila(ctx).apply {
                gravity = Gravity.END
                addView(botonLeido, LinearLayout.LayoutParams(-2, ctx.dp(40f)))
                addView(botonResponder, LinearLayout.LayoutParams(-2, ctx.dp(40f)).apply { marginStart = ctx.dp(8f) })
            }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ctx.dp(12f) })
        }
    }

    fun mostrar(m: Mensaje) {
        mensaje = m
        nombre.text = m.nombre
        linea.text = m.texto
        hora.text = horaDe(ctx, m.cuando)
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
        botonResponder.visibility = if (m.responder != null) View.VISIBLE else View.GONE
        botonLeido.visibility = if (m.leido != null) View.VISIBLE else View.GONE
        pintar()
    }

    /** Insignia igual en todos los estados: círculo de acento con el ícono, separado de la foto por un aro del fondo. */
    private fun pintar() {
        val r = recursos ?: return
        (insignia.background as GradientDrawable).apply { setColor(r.colores.acento); setStroke(ctx.dp(1.5f), r.colores.fondo) }
        insignia.imageTintList = ColorStateList.valueOf(r.sobreAcento)
        (iniciales.background as GradientDrawable).setColor(r.tonal)
        iniciales.setTextColor(r.sobreTonal)
        (botonResponder.background as GradientDrawable).setColor(r.colores.acento)
        botonResponder.setTextColor(r.sobreAcento)
        (botonLeido.background as GradientDrawable).setColor(r.tonal)
        botonLeido.setTextColor(r.sobreTonal)
    }

    override fun aplicar(r: Recursos) {
        super.aplicar(r)
        botonResponder.typeface = r.tipoPrincipal
        botonLeido.typeface = r.tipoPrincipal
        pintar()
    }

    override fun tocar(x: Float, y: Float) {
        val m = mensaje ?: return
        acc.vibrar(false)
        when {
            abierto && botonResponder.visibility == View.VISIBLE && dentro(botonResponder, vista, x, y, ctx.dp(4f)) -> acc.responder(m)
            abierto && botonLeido.visibility == View.VISIBLE && dentro(botonLeido, vista, x, y, ctx.dp(4f)) -> acc.marcarLeido(m)
            // Cerrado y con acciones: se abre para mostrarlas. Sin acciones (o abierto, fuera de los botones): abre la app.
            !abierto && m.conAcciones -> acc.abrirMensaje()
            else -> { if (!acc.enviar(m.abrir)) acc.abrirApp(m.paquete); acc.cerrarTemporal() }
        }
    }

    override fun mantener() { mensaje?.let { acc.vibrar(true); acc.abrirApp(it.paquete); acc.cerrarTemporal() } }

    private companion object {
        fun boton(ctx: Context, t: String) = TextView(ctx).apply {
            text = t
            textSize = 14f
            gravity = Gravity.CENTER
            isSingleLine = true
            val h = ctx.dp(16f); setPadding(h, 0, h, 0)
            background = GradientDrawable().apply { cornerRadius = ctx.dp(20f).toFloat() }
        }

        fun inicialesDe(nombre: String): String {
            val partes = nombre.split(' ', '·').filter { it.isNotBlank() && it.first().isLetterOrDigit() }
            return when {
                partes.isEmpty() -> "?"
                partes.size == 1 -> partes[0].take(1).uppercase()
                else -> (partes[0].take(1) + partes[1].take(1)).uppercase()
            }
        }

        /** "ahora" si es de este minuto; si no, "hace N min" o la hora con el formato del teléfono. */
        fun horaDe(ctx: Context, cuando: Long): String {
            val seg = (System.currentTimeMillis() - cuando) / 1000
            return when {
                seg < 60 -> ctx.getString(R.string.mensaje_ahora)
                seg < 3600 -> ctx.resources.getQuantityString(R.plurals.mensaje_hace_min, (seg / 60).toInt(), (seg / 60).toInt())
                else -> android.text.format.DateFormat.getTimeFormat(ctx).format(java.util.Date(cuando))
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
        else reloj.fijo(if (l.entrante) ctx.getString(R.string.llamada_entrante) else "…")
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
        titulo.text = ctx.getString(if (c.cargando) R.string.cargando else R.string.bateria)
        porcentaje.text = ctx.getString(R.string.formato_porcentaje, c.porcentaje)
        barra.progreso = c.porcentaje / 100f
        barra.activa = c.cargando
    }

    override fun tocar(x: Float, y: Float) { acc.vibrar(false); acc.cerrarTemporal() }

    override fun visible(si: Boolean) { barra.enPantalla = si }
}

private const val ROJO_COLGAR = 0xFFE5484D.toInt()
