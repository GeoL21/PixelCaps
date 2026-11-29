package com.geol.pixelcaps.config

import android.content.Context
import android.graphics.Typeface
import android.util.Log
import com.geol.pixelcaps.isla.barras.EstiloBarra
import java.io.File

/**
 * Todo lo que la isla necesita para dibujar, ya preparado a partir de [Ajustes]: fuentes
 * (Typeface con el grosor aplicado), estilos de barra y colores. Se crea UNA vez por cada
 * cambio de configuración, nunca durante el dibujo ni una animación.
 */
class Recursos(ctx: Context, val ajustes: Ajustes) {
    /** Colores efectivos: los elegidos, con las letras del fondo de pantalla si así se pidió. */
    val colores: Colores = ajustes.colores.let { c ->
        val (t1, t2) = coloresDelFondo(ctx)
        c.copy(
            texto = if (ajustes.textoDelFondo) t1 else c.texto,
            texto2 = if (ajustes.texto2DelFondo) t2 else c.texto2,
        )
    }
    val tipoPrincipal: Typeface = fuente(ctx, ajustes, ajustes.grosorPrincipal)
    val tipoSecundario: Typeface = fuente(ctx, ajustes, ajustes.grosorSecundario)

    val barra = EstiloBarra(
        alturaOnda = ajustes.ondaAltura,
        largoOnda = ajustes.ondaLargo,
        velocidadOnda = ajustes.ondaVelocidad,
        colorActivo = colores.acento,
        colorInactivo = colores.pista,
        colorIndicador = colores.acento,
        colorPunto = colores.acento,
    )
    val barraMini = EstiloBarra.MINI.copy(
        alturaOnda = ajustes.ondaAltura * 0.5f,
        largoOnda = ajustes.ondaLargo * 0.6f,
        velocidadOnda = ajustes.ondaVelocidad * 0.6f,
        colorActivo = colores.acento,
        colorInactivo = colores.pista,
        colorIndicador = colores.acento,
        colorPunto = colores.acento,
    )

    companion object {
        private val cache = HashMap<String, Typeface>()

        /**
         * Tonos claros de la paleta que Android saca del fondo de pantalla (Material You), para
         * leerse bien sobre negro: principal casi blanco teñido, secundario un poco más tenue.
         */
        fun coloresDelFondo(ctx: Context): Pair<Int, Int> =
            ctx.getColor(android.R.color.system_accent1_50) to ctx.getColor(android.R.color.system_accent2_200)

        /** Typeface para la fuente y el grosor pedidos (las variables usan el eje 'wght'). */
        fun fuente(ctx: Context, a: Ajustes, grosor: Int): Typeface {
            val clave = "${a.fuente}|${a.fuentePropia}|$grosor"
            cache[clave]?.let { return it }
            val t: Typeface = try {
                when (a.fuente) {
                    Fuente.SISTEMA -> Typeface.create(Typeface.DEFAULT, grosor, false)
                    Fuente.PROPIA -> {
                        // Solo archivos dentro de la carpeta privada de la app (lo importado con el selector).
                        val dir = File(ctx.filesDir, "fuentes").canonicalPath
                        val f = a.fuentePropia?.let { File(it) }?.takeIf { it.canRead() && it.canonicalPath.startsWith(dir) }
                        if (f == null) Typeface.create(Typeface.DEFAULT, grosor, false)
                        else {
                            // Si la fuente importada no es variable, el eje se ignora y el grosor
                            // se simula con la versión "negrita" del sistema.
                            val base = Typeface.Builder(f).setFontVariationSettings("'wght' $grosor").build()
                            Typeface.create(base, grosor, false)
                        }
                    }
                    else -> Typeface.Builder(ctx.assets, a.fuente.archivo!!)
                        .setFontVariationSettings("'wght' $grosor")
                        .build()
                }
            } catch (e: Exception) {
                Log.w("PixelCaps", "No se pudo cargar la fuente ${a.fuente}", e)
                Typeface.create(Typeface.DEFAULT, grosor, false)
            }
            if (cache.size > 24) cache.clear()
            cache[clave] = t
            return t
        }
    }
}
