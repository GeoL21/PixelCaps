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
import com.geol.isla.config.Ajustes
import com.geol.isla.config.Almacen
import com.geol.isla.config.Colores
import com.geol.isla.config.Config
import com.geol.isla.config.Recursos
import com.geol.isla.isla.Geometria
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.json.JSONObject
import com.geol.isla.estado.Arbitro
import com.geol.isla.estado.Carga
import com.geol.isla.estado.Ejemplos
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
    private val alcance = MainScope()
    private var ultimosDelFondo: Pair<Int, Int>? = null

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
        // La configuración se lee una vez al arrancar y luego solo cuando cambia (Flow).
        alcance.launch {
            Almacen.flujo(this@IslaAccesibilidad).collect { a ->
                if (ventana == null) crear(a) else aplicarAjustes(a)
            }
        }
        if (BuildConfig.DEBUG) {
            registerReceiver(receptorPrueba, IntentFilter(ACCION_PRUEBA), RECEIVER_EXPORTED)
        }
    }

    private fun crear(a: Ajustes) {
        Config.actual = a
        val v = VentanaIsla(this)
        v.agregar()
        ventana = v
        val p = Presentador(this, v, this)
        presentador = p
        val arb = Arbitro(manejador) { p.mostrar(it) }.apply {
            duracion = { Config.actual.duracion(it) }
        }
        arbitro = arb
        aplicarAjustes(a, primera = true)
        val m = FuenteMusica(this, arb, manejador)
        musica = m
        registerReceiver(receptorCarga, IntentFilter(Intent.ACTION_POWER_CONNECTED))
        val ah = Ahorro(this, manejador) { p.suspender(it) }
        ahorro = ah
        ah.horizontal(resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE)
        ah.iniciar()
        Centro.conectarIsla(arb, m)
    }

    /** Llega una configuración nueva: se prepara todo una vez y se aplica sin reiniciar nada. */
    private fun aplicarAjustes(a: Ajustes, primera: Boolean = false) {
        val antes = Config.actual
        Config.actual = a
        val r = Recursos(this, a)
        arbitro?.apply { orden = a.orden; habilitados = a.habilitados }
        val geo = if (primera || a.cambiaGeometria(antes)) Geometria.medir(this, a) else null
        presentador?.aplicar(r, geo)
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
        // Cambió el fondo de pantalla (el sistema avisa con un cambio de configuración): si las
        // letras siguen al fondo y sus colores cambiaron, se vuelve a preparar todo una vez.
        val delFondo = Recursos.coloresDelFondo(this)
        if (delFondo != ultimosDelFondo) {
            ultimosDelFondo = delFondo
            val a = Config.actual
            if (ventana != null && (a.textoDelFondo || a.texto2DelFondo)) aplicarAjustes(a)
        }
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(receptorCarga) }
        ahorro?.detener()
        if (BuildConfig.DEBUG) runCatching { unregisterReceiver(receptorPrueba) }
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
            i.getStringExtra("apps")?.let { lista ->
                val apps = lista.split(',').filter { s -> s.isNotBlank() }.toSet()
                alcance.launch { Almacen.cambiar(this@IslaAccesibilidad) { it.copy(apps = apps) } }
            }
            // Cambia ajustes con un JSON parcial, p. ej. {"colores":{"acento":"#FF8AB4F8"}}
            i.getStringExtra("ajustes")?.let { parche ->
                if (runCatching { JSONObject(parche) }.isFailure) {
                    Log.w(TAG, "Prueba: JSON inválido: $parche"); return@let
                }
                alcance.launch {
                    Almacen.cambiar(this@IslaAccesibilidad) { a ->
                        val base = a.aJson()
                        val p = JSONObject(parche)
                        for (k in p.keys()) {
                            val v = p.get(k)
                            val actual = base.optJSONObject(k)
                            if (v is JSONObject && actual != null) for (k2 in v.keys()) actual.put(k2, v.get(k2))
                            else base.put(k, v)
                        }
                        Ajustes.deJson(base)
                    }
                }
            }
            if (i.getBooleanExtra("restaurar", false)) {
                alcance.launch { Almacen.reemplazar(this@IslaAccesibilidad, Ajustes.POR_DEFECTO) }
            }
            i.getStringExtra("estado")?.let { probar(it) }
        }
    }

    private fun musicaFalsa(sonando: Boolean) { arbitro?.fijar(Ejemplos.musica(sonando)) }

    private fun probar(estado: String) {
        val a = arbitro ?: return
        when (estado) {
            "musica" -> musicaFalsa(true)
            "fin_musica" -> a.quitar(TipoEstado.MUSICA)
            "telegram" -> a.temporal(Ejemplos.telegram())
            "whatsapp" -> a.temporal(Ejemplos.whatsapp())
            "otras" -> a.temporal(Ejemplos.otras())
            "carga" -> a.temporal(Ejemplos.carga())
            "llamada" -> a.fijar(Ejemplos.llamada())
            "fin_llamada" -> a.quitar(TipoEstado.LLAMADA)
            "tiempo" -> a.fijar(Ejemplos.tiempo())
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
