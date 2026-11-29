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
    /**
     * Colores efectivos de la isla: la paleta (fondo de pantalla o color favorito, en su versión
     * oscura porque la isla es negra) y, encima, lo que el usuario fijó a mano.
     */
    val colores: Colores = coloresIsla(ctx, ajustes)

    /** Botón relleno (pausa): el acento, con el ícono en su color "sobre". */
    val sobreAcento: Int = sobre(colores.acento)
    /** Botón tonal (siguiente, foto sin imagen): tono oscuro de la paleta y su texto. */
    val tonal: Int = Tonos.de(ctx, ajustes).s(30)
    val sobreTonal: Int = Tonos.de(ctx, ajustes).s(90)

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

        /** Negro o blanco (con un toque del color) según lo claro que sea el fondo. */
        fun sobre(fondo: Int): Int =
            if (androidx.core.graphics.ColorUtils.calculateLuminance(fondo) > 0.45) 0xFF1B1B1F.toInt() else 0xFFFFFFFF.toInt()

        /** La paleta para la isla (sobre negro): tonos claros para letras y acento, oscuros para íconos. */
        fun paletaIsla(ctx: Context, a: Ajustes): Colores {
            val t = Tonos.de(ctx, a)
            val base = Colores()
            val acento = t.p(80)
            return base.copy(
                texto = t.n(95),
                texto2 = t.s(80),
                acento = acento,
                pista = (acento and 0x00FFFFFF) or 0x52000000,
                iconos = Colores.ICONOS_POR_DEFECTO.mapValues { (_, ci) -> ci.copy(fondo = t.p(25), icono = t.p(85)) },
            )
        }

        /** Paleta + lo personalizado a mano (claves de [Clave]). Fondo y borde de la isla, siempre los elegidos. */
        fun coloresIsla(ctx: Context, a: Ajustes): Colores {
            val p = paletaIsla(ctx, a)
            val c = a.colores
            val m = a.personalizados
            return c.copy(
                texto = if (Clave.TEXTO in m) c.texto else p.texto,
                texto2 = if (Clave.TEXTO2 in m) c.texto2 else p.texto2,
                acento = if (Clave.ACENTO in m) c.acento else p.acento,
                pista = if (Clave.PISTA in m) c.pista else p.pista,
                iconos = com.geol.pixelcaps.estado.TipoEstado.entries.associateWith { tipo ->
                    val ci = c.icono(tipo); val pi = p.icono(tipo)
                    ColoresIcono(
                        fondo = if (Clave.iconoFondo(tipo) in m) ci.fondo else pi.fondo,
                        icono = if (Clave.iconoColor(tipo) in m) ci.icono else pi.icono,
                        marca = ci.marca,
                    )
                },
            )
        }

        /** Para detectar un cambio de fondo de pantalla: el acento de la paleta del sistema. */
        fun huellaDelFondo(ctx: Context): Int = ctx.getColor(android.R.color.system_accent1_200) xor ctx.getColor(android.R.color.system_neutral1_50)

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
