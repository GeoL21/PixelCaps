package com.geol.pixelcaps.servicio

import android.accessibilityservice.AccessibilityService
import android.app.ActivityOptions
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.HapticFeedbackConstants
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityWindowInfo
import com.geol.pixelcaps.BuildConfig
import com.geol.pixelcaps.config.Ajustes
import com.geol.pixelcaps.config.Almacen
import com.geol.pixelcaps.config.Colores
import com.geol.pixelcaps.config.Config
import com.geol.pixelcaps.config.Recursos
import com.geol.pixelcaps.isla.Geometria
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.json.JSONObject
import com.geol.pixelcaps.estado.Arbitro
import com.geol.pixelcaps.estado.Avisos
import com.geol.pixelcaps.estado.Carga
import com.geol.pixelcaps.estado.Ejemplos
import com.geol.pixelcaps.estado.Llamada
import com.geol.pixelcaps.estado.Musica
import com.geol.pixelcaps.estado.Tiempo
import com.geol.pixelcaps.estado.TipoEstado
import com.geol.pixelcaps.isla.Presentador
import com.geol.pixelcaps.isla.VentanaIsla
import com.geol.pixelcaps.isla.contenido.Acciones

/**
 * Servicio de accesibilidad: aloja la isla (TYPE_ACCESSIBILITY_OVERLAY) y reúne las fuentes
 * (notificaciones, música, carga). Todo por eventos.
 */
class ServicioAccesibilidad : AccessibilityService(), Acciones {

    private val manejador = Handler(Looper.getMainLooper())
    private var ventana: VentanaIsla? = null
    private var presentador: Presentador? = null
    private var arbitro: Arbitro? = null
    private var musica: FuenteMusica? = null
    private var avisos: FuenteAvisos? = null
    private var sensores: FuenteSensores? = null
    private var control: ControlAccesos? = null
    private var automata: AutomataAjustes? = null

    /** El NFC cambió (por ejemplo, el usuario lo apagó antes de los 5 minutos). */
    private val receptorNfc = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            val estado = i.getIntExtra(android.nfc.NfcAdapter.EXTRA_ADAPTER_STATE, 0)
            if (estado == android.nfc.NfcAdapter.STATE_OFF) { TemporizadorNfc.cancelar(c); Pendientes.nfc = false }
        }
    }
    private var ahorro: Ahorro? = null
    private val alcance = MainScope()
    private var ultimaHuella: Int? = null
    private var ultimaHorizontal = false

    private val receptorCarga = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            if (i.action != Intent.ACTION_POWER_CONNECTED) return
            val bm = getSystemService(BatteryManager::class.java)
            val pct = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
            arbitro?.temporal(Carga(pct, cargando = true))
        }
    }

    override fun onServiceConnected() {
        AvisoSeguridad.revisar(this) // la isla volvió: quita el aviso si estaba
        com.geol.pixelcaps.movimiento.Movimiento.leerReducido(this)
        super.onServiceConnected()
        Log.i(TAG, "Servicio de accesibilidad conectado (${System.identityHashCode(this)})")
        // La configuración se lee una vez al arrancar y luego solo cuando cambia (Flow).
        alcance.launch {
            Almacen.flujo(this@ServicioAccesibilidad).collect { a ->
                if (ventana == null) crear(a) else aplicarAjustes(a)
            }
        }
        quitarPruebas = Pruebas.conectar(this)
    }

    private fun crear(a: Ajustes) {
        ultimaHuella = Recursos.huellaDelFondo(this)
        Config.actual = a
        // Las alarmas se borran al reiniciar: la de los pasos de medianoche se vuelve a poner aquí.
        Pasos.programar(this)
        val v = VentanaIsla(this)
        v.agregar()
        ventana = v
        val p = Presentador(this, v, this)
        presentador = p
        val arb = Arbitro(manejador) { a, b -> p.mostrar(a, b) }.apply {
            duracion = { Config.actual.duracion(it) }
        }
        arbitro = arb
        p.actividades = { arb.activas() }
        aplicarAjustes(a, primera = true)
        val m = FuenteMusica(this, arb, manejador)
        musica = m
        registerReceiver(receptorCarga, IntentFilter(Intent.ACTION_POWER_CONNECTED))
        avisos = FuenteAvisos(this, arb, manejador).also { it.iniciar() }
        sensores = FuenteSensores(this, arb, manejador).also { it.iniciar() }
        val au = AutomataAjustes(this, manejador)
        au.alCambiarOcupado = { si -> ahorro?.aplicandoAcceso(si); presentador?.aplicandoAcceso = si }
        automata = au
        control = ControlAccesos(this, manejador, au) { e -> presentador?.estadoAccesos(e) }.also { it.iniciar() }
        registerReceiver(receptorNfc, IntentFilter(android.nfc.NfcAdapter.ACTION_ADAPTER_STATE_CHANGED), Context.RECEIVER_NOT_EXPORTED)
        instancia = java.lang.ref.WeakReference(this)
        AppsVideo.consultar = { estadoVideo(it) }
        val ah = Ahorro(this, manejador) { s ->
            p.suspender(s)
            if (!s) revisarFrente()
            if (!s && Pendientes.nfc) apagarNfc()
        }
        ah.alRevisarBarra = { revisarBarra() }
        ah.alCambiarBloqueo = { p.bloqueada = it }
        ah.alCambiarLlamadas = { p.soloLlamadas = it }
        ahorro = ah
        ultimaHorizontal = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        ah.horizontal(ultimaHorizontal)
        ah.apagadaPorUsuario(!a.activa)
        ah.iniciar()
        Centro.conectarIsla(arb, m)
        revisarFrente()
    }

    /** Llega una configuración nueva: se prepara todo una vez y se aplica sin reiniciar nada. */
    private fun aplicarAjustes(a: Ajustes, primera: Boolean = false) {
        val antes = Config.actual
        Config.actual = a
        val r = Recursos(this, a)
        // Los mensajes no se apagan en "Estados": los gobierna el modo de notificaciones.
        arbitro?.apply { orden = a.orden; habilitados = a.habilitados + com.geol.pixelcaps.estado.TipoEstado.MENSAJES }
        if (!primera && (a.modoNotificaciones != antes.modoNotificaciones || a.appsIsla != antes.appsIsla)) { Centro.cambioModo(); AvisoSeguridad.revisar(this) }
        if (!primera && Pasos.enUso(a) != Pasos.enUso(antes)) Pasos.programar(this)
        ahorro?.apagadaPorUsuario(!a.activa)
        val geo = if (primera || a.cambiaGeometria(antes)) Geometria.medir(this, a) else null
        presentador?.aplicar(r, geo)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType == AccessibilityEvent.TYPE_WINDOWS_CHANGED) {
            revisarBarra()
            // Una app de video entró o salió de la ventana flotante, o volvió al frente.
            musica?.revisarVideo()
        }
        if (event?.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            event.packageName?.toString()?.let {
                // Solo una pantalla de verdad (actividad) cambia la app al frente: algunas apps
                // (Mornye) mandan eventos de ventanas sueltas estando en segundo plano.
                if (BuildConfig.DEBUG && it != Centro.paqueteFrente) Log.d(TAG, "Ventana: $it ${event.className} actividad=${esActividad(it, event.className)}")
                if (it != packageName && it != Centro.paqueteFrente && esActividad(it, event.className)) {
                    Centro.paqueteFrente = it
                    musica?.reevaluar() // la música de la app que está al frente no se muestra
                }
                ahorro?.appAlFrente(it)
            }
        }
    }

    private val rect = android.graphics.Rect()

    /**
     * App que está al frente ahora mismo (la de la ventana activa). Al arrancar el servicio o al
     * volver la isla no hay ningún evento todavía: sin esto, la música de YouTube abierto salía.
     */
    private fun revisarFrente() {
        val p = runCatching { rootInActiveWindow?.packageName?.toString() }.getOrNull() ?: return
        if (p == packageName || p == "com.android.systemui" || p == Centro.paqueteFrente) return
        Centro.paqueteFrente = p
        musica?.reevaluar()
    }

    /** Cache: ¿esta clase es una actividad? (se pregunta una vez por clase). */
    private val actividades = HashMap<String, Boolean>()

    private fun esActividad(paquete: String, clase: CharSequence?): Boolean {
        val c = clase?.toString() ?: return false
        return actividades.getOrPut("$paquete/$c") {
            // Si Android no deja ver esa app, vale cualquier clase que no sea una vista suelta (android.widget…).
            runCatching { packageManager.getActivityInfo(android.content.ComponentName(paquete, c), 0) }.isSuccess ||
                !c.startsWith("android.")
        }
    }

    /** Segunda mirada a las ventanas: confirma que la barra sigue sin estar. */
    private val confirmarSinBarra = Runnable { ahorro?.barraDeEstado(hayBarraDeEstado()) }

    /**
     * Al cambiar de app o girar, la lista de ventanas pasa ~250 ms sin la barra de estado.
     * Por eso "hay barra" se aplica al momento, pero "no hay barra" se confirma mirando de nuevo
     * 400 ms después (así no parpadea la isla y no depende de que llegue otro evento).
     */
    private fun revisarBarra() {
        manejador.removeCallbacks(confirmarSinBarra)
        if (hayBarraDeEstado()) ahorro?.barraDeEstado(true)
        else manejador.postDelayed(confirmarSinBarra, CONFIRMAR_SIN_BARRA_MS)
    }

    /**
     * ¿Está la barra de estado? Es una ventana del sistema pegada arriba y de todo el ancho.
     * En un video o juego a pantalla completa desaparece. Solo se mira el tipo y la posición
     * de las ventanas, nunca su contenido.
     */
    private fun hayBarraDeEstado(): Boolean {
        val ancho = ventana?.geo?.anchoPantalla ?: return true
        for (w in windows) {
            if (w.type != AccessibilityWindowInfo.TYPE_SYSTEM) continue
            w.getBoundsInScreen(rect)
            if (rect.top == 0 && rect.left == 0 && rect.width() >= ancho * 9 / 10 && rect.height() in 1..ancho / 3) return true
        }
        return false
    }

    /**
     * Estado de una app de video según las ventanas en pantalla: ventana normal (al frente),
     * solo ventana flotante (PiP) o fuera. Solo se mira el tipo de ventana y a qué app pertenece.
     */
    private fun estadoVideo(paquete: String): AppsVideo.Estado {
        var normal = false
        var flotante = false
        for (w in runCatching { windows }.getOrDefault(emptyList())) {
            if (w.type != AccessibilityWindowInfo.TYPE_APPLICATION) continue
            if (runCatching { w.root?.packageName?.toString() }.getOrNull() != paquete) continue
            if (w.isInPictureInPictureMode) flotante = true else normal = true
        }
        return when {
            normal -> AppsVideo.Estado.AL_FRENTE
            flotante -> AppsVideo.Estado.FLOTANTE
            else -> AppsVideo.Estado.FUERA
        }
    }

    override fun onInterrupt() = Unit

    override fun onConfigurationChanged(nueva: Configuration) {
        super.onConfigurationChanged(nueva)
        // En horizontal la cámara queda a un costado: la isla se oculta.
        val horizontal = nueva.orientation == Configuration.ORIENTATION_LANDSCAPE
        ahorro?.horizontal(horizontal)
        // Al girar se mide de nuevo la isla (en horizontal flota arriba al centro, solo para llamadas).
        if (horizontal != ultimaHorizontal) {
            ultimaHorizontal = horizontal
            if (ventana != null) presentador?.aplicar(Recursos(this, Config.actual), Geometria.medir(this, Config.actual))
        }
        // Cambió el fondo de pantalla (el sistema avisa con un cambio de configuración): la
        // paleta Material You es otra, así que se prepara todo una vez con los colores nuevos.
        val huella = Recursos.huellaDelFondo(this)
        if (huella != ultimaHuella) {
            ultimaHuella = huella
            if (ventana != null) aplicarAjustes(Config.actual)
        }
    }

    override fun onUnbind(intent: Intent?): Boolean {
        Log.i(TAG, "Servicio desvinculado (${System.identityHashCode(this)})")
        // Se espera un momento: si el servicio solo se reinició (o el sistema lo pausó un instante),
        // no hay aviso. Si de verdad se apagó la accesibilidad, el ajuste ya no está y se avisa.
        val app = applicationContext
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ AvisoSeguridad.revisar(app) }, 3000L)
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        Log.i(TAG, "Servicio destruido (${System.identityHashCode(this)})")
        runCatching { unregisterReceiver(receptorCarga) }
        avisos?.detener()
        sensores?.detener()
        control?.detener()
        runCatching { unregisterReceiver(receptorNfc) }
        if (instancia?.get() === this) instancia = null
        AppsVideo.consultar = null
        ahorro?.detener()
        quitarPruebas?.invoke()
        Centro.desconectarIsla()
        alcance.cancel()
        manejador.removeCallbacksAndMessages(null)
        ventana?.quitar()
        ventana = null
        super.onDestroy()
    }

    // ---- Acciones que piden los contenidos ----

    override fun enviar(pi: PendingIntent?): Boolean {
        pi ?: return false
        val op = ActivityOptions.makeBasic()
        if (Build.VERSION.SDK_INT >= 36) {
            op.setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOW_ALWAYS)
        } else if (Build.VERSION.SDK_INT >= 34) {
            @Suppress("DEPRECATION")
            op.setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED)
        }
        return try {
            pi.send(this, 0, null, null, null, null, op.toBundle())
            if (BuildConfig.DEBUG) Log.d(TAG, "Enviado: $pi")
            true
        } catch (e: Exception) {
            Log.w(TAG, "No se pudo abrir", e)
            false
        }
    }

    /** Respuesta de un mensaje: la acción original con el RemoteInput lleno (no abre la app). */
    override fun enviarCon(pi: PendingIntent, datos: Intent): Boolean = try {
        pi.send(this, 0, datos)
        true
    } catch (e: Exception) {
        // Sin el texto en el registro: solo el tipo de error.
        Log.w(TAG, "No se pudo responder: ${e.javaClass.simpleName}")
        false
    }

    override fun quitarMensajes(clave: String?) {
        val a = arbitro ?: return
        if (clave == null) com.geol.pixelcaps.estado.Bandeja.vaciar(a) else com.geol.pixelcaps.estado.Bandeja.quitarConversacion(clave, a)
    }

    override fun tecladoAbierto(): Boolean =
        runCatching { windows.any { it.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD } }.getOrDefault(false)

    override fun abrirApp(paquete: String) {
        val i = packageManager.getLaunchIntentForPackage(paquete) ?: return
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        runCatching { startActivity(i) }
    }

    override fun pausarOReanudar(m: Musica) {
        val c = m.controlador
        if (c == null) { musicaFalsa(!m.sonando); return }
        if (m.sonando) c.transportControls.pause() else c.transportControls.play()
    }

    override fun siguiente(m: Musica) {
        m.controlador?.transportControls?.skipToNext()
    }

    /**
     * Como en el Pixel: si la canción ya avanzó más de 3 s, vuelve a su inicio; si está al
     * principio (por ejemplo, justo después de ese primer toque), pasa a la anterior.
     */
    override fun anterior(m: Musica) {
        val c = m.controlador ?: return
        val pos = if (m.duracionMs > 0) (m.progreso() * m.duracionMs).toLong() else (c.playbackState?.position ?: 0L)
        if (pos > REINICIAR_SI_PASO_MS) c.transportControls.seekTo(0) else c.transportControls.skipToPrevious()
    }

    override fun abrirMusica(m: Musica) {
        if (!enviar(m.controlador?.sessionActivity)) abrirApp(m.paquete)
    }

    override fun expandirMusica() { presentador?.expandirMusica() }

    override fun expandir(t: TipoEstado) { presentador?.expandirActividad(t) }

    override fun buscar(m: Musica, ms: Long) { m.controlador?.transportControls?.seekTo(ms) }

    override fun cerrarTemporal() { arbitro?.cerrarTemporal() }

    override fun tic() {
        ventana?.vista?.performHapticFeedback(
            if (android.os.Build.VERSION.SDK_INT >= 34) HapticFeedbackConstants.SEGMENT_FREQUENT_TICK else HapticFeedbackConstants.CLOCK_TICK,
        )
    }

    override fun mantenerMusica() { presentador?.mantenerMusica() }

    override fun abrirCortina() { performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS) }

    override val accesos: com.geol.pixelcaps.isla.contenido.AccionesAccesos? get() = control

    /**
     * Pasaron los 5 minutos del NFC encendido desde la isla: se apaga desde los ajustes rápidos.
     * Con la pantalla apagada o bloqueada no se puede: se deja pendiente hasta que vuelva.
     */
    fun apagarNfc() {
        val pm = getSystemService(android.os.PowerManager::class.java)
        val km = getSystemService(android.app.KeyguardManager::class.java)
        if (!pm.isInteractive || km.isKeyguardLocked) { Pendientes.nfc = true; return }
        Pendientes.nfc = false
        val encendido = runCatching { android.nfc.NfcAdapter.getDefaultAdapter(this)?.isEnabled == true }.getOrDefault(false)
        if (!encendido) { TemporizadorNfc.cancelar(this); return }
        automata?.alternar(AutomataAjustes.Interruptor.NFC) { TemporizadorNfc.cancelar(this) }
    }

    override fun grabacionDetenida(inicio: Long) { arbitro?.let { LectorNotificaciones.olvidarGrabacion(inicio, it) } }

    override fun vibrar(largo: Boolean) {
        ventana?.vista?.performHapticFeedback(
            if (largo) HapticFeedbackConstants.LONG_PRESS else HapticFeedbackConstants.CONTEXT_CLICK,
        )
    }

    // ---- Pruebas: el receptor vive en src/debug (Pruebas.kt); la versión final no lo incluye ----

    private var quitarPruebas: (() -> Unit)? = null


    internal fun diagnostico(): String =
        "servicio=${System.identityHashCode(this)} ventana=${ventana != null} vista=${ventana?.vista?.visibility} ${ahorro?.describir()}"

    internal fun pruebaAjustes(cambio: (Ajustes) -> Ajustes) {
        alcance.launch { Almacen.cambiar(this@ServicioAccesibilidad, cambio) }
    }

    private fun musicaFalsa(sonando: Boolean) { arbitro?.fijar(Ejemplos.musica(this, sonando)) }

    /**
     * "Probar" y los chips de estilo: un mensaje de ejemplo en la isla. [reemplazar] deja el
     * contador como estaba (el chip solo vuelve a mostrar el aviso con el estilo nuevo).
     */
    fun probarAviso(app: com.geol.pixelcaps.config.AppIsla, reemplazar: Boolean) {
        val a = arbitro ?: return
        val m = Ejemplos.mensaje(this, app)
        if (reemplazar) com.geol.pixelcaps.estado.Bandeja.quitarConversacion(m.clave, a)
        com.geol.pixelcaps.estado.Bandeja.agregar(listOf(m), a)
    }

    /** "Tamaño de la isla": la isla real se queda en [estado] mientras se ajusta (null = normal). */
    fun previaTamano(estado: String?) { presentador?.fijarPreviaTamano(estado) }

    /** "Probar" de una app agregada. */
    fun probarAvisoExtra(paquete: String) {
        val a = arbitro ?: return
        com.geol.pixelcaps.estado.Bandeja.agregar(listOf(Ejemplos.mensajeExtra(this, paquete)), a)
    }

    /** Conversación simulada (solo desde el receptor de pruebas): abrirla abre los Ajustes del teléfono. */
    internal fun pruebaChat(dato: String) {
        val a = arbitro ?: return
        val (quien, texto) = dato.split("|", limit = 2).let { it[0] to it.getOrElse(1) { "Hola" } }
        val abrir = PendingIntent.getActivity(this, 77, Intent(android.provider.Settings.ACTION_SETTINGS), PendingIntent.FLAG_IMMUTABLE)
        com.geol.pixelcaps.estado.Bandeja.agregar(listOf(com.geol.pixelcaps.estado.Mensaje(
            "prueba.$quien", "com.whatsapp", com.geol.pixelcaps.config.AppIsla.WHATSAPP, quien, texto, null, null, null, abrir, emptyList(),
        )), a)
    }

    internal fun probar(estado: String) {
        val a = arbitro ?: return
        if (presentador?.probarForma(estado) == true) return
        when (estado) {
            "musica" -> musicaFalsa(true)
            "fin_musica" -> a.quitar(TipoEstado.MUSICA)
            "carga" -> a.temporal(Ejemplos.carga())
            "llamada" -> a.fijar(Ejemplos.llamada(this))
            "fin_llamada" -> a.quitar(TipoEstado.LLAMADA)
            "tiempo" -> a.fijar(Ejemplos.tiempo())
            "fin_tiempo" -> a.quitar(TipoEstado.TEMPORIZADOR)
            "nada" -> a.quitarTodo()
            "aviso_silencio" -> a.temporal(Avisos.sonido(this, 0))
            "aviso_vibracion" -> a.temporal(Avisos.sonido(this, 1))
            "aviso_timbre" -> a.temporal(Avisos.sonido(this, 2))
            "aviso_dnd" -> a.temporal(Avisos.noMolestar(this, true))
            "aviso_dnd_off" -> a.temporal(Avisos.noMolestar(this, false))
            "aviso_auriculares" -> a.temporal(Avisos.auriculares(this, 85))
            "aviso_auriculares_sin" -> a.temporal(Avisos.auriculares(this, -1))
            "aviso_archivo" -> a.temporal(Avisos.archivo("Foto.jpg"))
            // Llamada simulada interactiva: sim_whatsapp | sim_telefono. Contestar → en curso; Rechazar/Colgar → fin.
            "sim_whatsapp", "sim_telefono", "sim_curso_whatsapp", "sim_curso_telefono" -> {
                val wa = estado.endsWith("whatsapp")
                fun orden(e: String, n: Int) = android.app.PendingIntent.getBroadcast(
                    this, n, Intent("com.geol.pixelcaps.PRUEBA").setPackage(packageName).putExtra("estado", e),
                    android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT,
                )
                val fin = orden("fin_llamada", 91)
                val nada = android.app.PendingIntent.getBroadcast(this, 0, Intent("com.geol.pixelcaps.NADA").setPackage(packageName),
                    android.app.PendingIntent.FLAG_IMMUTABLE)
                val nombre = if (wa) "Mi Amor" else "Mamá"
                val paquete = if (wa) "com.whatsapp" else "com.google.android.dialer"
                if (estado.startsWith("sim_curso")) a.fijar(com.geol.pixelcaps.estado.Llamada(
                    "sim", nombre, System.currentTimeMillis(), false, fin, null, paquete = paquete, altavoz = nada,
                )) else a.fijar(com.geol.pixelcaps.estado.Llamada(
                    "sim", nombre, 0L, true, fin, null, aceptar = orden(if (wa) "sim_curso_whatsapp" else "sim_curso_telefono", 92), paquete = paquete,
                ))
            }
            "entrante" -> {
                // Acciones de mentira (no hacen nada) para ver los botones de colgar y contestar.
                val nada = android.app.PendingIntent.getBroadcast(this, 0, Intent("com.geol.pixelcaps.NADA").setPackage(packageName),
                    android.app.PendingIntent.FLAG_IMMUTABLE)
                a.fijar(com.geol.pixelcaps.estado.Llamada("e3", "Ana", 0L, true, nada, null, aceptar = nada))
            }
            "navegacion" -> a.fijar(com.geol.pixelcaps.estado.Navegacion("e6", null, "250 m", "Calle 10", null))
            "fin_navegacion" -> a.quitar(TipoEstado.NAVEGACION)
            "grabacion" -> a.fijar(com.geol.pixelcaps.estado.Grabacion("e7", System.currentTimeMillis() - 12_000L, null, null))
            "fin_grabacion" -> a.quitar(TipoEstado.GRABACION)
            "microfono" -> a.fijar(com.geol.pixelcaps.estado.Microfono(0L))
            "fin_microfono" -> a.quitar(TipoEstado.MICROFONO)
            "camara" -> a.fijar(com.geol.pixelcaps.estado.Camara)
            "fin_camara" -> a.quitar(TipoEstado.CAMARA)
            "expandir_llamada" -> presentador?.expandirActividad(TipoEstado.LLAMADA)
            "compactar" -> presentador?.compactar()
        }
    }

    companion object {
        private const val TAG = "PixelCaps"
        /** El servicio en marcha (para el temporizador del NFC). */
        @Volatile var instancia: java.lang.ref.WeakReference<ServicioAccesibilidad>? = null
        private const val CONFIRMAR_SIN_BARRA_MS = 400L
        private const val REINICIAR_SI_PASO_MS = 3000L
    }
}
