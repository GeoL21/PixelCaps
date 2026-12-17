package com.geol.pixelcaps.config

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.Drawable
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.createBitmap

/**
 * Ícono, nombre y color de las apps que el usuario agregó a la isla. El color es el dominante del
 * ícono (el más vivo), calculado una vez por app y guardado solo en memoria.
 */
object AppsExtra {
    private val colores = HashMap<String, Int>()

    fun icono(ctx: Context, paquete: String): Drawable? =
        runCatching { ctx.packageManager.getApplicationIcon(paquete) }.getOrNull()

    fun nombre(ctx: Context, paquete: String): String = runCatching {
        val pm = ctx.packageManager
        pm.getApplicationLabel(pm.getApplicationInfo(paquete, 0)).toString()
    }.getOrDefault(paquete)

    fun color(ctx: Context, paquete: String): Int = colores.getOrPut(paquete) {
        icono(ctx, paquete)?.let { dominante(it) } ?: AppIsla.OTRA.color
    }

    /** Color dominante: se agrupan los píxeles por tono, pesando más los saturados. */
    private fun dominante(d: Drawable): Int? {
        val lado = 48
        val b: Bitmap = createBitmap(lado, lado)
        val c = android.graphics.Canvas(b)
        d.setBounds(0, 0, lado, lado)
        d.draw(c)
        val peso = FloatArray(36)
        val suma = Array(36) { FloatArray(3) }
        val hsl = FloatArray(3)
        for (y in 0 until lado) for (x in 0 until lado) {
            val p = b.getPixel(x, y)
            if (Color.alpha(p) < 200) continue
            ColorUtils.colorToHSL(p, hsl)
            if (hsl[1] < 0.25f || hsl[2] < 0.15f || hsl[2] > 0.88f) continue
            val i = (hsl[0] / 10f).toInt().coerceIn(0, 35)
            val w = hsl[1]
            peso[i] += w
            suma[i][0] += Color.red(p) * w; suma[i][1] += Color.green(p) * w; suma[i][2] += Color.blue(p) * w
        }
        b.recycle()
        val mejor = peso.indices.maxByOrNull { peso[it] } ?: return null
        if (peso[mejor] < 3f) return null
        val w = peso[mejor]
        val col = Color.rgb((suma[mejor][0] / w).toInt(), (suma[mejor][1] / w).toInt(), (suma[mejor][2] / w).toInt())
        // Que se lea sobre el negro de la isla: luminosidad entre 0,45 y 0,62.
        ColorUtils.colorToHSL(col, hsl)
        hsl[2] = hsl[2].coerceIn(0.45f, 0.62f)
        return ColorUtils.HSLToColor(hsl)
    }
}
