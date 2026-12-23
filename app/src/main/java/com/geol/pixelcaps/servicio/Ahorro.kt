package com.geol.pixelcaps.servicio

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Handler
import android.os.PowerManager
import android.provider.Settings
import android.util.Log

/**
 * Decide cuándo la isla debe dejar de dibujarse por completo. Todo por eventos del sistema:
 * nada de sondeos. Mientras haya algún motivo, la isla queda suspendida (sigue recibiendo
 * estados, pero no dibuja ni anima nada).
 */
class Ahorro(
    private val ctx: Context,
    private val manejador: Handler,
    private val alCambiar: (suspendida: Boolean) -> Unit,
) {
    private var motivos = 0
    private val pm = ctx.getSystemService(PowerManager::class.java)
    private val km = ctx.getSystemService(android.app.KeyguardManager::class.java)
    private var barraVisible = true
    /** En la pantalla de bloqueo el sistema dice que la barra de estado está oculta (el bloqueo
     *  dibuja la suya), así que ahí no se aplica la regla de pantalla completa. */
    private var bloqueada = false
        set(v) { field = v; alCambiarBloqueo?.invoke(v) }
    /** Pantalla bloqueada o no (apagada cuenta como bloqueada). */
    var alCambiarBloqueo: ((Boolean) -> Unit)? = null
    private val esJuego = HashMap<String, Boolean>()

    val suspendida get() = motivos != 0

    /** Para diagnóstico (versión de depuración). */
    fun describir() = "motivos=[${nombres()}] barra=$barraVisible bloqueada=$bloqueada"

    private val receptor = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            when (i.action) {
                Intent.ACTION_SCREEN_OFF -> { terminarGracia(); bloqueada = true; evaluarPantallaCompleta(); poner(PANTALLA_APAGADA, true) }
                Intent.ACTION_SCREEN_ON -> { if (!km.isKeyguardLocked) empezarGracia(); bloqueada = km.isKeyguardLocked; evaluarPantallaCompleta(); poner(PANTALLA_APAGADA, false) }
                Intent.ACTION_USER_PRESENT -> {
                    empezarGracia()
                    bloqueada = false; evaluarPantallaCompleta()
                    // Al desbloquear: si el lector de notificaciones quedó suelto, se vuelve a unir.
                    if (!Centro.lectorConectado) ServicioNotificaciones.reconectar(ctx)
                }
            }
        }
    }

    /**
     * Recién desbloqueado: el bloqueo deja dicho que no hay barra de estado y tarda en corregirse.
     * Durante este momento no se toma como pantalla completa (si no, la isla se escondía 1 o 2 s y se
     * perdía el primer toque en la cámara). Al terminar se mira de nuevo si hay barra.
     */
    private var recienDesbloqueada = false
    /** Pide mirar otra vez si está la barra de estado. */
    var alRevisarBarra: (() -> Unit)? = null
    private val finGracia = Runnable {
        recienDesbloqueada = false
        barraVisible = true // si de verdad no está, la revisión lo confirma enseguida
        alRevisarBarra?.invoke()
    }

    private fun empezarGracia() {
        recienDesbloqueada = true
        manejador.removeCallbacks(finGracia)
        manejador.postDelayed(finGracia, GRACIA_MS)
    }

    private fun terminarGracia() { recienDesbloqueada = false; manejador.removeCallbacks(finGracia) }

    /** Al volver la barra de estado se espera un momento: si fue solo un deslizamiento para
     *  ver las barras en un video, la isla no aparece y desaparece de golpe. */
    private val volverDePantallaCompleta = Runnable { poner(PANTALLA_COMPLETA, false) }

    fun iniciar() {
        ctx.registerReceiver(receptor, IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        })
        bloqueada = km.isKeyguardLocked
        poner(PANTALLA_APAGADA, !pm.isInteractive)
        // El ahorro de batería ya no oculta la isla (desde 2.3.0): sigue igual con el ahorro activo.
    }

    fun detener() {
        runCatching { ctx.unregisterReceiver(receptor) }
        manejador.removeCallbacks(volverDePantallaCompleta)
        terminarGracia()
    }

    private var aplicandoAcceso = false

    /** PixelCaps está tocando un interruptor en un panel de Android (la isla debe seguir abierta). */
    fun aplicandoAcceso(si: Boolean) {
        aplicandoAcceso = si
        evaluarPantallaCompleta()
    }

    fun barraDeEstado(visible: Boolean) {
        barraVisible = visible
        evaluarPantallaCompleta()
    }

    private fun evaluarPantallaCompleta() {
        manejador.removeCallbacks(volverDePantallaCompleta)
        // Mientras PixelCaps aplica un acceso, el panel de Android esconde la barra: no es pantalla completa.
        val completa = !barraVisible && !bloqueada && !aplicandoAcceso && !recienDesbloqueada
        if (completa) poner(PANTALLA_COMPLETA, true)
        else if (motivos and PANTALLA_COMPLETA != 0) {
            // En el bloqueo se quita al momento; si la barra volvió dentro de una app (por
            // ejemplo, al deslizar en un video), se espera un poco.
            if (bloqueada) poner(PANTALLA_COMPLETA, false)
            else manejador.postDelayed(volverDePantallaCompleta, ESPERA_BARRAS)
        }
    }

    fun horizontal(si: Boolean) = poner(HORIZONTAL, si)

    /** Interruptor "Usar PixelCaps" apagado. */
    fun apagadaPorUsuario(si: Boolean) = poner(USUARIO, si)

    /** App en primer plano. Se ignoran el teclado y la interfaz del sistema. */
    fun appAlFrente(paquete: String) {
        if (paquete == "com.android.systemui" || paquete == tecladoActual()) return
        val juego = esJuego.getOrPut(paquete) {
            try {
                val ai = ctx.packageManager.getApplicationInfo(paquete, 0)
                @Suppress("DEPRECATION")
                ai.category == ApplicationInfo.CATEGORY_GAME || (ai.flags and ApplicationInfo.FLAG_IS_GAME) != 0
            } catch (e: PackageManager.NameNotFoundException) {
                false
            }
        }
        poner(JUEGO, juego)
    }

    private fun tecladoActual(): String? =
        Settings.Secure.getString(ctx.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)?.substringBefore('/')

    /**
     * Suspendida solo por estar viendo algo (pantalla completa, horizontal, juego): las llamadas
     * entrantes igual se muestran, como tarjeta flotante.
     */
    val soloLlamadas get() = motivos != 0 && motivos and (PANTALLA_APAGADA or USUARIO) == 0

    /** Avisa cuando cambia [soloLlamadas]. */
    var alCambiarLlamadas: ((Boolean) -> Unit)? = null

    private fun poner(motivo: Int, si: Boolean) {
        val antes = motivos
        val antesLlamadas = soloLlamadas
        motivos = if (si) motivos or motivo else motivos and motivo.inv()
        if (com.geol.pixelcaps.BuildConfig.DEBUG && antes != motivos) Log.d("PixelCaps", "Motivos de suspensión: [${nombres()}]")
        if ((antes != 0) != (motivos != 0)) {
            Log.i("PixelCaps", if (motivos != 0) "Isla suspendida (${nombres()})" else "Isla activa")
            alCambiar(motivos != 0)
        }
        if (antesLlamadas != soloLlamadas) alCambiarLlamadas?.invoke(soloLlamadas)
    }

    private fun nombres() = buildList {
        if (motivos and PANTALLA_APAGADA != 0) add("pantalla apagada")
        if (motivos and PANTALLA_COMPLETA != 0) add("pantalla completa")
        if (motivos and JUEGO != 0) add("juego")
        if (motivos and HORIZONTAL != 0) add("horizontal")
        if (motivos and USUARIO != 0) add("apagada por el usuario")
    }.joinToString()

    private companion object {
        const val PANTALLA_APAGADA = 1
        const val PANTALLA_COMPLETA = 4
        const val JUEGO = 8
        const val HORIZONTAL = 16
        const val USUARIO = 32
        const val ESPERA_BARRAS = 700L
        /** Lo que tarda la animación de desbloqueo en dejar la barra de estado en su sitio. */
        const val GRACIA_MS = 1000L
    }
}
