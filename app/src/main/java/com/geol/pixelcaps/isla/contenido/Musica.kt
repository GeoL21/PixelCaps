package com.geol.pixelcaps.isla.contenido

import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import com.geol.pixelcaps.R
import com.geol.pixelcaps.config.Colores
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

/** Tarjeta grande: carátula, título, artista, pausa, siguiente y barra ondulada. */
class TarjetaMusica(private val ctx: Context, geo: Geometria, private val acc: Acciones) : Contenido() {
    override val forma: Forma = geo.tarjeta

    private val arte = imagenRedondeada(ctx, ctx.dp(56f), ctx.dp(14f).toFloat())
    private val titulo = texto(ctx, 17f, Colores.ROSA, grueso = true).rol(Rol.PRINCIPAL, 1f)
    private val artista = texto(ctx, 14f, Colores.ROSA, grueso = false).rol(Rol.SECUNDARIO)
    private val pausa = iconoCirculo(ctx, R.drawable.ic_pausa, ctx.dp(42f), Colores.VINO, Colores.ROSA).iconoDe(TipoEstado.MUSICA)
    private val siguiente = iconoCirculo(ctx, R.drawable.ic_siguiente, ctx.dp(42f), Colores.VINO, Colores.ROSA).iconoDe(TipoEstado.MUSICA)
    val barra = BarraOndulada(ctx).registrar()
    private var musica: Musica? = null

    override val vista: View = columna(ctx).apply {
        setPadding(ctx.dp(20f), geo.despejeCamara.toInt(), ctx.dp(20f), ctx.dp(12f))
        addView(fila(ctx).apply {
            addView(arte)
            addView(columna(ctx).apply {
                setPadding(ctx.dp(14f), 0, ctx.dp(8f), 0)
                addView(titulo)
                addView(artista, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ctx.dp(3f) })
            }, pesoUno())
            addView(pausa)
            addView(siguiente, LinearLayout.LayoutParams(ctx.dp(42f), ctx.dp(42f)).apply { marginStart = ctx.dp(8f) })
        }, LinearLayout.LayoutParams(-1, -2))
        addView(barra, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ctx.dp(14f) })
    }

    fun mostrar(m: Musica) {
        val antes = musica
        musica = m
        if (antes?.clave != m.clave) {
            titulo.text = m.titulo
            artista.text = m.artista
            arte.portada(ctx, m)
        }
        pausa.setImageResource(if (m.sonando) R.drawable.ic_pausa else R.drawable.ic_reproducir)
        barra.proveedor = m
        barra.activa = m.sonando
    }

    override fun tocar(x: Float, y: Float) {
        val m = musica ?: return
        acc.vibrar(false)
        if (dentro(siguiente, vista, x, y, ctx.dp(8f))) acc.siguiente(m) else acc.pausarOReanudar(m)
        acc.expandirMusica()
    }

    override fun mantener() { musica?.let { acc.vibrar(true); acc.abrirMusica(it) } }

    override fun visible(si: Boolean) { barra.enPantalla = si }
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

