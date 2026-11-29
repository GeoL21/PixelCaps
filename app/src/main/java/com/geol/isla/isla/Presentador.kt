package com.geol.isla.isla

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.geol.isla.config.Tiempos
import com.geol.isla.estado.Actividad
import com.geol.isla.estado.Carga
import com.geol.isla.estado.Llamada
import com.geol.isla.estado.Mensaje
import com.geol.isla.estado.Musica
import com.geol.isla.estado.Tiempo
import com.geol.isla.isla.contenido.Acciones
import com.geol.isla.isla.contenido.Contenido
import com.geol.isla.isla.contenido.ContenidoCarga
import com.geol.isla.isla.contenido.ContenidoMensaje
import com.geol.isla.isla.contenido.PildoraLlamada
import com.geol.isla.isla.contenido.PildoraMusica
import com.geol.isla.isla.contenido.PildoraTiempo
import com.geol.isla.isla.contenido.TarjetaMusica

/**
 * Traduce la actividad elegida por el árbitro a un contenido y una forma.
 * Si el contenido no cambia, solo actualiza sus datos (sin transición).
 */
class Presentador(ctx: Context, ventana: VentanaIsla, acc: Acciones) {

    private val vista = ventana.vista
    private val geo = ventana.geo
    private val manejador = Handler(Looper.getMainLooper())

    private val tarjeta = TarjetaMusica(ctx, geo, acc)
    private val pildoraMusica = PildoraMusica(ctx, geo, acc)
    private val mensaje = ContenidoMensaje(ctx, geo, acc)
    private val llamada = PildoraLlamada(ctx, geo, acc)
    private val tiempo = PildoraTiempo(ctx, geo, acc)
    private val carga = ContenidoCarga(ctx, geo, acc)
    private val todos = listOf<Contenido>(tarjeta, pildoraMusica, mensaje, llamada, tiempo, carga)

    private var actual: Contenido? = null
    private var ultima: Actividad? = null

    private var musicaExpandida = false
    private var claveMusica: String? = null
    private var sonabaMusica = false
    private val colapsarMusica = Runnable { musicaExpandida = false; refrescar() }

    init {
        for (c in todos) vista.registrar(c.vista, c.forma)
        vista.alCambiarVisible = { v, si -> todos.firstOrNull { it.vista === v }?.visible(si) }
        vista.alTocar = { x, y -> actual?.tocar(x, y) }
        vista.alMantener = { actual?.mantener() }
    }

    private var suspendida = false

    /** Suspendida: no se dibuja nada; se guarda lo último para mostrarlo al volver. */
    fun suspender(si: Boolean) {
        if (si == suspendida) return
        suspendida = si
        if (si) {
            vista.ocultarYa()
            actual = null
        } else {
            mostrar(ultima)
        }
    }

    fun mostrar(a: Actividad?) {
        ultima = a
        if (suspendida) return
        val c: Contenido? = when (a) {
            null -> {
                // Isla vacía: la música se fue. Si vuelve, se trata como nueva (tarjeta).
                claveMusica = null
                sonabaMusica = false
                null
            }
            is Musica -> {
                // Canción nueva o vuelve a sonar: tarjeta grande un momento.
                if (a.clave != claveMusica || (a.sonando && !sonabaMusica)) expandir()
                claveMusica = a.clave
                sonabaMusica = a.sonando
                tarjeta.mostrar(a)
                pildoraMusica.mostrar(a)
                if (musicaExpandida) tarjeta else pildoraMusica
            }
            is Mensaje -> mensaje.also { it.mostrar(a) }
            is Llamada -> llamada.also { it.mostrar(a) }
            is Tiempo -> tiempo.also { it.mostrar(a) }
            is Carga -> carga.also { it.mostrar(a) }
        }
        if (a !is Musica && musicaExpandida) {
            // Otro estado tapó la tarjeta: al volver, la música vuelve como píldora.
            manejador.removeCallbacks(colapsarMusica)
            musicaExpandida = false
        }
        if (c === actual) return
        actual = c
        if (c == null) vista.ocultar() else vista.mostrar(c.forma, c.vista)
    }

    /** Tarjeta de música expandida durante [Tiempos.musicaTarjetaMs]; tocarla reinicia el tiempo. */
    fun expandir() {
        musicaExpandida = true
        manejador.removeCallbacks(colapsarMusica)
        manejador.postDelayed(colapsarMusica, Tiempos.musicaTarjetaMs)
    }

    fun expandirMusica() {
        expandir()
        refrescar()
    }

    private fun refrescar() = mostrar(ultima)
}
