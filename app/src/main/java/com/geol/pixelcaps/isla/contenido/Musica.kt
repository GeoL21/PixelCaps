package com.geol.pixelcaps.isla.contenido

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import com.geol.pixelcaps.R
import com.geol.pixelcaps.config.Colores
import com.geol.pixelcaps.config.Recursos
import com.geol.pixelcaps.estado.TipoEstado
import com.geol.pixelcaps.estado.Musica
import com.geol.pixelcaps.isla.Forma
import com.geol.pixelcaps.isla.Geometria
import com.geol.pixelcaps.isla.barras.BarraOndulada
import com.geol.pixelcaps.isla.barras.EstiloBarra

/** Carátula de la canción, o el ícono de la app si no trae. Se resuelve por evento. */
private fun ImageView.portada(ctx: Context, m: Musica) {
    if (m.arte != null) setImageBitmap(m.arte)
    else setImageDrawable(runCatching { ctx.packageManager.getApplicationIcon(m.paquete) }.getOrNull())
}

/**
 * Tarjeta grande: carátula (o un cuadro tonal con una nota), título que se desplaza si es largo,
 * artista, anterior y siguiente (tonales) con la pausa en medio (rellena del color primario), y la barra ondulada
 * con el tiempo transcurrido y el total a los lados.
 */
class TarjetaMusica(private val ctx: Context, geo: Geometria, private val acc: Acciones) : Contenido() {
    override val forma: Forma = geo.tarjeta

    private val radioBoton = ctx.dp(14f).toFloat()
    private val arte = imagenRedondeada(ctx, ctx.dp(56f), ctx.dp(14f).toFloat())
    private val titulo = texto(ctx, 17f, Colores.ROSA, grueso = true).rol(Rol.PRINCIPAL, 1f).apply {
        // Si el título no cabe, se desplaza (solo mientras la tarjeta se ve: ver visible()).
        ellipsize = android.text.TextUtils.TruncateAt.MARQUEE
        marqueeRepeatLimit = 3
        isHorizontalFadingEdgeEnabled = true
        // Difuminado más ancho en los bordes: mientras se desplaza no se ve cortado de golpe.
        setFadingEdgeLength(ctx.dp(24f))
    }
    private val artista = texto(ctx, 14f, Colores.ROSA, grueso = false).rol(Rol.SECUNDARIO)
    private val pausa = ImageView(ctx).apply {
        setImageResource(R.drawable.tb_player_pause)
        background = GradientDrawable().apply { cornerRadius = radioBoton }
        val p = ctx.dp(11f); setPadding(p, p, p, p)
    }
    private val anterior = ImageView(ctx).apply {
        setImageResource(R.drawable.tb_player_skip_back)
        background = GradientDrawable().apply { shape = GradientDrawable.OVAL }
        val p = ctx.dp(11f); setPadding(p, p, p, p)
    }
    private val siguiente = ImageView(ctx).apply {
        setImageResource(R.drawable.tb_player_skip_forward)
        background = GradientDrawable().apply { shape = GradientDrawable.OVAL }
        val p = ctx.dp(11f); setPadding(p, p, p, p)
    }
    val barra = BarraOndulada(ctx).registrar()
    private val transcurrido = TiempoMusica(ctx, total = false)
    private val duracion = TiempoMusica(ctx, total = true)
    private var musica: Musica? = null
    private var sinArte = false

    override val vista: View = columna(ctx).apply {
        // Arriba, lo justo para no tapar la cámara; abajo, el mismo margen que a los lados.
        setPadding(ctx.dp(18f), geo.despejeCamara.toInt(), ctx.dp(18f), ctx.dp(14f))
        addView(fila(ctx).apply {
            addView(arte)
            addView(columna(ctx).apply {
                setPadding(ctx.dp(14f), 0, ctx.dp(8f), 0)
                addView(titulo)
                addView(artista, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ctx.dp(3f) })
            }, pesoUno())
            addView(anterior, LinearLayout.LayoutParams(ctx.dp(46f), ctx.dp(46f)).apply { marginEnd = ctx.dp(6f) })
            addView(pausa, LinearLayout.LayoutParams(ctx.dp(46f), ctx.dp(46f)))
            addView(siguiente, LinearLayout.LayoutParams(ctx.dp(46f), ctx.dp(46f)).apply { marginStart = ctx.dp(6f) })
        }, LinearLayout.LayoutParams(-1, -2))
        addView(fila(ctx).apply {
            addView(transcurrido, LinearLayout.LayoutParams(-2, -2))
            addView(barra, pesoUno().apply { marginStart = ctx.dp(8f); marginEnd = ctx.dp(8f) })
            addView(duracion, LinearLayout.LayoutParams(-2, -2))
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ctx.dp(10f) })
    }

    fun mostrar(m: Musica) {
        val antes = musica
        musica = m
        if (antes?.clave != m.clave) {
            titulo.text = m.titulo
            artista.text = m.artista
            sinArte = m.arte == null
            if (m.arte != null) {
                arte.setImageBitmap(m.arte); arte.imageTintList = null
                arte.scaleType = ImageView.ScaleType.CENTER_CROP; arte.setPadding(0, 0, 0, 0)
            } else {
                // Sin carátula: cuadro tonal con una nota musical (no el ícono de la app).
                arte.setImageResource(R.drawable.tb_music)
                arte.scaleType = ImageView.ScaleType.FIT_CENTER
                val p = ctx.dp(15f); arte.setPadding(p, p, p, p)
            }
            pintarArte()
        }
        pausa.setImageResource(if (m.sonando) R.drawable.tb_player_pause else R.drawable.tb_player_play)
        barra.proveedor = m
        barra.activa = m.sonando
        transcurrido.mostrar(m)
        duracion.mostrar(m)
    }

    private fun pintarArte() {
        val r = recursos ?: return
        if (sinArte) {
            (arte.background as? GradientDrawable)?.setColor(r.tonal)
            arte.imageTintList = ColorStateList.valueOf(r.sobreTonal)
        }
    }

    override fun aplicar(r: Recursos) {
        super.aplicar(r)
        // Pausa: relleno del color primario claro con el ícono en su color "sobre" (buen contraste).
        (pausa.background as GradientDrawable).setColor(r.colores.acento)
        pausa.imageTintList = ColorStateList.valueOf(r.sobreAcento)
        // Anterior y siguiente: tonales y redondos.
        for (b in listOf(anterior, siguiente)) {
            (b.background as GradientDrawable).setColor(r.tonal)
            b.imageTintList = ColorStateList.valueOf(r.sobreTonal)
        }
        transcurrido.estilo(r.tipoSecundario, r.colores.texto2)
        duracion.estilo(r.tipoSecundario, r.colores.texto2)
        pintarArte()
    }

    override fun tocar(x: Float, y: Float) {
        val m = musica ?: return
        acc.vibrar(false)
        when {
            dentro(siguiente, vista, x, y, ctx.dp(3f)) -> acc.siguiente(m)
            dentro(anterior, vista, x, y, ctx.dp(3f)) -> acc.anterior(m)
            else -> acc.pausarOReanudar(m)
        }
        acc.expandirMusica()
    }

    override fun mantener() { musica?.let { acc.vibrar(true); acc.abrirMusica(it) } }

    override fun visible(si: Boolean) {
        barra.enPantalla = si
        transcurrido.activo = si
        titulo.isSelected = si // el desplazamiento del título solo corre mientras se ve
    }
}

/** Píldora pequeña: carátula a la izquierda de la cámara y barra mini (quieta) a la derecha. */
class PildoraMusica(private val ctx: Context, geo: Geometria, private val acc: Acciones) : Contenido() {
    override val forma: Forma = geo.pildora

    private val arte = imagenRedondeada(ctx, ctx.dp(26f), ctx.dp(8f).toFloat())
    private val barra = BarraOndulada(ctx, EstiloBarra.MINI).registrar(mini = true)
    private var musica: Musica? = null

    override val vista: View = fila(ctx).apply {
        setPadding(ctx.dp(8f), 0, ctx.dp(14f), 0)
        addView(arte)
        addView(View(ctx), LinearLayout.LayoutParams(0, 1, 1f))
        val lado = ((forma.ancho - geo.huecoCamara) / 2f).toInt() - ctx.dp(18f)
        addView(barra, LinearLayout.LayoutParams(lado, ViewGroup.LayoutParams.WRAP_CONTENT))
    }

    fun mostrar(m: Musica) {
        if (musica?.clave != m.clave) arte.portada(ctx, m)
        musica = m
        // La onda mini nunca se anima (la isla no está expandida): solo refleja el estado.
        barra.fijarSinAnimar(m.sonando)
        barra.progreso = m.progreso()
    }

    override fun visible(si: Boolean) {
        if (si) musica?.let { barra.progreso = it.progreso() }
    }

    override fun tocar(x: Float, y: Float) { acc.vibrar(false); acc.expandirMusica() }

    override fun mantener() { musica?.let { acc.vibrar(true); acc.abrirMusica(it) } }
}

