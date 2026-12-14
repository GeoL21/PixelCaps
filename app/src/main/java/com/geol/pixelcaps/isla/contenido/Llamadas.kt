package com.geol.pixelcaps.isla.contenido

import androidx.core.view.isVisible
import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.geol.pixelcaps.R
import com.geol.pixelcaps.config.AppIsla
import com.geol.pixelcaps.config.Recursos
import com.geol.pixelcaps.estado.Llamada
import com.geol.pixelcaps.isla.BordesIsla
import com.geol.pixelcaps.isla.Disposicion
import com.geol.pixelcaps.isla.Forma
import com.geol.pixelcaps.isla.Geometria

/** Tipo de llamada que se lee después de "Llamada entrante ·". */
private fun tipoLlamada(ctx: Context, paquete: String): String = when {
    paquete in AppIsla.WHATSAPP.paquetes -> ctx.getString(R.string.app_whatsapp)
    paquete in AppIsla.TELEGRAM.paquetes -> ctx.getString(R.string.app_telegram)
    else -> ctx.getString(R.string.llamada_tipo_telefono)
}

/**
 * Tarjeta con un par de botones unidos (concéntricos) debajo de un encabezado (avatar, título y
 * subtítulo): la usan la llamada (entrante y en curso) y el aviso de notificación doble.
 */
abstract class TarjetaDosBotones(protected val ctx: Context, protected val geo: Geometria) : Contenido() {
    internal val avatar = Avatar(ctx)
    protected val titulo = textoMsj(ctx, 16f, ColMsj.BLANCO, 700)
    protected val subtitulo = textoMsj(ctx, 14f, ColMsj.TEXTO2, 500, lineas = 2).apply { setLineSpacing(0f, 1.15f) }
    private val altoArriba = altoEncabezado(ctx, avatar, titulo, subtitulo)
    private val disp = Disposicion(
        ctx.px(8f), geo.anchoPantalla - ctx.px(8f),
        geo.despejeCamara + altoArriba + ctx.px(11f + 36f + 14f),
    )
    override val forma = Forma(disp.ancho, disp.alto)
    override fun disposicion(g: Geometria): Disposicion = disp

    /** Línea del subtítulo: texto y, si hace falta, un reloj al lado. */
    protected val lineaSub = fila(ctx).apply { addView(subtitulo, LinearLayout.LayoutParams(-2, -2)) }
    protected val izq = boton(ctx, "", ColMsj.GRIS, ColMsj.BLANCO)
    protected val der = boton(ctx, "", ColMsj.GRIS, ColMsj.BLANCO)
    private val alto = ctx.px(36f)
    private val botones = parDeBotones(ctx, 36f, izq, der, ColMsj.GRIS, ColMsj.GRIS)

    override val vista: View = FrameLayout(ctx).apply {
        val m = ctx.dp(BordesIsla.MARGEN_INTERIOR_DP)
        setPadding(m, geo.despejeCamara.toInt(), m, ctx.dp(14f))
        addView(columna(ctx).apply {
            addView(fila(ctx).apply {
                gravity = Gravity.TOP
                addView(avatar.vista, LinearLayout.LayoutParams(avatar.medida, avatar.medida))
                addView(columna(ctx).apply {
                    setPadding(ctx.dp(12f), ctx.dp(1f), ctx.dp(8f), 0)
                    addView(titulo)
                    addView(lineaSub, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ctx.dp(3f) })
                }, pesoUno())
            }, LinearLayout.LayoutParams(-1, altoArriba))
            addView(botones, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ctx.dp(11f) })
        }, FrameLayout.LayoutParams(-1, -2))
    }

    /** Pinta los botones (cápsulas). Si solo hay uno, ocupa todo el ancho. */
    protected fun botones(textoIzq: String?, colorIzq: Int, tintaIzq: Int, textoDer: String?, colorDer: Int, tintaDer: Int) {
        val hayIzq = textoIzq != null; val hayDer = textoDer != null
        izq.visibility = if (hayIzq) View.VISIBLE else View.GONE
        der.visibility = if (hayDer) View.VISIBLE else View.GONE
        izq.text = textoIzq ?: ""; der.text = textoDer ?: ""
        izq.setTextColor(tintaIzq); der.setTextColor(tintaDer)
        izq.background = BordesIsla.capsula(colorIzq, alto)
        der.background = BordesIsla.capsula(colorDer, alto)
        (der.layoutParams as LinearLayout.LayoutParams).leftMargin = if (hayIzq) ctx.dp(BordesIsla.SEPARACION_DP) else 0
    }

    protected fun enIzq(x: Float, y: Float) = izq.isVisible && dentro(izq, vista, x, y, ctx.dp(4f))
    protected fun enDer(x: Float, y: Float) = der.isVisible && dentro(der, vista, x, y, ctx.dp(4f))

    /** Gris de los botones inactivos (blanco al 15 % con vidrio). */
    protected var gris = ColMsj.GRIS

    override fun aplicar(r: Recursos) {
        super.aplicar(r)
        gris = BordesIsla.inactivo(r, ColMsj.GRIS)
        titulo.typeface = Typeface.create(r.tipoPrincipal, 700, false)
        for (t in listOf<TextView>(subtitulo, izq, der)) t.typeface = Typeface.create(r.tipoPrincipal, 500, false)
    }
}

/**
 * Llamada en la isla expandida. Entrante: "Llamada entrante · tipo" con Rechazar (rojo) y Contestar
 * (verde); mientras suena no se encoge. En curso: "En llamada · m:ss" con Altavoz y Colgar (rojo).
 * Usa las acciones de la notificación original; si falta alguna, abre la pantalla de la llamada.
 */
class TarjetaLlamada(ctx: Context, geo: Geometria, private val acc: Acciones, private val alCompactar: () -> Unit) :
    TarjetaDosBotones(ctx, geo) {
    private val reloj = TextoTiempo(ctx, 14f, ColMsj.TEXTO2, alFinal = false)
    private var llamada: Llamada? = null
    private var altavozActivo = false

    init { lineaSub.addView(reloj, LinearLayout.LayoutParams(-2, -2)) }

    fun mostrar(l: Llamada) {
        val nueva = llamada?.clave != l.clave || llamada?.entrante != l.entrante
        llamada = l
        if (nueva) altavozActivo = false
        avatar.mostrar(l.nombre.ifEmpty { "?" }, l.foto, AppIsla.LLAMADAS)
        titulo.text = l.nombre.ifEmpty { ctx.getString(R.string.llamada_en_curso) }
        if (l.entrante) {
            subtitulo.text = ctx.getString(R.string.llamada_entrante_tipo, tipoLlamada(ctx, l.paquete))
            reloj.visibility = View.GONE
            botones(ctx.getString(R.string.llamada_rechazar), ColMsj.ROJO, ColMsj.BLANCO, ctx.getString(R.string.llamada_contestar), ColMsj.VERDE, ColMsj.BLANCO)
        } else {
            subtitulo.text = ctx.getString(R.string.llamada_en_llamada)
            reloj.visibility = View.VISIBLE
            if (l.inicio > 0L) reloj.cronometro(l.inicio, regresiva = false) else reloj.fijo("…")
            pintarAltavoz()
        }
    }

    private fun pintarAltavoz() = botones(
        ctx.getString(R.string.llamada_altavoz), if (altavozActivo) ColMsj.LILA else gris, if (altavozActivo) ColMsj.TINTA else ColMsj.BLANCO,
        ctx.getString(R.string.llamada_colgar), ColMsj.ROJO, ColMsj.BLANCO,
    )

    override fun aplicar(r: Recursos) {
        super.aplicar(r)
        reloj.estilo(Typeface.create(r.tipoPrincipal, 500, false), 14f, ColMsj.TEXTO2)
    }

    override fun tocar(x: Float, y: Float) {
        val l = llamada ?: return
        acc.vibrar(false)
        when {
            l.entrante && enIzq(x, y) -> acc.enviar(l.colgar ?: l.abrir)
            l.entrante && enDer(x, y) -> acc.enviar(l.aceptar ?: l.abrir)
            l.entrante -> acc.enviar(l.abrir)
            enIzq(x, y) -> {
                val a = l.altavoz
                if (a != null && acc.enviar(a)) { altavozActivo = !altavozActivo; pintarAltavoz() } else acc.enviar(l.abrir)
            }
            enDer(x, y) -> acc.enviar(l.colgar ?: l.abrir)
            // Toque fuera de los botones: abre la pantalla de la llamada (WhatsApp, Telegram o el teléfono).
            else -> { acc.enviar(l.abrir); alCompactar() }
        }
    }

    override fun visible(si: Boolean) { reloj.activo = si }
}

/** En llamada, compacta: ícono de teléfono verde a la izquierda y el cronómetro verde a la derecha. */
class PildoraEnLlamada(private val ctx: Context, geo: Geometria, private val acc: Acciones) : Contenido() {
    private val disp = geo.larga(2.4f)
    override val forma = Forma(disp.ancho, disp.alto)
    override fun disposicion(g: Geometria): Disposicion = disp
    private val icono = insignia(ctx, ctx.dp(24f)).apply { app(AppIsla.LLAMADAS) }
    private val reloj = TextoTiempo(ctx, 14f, ColMsj.VERDE_TIEMPO, alFinal = true)
    override val vista: View = FrameLayout(ctx).apply {
        val m = ((geo.altoPildora - ctx.px(24f)) / 2f).toInt()
        addView(icono, FrameLayout.LayoutParams(ctx.dp(24f), ctx.dp(24f), Gravity.START or Gravity.CENTER_VERTICAL).apply { marginStart = m })
        addView(reloj, FrameLayout.LayoutParams(-2, -2, Gravity.END or Gravity.CENTER_VERTICAL).apply { marginEnd = m + ctx.dp(4f) })
    }

    fun mostrar(l: Llamada) { if (l.inicio > 0L) reloj.cronometro(l.inicio, regresiva = false) else reloj.fijo("…") }

    override fun aplicar(r: Recursos) {
        super.aplicar(r)
        reloj.estilo(Typeface.create(r.tipoPrincipal, 700, false), 14f, ColMsj.VERDE_TIEMPO)
    }

    override fun tocar(x: Float, y: Float) { acc.vibrar(false); acc.expandir(com.geol.pixelcaps.estado.TipoEstado.LLAMADA) }
    override fun mantener() { acc.vibrar(true); acc.expandir(com.geol.pixelcaps.estado.TipoEstado.LLAMADA) }
    override fun visible(si: Boolean) { reloj.activo = si }
}

/**
 * Aviso de notificación doble: ícono rojo, "¿Ves la notificación doble?", qué app la muestra y los
 * botones "Arreglar" (lila) y "Ahora no".
 */
class TarjetaAvisoDoble(
    ctx: Context, geo: Geometria,
    private val alArreglar: (AppIsla) -> Unit,
    private val alAhoraNo: (AppIsla) -> Unit,
) : TarjetaDosBotones(ctx, geo) {
    private var app: AppIsla? = null

    init {
        avatar.mostrarIcono(R.drawable.tb_copy, ColMsj.ROJO)
        titulo.text = ctx.getString(R.string.doble_titulo)
        botones(ctx.getString(R.string.doble_arreglar), ColMsj.LILA, ColMsj.TINTA, ctx.getString(R.string.doble_ahora_no), gris, ColMsj.BLANCO)
    }

    fun mostrar(a: AppIsla) {
        app = a
        subtitulo.text = if (a == AppIsla.LLAMADAS) ctx.getString(R.string.doble_texto_llamadas)
        else ctx.getString(R.string.doble_texto_app, ctx.getString(a.nombre))
    }

    override fun tocar(x: Float, y: Float) {
        val a = app ?: return
        when {
            enIzq(x, y) -> alArreglar(a)
            enDer(x, y) -> alAhoraNo(a)
        }
    }
}
