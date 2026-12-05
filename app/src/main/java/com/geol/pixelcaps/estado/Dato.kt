package com.geol.pixelcaps.estado

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.geol.pixelcaps.R

/**
 * Datos del carrusel de la isla (deslizar ← → sobre la cámara). El orden de esta lista es el de
 * fábrica. Se leen solo mientras el carrusel se ve: en reposo no se consulta nada.
 */
enum class Dato(@StringRes val nombre: Int, @DrawableRes val icono: Int) {
    ALARMA(R.string.dato_alarma, R.drawable.tb_alarm),
    EVENTO(R.string.dato_evento, R.drawable.tb_calendar_event),
    BATERIA(R.string.dato_bateria, R.drawable.tb_battery_3),
    PASOS(R.string.dato_pasos, R.drawable.tb_walk),
    DATOS_MOVILES(R.string.dato_datos_moviles, R.drawable.tb_arrows_down_up),
    PANTALLA(R.string.dato_pantalla, R.drawable.tb_device_mobile),
    BLUETOOTH(R.string.dato_bluetooth, R.drawable.tb_bluetooth),
    RED(R.string.dato_red, R.drawable.tb_wifi),
    ALMACENAMIENTO(R.string.dato_almacenamiento, R.drawable.tb_database);

    companion object {
        /** Los que no necesitan permisos nuevos. */
        val SIN_PERMISOS = listOf(ALARMA, BATERIA, BLUETOOTH, RED, ALMACENAMIENTO)
        /** Los que esta versión sabe leer. */
        val DISPONIBLES: Set<Dato> = entries.toSet()
        /** Encendidos de fábrica. */
        val POR_DEFECTO: Set<Dato> = setOf(ALARMA, EVENTO, BATERIA, PASOS, DATOS_MOVILES)
    }
}

/** Una línea de la vista expandida (por ejemplo, un dispositivo Bluetooth y su batería). */
class LineaDato(@param:DrawableRes val icono: Int, val nombre: String, val valor: String, val apagada: Boolean = false)

/**
 * Lo que se muestra de un dato. [color] 0 = el color de acento de la isla.
 * Compacto: ícono a la izquierda de la cámara y [corto] a la derecha.
 * Expandido: [titulo] grande, [detalle] debajo y, si hay, una barra ([progreso] 0..1) o [lineas].
 */
class ValorDato(
    val dato: Dato,
    @param:DrawableRes val icono: Int,
    val color: Int,
    val corto: String,
    val titulo: String,
    val detalle: String? = null,
    val progreso: Float = -1f,
    /** Batería 0..100 para el anillo de la vista compacta; -1 = sin anillo. */
    val nivel: Int = -1,
    val lineas: List<LineaDato> = emptyList(),
)
