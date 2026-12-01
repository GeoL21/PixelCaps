package com.geol.pixelcaps.isla

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.geol.pixelcaps.config.Config
import com.geol.pixelcaps.config.Recursos
import com.geol.pixelcaps.estado.Actividad
import com.geol.pixelcaps.estado.Aviso
import com.geol.pixelcaps.estado.Avisos
import com.geol.pixelcaps.estado.TipoEstado
import com.geol.pixelcaps.isla.contenido.ContenidoAviso
import com.geol.pixelcaps.isla.contenido.ContenidoDesbloqueo
import com.geol.pixelcaps.estado.Carga
import com.geol.pixelcaps.estado.Llamada
import com.geol.pixelcaps.estado.Mensaje
import com.geol.pixelcaps.estado.Musica
import com.geol.pixelcaps.estado.Tiempo
import com.geol.pixelcaps.isla.contenido.Acciones
import com.geol.pixelcaps.isla.contenido.Contenido
import com.geol.pixelcaps.isla.contenido.ContenidoMensaje
import com.geol.pixelcaps.estado.Camara
import com.geol.pixelcaps.estado.Grabacion
import com.geol.pixelcaps.estado.Microfono
import com.geol.pixelcaps.estado.Navegacion
import com.geol.pixelcaps.isla.contenido.PildoraCamara
import com.geol.pixelcaps.isla.contenido.PildoraGrabacion
import com.geol.pixelcaps.isla.contenido.PildoraLlamada
import com.geol.pixelcaps.isla.contenido.PildoraMicrofono
import com.geol.pixelcaps.isla.contenido.PildoraMusica
import com.geol.pixelcaps.isla.contenido.PildoraNavegacion
import com.geol.pixelcaps.isla.contenido.PildoraTiempo
import com.geol.pixelcaps.isla.contenido.TarjetaControl
import com.geol.pixelcaps.isla.contenido.TarjetaMusica

/**
 * Traduce la actividad elegida por el árbitro a un contenido y una forma.
 * Si el contenido no cambia, solo actualiza sus datos (sin transición).
 */
class Presentador(private val ctx: Context, private val ventana: AnfitrionIsla, private val acc: Acciones) {

    private val vista = ventana.vista
    private val manejador = Handler(Looper.getMainLooper())

    private lateinit var tarjeta: TarjetaMusica
    private lateinit var pildoraMusica: PildoraMusica
    private lateinit var mensaje: ContenidoMensaje
    private lateinit var mensajeAbierto: ContenidoMensaje
    /** Clave del mensaje que el usuario abrió (para mostrar sus acciones). */
    private var claveAbierto: String? = null
    private lateinit var llamada: PildoraLlamada
    private lateinit var llamadaEntrante: PildoraLlamada
    private lateinit var tarjetaLlamada: TarjetaControl
    private lateinit var tiempo: PildoraTiempo
    private lateinit var navegacion: PildoraNavegacion
    private lateinit var grabacion: PildoraGrabacion
    private lateinit var tarjetaGrabacion: TarjetaControl
    private lateinit var microfono: PildoraMicrofono
    private lateinit var camara: PildoraCamara
    private lateinit var dividida: com.geol.pixelcaps.isla.contenido.IslaDividida
    /** Actividad en curso que el usuario expandió a tarjeta (llamada, grabación); null = compacta. */
    private var expandida: TipoEstado? = null
    private lateinit var aviso: ContenidoAviso
    private lateinit var avisoAncho: ContenidoAviso
    private lateinit var desbloqueo: ContenidoDesbloqueo
    private var todos: List<Contenido> = emptyList()

    private var actual: Contenido? = null
    private var ultima: Actividad? = null
    private var recursos: Recursos? = null

    private var musicaExpandida = false
    private var claveMusica: String? = null
    private var sonabaMusica = false
    private val colapsarMusica = Runnable { musicaExpandida = false; refrescar() }

    init {
        construir()
        vista.alCambiarVisible = { v, si -> todos.firstOrNull { it.vista === v }?.visible(si) }
        vista.alTocar = { x, y ->
            val c = actual
            if (c === dividida) enfocar(if (vista.enBurbuja(x)) dividida.segunda?.tipo else dividida.principal?.tipo)
            else c?.tocar(x, y)
        }
        vista.alMantener = {
            val c = actual
            if (c === dividida) {
                // Mantener en la isla dividida: la principal abre su tarjeta.
                when (val a = dividida.principal) {
                    is Musica -> { acc.vibrar(true); expandirMusica() }
                    is Llamada, is Grabacion -> { acc.vibrar(true); expandirActividad(a.tipo) }
                    else -> enfocar(a?.tipo)
                }
            } else c?.mantener()
        }
        vista.alDeslizarArriba = { if (prueba) { prueba = false; mostrar(ultima, forzar = true) } else compactar() }
        vista.alArrastrar = { x, y, fin -> actual?.arrastrar(x, y, fin) }
    }

    private var pruebas: PruebaFormas? = null
    private var prueba = false

    /** Fase 1: estados falsos para ver el motor de formas (solo desde el receptor de pruebas). */
    fun probarForma(cual: String): Boolean {
        val p = pruebas ?: PruebaFormas(ctx, vista, ventana.geo).also { pruebas = it }
        if (!p.mostrar(cual)) return false
        prueba = true
        actual = null
        return true
    }

    /** Crea los contenidos con la geometría actual y los coloca (una vez) en la isla. */
    private fun construir() {
        val geo = ventana.geo
        tarjeta = TarjetaMusica(ctx, geo, acc)
        pildoraMusica = PildoraMusica(ctx, geo, acc)
        mensaje = ContenidoMensaje(ctx, geo, acc, abierto = false)
        mensajeAbierto = ContenidoMensaje(ctx, geo, acc, abierto = true)
        llamada = PildoraLlamada(ctx, geo, acc, entrante = false)
        llamadaEntrante = PildoraLlamada(ctx, geo, acc, entrante = true)
        tarjetaLlamada = TarjetaControl(ctx, geo, acc, com.geol.pixelcaps.R.drawable.tb_phone, Avisos.VERDE, com.geol.pixelcaps.R.drawable.tb_phone_off)
        tiempo = PildoraTiempo(ctx, geo, acc)
        navegacion = PildoraNavegacion(ctx, geo, acc)
        grabacion = PildoraGrabacion(ctx, geo, acc)
        tarjetaGrabacion = TarjetaControl(ctx, geo, acc, com.geol.pixelcaps.R.drawable.tb_player_stop, Avisos.ROJO, com.geol.pixelcaps.R.drawable.tb_player_stop)
        microfono = PildoraMicrofono(ctx, geo, acc)
        camara = PildoraCamara(ctx, geo)
        dividida = com.geol.pixelcaps.isla.contenido.IslaDividida(ctx, geo)
        aviso = ContenidoAviso(ctx, geo, 2.4f, elastico = false)
        avisoAncho = ContenidoAviso(ctx, geo, 2.6f, elastico = true)
        desbloqueo = ContenidoDesbloqueo(ctx, geo)
        todos = listOf(
            tarjeta, pildoraMusica, mensaje, mensajeAbierto, llamada, llamadaEntrante, tarjetaLlamada, tiempo,
            navegacion, grabacion, tarjetaGrabacion, microfono, camara, aviso, avisoAncho, desbloqueo, dividida,
        )
        for (c in todos) vista.registrar(c.vista, geo.rect(c.disposicion(geo)))
        vista.registrar(dividida.burbuja, dividida.rectBurbuja)
        recursos?.let { r -> for (c in todos) c.aplicar(r) }
    }

    /**
     * Configuración nueva, ya preparada. Se aplica cuando la isla está quieta. Si cambió la
     * posición o el tamaño, se reconstruyen los contenidos (solo pasa al ajustar).
     */
    fun aplicar(r: Recursos, geometria: Geometria?) {
        vista.cuandoQuieta {
            recursos = r
            vista.resortes = r.ajustes.velocidad
            vista.colores(r.colores)
            if (geometria != null) {
                vista.quitarContenidos()
                actual = null
                pruebas = null
                ventana.reconfigurar(geometria)
                construir()
                mostrar(ultima)
            } else {
                // Ahora solo el que se ve; el resto, de a uno cuando el hilo esté libre entre
                // cuadros (así un cambio de ajustes no recarga un solo cuadro con todo).
                val visible = actual
                visible?.aplicar(r)
                porAplicar.clear()
                for (c in todos) if (c !== visible) porAplicar.add(c)
                if (!esperandoLibre) { esperandoLibre = true; Looper.myQueue().addIdleHandler(aplicarLibre) }
            }
        }
    }

    private val porAplicar = ArrayList<Contenido>()
    private var esperandoLibre = false
    private val aplicarLibre = android.os.MessageQueue.IdleHandler {
        val r = recursos
        if (r != null && porAplicar.isNotEmpty()) porAplicar.removeAt(porAplicar.size - 1).aplicar(r)
        esperandoLibre = porAplicar.isNotEmpty()
        esperandoLibre
    }

    private var suspendida = false

    /** Suspendida: no se dibuja nada; se guarda lo último para mostrarlo al volver. */
    fun suspender(si: Boolean) {
        if (si == suspendida) return
        suspendida = si
        if (si) {
            vista.ocultarYa()
            actual = null
        }
        mostrar(ultima)
    }

    /** Suspendida solo por pantalla completa u horizontal: las llamadas entrantes igual se ven. */
    var soloLlamadas = false
        set(v) { if (field != v) { field = v; mostrar(ultima) } }

    /** Segunda actividad fija (para la isla dividida). */
    private var segunda: Actividad? = null
    /** Parte de la isla dividida que el usuario tocó: se ve sola (alargada) un momento. */
    private var enfocada: TipoEstado? = null
    private val desenfocar = Runnable { enfocada = null; refrescar() }

    fun mostrar(a: Actividad?, b: Actividad? = segunda, forzar: Boolean = false) {
        ultima = a
        segunda = b
        prueba = false
        // Lo abierto vale solo para ese mensaje: con cualquier otra cosa vuelve a compacto.
        if (a !is Mensaje || a.clave != claveAbierto) claveAbierto = null
        if (suspendida) {
            // Viendo un video o en horizontal: solo una llamada entrante, como tarjeta flotante.
            val llamadaEntrante = (a as? Llamada)?.takeIf { it.entrante && soloLlamadas }
            val c = llamadaEntrante?.let { contenidoDe(it) }
            if (c === actual) return
            actual = c
            if (c == null) vista.ocultarYa() else {
                recursos?.let { r -> if (c.recursos !== r) c.aplicar(r) }
                vista.mostrar(c.disposicion(ventana.geo), c.vista)
            }
            return
        }

        // Música (vaya en la pastilla o en la burbuja): canción nueva o vuelve a sonar → tarjeta un momento.
        val m = (a as? Musica) ?: (b as? Musica)
        if (m != null) {
            if (m.clave != claveMusica || (m.sonando && !sonabaMusica)) expandir()
            claveMusica = m.clave
            sonabaMusica = m.sonando
            tarjeta.mostrar(m)
            pildoraMusica.mostrar(m)
        }
        if (enfocada != null && a?.tipo != enfocada && b?.tipo != enfocada) enfocada = null
        if (expandida != null && a?.tipo != expandida && b?.tipo != expandida) expandida = null
        if (m == null && musicaExpandida) {
            // Otro estado tapó la tarjeta: al volver, la música vuelve compacta.
            manejador.removeCallbacks(colapsarMusica)
            musicaExpandida = false
        }

        // ¿Qué actividad se ve sola? La principal, salvo que el usuario haya elegido la segunda.
        val vis = when {
            b == null -> a
            enfocada == b.tipo -> b
            musicaExpandida && b is Musica -> b
            expandida != null && expandida == b.tipo -> b
            else -> a
        }
        // Dos actividades fijas y ninguna expandida o elegida: isla dividida (forma C).
        val dividir = a != null && b != null && !a.tipo.temporal && enfocada == null && expandida == null &&
            !musicaExpandida && !(a is Llamada && a.entrante)

        val c: Contenido? = if (dividir) dividida.also { it.mostrar(a!!, b!!) } else contenidoDe(vis)

        if (c === actual && !forzar) {
            // Otro aviso del mismo tipo (por ejemplo, de silencio a vibración): un rebote.
            if (vis is Aviso || vis is Carga) vista.rebote()
            return
        }
        // Por si aún no le tocó en la cola de "hilo libre": se pone al día antes de mostrarse.
        val r = recursos
        if (c != null && r != null && c.recursos !== r) { porAplicar.remove(c); c.aplicar(r) }
        actual = c
        when {
            c == null -> vista.ocultar()
            c === dividida -> vista.mostrar(c.disposicion(ventana.geo), listOf(dividida.vista, dividida.burbuja))
            else -> vista.mostrar(c.disposicion(ventana.geo), c.vista)
        }
    }

    /** Contenido (y forma) para una actividad sola. */
    private fun contenidoDe(a: Actividad?): Contenido? = when (a) {
        null -> null
        is Musica -> if (musicaExpandida) tarjeta else pildoraMusica
        is Mensaje -> (if (a.clave == claveAbierto) mensajeAbierto else mensaje).also { it.mostrar(a) }
        is Llamada -> when {
            a.entrante -> llamadaEntrante.also { it.mostrar(a) }
            expandida == TipoEstado.LLAMADA -> tarjetaLlamada.also {
                it.mostrar(a.nombre.ifEmpty { ctx.getString(com.geol.pixelcaps.R.string.llamada_en_curso) }, a.inicio, a.colgar, a.abrir)
            }
            else -> llamada.also { it.mostrar(a) }
        }
        is Navegacion -> navegacion.also { it.mostrar(a) }
        is Grabacion -> if (expandida == TipoEstado.GRABACION) {
            tarjetaGrabacion.also { it.mostrar(ctx.getString(com.geol.pixelcaps.R.string.grabando), a.inicio, a.detener, a.abrir) }
        } else grabacion.also { it.mostrar(a) }
        is Microfono -> microfono
        Camara -> camara
        is Tiempo -> tiempo.also { it.mostrar(a) }
        is Carga -> aviso.also { it.mostrar(Avisos.carga(ctx, a.porcentaje)) }
        is Aviso -> when {
            a.tipo == TipoEstado.DESBLOQUEO -> desbloqueo
            a.elastico -> avisoAncho.also { it.mostrar(a) }
            else -> aviso.also { it.mostrar(a) }
        }
    }

    /** Toque en una parte de la isla dividida: esa actividad se ve sola y alargada unos segundos. */
    private fun enfocar(t: TipoEstado?) {
        t ?: return
        acc.vibrar(false)
        enfocada = t
        manejador.removeCallbacks(desenfocar)
        manejador.postDelayed(desenfocar, ENFOQUE_MS)
        refrescar()
    }

    /** Tarjeta de música expandida durante [com.geol.pixelcaps.config.Ajustes.musicaTarjetaMs]; tocarla reinicia el tiempo. */
    fun expandir() {
        musicaExpandida = true
        manejador.removeCallbacks(colapsarMusica)
        manejador.postDelayed(colapsarMusica, Config.actual.musicaTarjetaMs)
    }

    /** Abre el mensaje que se ve: la isla crece y muestra Responder / Marcar como leído. */
    fun abrirMensaje() {
        claveAbierto = (ultima as? Mensaje)?.clave ?: return
        refrescar()
    }

    /** Llamada o grabación en curso: tarjeta grande con sus controles (deslizar hacia arriba la compacta). */
    fun expandirActividad(t: TipoEstado) {
        if (ultima?.tipo != t && segunda?.tipo != t) return
        manejador.removeCallbacks(desenfocar)
        expandida = t
        refrescar()
    }

    /** Deslizar hacia arriba: todo vuelve a su forma compacta. */
    fun compactar() {
        var cambio = false
        if (expandida != null) { expandida = null; cambio = true }
        if (musicaExpandida) { manejador.removeCallbacks(colapsarMusica); musicaExpandida = false; cambio = true }
        if (claveAbierto != null) { claveAbierto = null; cambio = true }
        if (enfocada != null) { manejador.removeCallbacks(desenfocar); enfocada = null; cambio = true }
        if (cambio) { acc.vibrar(false); refrescar() }
    }

    /** Reinicia el tiempo de la tarjeta de música sin volver a mostrarla (arrastre de la barra). */
    fun mantenerMusica() {
        if (!musicaExpandida) return
        manejador.removeCallbacks(colapsarMusica)
        manejador.postDelayed(colapsarMusica, Config.actual.musicaTarjetaMs)
    }

    fun expandirMusica() {
        manejador.removeCallbacks(desenfocar)
        expandir()
        refrescar()
    }

    private fun refrescar() = mostrar(ultima, segunda)

    private companion object {
        /** Cuánto se ve sola la parte tocada de la isla dividida antes de volver a dividirse. */
        const val ENFOQUE_MS = 5000L
    }
}
