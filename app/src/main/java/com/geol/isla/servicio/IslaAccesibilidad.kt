package com.geol.isla.servicio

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
import com.geol.isla.BuildConfig
import com.geol.isla.config.AppsElegidas
import com.geol.isla.config.Paleta
import com.geol.isla.config.Tiempos
import com.geol.isla.estado.Arbitro
import com.geol.isla.estado.Carga
import com.geol.isla.estado.Llamada
import com.geol.isla.estado.Mensaje
import com.geol.isla.estado.Musica
import com.geol.isla.estado.Tiempo
import com.geol.isla.estado.TipoEstado
import com.geol.isla.isla.Presentador
import com.geol.isla.isla.Resortes
import com.geol.isla.isla.VentanaIsla
import com.geol.isla.isla.contenido.Acciones

/**
 * Servicio de accesibilidad: aloja la isla (TYPE_ACCESSIBILITY_OVERLAY) y reúne las fuentes
 * (notificaciones, música, carga). Todo por eventos.
 */
class IslaAccesibilidad : AccessibilityService(), Acciones {

    private val manejador = Handler(Looper.getMainLooper())
    private var ventana: VentanaIsla? = null
    private var presentador: Presentador? = null
    private var arbitro: Arbitro? = null
    private var musica: FuenteMusica? = null
    private var ahorro: Ahorro? = null

    private val receptorCarga = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            if (i.action != Intent.ACTION_POWER_CONNECTED) return
            val bm = getSystemService(BatteryManager::class.java)
            val pct = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
            arbitro?.temporal(Carga(pct, cargando = true))
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        Log.i(TAG, "Servicio de accesibilidad conectado")
        val v = VentanaIsla(this)
        v.agregar()
        ventana = v
        val p = Presentador(this, v, this)
        presentador = p
        val a = Arbitro(manejador) { p.mostrar(it) }.apply {
            duracion = {
                when (it) {
                    TipoEstado.CARGA -> Tiempos.cargaMs
                    TipoEstado.OTRAS -> Tiempos.otrasMs
                    else -> Tiempos.mensajeMs
                }
            }
        }
        arbitro = a
        val m = FuenteMusica(this, a, manejador)
        musica = m
        registerReceiver(receptorCarga, IntentFilter(Intent.ACTION_POWER_CONNECTED))
        val ah = Ahorro(this, manejador) { p.suspender(it) }
        ahorro = ah
        ah.horizontal(resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE)
        ah.iniciar()
        Centro.conectarIsla(a, m)
        if (BuildConfig.DEBUG) {
            registerReceiver(receptorPrueba, IntentFilter(ACCION_PRUEBA), RECEIVER_EXPORTED)
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType == AccessibilityEvent.TYPE_WINDOWS_CHANGED) revisarBarra()
        if (event?.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            event.packageName?.toString()?.let {
                if (it != packageName) Centro.paqueteFrente = it
                ahorro?.appAlFrente(it)
            }
        }
    }

    private val rect = android.graphics.Rect()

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

    override fun onInterrupt() = Unit

    override fun onConfigurationChanged(nueva: Configuration) {
        super.onConfigurationChanged(nueva)
        // En horizontal la cámara queda a un costado: la isla se oculta.
        ahorro?.horizontal(nueva.orientation == Configuration.ORIENTATION_LANDSCAPE)
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(receptorCarga) }
        ahorro?.detener()
        if (BuildConfig.DEBUG) runCatching { unregisterReceiver(receptorPrueba) }
        Centro.desconectarIsla()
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
            true
        } catch (e: Exception) {
            Log.w(TAG, "No se pudo abrir", e)
            false
        }
    }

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

    override fun abrirMusica(m: Musica) {
        if (!enviar(m.controlador?.sessionActivity)) abrirApp(m.paquete)
    }

    override fun expandirMusica() { presentador?.expandirMusica() }

    override fun cerrarTemporal() { arbitro?.cerrarTemporal() }

    override fun vibrar(largo: Boolean) {
        ventana?.vista?.performHapticFeedback(
            if (largo) HapticFeedbackConstants.LONG_PRESS else HapticFeedbackConstants.CONTEXT_CLICK,
        )
    }

    // ---- Pruebas (solo en depuración) ----

    private val receptorPrueba = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            i.getStringExtra("velocidad")?.let { v ->
                Resortes.entries.firstOrNull { it.name.equals(v, true) }?.let { ventana?.vista?.resortes = it }
            }
            i.getStringExtra("apps")?.let { AppsElegidas.paquetes = it.split(',').filter { s -> s.isNotBlank() }.toSet() }
            i.getStringExtra("estado")?.let { probar(it) }
        }
    }

    private fun musicaFalsa(sonando: Boolean) {
        arbitro?.fijar(
            Musica(
                "com.geol.isla", "Canción de prueba con un título largo", "Artista de prueba", null,
                sonando, 75_000L, 210_000L, 1f, SystemClock.elapsedRealtime(), null,
            ),
        )
    }

    private fun probar(estado: String) {
        val a = arbitro ?: return
        val ahora = System.currentTimeMillis()
        when (estado) {
            "musica" -> musicaFalsa(true)
            "fin_musica" -> a.quitar(TipoEstado.MUSICA)
            "telegram" -> a.temporal(Mensaje(TipoEstado.TELEGRAM, "p1", "Ana", "Hola, ¿cómo vas? Te escribo por lo de mañana", null, Paleta.telegram, "org.telegram.messenger", null))
            "whatsapp" -> a.temporal(Mensaje(TipoEstado.WHATSAPP, "p2", "Familia · Mamá", "¿Vienes a comer el domingo?", null, Paleta.whatsapp, "com.whatsapp", null))
            "carga" -> a.temporal(Carga(64, true))
            "llamada" -> a.fijar(Llamada("p3", "Ana", ahora - 83_000L, false, null, null))
            "fin_llamada" -> a.quitar(TipoEstado.LLAMADA)
            "tiempo" -> a.fijar(Tiempo("p4", ahora + 5 * 60_000L, true, true, "", null))
            "fin_tiempo" -> a.quitar(TipoEstado.TEMPORIZADOR)
            "nada" -> a.quitarTodo()
        }
    }

    companion object {
        private const val TAG = "Isla"
        const val ACCION_PRUEBA = "com.geol.isla.PRUEBA"
        private const val CONFIRMAR_SIN_BARRA_MS = 400L
    }
}
