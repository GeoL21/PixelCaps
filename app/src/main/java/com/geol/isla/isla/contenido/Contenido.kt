package com.geol.isla.isla.contenido

import android.app.PendingIntent
import android.view.View
import com.geol.isla.estado.Musica
import com.geol.isla.isla.Forma

/** Lo que los contenidos pueden pedir al servicio. */
interface Acciones {
    fun enviar(pi: PendingIntent?): Boolean
    fun abrirApp(paquete: String)
    fun pausarOReanudar(m: Musica)
    fun siguiente(m: Musica)
    fun abrirMusica(m: Musica)
    /** Muestra la tarjeta grande de música (y reinicia su tiempo). */
    fun expandirMusica()
    /** Cierra ya el mensaje o la carga que se está viendo. */
    fun cerrarTemporal()
    fun vibrar(largo: Boolean)
}

/** Un contenido de la isla: su vista (colocada una vez), su forma y cómo responde a toques. */
abstract class Contenido {
    abstract val vista: View
    abstract val forma: Forma
    /** Toque en (x, y) relativo a la forma. */
    open fun tocar(x: Float, y: Float) {}
    open fun mantener() {}
    /** Empieza (true) o deja (false) de verse: aquí se encienden y apagan los relojes y la onda. */
    open fun visible(si: Boolean) {}
}
