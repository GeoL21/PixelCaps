package com.geol.pixelcaps.isla.contenido

import com.geol.pixelcaps.isla.rect
import android.app.PendingIntent
import android.content.res.ColorStateList
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import com.geol.pixelcaps.config.Recursos
import com.geol.pixelcaps.estado.TipoEstado
import com.geol.pixelcaps.isla.barras.BarraOndulada
import com.geol.pixelcaps.estado.Musica
import com.geol.pixelcaps.isla.Forma

/** Lo que los contenidos pueden pedir al servicio. */
interface Acciones {
    fun enviar(pi: PendingIntent?): Boolean
    fun abrirApp(paquete: String)
    fun pausarOReanudar(m: Musica)
    fun siguiente(m: Musica)
    fun anterior(m: Musica)
    fun abrirMusica(m: Musica)
    /** Muestra la tarjeta grande de música (y reinicia su tiempo). */
    fun expandirMusica()
    /** Cierra ya el mensaje o la carga que se está viendo. */
    fun cerrarTemporal()
    fun vibrar(largo: Boolean)
    /** Muestra la tarjeta grande de una actividad en curso (llamada, grabación). */
    fun expandir(t: TipoEstado) {}
    /** Salta a [ms] dentro de la canción. */
    fun buscar(m: Musica, ms: Long) {}
    /** Vibración muy suave de recorrido (como los tics de un control deslizante). */
    fun tic() {}
    /** Control del sistema para los accesos de la isla expandida (null en la vista previa sin sistema). */
    val accesos: AccionesAccesos? get() = null
    /** Se pulsó detener en la grabación que empezó en [inicio]: se quita ya y no vuelve. */
    fun grabacionDetenida(inicio: Long) {}
    /** Abre la cortina de notificaciones (el gesto de bajarla empezó sobre la isla). */
    fun abrirCortina() {}
    /** Mantiene abierta la tarjeta de música sin redibujarla (mientras se arrastra la barra). */
    fun mantenerMusica() {}
    /** Envía [pi] con datos (la respuesta de un RemoteInput). */
    fun enviarCon(pi: PendingIntent, datos: android.content.Intent): Boolean = false
    /** Quita de la bandeja los mensajes de la conversación [clave] (null = todos). */
    fun quitarMensajes(clave: String?) {}
    /** ¿Está el teclado en pantalla? (escribir no cuenta como "tocar fuera" de la isla). */
    fun tecladoAbierto(): Boolean = false
}

/** Un contenido de la isla: su vista (colocada una vez), su forma y cómo responde a toques. */
abstract class Contenido {
    abstract val vista: View
    abstract val forma: Forma
    /** Destino de la isla para este contenido (por defecto, centrado sobre la cámara). */
    open fun disposicion(g: com.geol.pixelcaps.isla.Geometria): com.geol.pixelcaps.isla.Disposicion = g.centrada(forma)
    /**
     * Dónde se coloca la vista (una sola vez). Normalmente, la misma disposición; las islas que
     * crecen con su texto se colocan con su ancho máximo y la forma recorta lo que no se usa.
     */
    open fun registro(g: com.geol.pixelcaps.isla.Geometria): android.graphics.RectF = g.rect(disposicion(g))

    /** Papel de un texto: decide su fuente, tamaño y color según la configuración. */
    enum class Rol { PRINCIPAL, SECUNDARIO, ACENTO }

    private val textos = ArrayList<Triple<TextView, Rol, Float>>()
    private val iconos = ArrayList<Pair<ImageView, TipoEstado>>()
    private val barras = ArrayList<Pair<BarraOndulada, Boolean>>()
    private val relojes = ArrayList<TextoTiempo>()
    var recursos: Recursos? = null
        private set

    /** Registra un texto; [delta] se suma al tamaño configurado (en sp). */
    protected fun <T : TextView> T.rol(r: Rol, delta: Float = 0f): T = also { textos.add(Triple(it, r, delta)) }
    protected fun <T : ImageView> T.iconoDe(t: TipoEstado): T = also { iconos.add(it to t) }
    protected fun BarraOndulada.registrar(mini: Boolean = false): BarraOndulada = also { barras.add(it to mini) }
    protected fun TextoTiempo.registrar(): TextoTiempo = also { relojes.add(it) }

    /**
     * Aplica la configuración ya preparada. Solo se llama al cambiar los ajustes y nunca
     * durante una animación (lo garantiza [com.geol.pixelcaps.isla.Presentador]).
     */
    open fun aplicar(r: Recursos) {
        recursos = r
        val c = r.colores
        val a = r.ajustes
        for ((t, rol, delta) in textos) {
            when (rol) {
                Rol.PRINCIPAL -> { t.typeface = r.tipoPrincipal; t.textSize = a.tamPrincipal + delta; t.setTextColor(c.texto) }
                Rol.SECUNDARIO -> { t.typeface = r.tipoSecundario; t.textSize = a.tamSecundario + delta; t.setTextColor(c.texto2) }
                Rol.ACENTO -> { t.typeface = r.tipoPrincipal; t.textSize = a.tamPrincipal + delta; t.setTextColor(c.acento) }
            }
        }
        for ((v, tipo) in iconos) {
            val ci = c.icono(tipo)
            v.circulo(ci.fondo)
            v.imageTintList = ColorStateList.valueOf(ci.icono)
        }
        for ((b, mini) in barras) {
            b.estilo(if (mini) r.barraMini else r.barra)
            b.animada = a.ondaAnimada
        }
        for (t in relojes) t.estilo(r.tipoPrincipal, a.tamPrincipal - 1f, c.acento)
    }
    /** Toque en (x, y) relativo a la forma. */
    open fun tocar(x: Float, y: Float) {}
    open fun mantener() {}
    /** Mantener presionado en (x, y) relativo a la forma (por defecto, como [mantener]). */
    open fun mantenerEn(x: Float, y: Float) = mantener()
    /** Arrastre con el dedo (x, y relativos a la forma). Devuelve true si lo usó. */
    open fun arrastrar(x: Float, y: Float, fin: Boolean): Boolean = false
    /** Empieza (true) o deja (false) de verse: aquí se encienden y apagan los relojes y la onda. */
    open fun visible(si: Boolean) {}
}
