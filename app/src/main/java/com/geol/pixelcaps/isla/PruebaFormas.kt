package com.geol.pixelcaps.isla

import android.content.Context
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import com.geol.pixelcaps.R
import com.geol.pixelcaps.isla.contenido.columna
import com.geol.pixelcaps.isla.contenido.dp
import com.geol.pixelcaps.isla.contenido.fila
import com.geol.pixelcaps.isla.contenido.iconoCirculo
import com.geol.pixelcaps.isla.contenido.texto

/**
 * Estados falsos de la fase 1 para ver el motor de formas sin datos reales:
 * A reposo · B alargada · B elástica (silencio) · C dividida · D tarjeta.
 * Solo se crean la primera vez que se piden (desde el receptor de pruebas).
 */
class PruebaFormas(private val ctx: Context, private val vista: VistaIsla, private val geo: Geometria) {

    private var b: View? = null
    private var silencio: View? = null
    private var cPastilla: View? = null
    private var cBurbuja: View? = null
    private var d: View? = null

    private fun lados(izqIcono: Int, izqColor: Int, derTexto: String, derColor: Int): View {
        val lado = (geo.altoPildora * 0.62f).toInt()
        return FrameLayout(ctx).apply {
            val m = ((geo.altoPildora - lado) / 2f).toInt()
            addView(
                iconoCirculo(ctx, izqIcono, lado, 0x00000000, izqColor, 0.1f),
                FrameLayout.LayoutParams(lado, lado, Gravity.START or Gravity.CENTER_VERTICAL).apply { marginStart = m + ctx.dp(4f) },
            )
            addView(
                texto(ctx, 14f, derColor, true).apply { text = derTexto },
                FrameLayout.LayoutParams(-2, -2, Gravity.END or Gravity.CENTER_VERTICAL).apply { marginEnd = m + ctx.dp(6f) },
            )
        }
    }

    private fun preparar() {
        if (b != null) return
        val verde = 0xFF34C759.toInt(); val rojo = 0xFFFF453A.toInt(); val blanco = 0xFFFFFFFF.toInt()

        val dB = geo.larga(2.4f)
        b = lados(R.drawable.tb_bolt, verde, "80 %", verde).also { vista.registrar(it, geo.rect(dB)) }
        val dS = geo.larga(2.8f, elastico = true)
        silencio = lados(R.drawable.tb_bell, rojo, "Silencio", rojo).also { vista.registrar(it, geo.rect(dS)) }

        val dC = geo.dividida()
        cPastilla = lados(R.drawable.tb_hourglass, 0xFFFF9F0A.toInt(), "4:59", 0xFFFF9F0A.toInt())
            .also { vista.registrar(it, geo.rect(dC)) }
        val rb = geo.rectBurbuja(dC)
        cBurbuja = iconoCirculo(ctx, R.drawable.tb_music, rb.width().toInt(), 0x00000000, 0xFFFF2D55.toInt(), 0.24f)
            .also { vista.registrar(it, rb) }

        val dD = tarjeta()
        d = columna(ctx).apply {
            gravity = Gravity.CENTER
            setPadding(ctx.dp(20f), geo.despejeCamara.toInt(), ctx.dp(20f), ctx.dp(16f))
            addView(fila(ctx).apply {
                gravity = Gravity.CENTER
                addView(iconoCirculo(ctx, R.drawable.tb_phone, ctx.dp(44f), verde, blanco))
                addView(texto(ctx, 17f, blanco, true).apply { text = "  Forma D · tarjeta" })
            }, LinearLayout.LayoutParams(-1, -2))
            addView(texto(ctx, 13f, 0xFFB0B0B0.toInt(), false).apply {
                text = "Desliza hacia arriba para compactar"; gravity = Gravity.CENTER
                setPadding(0, ctx.dp(10f), 0, 0)
            }, LinearLayout.LayoutParams(-1, -2))
        }.also { vista.registrar(it, geo.rect(dD)) }
    }

    private fun tarjeta() = geo.tarjetaDe(geo.despejeCamara + ctx.dp(96f))

    /** Muestra una forma de prueba. Devuelve false si [cual] no es una prueba de formas. */
    fun mostrar(cual: String): Boolean {
        preparar()
        when (cual) {
            "forma_a" -> vista.ocultar()
            "rebote" -> { vista.ocultar(); vista.postDelayed({ vista.rebote() }, 400) }
            "forma_b" -> vista.mostrar(geo.larga(2.4f), b)
            "silencio" -> vista.mostrar(geo.larga(2.8f, elastico = true), silencio)
            "forma_c" -> vista.mostrar(geo.dividida(), listOfNotNull(cPastilla, cBurbuja))
            "forma_d" -> vista.mostrar(tarjeta(), d)
            else -> return false
        }
        return true
    }
}
