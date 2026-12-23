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
import com.geol.pixelcaps.estado.Carga
import com.geol.pixelcaps.estado.Llamada
import com.geol.pixelcaps.estado.Musica
import com.geol.pixelcaps.estado.Tiempo
import com.geol.pixelcaps.isla.contenido.Acciones
import com.geol.pixelcaps.isla.contenido.Contenido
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
    private lateinit var llamadaEntrante: PildoraLlamada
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
    private var todos: List<Contenido> = emptyList()

    private var actual: Contenido? = null
    private var ultima: Actividad? = null
    private var recursos: Recursos? = null

    private var musicaExpandida = false
    private var claveMusica: String? = null
    private var sonabaMusica = false
    private val colapsarMusica = Runnable { musicaExpandida = false; refrescar() }

    // ---- Accesos de la isla expandida ----
    private lateinit var accesos: com.geol.pixelcaps.isla.contenido.ContenidoAccesos
    /**
     * Isla expandida con accesos. Mientras está abierta (y solo entonces) se vigilan los toques
     * fuera y los cambios del sistema (brillo, volumen): así no gasta nada el resto del tiempo.
     */
    private var accesosAbiertos = false

        set(v) {
            if (field == v) return
            field = v
            if (!v) accesosSobreAviso = false
            vigilar()
            acc.accesos?.escuchar(v)
        }
    /** Los accesos se abrieron manteniendo presionada la compacta con un aviso pendiente. */
    private var accesosSobreAviso = false
    private var vigilando = false

    /**
     * Toques fuera: con los accesos abiertos o con un mensaje abierto (en el cierre automático,
     * solo en el modo "Al tocar"; en el manual, solo mientras el mensaje se ve).
     */
    private fun vigilar() {
        val v = accesosAbiertos || (if (manual()) mensajeEnPantalla else mensajeAbierto && alTocar())
        if (v != vigilando) { vigilando = v; ventana.vigilarFuera(v) }
    }

    /** Modo "Al tocar": el mensaje avisa en compacto y se abre al tocar. */
    private fun alTocar() = com.geol.pixelcaps.config.Config.actual.modoExpansion == com.geol.pixelcaps.config.ModoExpansion.AL_TOCAR
    /** "Cerrar mensajes: Manual": el mensaje abierto se queda hasta la X, abrir el chat o un toque fuera. */
    private fun manual() = Config.actual.cierreMensajes == com.geol.pixelcaps.config.CierreMensajes.MANUAL
    /** La tarjeta del mensaje es lo que se ve ahora mismo. */
    private var mensajeEnPantalla = false
    /** Mensaje que muestra la tarjeta y desde cuándo (contra toques accidentales). */
    private var mensajeMostrado: com.geol.pixelcaps.estado.Mensaje? = null
    private var mensajeDesde = 0L
    /** El mensaje abierto se puede ver (no lo tapa una llamada ni la pantalla bloqueada). */
    private var mensajeVisible = false
    /** El usuario abrió el mensaje durante una llamada en curso, o con la pantalla bloqueada. */
    private var abiertoEnLlamada = false
    private var abiertoBloqueado = false
    /** Pantalla bloqueada: en el cierre manual, el mensaje que quedó abierto se ve compacto. */
    var bloqueada = false
        set(v) { if (field != v) { field = v; abiertoBloqueado = false; if (manual() && mensajeAbierto) refrescar() } }
    /** Llegó un mensaje y la animación de aviso aún no se reprodujo. */
    private var avisoNuevo = false

    /** PixelCaps está aplicando un acceso en un panel de Android (ver AutomataAjustes). */
    var aplicandoAcceso = false
        set(v) {
            field = v
            // Al terminar, el tiempo para contraerse vuelve a empezar (para elegir otro con calma).
            if (!v && accesosAbiertos) reiniciarContraer()
        }
    /** En la vista previa de Ajustes la isla expandida no se contrae sola. */
    var previa = false
    /**
     * "Tamaño de la isla": la isla real se queda en este estado mientras se ajusta (compacta,
     * accesos, notificacion o musica). Sus botones no hacen nada. null = isla normal.
     */
    private var previaTam: String? = null

    fun fijarPreviaTamano(estado: String?) {
        if (previaTam == estado) return
        previaTam = estado
        if (estado == null) { actual = null; mostrar(ultima, segunda, forzar = true) } else refrescar()
    }

    /** Muestra el estado de [previaTam] con datos de ejemplo (o la canción actual). */
    private fun mostrarPreviaTamano(e: String) {
        val r = recursos
        val ejemplo = com.geol.pixelcaps.estado.Mensajes(
            listOf(com.geol.pixelcaps.estado.Ejemplos.mensaje(ctx, com.geol.pixelcaps.config.AppIsla.WHATSAPP)), 1,
        )
        val c: Contenido = when (e) {
            "compacta" -> pildoraMensajes.also { it.mostrar(ejemplo) }
            "notificacion" -> tarjetaMensaje.also { it.mostrar(ejemplo) }
            "musica" -> tarjeta.also {
                it.mostrar((ultima as? Musica) ?: (segunda as? Musica) ?: com.geol.pixelcaps.estado.Ejemplos.musica(ctx))
            }
            else -> accesos.also { it.refrescar() }
        }
        vista.aviso.detener()
        if (c === actual) return
        if (r != null && c.recursos !== r) { porAplicar.remove(c); c.aplicar(r) }
        actual = c
        anchoMostrado = c.disposicion(ventana.geo).ancho
        vista.mostrar(c.disposicion(ventana.geo), c.vista)
    }
    /** La vista previa abre los accesos (pantalla de accesos); la del carrusel, no. */
    var previaAccesos = true

    // ---- Carrusel (deslizar ← → sobre la cámara o la isla) ----

    /** Actividades en curso de mayor a menor prioridad (las da el árbitro). */
    var actividades: () -> List<Actividad> = { listOfNotNull(ultima, segunda) }
    /** Datos encendidos, en el orden del usuario. */
    var datosCarrusel: () -> List<com.geol.pixelcaps.estado.Dato> = { (recursos?.ajustes ?: Config.actual).datosCarrusel.filter { com.geol.pixelcaps.config.PermisosDatos.listo(ctx, it) } }
    private val fuenteDatos = com.geol.pixelcaps.servicio.FuenteDatos(ctx) { if (pagina != null) refrescar() }
    private var paginas: List<Pagina> = emptyList()
    /** Página que se ve; null = fuera del carrusel (se ve lo de siempre). */
    private var pagina: Int? = null
    /** La página se ve expandida (tarjeta). */
    private var grande = false
    /** Lado de la próxima transición (0 = fundido normal). */
    private var lado = 0
    private var claveMostrada: String? = null
    private lateinit var datoA: com.geol.pixelcaps.isla.contenido.ContenidoAviso
    private lateinit var datoB: com.geol.pixelcaps.isla.contenido.ContenidoAviso
    private lateinit var grandeA: com.geol.pixelcaps.isla.contenido.ContenidoDatoGrande
    private lateinit var grandeB: com.geol.pixelcaps.isla.contenido.ContenidoDatoGrande
    private val salirCarrusel = Runnable { cerrarCarrusel() }
    /** El arrastre en curso lo usó un contenido (la barra de la música): no cuenta como deslizar. */
    private var arrastreUsado = false
    private val contraer = Runnable { cerrarAccesos() }

    // ---- Mensajes (modo "Todo en la isla") ----
    private lateinit var pildoraMensajes: com.geol.pixelcaps.isla.contenido.PildoraMensajes
    private lateinit var tarjetaMensaje: com.geol.pixelcaps.isla.contenido.TarjetaMensaje
    private lateinit var tarjetaRespuesta: com.geol.pixelcaps.isla.contenido.TarjetaRespuesta
    /** El último mensaje se ve expandido (al llegar ~4 s; al tocar la compacta ~5 s). */
    private var mensajeAbierto = false
    /** Último valor de [com.geol.pixelcaps.estado.Mensajes.nuevos] visto (para saber si llegó uno). */
    private var nuevosVistos = 0
    /** Mensaje que se está respondiendo (la isla no se encoge ni la tapa nada salvo una llamada). */
    private var respondiendo: com.geol.pixelcaps.estado.Mensaje? = null
    /** "Enviado a…" o "No se pudo enviar", un momento. */
    private var resultado: com.geol.pixelcaps.isla.contenido.Resultado? = null
    private val cerrarMensaje = Runnable {
        mensajeAbierto = false
        // Se encogió el mensaje que acaba de llegar: si su app sale doble, se ofrece arreglarlo.
        if (llegadaPendiente) { llegadaPendiente = false; mensajes()?.let { ofrecerDoble(it.ultimo.app) } }
        else if (alTocar() && mensajes() != null) { mensajeVisto(); return@Runnable }
        refrescar()
    }

    /** "Al tocar": el usuario ya vio el mensaje abierto: el contador vuelve a 0 y la isla a reposo. */
    private fun mensajeVisto() {
        manejador.removeCallbacks(cerrarMensaje)
        mensajeAbierto = false
        val app = mensajes()?.ultimo?.app
        acc.quitarMensajes(null)
        if (app != null) ofrecerDoble(app)
        refrescar()
    }
    /** Cierre manual, la X: quita solo la conversación que se ve; si quedan otras, sale la siguiente. */
    private fun cerrarConversacion(m: com.geol.pixelcaps.estado.Mensaje) {
        if (previa || android.os.SystemClock.uptimeMillis() - mensajeDesde < ESPERA_EQUIS_MS) return
        acc.vibrar(false)
        acc.quitarMensajes(m.clave)
        if (com.geol.pixelcaps.estado.Bandeja.vacia) sinMensajes(m.app)
    }

    /** Cierre manual, toque fuera: quita todos los mensajes. */
    private fun cerrarTodos() {
        val app = mensajes()?.ultimo?.app
        acc.quitarMensajes(null)
        sinMensajes(app)
    }

    /** Cierre manual: ya no queda ninguno (también si se veía dentro del carrusel). */
    private fun sinMensajes(app: com.geol.pixelcaps.config.AppIsla?) {
        mensajeAbierto = false; llegadaPendiente = false
        if (pagina != null) salirDelCarrusel()
        if (app != null) ofrecerDoble(app)
        refrescar()
    }

    /** El mensaje abierto es uno que acaba de llegar (no uno que el usuario abrió). */
    private var llegadaPendiente = false

    // ---- Llamadas (diseño nuevo) y aviso de notificación doble ----
    private lateinit var tarjetaLlamadaIsla: com.geol.pixelcaps.isla.contenido.TarjetaLlamada
    private lateinit var pildoraEnLlamada: com.geol.pixelcaps.isla.contenido.PildoraEnLlamada
    private lateinit var tarjetaDoble: com.geol.pixelcaps.isla.contenido.TarjetaAvisoDoble
    /** App cuyo aviso de notificación doble se está mostrando. */
    private var avisoDoble: com.geol.pixelcaps.config.AppIsla? = null
    private val cerrarAviso = Runnable { avisoDoble = null; refrescar() }
    private var huboLlamada = false
    private val cerrarResultado = Runnable { resultado = null; refrescar() }

    init {
        construir()
        vista.alCambiarVisible = { v, si -> todos.firstOrNull { it.vista === v }?.visible(si) }
        vista.alTocar = alTocar@{ x, y ->
            if (previaTam != null) return@alTocar
            val c = actual
            when {
                pagina != null -> tocarCarrusel(x, y)
                listaBluetooth -> { listaBluetooth = false; acc.vibrar(false); accesos.refrescar(); reiniciarContraer(); refrescar() } // vuelve a los accesos
                c == null -> abrirAccesos() // toque en la cámara con la isla en reposo
                c === dividida -> enfocar(if (vista.enBurbuja(x)) dividida.segunda?.tipo else dividida.principal?.tipo)
                else -> c.tocar(x, y)
            }
        }
        // Mientras PixelCaps toca un interruptor en un panel de Android llega un "toque fuera" que
        // no es del usuario: los accesos siguen abiertos para elegir otro.
        // Mientras se aplica un acceso, al tocar el interruptor en el panel llega un "toque fuera"
        // falso del sistema (dispositivo 0): ese se ignora. Un toque real del usuario cierra al
        // instante; el cambio termina de aplicarse detrás de la captura que tapa el panel.
        vista.alFuera = alFuera@{ d ->
            if (previaTam != null) return@alFuera
            if (accesosAbiertos) { if (!(aplicandoAcceso && d == 0)) cerrarAccesos() }
            else if (manual()) {
                // Escribir en el teclado también llega como "toque fuera": no cierra nada.
                if (mensajeEnPantalla && android.os.SystemClock.uptimeMillis() - mensajeDesde >= ESPERA_FUERA_MS && !acc.tecladoAbierto()) cerrarTodos()
            } else if (mensajeAbierto && alTocar() && respondiendo == null) mensajeVisto()
        }
        vista.alDeslizarAbajo = { if (previaTam == null) { cerrarAccesos(); acc.abrirCortina() } }
        vista.alMantener = alMantener@{ x, y ->
            if (previaTam != null) return@alMantener
            val c = actual
            if (pagina != null) tocarCarrusel(x, y)
            else if (c === dividida) {
                // Mantener en la isla dividida: la principal abre su tarjeta.
                when (val a = dividida.principal) {
                    is Musica -> { acc.vibrar(true); expandirMusica() }
                    is Llamada, is Grabacion -> { acc.vibrar(true); expandirActividad(a.tipo) }
                    else -> enfocar(a?.tipo)
                }
            } else if (c === pildoraMensajes && alTocar()) {
                // Mantener la compacta con aviso: los accesos (al cerrarlos vuelve la compacta).
                abrirAccesos(sobreAviso = true)
            } else c?.mantenerEn(x, y)
        }
        vista.alDeslizarArriba = alDeslizarArriba@{
            if (previaTam != null) return@alDeslizarArriba
            when {
                prueba -> { prueba = false; mostrar(ultima, forzar = true) }
                mensajeEnPantalla && manual() -> Unit // el mensaje solo se cierra con la X, al abrirlo o tocando fuera
                pagina != null -> arribaCarrusel()
                else -> compactar()
            }
        }
        vista.alArrastrar = alArrastrar@{ x, y, fin ->
            if (previaTam != null) return@alArrastrar
            if (actual?.arrastrar(x, y, fin) == true) {
                arrastreUsado = true
                if (pagina != null) reiniciarCarrusel()
            }
            if (fin) arrastreUsado = false
        }
        // El deslizar llega en pleno gesto: se ignora si este arrastre lo usa una barra (la de la música).
        vista.alDeslizarLado = { dx, fin, vx -> alLado(dx, fin, vx) }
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
        llamadaEntrante = PildoraLlamada(ctx, geo, acc, entrante = true)
        tiempo = PildoraTiempo(ctx, geo, acc)
        navegacion = PildoraNavegacion(ctx, geo, acc)
        grabacion = PildoraGrabacion(ctx, geo, acc)
        tarjetaGrabacion = TarjetaControl(ctx, geo, acc, com.geol.pixelcaps.R.drawable.tb_player_record, Avisos.ROJO, com.geol.pixelcaps.R.drawable.tb_player_stop) {
            ((ultima as? Grabacion) ?: (segunda as? Grabacion))?.let { acc.grabacionDetenida(it.inicio) }
        }
        microfono = PildoraMicrofono(ctx, geo, acc)
        camara = PildoraCamara(ctx, geo)
        dividida = com.geol.pixelcaps.isla.contenido.IslaDividida(ctx, geo)
        aviso = ContenidoAviso(ctx, geo, 2.4f, elastico = false)
        avisoAncho = ContenidoAviso(ctx, geo, 2.6f, elastico = true)
        accesos = com.geol.pixelcaps.isla.contenido.ContenidoAccesos(
            ctx, geo, acc, recursos?.ajustes ?: com.geol.pixelcaps.config.Config.actual,
            alInteractuar = { reiniciarContraer() }, alCerrar = { cerrarAccesos() },
            alVerBluetooth = { verBluetooth() },
        )
        accesosAbiertos = false
        datoA = com.geol.pixelcaps.isla.contenido.ContenidoAviso(ctx, geo, 2.4f, elastico = false, deslizarTexto = false)
        datoB = com.geol.pixelcaps.isla.contenido.ContenidoAviso(ctx, geo, 2.4f, elastico = false, deslizarTexto = false)
        grandeA = com.geol.pixelcaps.isla.contenido.ContenidoDatoGrande(ctx, geo)
        grandeB = com.geol.pixelcaps.isla.contenido.ContenidoDatoGrande(ctx, geo)
        pildoraMensajes = com.geol.pixelcaps.isla.contenido.PildoraMensajes(ctx, geo) { abrirMensaje() }
        tarjetaLlamadaIsla = com.geol.pixelcaps.isla.contenido.TarjetaLlamada(ctx, geo, acc) { compactar() }
        pildoraEnLlamada = com.geol.pixelcaps.isla.contenido.PildoraEnLlamada(ctx, geo, acc)
        tarjetaDoble = com.geol.pixelcaps.isla.contenido.TarjetaAvisoDoble(
            ctx, geo,
            alArreglar = { app -> acc.vibrar(false); cerrarAvisoDoble(); com.geol.pixelcaps.servicio.RevisionDoble.arreglar(ctx, app) },
            alAhoraNo = { app -> acc.vibrar(false); com.geol.pixelcaps.servicio.RevisionDoble.ahoraNo(ctx, app); cerrarAvisoDoble() },
        )
        tarjetaMensaje = com.geol.pixelcaps.isla.contenido.TarjetaMensaje(
            ctx, geo, alResponder = { iniciarRespuesta(it) }, alLeer = { marcarLeido() },
            alAbrirChat = { m ->
                resultado = null; manejador.removeCallbacks(cerrarResultado)
                manejador.removeCallbacks(cerrarMensaje); mensajeAbierto = false
                acc.vibrar(false); acc.enviar(m.abrir)
                if (manual()) {
                    // Solo esta conversación; si quedan otras, la compacta (no tapa el chat).
                    if (pagina != null) salirDelCarrusel()
                    avisoNuevo = false; llegadaPendiente = false
                    acc.quitarMensajes(m.clave)
                }
                // "Al tocar": abrir el chat cuenta como visto (contador a 0).
                else if (alTocar()) acc.quitarMensajes(null)
                refrescar()
            },
            alEquis = { cerrarConversacion(it) },
            alCerrar = { if (manual() && resultado == null) mensajes()?.let { cerrarConversacion(it.ultimo) } else if (alTocar() && resultado == null) mensajeVisto() else cerrarMensajeYa() },
        )
        tarjetaRespuesta = com.geol.pixelcaps.isla.contenido.TarjetaRespuesta(
            ctx, geo, alEnviar = { t, eleccion -> enviarRespuesta(t, eleccion) }, alCancelar = { cancelarRespuesta() },
        )
        pagina = null; grande = false; claveMostrada = null
        todos = listOf(
            tarjeta, pildoraMusica, llamadaEntrante, tiempo,
            navegacion, grabacion, tarjetaGrabacion, microfono, camara, aviso, avisoAncho, dividida, accesos,
            datoA, datoB, grandeA, grandeB, pildoraMensajes, tarjetaMensaje, tarjetaRespuesta,
            tarjetaLlamadaIsla, pildoraEnLlamada, tarjetaDoble,
        )
        for (c in todos) vista.registrar(c.vista, c.registro(geo))
        vista.registrar(dividida.burbuja, dividida.rectBurbuja)
        recursos?.let { r -> for (c in todos) c.aplicar(r) }
        // La cámara recibe el toque (accesos) y el deslizar de lado (carrusel) aunque la isla esté oculta.
        vista.zonaReposo = zonaReposo(geo)
        if (actual == null && !suspendida) vista.colocarZonaReposo()
        // Vista previa de Ajustes: la isla expandida queda abierta para ver los cambios en vivo.
        if (previa && previaAccesos && !accesos.vacio) { accesos.refrescar(); accesosAbiertos = true }
    }

    /**
     * Configuración nueva, ya preparada. Se aplica cuando la isla está quieta. Si cambió la
     * posición o el tamaño, se reconstruyen los contenidos (solo pasa al ajustar).
     */
    fun aplicar(r: Recursos, geometria: Geometria?) {
        if (!previa) aplicarInterruptores()
        vista.cuandoQuieta {
            recursos = r
            vista.colores(r.colores)
            vista.estiloVidrio(r.ajustes)
            if (geometria != null) {
                vista.quitarContenidos()
                actual = null
                pruebas = null
                ventana.reconfigurar(geometria)
                construir()
                mostrar(ultima)
            } else {
                // Accesos o carrusel encendidos o apagados: la zona de la cámara cambia ya.
                val z = zonaReposo(ventana.geo)
                if (z != vista.zonaReposo) { vista.zonaReposo = z; if (!suspendida) vista.recolocarToque() }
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

    /** Lo apagado se cierra, y el mensaje abierto toma el modo de cierre elegido. */
    private fun aplicarInterruptores() {
        if (!Config.actual.usarAccesos) cerrarAccesos()
        if (!Config.actual.usarCarrusel) cerrarCarrusel()
        val m = manual()
        if (m != eraManual) {
            eraManual = m
            manejador.removeCallbacks(cerrarMensaje)
            if (mensajeAbierto) { if (!m) manejador.postDelayed(cerrarMensaje, MENSAJE_TOQUE_MS); refrescar() }
        }
    }
    private var eraManual = manual()

    /** Zona de la cámara en reposo; sin accesos ni carrusel no hay (los toques pasan a la app). */
    private fun zonaReposo(geo: Geometria) =
        if (Config.actual.usarAccesos || Config.actual.usarCarrusel) zonaCamara(geo) else null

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
            if (respondiendo != null) terminarRespuesta()
            accesosAbiertos = false
            manejador.removeCallbacks(contraer)
            salirDelCarrusel()
            vista.ocultarYa()
            actual = null
        }
        mostrar(ultima)
        if (!si && actual == null) vista.colocarZonaReposo()
    }

    /** Suspendida solo por pantalla completa u horizontal: las llamadas entrantes igual se ven. */
    var soloLlamadas = false
        set(v) { if (field != v) { field = v; mostrar(ultima) } }

    /** Segunda actividad fija (para la isla dividida). */
    private var segunda: Actividad? = null
    /** Ancho con el que se mostró el contenido actual (para ajustarlo si cambia su texto). */
    private var anchoMostrado = 0f
    /** Parte de la isla dividida que el usuario tocó: se ve sola (alargada) un momento. */
    private var enfocada: TipoEstado? = null
    private val desenfocar = Runnable { enfocada = null; refrescar() }

    fun mostrar(a: Actividad?, b: Actividad? = segunda, forzar: Boolean = false) {
        ultima = a
        segunda = b
        prueba = false
        previaTam?.let { if (!suspendida) { mostrarPreviaTamano(it); return } }
        if (suspendida) {
            mensajeEnPantalla = false
            vigilar()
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
        // Mensajes: si llegó uno nuevo se abre (salvo en llamada o respondiendo, que no se tapan).
        val msj = (a as? com.geol.pixelcaps.estado.Mensajes) ?: (b as? com.geol.pixelcaps.estado.Mensajes)
        if (a is Llamada && respondiendo != null) terminarRespuesta()
        // Terminó una llamada (rechazada o colgada): si el teléfono mostró su ventana, se ofrece arreglarlo.
        val hayLlamada = a is Llamada || b is Llamada
        huboLlamada = hayLlamada
        var llegoNuevo = false
        if (msj == null && manual() && !com.geol.pixelcaps.estado.Bandeja.vacia) {
            // Un aviso breve u otras actividades lo tapan un momento: el mensaje abierto vuelve después.
        } else if (msj == null) {
            if (mensajeAbierto) { manejador.removeCallbacks(cerrarMensaje); mensajeAbierto = false }
            nuevosVistos = 0
            avisoNuevo = false
        } else if (msj.nuevos != nuevosVistos) {
            val llego = msj.nuevos > nuevosVistos
            nuevosVistos = msj.nuevos
            if (llego && respondiendo == null && resultado == null && a !is Llamada) {
                // Otra notificación tapa el aviso de doble: volverá a salir la próxima vez.
                if (avisoDoble != null) { manejador.removeCallbacks(cerrarAviso); avisoDoble = null }
                llegoNuevo = true
                if (manual() && mensajeAbierto) {
                    // Ya hay uno abierto: se ve el nuevo en su lugar, con "+N más".
                } else if (alTocar()) {
                    // Avisa en compacto: cada mensaje nuevo vuelve a reproducir la animación.
                    avisoNuevo = true
                } else {
                    mensajeAbierto = true
                    llegadaPendiente = true
                    abiertoBloqueado = false
                    manejador.removeCallbacks(cerrarMensaje)
                    if (!manual()) manejador.postDelayed(cerrarMensaje, MENSAJE_LLEGA_MS)
                }
                if (pagina != null) salirDelCarrusel()
            }
        }
        // Llegó una actividad: la isla expandida con accesos se cierra.
        // (Salvo los abiertos desde la compacta con aviso: esos siguen hasta que llegue otro mensaje.)
        if ((a != null || b != null) && !(accesosSobreAviso && accesosAbiertos && !llegoNuevo)) {
            accesosAbiertos = false; manejador.removeCallbacks(contraer)
        }
        if (enfocada != null && a?.tipo != enfocada && b?.tipo != enfocada) enfocada = null
        if (expandida != null && a?.tipo != expandida && b?.tipo != expandida) expandida = null
        if (m == null && musicaExpandida) {
            // Otro estado tapó la tarjeta: al volver, la música vuelve compacta.
            manejador.removeCallbacks(colapsarMusica)
            musicaExpandida = false
        }

        if (a !is Llamada || a.entrante) abiertoEnLlamada = false
        // Una llamada siempre tapa el mensaje abierto (salvo que se abra a propósito durante la llamada).
        mensajeVisible = mensajeAbierto && (a !is Llamada || abiertoEnLlamada) && !(manual() && bloqueada && !abiertoBloqueado)

        // ¿Qué actividad se ve sola? La principal, salvo que el usuario haya elegido la segunda.
        val vis = when {
            b == null -> a
            manual() && mensajeVisible && msj != null -> msj
            enfocada == b.tipo -> b
            musicaExpandida && b is Musica -> b
            mensajeVisible && b is com.geol.pixelcaps.estado.Mensajes -> b
            expandida != null && expandida == b.tipo -> b
            else -> a
        }
        // Dos actividades fijas y ninguna expandida o elegida: isla dividida (forma C).
        val dividir = a != null && b != null && !a.tipo.temporal && enfocada == null && expandida == null &&
            !musicaExpandida && !mensajeVisible && !(a is Llamada && a.entrante)

        // Un aviso breve (mensaje, carga…) interrumpe el carrusel.
        if (pagina != null && a?.tipo?.temporal == true) salirDelCarrusel()
        val enCarrusel = if (pagina != null && !accesosAbiertos) contenidoCarrusel() else null
        if (!accesosAbiertos) listaBluetooth = false
        // Respondiendo o mostrando el resultado: solo una llamada lo tapa.
        val enMensaje: Contenido? = when {
            a is Llamada -> null
            respondiendo != null -> tarjetaRespuesta
            resultado != null -> tarjetaMensaje.also { it.mostrar(resultado!!) }
            avisoDoble != null -> tarjetaDoble.also { it.mostrar(avisoDoble!!) }
            else -> null
        }
        val c: Contenido? = when {
            enMensaje != null -> enMensaje
            enCarrusel != null -> enCarrusel
            accesosAbiertos && listaBluetooth -> (if (actual === grandeB) grandeB else grandeA).also { it.mostrar(fuenteDatos.listaBluetooth()) }
            accesosAbiertos -> accesos
            dividir -> dividida.also { it.mostrar(a!!, b!!) }
            else -> contenidoDe(vis)
        }
        actualizarAviso(c)
        mensajeEnPantalla = c === tarjetaMensaje && resultado == null
        if (!mensajeEnPantalla) mensajeMostrado = null
        else if (msj != null && msj.ultimo !== mensajeMostrado) { mensajeMostrado = msj.ultimo; mensajeDesde = android.os.SystemClock.uptimeMillis() }
        vigilar()
        val ladoAhora = lado
        lado = 0

        if (c === actual && !forzar) {
            // Mismo contenido con otro texto: si necesita otro ancho, la isla se ajusta con resorte;
            // si no (por ejemplo, otro aviso del mismo tipo), un rebote.
            val d = c?.disposicion(ventana.geo)
            if (c != null && d != null && kotlin.math.abs(d.ancho - anchoMostrado) > 0.5f && c !== dividida && !accesosAbiertos) {
                anchoMostrado = d.ancho
                vista.mostrar(d, c.vista)
            } else if (vis is Aviso || vis is Carga) vista.rebote()
            return
        }
        // Por si aún no le tocó en la cola de "hilo libre": se pone al día antes de mostrarse.
        val r = recursos
        if (c != null && r != null && c.recursos !== r) { porAplicar.remove(c); c.aplicar(r) }
        actual = c
        anchoMostrado = c?.disposicion(ventana.geo)?.ancho ?: 0f
        when {
            c == null -> vista.ocultar()
            c === dividida -> vista.mostrar(c.disposicion(ventana.geo), listOf(dividida.vista, dividida.burbuja), ladoAhora)
            else -> vista.mostrar(c.disposicion(ventana.geo), c.vista, ladoAhora)
        }
    }

    // ---- Carrusel ----

    private fun construirPaginas(): List<Pagina> =
        actividades().filter { !it.tipo.temporal }.map { Pagina.Act(it) } + datosCarrusel().map { Pagina.Dat(it) }

    /** ¿Se ve ahora una tarjeta grande fuera del carrusel (música, llamada, grabación)? */
    private fun expandidaAhora(): Boolean = musicaExpandida || expandida != null

    /** Este gesto ya cambió de página desde el reposo (lo que queda del gesto no arrastra). */
    private var ladoCambiado = false
    private val dpx = ctx.resources.displayMetrics.density

    /** ¿Hay una página hacia [dir]? Dentro del carrusel no da la vuelta: en los extremos, efecto liga. */
    private fun puedeIr(dir: Int): Boolean {
        val n = construirPaginas().size
        if (n == 0) return false
        val p = pagina ?: return true
        return p + dir in 0 until n
    }

    /**
     * Deslizar de lado, 1:1 con el dedo. Con la isla en reposo cambia en cuanto se reconoce el
     * gesto; con algo a la vista, el contenido sigue al dedo y al soltar decide la distancia más
     * la inercia (r = 0,998): cambia de página o vuelve con .snappy y la velocidad del dedo.
     */
    private fun alLado(dx: Float, fin: Boolean, vx: Float) {
        if (!Config.actual.usarCarrusel || arrastreUsado || previaTam != null || suspendida || accesosAbiertos || prueba) {
            if (fin) { ladoCambiado = false; vista.soltarLado(vx) }
            return
        }
        if (ladoCambiado) { if (fin) ladoCambiado = false; return }
        val total = dx + com.geol.pixelcaps.movimiento.Movimiento.proyeccion(vx)
        if (vista.visibility != android.view.View.VISIBLE || actual == null) {
            val d = if (fin) total else dx
            if (kotlin.math.abs(d) > UMBRAL_LADO_REPOSO_DP * dpx) {
                if (!fin) ladoCambiado = true
                deslizar(if (d < 0) 1 else -1)
            }
            return
        }
        val dirDedo = if (dx < 0) 1 else -1
        if (!fin) {
            vista.arrastrarLado(if (puedeIr(dirDedo)) dx else com.geol.pixelcaps.movimiento.Movimiento.liga(dx, vista.ancho))
            return
        }
        val dir = if (total < 0) 1 else -1
        if (kotlin.math.abs(total) > vista.ancho * FRACCION_CAMBIO && puedeIr(dir)) {
            vista.velocidadLado = vx.coerceIn(-VEL_MAX_LADO, VEL_MAX_LADO)
            deslizar(dir)
        } else vista.soltarLado(vx)
    }

    /** Deslizar de lado: entra al carrusel o pasa a la página siguiente o anterior. */
    fun deslizar(dir: Int) {
        if (!Config.actual.usarCarrusel || suspendida || accesosAbiertos || prueba) return
        val nuevas = construirPaginas()
        if (nuevas.isEmpty()) return
        // Vibración suave en cada deslizamiento (con la intensidad elegida): el gesto se tomó.
        acc.accesos?.vibrar(com.geol.pixelcaps.isla.contenido.Vibra.DESLIZAR) ?: acc.vibrar(false)
        val p = pagina
        val destino: Int
        if (p == null) {
            val conActividad = nuevas.first() is Pagina.Act
            if (expandidaAhora() && conActividad) {
                // Isla expandida: cambia de elemento sin cerrarse.
                val visible = (if (musicaExpandida) TipoEstado.MUSICA else expandida) ?: ultima?.tipo
                val i = nuevas.indexOfFirst { it is Pagina.Act && it.a.tipo == visible }.coerceAtLeast(0)
                destino = Math.floorMod(i + dir, nuevas.size)
                grande = true
            } else {
                // Desde el reposo, el primer gesto siempre muestra el n.º 1 de los datos
                // (con una actividad, el elemento que sigue a la que se ve).
                destino = if (conActividad && nuevas.size > 1) 1 else 0
                grande = false
            }
            manejador.removeCallbacks(colapsarMusica); musicaExpandida = false
            manejador.removeCallbacks(desenfocar); enfocada = null
            expandida = null
            fuenteDatos.preparar(datosCarrusel())
        } else {
            destino = (p + dir).coerceIn(0, nuevas.size - 1)
        }
        paginas = nuevas
        vista.puntos(nuevas.size, destino, Carrusel.PUNTOS_MS)
        reiniciarCarrusel()
        if (destino == p) return
        pagina = destino
        lado = dir
        refrescar()
    }

    /** Contenido de la página actual del carrusel (null = no hay nada que mostrar y se sale). */
    private fun contenidoCarrusel(): Contenido? {
        val nuevas = construirPaginas()
        if (nuevas.isEmpty()) { salirDelCarrusel(); return null }
        // Si cambió la lista (terminó una actividad), se sigue en la misma página si existe.
        val antes = paginas.getOrNull(pagina ?: 0)?.clave
        paginas = nuevas
        val i = nuevas.indexOfFirst { it.clave == antes }.takeIf { it >= 0 } ?: (pagina ?: 0).coerceIn(0, nuevas.size - 1)
        pagina = i
        val pg = nuevas[i]
        val clave = pg.clave + if (grande) "|g" else "|c"
        val misma = clave == claveMostrada
        claveMostrada = clave
        return when (pg) {
            is Pagina.Act -> contenidoActividad(pg.a, grande)
            is Pagina.Dat -> {
                val v = fuenteDatos.leer(pg.d)
                if (grande) {
                    // Dos vistas que se turnan: así la anterior puede salir de lado mientras entra la nueva.
                    val g = if (misma && (actual === grandeA || actual === grandeB)) actual as com.geol.pixelcaps.isla.contenido.ContenidoDatoGrande
                    else if (actual === grandeA) grandeB else grandeA
                    g.also { it.mostrar(v) }
                } else {
                    val d = if (misma && (actual === datoA || actual === datoB)) actual as com.geol.pixelcaps.isla.contenido.ContenidoAviso
                    else if (actual === datoA) datoB else datoA
                    d.also { it.mostrarDato(v) }
                }
            }
        }
    }

    /**
     * Vista previa de Ajustes: muestra el dato [i] de los encendidos, como en el carrusel (sin
     * gestos ni tiempo de espera). La pantalla de Ajustes lo va avanzando sola.
     */
    fun previaCarrusel(i: Int) {
        val nuevas = datosCarrusel().map { Pagina.Dat(it) }
        if (nuevas.isEmpty()) { if (pagina != null) cerrarCarrusel(); return }
        if (pagina == null) fuenteDatos.preparar(datosCarrusel())
        lado = if (pagina == null) 0 else 1
        paginas = nuevas
        val destino = Math.floorMod(i, nuevas.size)
        pagina = destino; grande = false
        vista.puntos(nuevas.size, destino, Carrusel.PUNTOS_MS)
        refrescar()
    }

    /** Una actividad dentro del carrusel: compacta o expandida (si tiene tarjeta). */
    private fun contenidoActividad(a: Actividad, grande: Boolean): Contenido? = when {
        a is Musica -> if (grande) tarjeta else pildoraMusica
        a is Llamada && !a.entrante && grande -> tarjetaLlamadaIsla.also { it.mostrar(a) }
        a is Llamada -> contenidoDe(a)
        a is Grabacion && grande -> tarjetaGrabacion.also { it.mostrar(ctx.getString(com.geol.pixelcaps.R.string.grabando), a.inicio, a.detener, a.abrir) }
        a is Grabacion -> grabacion.also { it.mostrar(a) }
        else -> contenidoDe(a)
    }

    private fun tieneGrande(a: Actividad) = a is Musica || (a is Llamada && !a.entrante) || a is Grabacion

    /** Toque en el carrusel: expande lo que se ve; un dato expandido se compacta al tocarlo otra vez. */
    private fun tocarCarrusel(x: Float, y: Float) {
        reiniciarCarrusel()
        when (val pg = paginas.getOrNull(pagina ?: return)) {
            is Pagina.Dat -> { acc.vibrar(false); grande = !grande; refrescar() }
            is Pagina.Act -> if (!grande && tieneGrande(pg.a)) { acc.vibrar(false); grande = true; refrescar() } else actual?.tocar(x, y)
            null -> Unit
        }
    }

    /** Deslizar hacia arriba en el carrusel: la tarjeta se compacta; compacto, se cierra. */
    private fun arribaCarrusel() {
        acc.vibrar(false)
        if (grande) { grande = false; reiniciarCarrusel(); refrescar() } else cerrarCarrusel()
    }

    private fun reiniciarCarrusel() {
        manejador.removeCallbacks(salirCarrusel)
        manejador.postDelayed(salirCarrusel, Carrusel.ESPERA_MS)
    }

    /** Fin del carrusel: vuelve el reposo o la actividad de mayor prioridad. */
    fun cerrarCarrusel() {
        if (pagina == null) return
        salirDelCarrusel()
        refrescar()
    }

    /** Sale del carrusel sin redibujar (quien llama decide qué se ve). */
    private fun salirDelCarrusel() {
        manejador.removeCallbacks(salirCarrusel)
        fuenteDatos.soltarRed()
        pagina = null; grande = false; claveMostrada = null; lado = 0
    }

    /**
     * Toque en la isla en reposo (sin multimedia ni otra actividad): se expande con los accesos.
     * Con un solo acceso activo, el toque lo ejecuta directamente.
     */
    fun abrirAccesos(sobreAviso: Boolean = false) {
        if (suspendida || accesos.vacio || !(previa || Config.actual.usarAccesos)) return
        if (sobreAviso) {
            if (mensajes() == null) return
            acc.vibrar(true)
        } else if (ultima != null || segunda != null) return
        val unico = accesos.unico
        val s = acc.accesos
        if (unico != null && s != null && !previa) { ejecutar(s, unico); return }
        accesos.refrescar()
        accesosAbiertos = true
        accesosSobreAviso = sobreAviso
        reiniciarContraer()
        refrescar()
    }

    private fun ejecutar(s: com.geol.pixelcaps.isla.contenido.AccionesAccesos, a: com.geol.pixelcaps.config.Acceso) {
        val e = s.leer()
        if (a == com.geol.pixelcaps.config.Acceso.WALLET && e.bloqueado) { s.vibrar(com.geol.pixelcaps.isla.contenido.Vibra.MANTENER); return }
        s.vibrar(com.geol.pixelcaps.isla.contenido.Vibra.TOQUE)
        when (a) {
            com.geol.pixelcaps.config.Acceso.BRILLO -> s.brilloAutomatico(!e.brilloAuto)
            com.geol.pixelcaps.config.Acceso.VOLUMEN -> s.silenciar(!e.silencio)
            com.geol.pixelcaps.config.Acceso.LINTERNA -> s.linterna(!e.linterna, e.linternaPct)
            else -> s.alternar(a)
        }
    }

    /**
     * Zona que recibe el toque y el deslizar con la isla oculta: la cámara con [MARGEN_CAMARA_DP]
     * a cada lado y todo el alto de la barra de estado. Nunca baja de esa barra (medida con las
     * inserciones del sistema): debajo empiezan las apps (barras de direcciones, etc.).
     */
    private fun zonaCamara(geo: Geometria): android.graphics.RectF {
        val r = geo.rect(geo.enCamara)
        r.inset(-MARGEN_CAMARA_DP * ctx.resources.displayMetrics.density, 0f)
        r.top = 0f
        if (geo.barraEstado > 0f) r.bottom = geo.barraEstado
        return r
    }

    /** 3 s sin tocar la isla expandida: se contrae. */
    private fun reiniciarContraer() {
        manejador.removeCallbacks(contraer)
        // La lista de Bluetooth tiene más que leer: se queda un poco más.
        if (!previa && accesosAbiertos) manejador.postDelayed(contraer, if (listaBluetooth) Carrusel.ESPERA_MS else CONTRAER_MS)
    }

    /** Mantener Bluetooth en los accesos: la isla muestra los dispositivos (un toque vuelve). */
    private var listaBluetooth = false

    private fun verBluetooth() {
        if (!accesosAbiertos) return
        listaBluetooth = true
        reiniciarContraer()
        refrescar()
    }

    fun cerrarAccesos() {
        if (!accesosAbiertos) return
        listaBluetooth = false
        accesosAbiertos = false
        manejador.removeCallbacks(contraer)
        refrescar()
    }

    /** Cambió algo del sistema (linterna, volumen…) con la isla expandida: se repinta. */
    fun estadoAccesos(e: com.geol.pixelcaps.isla.contenido.EstadoAccesos) { if (accesosAbiertos) accesos.actualizar(e) }

    /** Contenido (y forma) para una actividad sola. */
    private fun contenidoDe(a: Actividad?): Contenido? = when (a) {
        null -> null
        is Musica -> if (musicaExpandida) tarjeta else pildoraMusica
        is Llamada -> when {
            // En horizontal no cabe la tarjeta: la píldora entrante de siempre.
            a.entrante && ventana.geo.horizontal -> llamadaEntrante.also { it.mostrar(a) }
            // Mientras suena, siempre la tarjeta grande (nunca se encoge).
            a.entrante -> tarjetaLlamadaIsla.also { it.mostrar(a) }
            expandida == TipoEstado.LLAMADA -> tarjetaLlamadaIsla.also { it.mostrar(a) }
            else -> pildoraEnLlamada.also { it.mostrar(a) }
        }
        is Navegacion -> navegacion.also { it.mostrar(a) }
        is Grabacion -> if (expandida == TipoEstado.GRABACION) {
            tarjetaGrabacion.also { it.mostrar(ctx.getString(com.geol.pixelcaps.R.string.grabando), a.inicio, a.detener, a.abrir) }
        } else grabacion.also { it.mostrar(a) }
        is Microfono -> microfono
        Camara -> camara
        is com.geol.pixelcaps.estado.Mensajes -> if (mensajeVisible) tarjetaMensaje.also { it.mostrar(a) } else pildoraMensajes.also { it.mostrar(a) }
        is Tiempo -> tiempo.also { it.mostrar(a) }
        is Carga -> aviso.also { it.mostrar(Avisos.carga(ctx, a.porcentaje)) }
        is Aviso -> when {
            a.elastico -> avisoAncho.also { it.mostrar(a) }
            else -> aviso.also { it.mostrar(a) }
        }
    }

    /** Toque en una parte de la isla dividida: esa actividad se ve sola y alargada unos segundos. */
    private fun enfocar(t: TipoEstado?) {
        t ?: return
        acc.vibrar(false)
        enfocada = t
        // Mensaje abierto debajo de la llamada: tocar su burbuja lo vuelve a mostrar.
        if (t == TipoEstado.MENSAJES && mensajeAbierto) abiertoEnLlamada = true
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
        if (enfocada != null) { manejador.removeCallbacks(desenfocar); enfocada = null; cambio = true }
        if (mensajeAbierto && !manual() && respondiendo == null) { manejador.removeCallbacks(cerrarMensaje); mensajeAbierto = false; cambio = true }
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

    // ---- Mensajes ----

    private fun mensajes() = (ultima as? com.geol.pixelcaps.estado.Mensajes) ?: (segunda as? com.geol.pixelcaps.estado.Mensajes)

    /** Muestra el aviso de notificación doble de [app] (si sale doble y el usuario no dijo "Ahora no"). */
    private fun ofrecerDoble(app: com.geol.pixelcaps.config.AppIsla) {
        if (app == com.geol.pixelcaps.config.AppIsla.OTRA) return // apps agregadas: sin revisión de doble
        if (previa || respondiendo != null || !com.geol.pixelcaps.servicio.RevisionDoble.avisar(ctx, app)) return
        avisoDoble = app
        manejador.removeCallbacks(cerrarAviso)
        manejador.postDelayed(cerrarAviso, AVISO_DOBLE_MS)
    }

    private fun cerrarAvisoDoble() {
        manejador.removeCallbacks(cerrarAviso)
        avisoDoble = null
        refrescar()
    }

    /**
     * Animación de aviso: solo en "Al tocar", con la compacta de mensajes a la vista. Un mensaje
     * nuevo la reproduce una vez; si no, queda el borde encendido (quieto, sin cuadros).
     */
    private fun actualizarAviso(c: Contenido?) {
        val aj = com.geol.pixelcaps.config.Config.actual
        val m = mensajes()
        if (c === pildoraMensajes && m != null && alTocar() && aj.animacionAviso && !previa) {
            if (avisoNuevo || !vista.aviso.activo) {
                vista.aviso.iniciar(aj.estiloAviso, com.geol.pixelcaps.isla.contenido.colorDe(ctx, m.ultimo), aj.velocidadAviso, animar = avisoNuevo)
                avisoNuevo = false
            }
        } else {
            vista.aviso.detener()
            if (!aj.animacionAviso || !alTocar()) avisoNuevo = false
        }
    }

    /** Toque en la compacta: abre el último mensaje (se vuelve a encoger a los ~5 s). */
    private fun abrirMensaje() {
        if (mensajes() == null) return
        acc.vibrar(false)
        if (pagina != null) salirDelCarrusel()
        mensajeAbierto = true
        llegadaPendiente = false
        avisoNuevo = false
        abiertoEnLlamada = ultima is Llamada
        abiertoBloqueado = bloqueada
        manejador.removeCallbacks(cerrarMensaje)
        if (!manual()) manejador.postDelayed(cerrarMensaje, if (alTocar()) MENSAJE_AL_TOCAR_MS else MENSAJE_TOQUE_MS)
        refrescar()
    }

    private fun cerrarMensajeYa() {
        manejador.removeCallbacks(cerrarMensaje)
        if (resultado != null) { manejador.removeCallbacks(cerrarResultado); resultado = null }
        mensajeAbierto = false
        refrescar()
    }

    /** "Marcar como leído": la acción de cada conversación (si la trae) y el contador a 0. */
    private fun marcarLeido() {
        acc.vibrar(false)
        for (m in com.geol.pixelcaps.estado.Bandeja.conversaciones()) m.leido?.actionIntent?.let { acc.enviar(it) }
        manejador.removeCallbacks(cerrarMensaje)
        mensajeAbierto = false
        acc.quitarMensajes(null)
    }

    /** "Responder": la isla crece con el campo y el teclado (sin acción de respuesta, abre el chat). */
    private fun iniciarRespuesta(m: com.geol.pixelcaps.estado.Mensaje) {
        acc.vibrar(false)
        val ac = m.responder
        if (ac == null || com.geol.pixelcaps.servicio.LectorMensajes.pideDesbloqueo(ctx, ac)) {
            manejador.removeCallbacks(cerrarMensaje)
            mensajeAbierto = false
            acc.enviar(m.abrir)
            refrescar()
            return
        }
        manejador.removeCallbacks(cerrarMensaje)
        mensajeAbierto = false
        respondiendo = m
        tarjetaRespuesta.preparar(m, listOf(
            ctx.getString(com.geol.pixelcaps.R.string.msj_rapida_ok), ctx.getString(com.geol.pixelcaps.R.string.msj_rapida_voy),
            ctx.getString(com.geol.pixelcaps.R.string.msj_rapida_llamo),
        ))
        ventana.teclado(true) { cancelarRespuesta() }
        refrescar()
        // El teclado, cuando la isla ya creció (y la ventana ya es enfocable).
        manejador.postDelayed(enfocarCampo, ENFOCAR_MS)
    }

    private val enfocarCampo = Runnable { if (respondiendo != null) tarjetaRespuesta.enfocar() }

    /** Fin de la respuesta (enviada, cancelada o tapada por una llamada): teclado fuera, nada guardado. */
    private fun terminarRespuesta() {
        manejador.removeCallbacks(enfocarCampo)
        tarjetaRespuesta.limpiar()
        ventana.teclado(false)
        respondiendo = null
    }

    private fun cancelarRespuesta() {
        if (respondiendo == null) return
        acc.vibrar(false)
        terminarRespuesta()
        refrescar()
    }

    private fun enviarRespuesta(texto: String, eleccion: Boolean) {
        val m = respondiendo ?: return
        if (texto.isBlank()) { tarjetaRespuesta.avisarVacio(); return }
        val ac = m.responder
        val datos = ac?.let { com.geol.pixelcaps.servicio.LectorMensajes.intentRespuesta(it, texto.trim(), eleccion) }
        val ok = ac != null && datos != null && acc.enviarCon(ac.actionIntent, datos)
        acc.vibrar(ok)
        terminarRespuesta()
        manejador.removeCallbacks(cerrarResultado)
        if (ok) {
            resultado = com.geol.pixelcaps.isla.contenido.Resultado.Enviado(m.quien)
            manejador.postDelayed(cerrarResultado, ENVIADO_MS)
            acc.quitarMensajes(m.clave)
        } else {
            resultado = com.geol.pixelcaps.isla.contenido.Resultado.Fallo(m)
            manejador.postDelayed(cerrarResultado, FALLO_MS)
        }
        refrescar()
    }

    private companion object {
        /** Con la isla en reposo, el deslizar cuenta pasados estos dp (más los 10 del umbral). */
        const val UMBRAL_LADO_REPOSO_DP = 6f
        /** Con contenido a la vista: cambia de página si dedo + inercia pasan esta fracción del ancho. */
        const val FRACCION_CAMBIO = 0.3f
        /** Tope de la velocidad que hereda el contenido (px/s): un fling fuerte no lo lanza lejos. */
        const val VEL_MAX_LADO = 4000f
        /** Margen a cada lado de la cámara para el toque y el deslizar en reposo. */
        const val MARGEN_CAMARA_DP = 15f
        /** Cuánto se ve sola la parte tocada de la isla dividida antes de volver a dividirse. */
        const val ENFOQUE_MS = 5000L
        const val CONTRAER_MS = 3000L
        const val MENSAJE_LLEGA_MS = 4200L
        const val MENSAJE_TOQUE_MS = 5000L
        /** "Al tocar": el mensaje abierto se cierra solo a los 8 s (o con un toque fuera). */
        const val MENSAJE_AL_TOCAR_MS = 8000L
        /** Cierre manual: contra toques accidentales, desde que el mensaje aparece o cambia. */
        const val ESPERA_EQUIS_MS = 400L
        const val ESPERA_FUERA_MS = 1500L
        const val ENFOCAR_MS = 350L
        const val ENVIADO_MS = 1300L
        const val FALLO_MS = 6000L
        const val AVISO_DOBLE_MS = 8000L
    }
}
