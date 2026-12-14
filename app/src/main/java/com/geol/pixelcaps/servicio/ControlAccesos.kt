package com.geol.pixelcaps.servicio

import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.wifi.WifiManager
import android.nfc.NfcAdapter
import android.os.Handler
import android.os.VibrationEffect
import android.os.VibratorManager
import android.provider.Settings
import android.telephony.TelephonyManager
import android.util.Log
import com.geol.pixelcaps.config.Acceso
import com.geol.pixelcaps.config.Config
import com.geol.pixelcaps.isla.contenido.AccionesAccesos
import com.geol.pixelcaps.isla.contenido.EstadoAccesos
import com.geol.pixelcaps.isla.contenido.Vibra
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Lo que hacen los accesos de la isla expandida en el sistema: brillo, volumen multimedia,
 * linterna (con intensidad), Wi‑Fi / datos / NFC (desde los ajustes rápidos) y Wallet.
 */
class ControlAccesos(
    private val ctx: Context,
    private val h: Handler,
    private val automata: AutomataAjustes,
    /** Cambió la linterna (encendida o intensidad) fuera de la isla: se repinta si está abierta. */
    private val alCambiar: (EstadoAccesos) -> Unit,
) : AccionesAccesos {

    private val audio = ctx.getSystemService(AudioManager::class.java)
    private val camaras = ctx.getSystemService(CameraManager::class.java)
    private val vibrador = ctx.getSystemService(VibratorManager::class.java).defaultVibrator

    /** Cámara trasera con flash (la de la linterna) y su intensidad máxima. */
    private val linternaId: String? = runCatching {
        camaras.cameraIdList.firstOrNull { id ->
            val c = camaras.getCameraCharacteristics(id)
            c.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true &&
                c.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
        }
    }.getOrNull()
    private val nivelMax: Int = linternaId?.let {
        runCatching { camaras.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_STRENGTH_MAXIMUM_LEVEL) }.getOrNull()
    } ?: 1

    /**
     * Las escrituras al sistema (brillo, volumen, intensidad de la linterna) son llamadas a
     * Android que tardan unos milisegundos: van en un hilo aparte para no frenar la isla mientras
     * se desliza. Si llegan varias seguidas, solo se aplica la última.
     */
    private val hilo = android.os.HandlerThread("PixelCapsAccesos").apply { start() }
    private val fondo = Handler(hilo.looper)
    @Volatile private var brilloPendiente = -1
    @Volatile private var modoManualPendiente = false
    @Volatile private var volumenPendiente = -1
    @Volatile private var activarSonido = false
    @Volatile private var nivelPendiente = -1
    private var maxVolumen = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
    private var puedeEscribirAjustes = Settings.System.canWrite(ctx)
    private var modoManual = false

    private val escribirBrillo = Runnable {
        val cr = ctx.contentResolver
        if (modoManualPendiente) {
            modoManualPendiente = false
            Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
        }
        val v = brilloPendiente
        if (v > 0) runCatching { Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS, v) }
    }
    private val escribirVolumen = Runnable {
        if (activarSonido) { activarSonido = false; audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_UNMUTE, 0) }
        val v = volumenPendiente
        if (v >= 0) audio.setStreamVolume(AudioManager.STREAM_MUSIC, v, 0)
    }
    private val escribirLinterna = Runnable {
        val id = linternaId ?: return@Runnable
        val n = nivelPendiente
        if (n > 0) runCatching { camaras.turnOnTorchWithStrengthLevel(id, n) }
    }

    private var linternaEncendida = false
    private var linternaNivel = nivelMax

    private val oyenteLinterna = object : CameraManager.TorchCallback() {
        override fun onTorchModeChanged(id: String, encendida: Boolean) {
            if (id != linternaId) return
            linternaEncendida = encendida
            if (escuchando) alCambiar(leer())
        }
        override fun onTorchStrengthLevelChanged(id: String, nivel: Int) {
            if (id != linternaId) return
            linternaNivel = nivel
        }
    }

    /**
     * Brillo y volumen cambiados por el sistema (por ejemplo, el brillo automático ajustándose):
     * la isla abierta se repinta al momento, sin cerrarla y abrirla.
     */
    private val oyenteAjustes = object : android.database.ContentObserver(h) {
        // Agrupados: mientras se desliza llegan muchos cambios seguidos; se lee una vez al final.
        override fun onChange(propio: Boolean) { h.removeCallbacks(releer); h.postDelayed(releer, 180) }
    }

    /** Con la isla cerrada no se escucha nada: ni el brillo automático ni la linterna despiertan a la app. */
    private var escuchando = false

    override fun escuchar(si: Boolean) {
        if (si == escuchando) return
        escuchando = si
        if (si) {
            val cr = ctx.contentResolver
            for (u in listOf(Settings.System.SCREEN_BRIGHTNESS, Settings.System.SCREEN_BRIGHTNESS_MODE, "volume_music_speaker")) {
                runCatching { cr.registerContentObserver(Settings.System.getUriFor(u), false, oyenteAjustes) }
            }
        } else {
            runCatching { ctx.contentResolver.unregisterContentObserver(oyenteAjustes) }
            h.removeCallbacks(releer)
        }
    }

    /** La linterna se sigue siempre (solo avisa al encenderse o apagarse): el acceso único la necesita. */
    fun iniciar() { runCatching { camaras.registerTorchCallback(oyenteLinterna, h) } }

    fun detener() {
        h.removeCallbacks(confirmar); esperados.clear()
        escuchar(false)
        runCatching { camaras.unregisterTorchCallback(oyenteLinterna) }
        hilo.quitSafely()
    }

    /** Tras pasar a automático, Android ajusta el brillo con una transición: se vuelve a leer unas veces. */
    private val releer = Runnable { alCambiar(leer()) }

    // ---- Estado ----

    @android.annotation.SuppressLint("MissingPermission") // isDataEnabled va en runCatching con respaldo
    override fun leer(): EstadoAccesos {
        val cr = ctx.contentResolver
        val auto = Settings.System.getInt(cr, Settings.System.SCREEN_BRIGHTNESS_MODE, 1) == Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC
        modoManual = !auto
        puedeEscribirAjustes = Settings.System.canWrite(ctx)
        maxVolumen = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val valor = Settings.System.getInt(cr, Settings.System.SCREEN_BRIGHTNESS, 128)
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val ahora = android.os.SystemClock.uptimeMillis()
        /** Lo que eligió el usuario manda hasta que Android lo confirme (o pase el tiempo). */
        fun aj(a: com.geol.pixelcaps.config.Acceso, real: Boolean): Boolean {
            val e = esperados[a] ?: return real
            if (real == e.first || ahora > e.second) { esperados.remove(a); return real }
            return e.first
        }
        return EstadoAccesos(
            brilloAuto = auto,
            brillo = linealAGamma((valor - 1) / 254f) * 100f,
            volumen = audio.getStreamVolume(AudioManager.STREAM_MUSIC) * 100f / max,
            silencio = (audio.isStreamMute(AudioManager.STREAM_MUSIC) || audio.getStreamVolume(AudioManager.STREAM_MUSIC) == 0)
                .also { silenciado = audio.isStreamMute(AudioManager.STREAM_MUSIC) },
            linterna = linternaEncendida,
            linternaPct = (linternaId?.takeIf { nivelMax > 1 }?.let { runCatching { camaras.getTorchStrengthLevel(it) }.getOrNull() }
                ?: linternaNivel) * 100f / nivelMax,
            linternaGradual = nivelMax > 1,
            wifi = aj(com.geol.pixelcaps.config.Acceso.WIFI, leerReal(com.geol.pixelcaps.config.Acceso.WIFI)),
            datos = aj(com.geol.pixelcaps.config.Acceso.DATOS, leerReal(com.geol.pixelcaps.config.Acceso.DATOS)),
            nfc = aj(com.geol.pixelcaps.config.Acceso.WALLET, leerReal(com.geol.pixelcaps.config.Acceso.WALLET)),
            bluetooth = aj(com.geol.pixelcaps.config.Acceso.BLUETOOTH, leerReal(com.geol.pixelcaps.config.Acceso.BLUETOOTH)),
            ubicacion = aj(com.geol.pixelcaps.config.Acceso.UBICACION, leerReal(com.geol.pixelcaps.config.Acceso.UBICACION)),
            avion = aj(com.geol.pixelcaps.config.Acceso.AVION, leerReal(com.geol.pixelcaps.config.Acceso.AVION)),
            bloqueado = ctx.getSystemService(android.app.KeyguardManager::class.java).isKeyguardLocked,
        )
    }

    // ---- Brillo (pide "Modificar ajustes del sistema") ----

    private fun puedeEscribir(): Boolean {
        if (Settings.System.canWrite(ctx)) return true
        // Sin permiso: se abre la pantalla para concederlo.
        runCatching {
            ctx.startActivity(
                Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, android.net.Uri.parse("package:${ctx.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
        return false
    }

    override fun brilloAutomatico(si: Boolean) {
        if (!puedeEscribir()) return
        puedeEscribirAjustes = true
        ultimoBrillo = -1
        modoManual = !si
        Settings.System.putInt(
            ctx.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE,
            if (si) Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC else Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL,
        )
        h.removeCallbacks(releer)
        for (ms in longArrayOf(150, 450, 900, 1600)) h.postDelayed(releer, ms)
    }

    private var avisoPermiso = false
    private var ultimoBrillo = -1
    private var ultimoVolumen = -1

    override fun brillo(pct: Float) {
        if (!puedeEscribirAjustes) {
            puedeEscribirAjustes = Settings.System.canWrite(ctx)
            if (!puedeEscribirAjustes) { if (!avisoPermiso) { avisoPermiso = true; puedeEscribir() }; return }
        }
        avisoPermiso = false
        val lineal = gammaALineal(pct / 100f)
        val v = (1 + lineal * 254f).roundToInt().coerceIn(1, 255)
        if (v == ultimoBrillo) return // mismo nivel: no se molesta al sistema en cada movimiento del dedo
        ultimoBrillo = v
        if (!modoManual) { modoManual = true; modoManualPendiente = true }
        brilloPendiente = v
        fondo.removeCallbacks(escribirBrillo)
        fondo.post(escribirBrillo)
    }

    // ---- Volumen multimedia ----

    /** Se sabe sin preguntar a Android en cada movimiento del dedo. */
    private var silenciado = false

    override fun silenciar(si: Boolean) {
        silenciado = si
        ultimoVolumen = -1
        audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, if (si) AudioManager.ADJUST_MUTE else AudioManager.ADJUST_UNMUTE, 0)
    }

    override fun volumen(pct: Float) {
        val i = (pct / 100f * maxVolumen).roundToInt().coerceIn(0, maxVolumen)
        // El volumen tiene pocos pasos (~25): solo se cambia cuando el dedo pasa a otro paso.
        if (i == ultimoVolumen && !silenciado) return
        ultimoVolumen = i
        if (silenciado) { activarSonido = true; silenciado = false }
        volumenPendiente = i
        fondo.removeCallbacks(escribirVolumen)
        fondo.post(escribirVolumen)
    }

    // ---- Linterna ----

    private fun nivelDe(pct: Float) = (pct / 100f * nivelMax).roundToInt().coerceIn(1, nivelMax)

    override fun linterna(si: Boolean, pct: Float) {
        val id = linternaId ?: return
        runCatching {
            if (si && nivelMax > 1) camaras.turnOnTorchWithStrengthLevel(id, nivelDe(pct))
            else camaras.setTorchMode(id, si)
        }.onFailure { Log.w("PixelCaps", "Linterna: ${it.message}") }
    }

    override fun intensidadLinterna(pct: Float) {
        val id = linternaId ?: return
        if (nivelMax <= 1) { linterna(true, pct); return }
        val n = nivelDe(pct)
        if (n == linternaNivel && linternaEncendida) return
        linternaNivel = n
        nivelPendiente = n
        fondo.removeCallbacks(escribirLinterna)
        fondo.post(escribirLinterna)
    }

    // ---- Wi‑Fi, datos y NFC (ajustes rápidos) y Wallet ----

    /** Estado real de un interruptor, tal como lo dice Android ahora (si falta un permiso, cuenta como apagado). */
    @android.annotation.SuppressLint("MissingPermission")
    private fun leerReal(a: Acceso): Boolean = when (a) {
        // "Encendiendo" cuenta como encendido: el Wi‑Fi tarda un momento en quedar listo.
        Acceso.WIFI -> runCatching {
            val w = ctx.getSystemService(WifiManager::class.java)
            w.isWifiEnabled || w.wifiState == WifiManager.WIFI_STATE_ENABLING
        }.getOrDefault(false)
        Acceso.DATOS -> runCatching { ctx.getSystemService(TelephonyManager::class.java).isDataEnabled }
            .getOrElse { Settings.Global.getInt(ctx.contentResolver, "mobile_data", 0) == 1 }
        Acceso.WALLET -> runCatching { NfcAdapter.getDefaultAdapter(ctx)?.isEnabled == true }.getOrDefault(false)
        Acceso.BLUETOOTH -> runCatching { ctx.getSystemService(android.bluetooth.BluetoothManager::class.java)?.adapter?.isEnabled == true }.getOrDefault(false)
        Acceso.UBICACION -> runCatching { ctx.getSystemService(android.location.LocationManager::class.java).isLocationEnabled }.getOrDefault(false)
        Acceso.AVION -> Settings.Global.getInt(ctx.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0) == 1
        else -> false
    }

    /**
     * Lo que el usuario eligió en la isla y todavía no se ve en Android (valor y hasta cuándo se
     * espera). Así el botón no parpadea mientras el Wi‑Fi o el Bluetooth terminan de encenderse.
     */
    private val esperados = HashMap<Acceso, Pair<Boolean, Long>>()

    /**
     * Mientras haya algo sin confirmar, se mira cada [CONFIRMAR_MS] SOLO ese interruptor (una
     * consulta barata); el estado completo se relee una vez, cuando Android lo confirma o vence.
     */
    private val confirmar = object : Runnable {
        override fun run() {
            val ahora = android.os.SystemClock.uptimeMillis()
            val listo = esperados.any { (a, e) -> leerReal(a) == e.first || ahora > e.second }
            if (listo) alCambiar(leer()) // leer() quita los confirmados o vencidos
            if (esperados.isNotEmpty()) h.postDelayed(this, CONFIRMAR_MS)
        }
    }

    private fun esperar(a: Acceso) {
        val real = leerReal(a)
        val actual = esperados[a]?.first ?: real
        val nuevo = !actual
        // Dos toques seguidos al mismo: vuelve a como estaba, no hay nada que esperar.
        if (nuevo == real) esperados.remove(a) else esperados[a] = nuevo to (android.os.SystemClock.uptimeMillis() + ESPERA_CONFIRMACION_MS)
        h.removeCallbacks(confirmar)
        h.postDelayed(confirmar, CONFIRMAR_MS)
    }

    override fun alternar(a: Acceso) {
        if (a != Acceso.WALLET || !ctx.getSystemService(android.app.KeyguardManager::class.java).isKeyguardLocked) esperar(a)
        when (a) {
            Acceso.WIFI -> automata.alternar(AutomataAjustes.Interruptor.WIFI) { alCambiar(leer()) }
            Acceso.DATOS -> automata.alternar(AutomataAjustes.Interruptor.DATOS) { alCambiar(leer()) }
            Acceso.AVION -> automata.alternar(AutomataAjustes.Interruptor.AVION) { alCambiar(leer()) }
            Acceso.BLUETOOTH -> automata.alternar(AutomataAjustes.Interruptor.BLUETOOTH) { alCambiar(leer()) }
            Acceso.UBICACION -> automata.alternar(AutomataAjustes.Interruptor.UBICACION) { alCambiar(leer()) }
            Acceso.WALLET -> {
                // Segunda barrera: con el teléfono bloqueado el NFC (pagos) nunca se toca.
                if (ctx.getSystemService(android.app.KeyguardManager::class.java).isKeyguardLocked) return
                val antes = leer().nfc
                automata.alternar(AutomataAjustes.Interruptor.NFC) {
                    // Encendido desde la isla: se apaga solo a los 5 minutos. Apagado: sin temporizador.
                    val ahora = leer().nfc
                    if (ahora && !antes) TemporizadorNfc.programar(ctx) else if (!ahora) TemporizadorNfc.cancelar(ctx)
                    alCambiar(leer())
                }
            }
            else -> Unit
        }
    }

    override fun abrirWallet() {
        if (ctx.getSystemService(android.app.KeyguardManager::class.java).isKeyguardLocked) return
        val i = ctx.packageManager.getLaunchIntentForPackage(WALLET)
            ?: Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://pay.google.com"))
        runCatching { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    // ---- Vibración suave ----

    override fun vibrar(v: Vibra) {
        val escala = Config.actual.vibracionAccesos.escala
        val (primitiva, factor) = when (v) {
            Vibra.TOQUE -> VibrationEffect.Composition.PRIMITIVE_TICK to 1f
            Vibra.MANTENER -> VibrationEffect.Composition.PRIMITIVE_CLICK to 0.8f
            Vibra.PASO -> VibrationEffect.Composition.PRIMITIVE_TICK to 0.45f
            Vibra.DESLIZAR -> VibrationEffect.Composition.PRIMITIVE_CLICK to 2.0f
        }
        val efecto = if (vibrador.areAllPrimitivesSupported(primitiva)) {
            VibrationEffect.startComposition().addPrimitive(primitiva, (escala * factor).coerceIn(0.05f, 1f)).compose()
        } else {
            VibrationEffect.createPredefined(if (v == Vibra.MANTENER) VibrationEffect.EFFECT_CLICK else VibrationEffect.EFFECT_TICK)
        }
        runCatching { vibrador.vibrate(efecto) }
    }

    private companion object {
        const val WALLET = "com.google.android.apps.walletnfcrel"

        // Curva de la barra de brillo de Android (BrightnessUtils): la barra va en "gamma"
        // (como la ve el ojo) y el ajuste del sistema en lineal.
        const val R = 0.5f
        const val A = 0.17883277f
        const val B = 0.28466892f
        const val C = 0.55991073f

        fun gammaALineal(g: Float): Float {
            val v = g.coerceIn(0f, 1f)
            val r = if (v <= R) (v / R) * (v / R) else exp((v - C) / A) + B
            return (r / 12f).coerceIn(0f, 1f)
        }

        fun linealAGamma(l: Float): Float {
            val n = l.coerceIn(0f, 1f) * 12f
            return (if (n <= 1f) sqrt(n) * R else A * ln(n - B) + C).coerceIn(0f, 1f)
        }
    }
}

/** Cada cuánto se mira si Android ya aplicó lo elegido en la isla. */
private const val CONFIRMAR_MS = 300L
/** Hasta cuándo manda lo elegido en la isla si Android no lo confirma (luego se muestra lo real). */
private const val ESPERA_CONFIRMACION_MS = 8000L
