package com.geol.pixelcaps.config

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.geol.pixelcaps.R

/**
 * Accesos de la isla expandida (toque en la isla en reposo, sin multimedia ni otra actividad).
 * Las barras van arriba (brillo y volumen); los botones abajo, en el orden que elige el usuario.
 */
enum class Acceso(@StringRes val nombre: Int, @StringRes val detalle: Int, @DrawableRes val icono: Int, val barra: Boolean) {
    BRILLO(R.string.acceso_brillo, R.string.acceso_brillo_det, R.drawable.tb_brightness_auto, barra = true),
    VOLUMEN(R.string.acceso_volumen, R.string.acceso_volumen_det, R.drawable.tb_volume, barra = true),
    WIFI(R.string.acceso_wifi, R.string.acceso_wifi_det, R.drawable.tb_wifi, barra = false),
    DATOS(R.string.acceso_datos, R.string.acceso_datos_det, R.drawable.tb_antenna_bars_5, barra = false),
    WALLET(R.string.acceso_wallet, R.string.acceso_wallet_det, R.drawable.tb_wallet, barra = false),
    LINTERNA(R.string.acceso_linterna, R.string.acceso_linterna_det, R.drawable.tb_linterna, barra = false),
    BLUETOOTH(R.string.acceso_bluetooth, R.string.acceso_bluetooth_det, R.drawable.tb_bluetooth, barra = false),
    UBICACION(R.string.acceso_ubicacion, R.string.acceso_ubicacion_det, R.drawable.tb_map_pin, barra = false),
    AVION(R.string.acceso_avion, R.string.acceso_avion_det, R.drawable.tb_plane, barra = false);

    companion object {
        val BARRAS = listOf(BRILLO, VOLUMEN)
        /** Los 4 de fábrica (los mismos de antes de la 2.1). */
        val BOTONES_POR_DEFECTO = listOf(WIFI, DATOS, WALLET, LINTERNA)
        /** Todos los botones posibles, en su orden de fábrica (los nuevos al final, apagados). */
        val BOTONES = entries.filter { !it.barra }
        /** Botones que caben en la isla. */
        const val MAX_BOTONES = 4
    }
}

/** Intensidad de la vibración en la isla expandida (escala de VibrationEffect.Composition). */
enum class VibracionAccesos(@StringRes val nombre: Int, val escala: Float) {
    SUAVE(R.string.vibracion_suave, 0.3f),
    MEDIA(R.string.vibracion_media, 0.6f),
    FUERTE(R.string.vibracion_fuerte, 0.9f),
}
