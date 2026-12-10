package com.geol.pixelcaps.isla.contenido

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import com.geol.pixelcaps.R
import com.geol.pixelcaps.config.Recursos
import com.geol.pixelcaps.estado.Actividad
import com.geol.pixelcaps.estado.Avisos
import com.geol.pixelcaps.estado.Camara
import com.geol.pixelcaps.estado.Grabacion
import com.geol.pixelcaps.estado.Llamada
import com.geol.pixelcaps.estado.Microfono
import com.geol.pixelcaps.estado.Musica
import com.geol.pixelcaps.estado.Navegacion
import com.geol.pixelcaps.estado.Tiempo
import com.geol.pixelcaps.isla.Disposicion
import com.geol.pixelcaps.isla.Forma
import com.geol.pixelcaps.isla.Geometria
import com.geol.pixelcaps.isla.rect
import com.geol.pixelcaps.isla.rectBurbuja

/**
 * Isla dividida (forma C): dos actividades a la vez.
 *  - Pastilla (a la izquierda, cubre la cámara): la principal, en versión mínima (ícono y tiempo o texto).
 *  - Burbuja (a la derecha, brota de la pastilla): la segunda, solo su ícono o carátula.
 * Cada parte responde a su propio toque (lo decide el presentador con [enBurbuja]).
 */
class IslaDividida(private val ctx: Context, private val geo: Geometria) : Contenido() {
    private val disp = geo.dividida()
    override val forma = Forma(disp.ancho, disp.alto)
    override fun disposicion(g: Geometria): Disposicion = disp

    /** Mínimo de una actividad: ícono (o carátula), punto, ondas y un texto o reloj. */
    private inner class Mini(lado: Int, conTexto: Boolean) {
        val icono = ImageView(ctx).apply { scaleType = ImageView.ScaleType.FIT_CENTER }
        val arte = imagenRedondeada(ctx, lado, lado * 0.22f)
        val punto = View(ctx).apply { background = GradientDrawable().apply { shape = GradientDrawable.OVAL } }
        val ondas = BarrasVivas(ctx, 4, simetricas = false)
        val reloj = if (conTexto) TextoTiempo(ctx, 14f, Avisos.BLANCO, alFinal = false) else null
        val texto = if (conTexto) texto(ctx, 14f, Avisos.BLANCO, grueso = true) else null
        val fila = fila(ctx).apply {
            gravity = Gravity.CENTER
            addView(icono, LinearLayout.LayoutParams(lado, lado))
            addView(arte, LinearLayout.LayoutParams(lado, lado))
            val p = (lado * 0.42f).toInt()
            addView(punto, LinearLayout.LayoutParams(p, p))
            if (!conTexto) addView(ondas, LinearLayout.LayoutParams((lado * 0.85f).toInt(), (lado * 0.65f).toInt()))
            reloj?.let { addView(it, LinearLayout.LayoutParams(-2, -2).apply { marginStart = ctx.dp(6f) }) }
            texto?.let { addView(it, LinearLayout.LayoutParams(-2, -2).apply { marginStart = ctx.dp(6f) }) }
        }

        fun mostrar(a: Actividad, r: Recursos?) {
            fun ver(v: View?, si: Boolean) { v?.visibility = if (si) View.VISIBLE else View.GONE }
            ver(icono, false); ver(arte, false); ver(punto, false); ver(ondas, false); ver(reloj, false); ver(texto, false)
            fun icono(res: Int, c: Int) { ver(icono, true); icono.setImageResource(res); icono.imageTintList = ColorStateList.valueOf(c) }
            fun reloj(base: Long, regresiva: Boolean, c: Int) {
                val t = reloj ?: return
                ver(t, true); t.cronometro(base, regresiva)
                r?.let { t.estilo(it.tipoPrincipal, it.ajustes.tamPrincipal - 2f, c) }
            }
            fun texto(s: String, c: Int) { val t = texto ?: return; ver(t, true); t.text = s; t.setTextColor(c) }
            when (a) {
                is Musica -> {
                    ver(arte, true)
                    if (a.arte != null) arte.setImageBitmap(a.arte) else arte.setImageResource(R.drawable.tb_music)
                }
                is Llamada -> { icono(R.drawable.tb_phone, Avisos.VERDE); if (a.inicio > 0L) reloj(a.inicio, false, Avisos.VERDE) }
                is Tiempo -> {
                    icono(R.drawable.tb_hourglass, Avisos.NARANJA)
                    if (a.corriendo) reloj(a.base, a.regresiva, Avisos.NARANJA) else texto(a.textoFijo, Avisos.NARANJA)
                }
                is Navegacion -> { icono(R.drawable.tb_navigation, Avisos.AZUL); texto(a.distancia, Avisos.BLANCO) }
                is Grabacion -> { ver(punto, true); (punto.background as GradientDrawable).setColor(Avisos.ROJO); reloj(a.inicio, false, Avisos.ROJO) }
                is Microfono -> icono(R.drawable.tb_microphone, Avisos.ROJO)
                Camara -> { ver(punto, true); (punto.background as GradientDrawable).setColor(Avisos.VERDE) }
                is com.geol.pixelcaps.estado.Mensajes -> {
                    icono(a.ultimo.app.icono, a.ultimo.app.color)
                    texto(if (a.lista.size > 99) "99+" else a.lista.size.toString(), Avisos.BLANCO)
                }
                else -> icono(R.drawable.tb_bell, Avisos.BLANCO)
            }
        }

        fun visible(si: Boolean) { reloj?.activo = si; ondas.enPantalla = si }
    }

    private val ladoPastilla = (geo.altoPildora * 0.52f).toInt()
    private val pastilla = Mini(ladoPastilla, conTexto = true)
    private val enBurbujaMini = Mini((geo.diametroBurbuja * 0.5f).toInt(), conTexto = false)

    override val vista: View = FrameLayout(ctx).apply {
        val borde = (geo.altoPildora * 0.3f).toInt()
        // Lo que queda a la izquierda de la cámara (la cámara está en la parte derecha de la pastilla).
        val ancho = (geo.centroX - geo.huecoCamara / 2f - disp.izq - borde).toInt()
        addView(pastilla.fila.apply { gravity = Gravity.CENTER_VERTICAL or Gravity.START },
            FrameLayout.LayoutParams(ancho, -1, Gravity.START).apply { marginStart = borde })
    }

    /** La burbuja es otra vista, colocada en el círculo de la derecha. */
    val burbuja: View = FrameLayout(ctx).apply {
        addView(enBurbujaMini.fila, FrameLayout.LayoutParams(-1, -1))
    }

    val rectBurbuja get() = geo.rectBurbuja(disp)
    val rectPastilla get() = geo.rect(disp)

    var principal: Actividad? = null; private set
    var segunda: Actividad? = null; private set

    fun mostrar(a: Actividad, b: Actividad) {
        principal = a; segunda = b
        pastilla.mostrar(a, recursos)
        enBurbujaMini.mostrar(b, recursos)
    }

    override fun visible(si: Boolean) { pastilla.visible(si); enBurbujaMini.visible(si) }
}
