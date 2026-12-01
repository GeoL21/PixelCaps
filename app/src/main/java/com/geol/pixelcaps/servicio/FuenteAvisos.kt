package com.geol.pixelcaps.servicio

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationManager
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Handler
import android.os.SystemClock
import com.geol.pixelcaps.estado.Arbitro
import com.geol.pixelcaps.estado.Avisos

/**
 * Avisos breves del sistema, todos por eventos (sin sondeos):
 *  - Modo de sonido (silencio / vibración / timbre): RINGER_MODE_CHANGED.
 *  - No molestar: ACTION_INTERRUPTION_FILTER_CHANGED.
 *  - Desbloqueo: USER_PRESENT.
 *  - Auriculares: AudioDeviceCallback (sin permisos). La batería, si el auricular la informa
 *    y el usuario dio "Dispositivos cercanos".
 */
class FuenteAvisos(
    private val ctx: Context,
    private val arb: Arbitro,
    private val h: Handler,
    /** ¿La isla está suspendida (pantalla de bloqueo, pantalla completa…)? */
    private val suspendida: () -> Boolean,
) {

    private val audio = ctx.getSystemService(AudioManager::class.java)
    private val nm = ctx.getSystemService(NotificationManager::class.java)

    private var modo = audio.ringerMode
    private var noMolestar = nm.currentInterruptionFilter.let { it != NotificationManager.INTERRUPTION_FILTER_ALL && it != NotificationManager.INTERRUPTION_FILTER_UNKNOWN }
    private var cambioNoMolestar = 0L
    private var registradoEn = 0L

    private var auricular: String? = null
    private var auricularEn = 0L

    /** El aviso de sonido espera un momento: si No molestar cambió a la vez, gana ese. */
    private val avisoSonido = Runnable {
        if (SystemClock.elapsedRealtime() - cambioNoMolestar < IGNORAR_SONIDO_MS) return@Runnable
        arb.temporal(Avisos.sonido(ctx, modo))
    }

    private val receptor = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            when (i.action) {
                AudioManager.RINGER_MODE_CHANGED_ACTION -> {
                    if (isInitialStickyBroadcast) return
                    val m = audio.ringerMode
                    if (m == modo) return
                    modo = m
                    h.removeCallbacks(avisoSonido)
                    h.postDelayed(avisoSonido, ESPERA_SONIDO_MS)
                }
                NotificationManager.ACTION_INTERRUPTION_FILTER_CHANGED -> {
                    val f = nm.currentInterruptionFilter
                    val activo = f != NotificationManager.INTERRUPTION_FILTER_ALL && f != NotificationManager.INTERRUPTION_FILTER_UNKNOWN
                    if (activo == noMolestar) return
                    noMolestar = activo
                    cambioNoMolestar = SystemClock.elapsedRealtime()
                    h.removeCallbacks(avisoSonido)
                    modo = audio.ringerMode
                    arb.temporal(Avisos.noMolestar(ctx, activo))
                }
                // Android avisa antes de que termine la animación de la pantalla de bloqueo, con la
                // isla aún suspendida: el candado espera a que la isla vuelva (ver [islaActiva]).
                Intent.ACTION_USER_PRESENT -> revisarBloqueo()
                Intent.ACTION_SCREEN_ON, Intent.ACTION_SCREEN_OFF -> bloqueado = km.isKeyguardLocked
                ACCION_BATERIA_BT -> {
                    val d = dispositivo(i) ?: return
                    if (d.address != auricular || SystemClock.elapsedRealtime() - auricularEn > ESPERA_BATERIA_MS) return
                    val nivel = i.getIntExtra(EXTRA_NIVEL_BT, -1)
                    if (nivel in 0..100) arb.temporal(Avisos.auriculares(ctx, nivel))
                }
            }
        }
    }

    private val dispositivos = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(agregados: Array<out AudioDeviceInfo>) {
            val ahora = SystemClock.elapsedRealtime()
            // Al registrarse llegan los que ya estaban conectados: no son una conexión nueva.
            if (ahora - registradoEn < IGNORAR_INICIALES_MS) return
            val d = agregados.firstOrNull { it.isSink && it.type in AURICULARES } ?: return
            val clave = d.address.ifEmpty { d.productName.toString() }
            if (clave == auricular && ahora - auricularEn < REPETIDO_MS) return // A2DP y BLE llegan juntos
            auricular = clave; auricularEn = ahora
            val nivel = if (d.type in BLUETOOTH) bateria(d.address) else -1
            arb.temporal(Avisos.auriculares(ctx, nivel))
        }
    }

    private var desbloqueoEn = 0L
    private val km = ctx.getSystemService(android.app.KeyguardManager::class.java)
    private var bloqueado = km.isKeyguardLocked

    /**
     * En Android 17 USER_PRESENT no llega a esta app: el desbloqueo se detecta al cambiar las
     * ventanas (evento de accesibilidad que ya se recibe), viendo si el bloqueo pasó de sí a no.
     */
    fun revisarBloqueo() {
        val ahora = km.isKeyguardLocked
        if (bloqueado && !ahora) {
            if (suspendida()) desbloqueoEn = SystemClock.elapsedRealtime() else arb.temporal(Avisos.desbloqueo())
        }
        bloqueado = ahora
    }

    /** La isla dejó de estar suspendida: si se acaba de desbloquear, se muestra el candado. */
    fun islaActiva() {
        if (desbloqueoEn == 0L) return
        val reciente = SystemClock.elapsedRealtime() - desbloqueoEn < ESPERA_DESBLOQUEO_MS
        desbloqueoEn = 0L
        if (reciente) arb.temporal(Avisos.desbloqueo())
    }

    fun iniciar() {
        registradoEn = SystemClock.elapsedRealtime()
        val f = IntentFilter().apply {
            addAction(AudioManager.RINGER_MODE_CHANGED_ACTION)
            addAction(NotificationManager.ACTION_INTERRUPTION_FILTER_CHANGED)
            addAction(Intent.ACTION_USER_PRESENT)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(ACCION_BATERIA_BT)
        }
        // Son difusiones del sistema: llegan aunque el receptor no esté exportado.
        ctx.registerReceiver(receptor, f, Context.RECEIVER_NOT_EXPORTED)
        audio.registerAudioDeviceCallback(dispositivos, h)
    }

    fun detener() {
        runCatching { ctx.unregisterReceiver(receptor) }
        audio.unregisterAudioDeviceCallback(dispositivos)
        h.removeCallbacks(avisoSonido)
    }

    private fun permisoBt() = ctx.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED

    /** Batería del auricular si ya la conoce el sistema; si no, -1 (puede llegar después por difusión). */
    @SuppressLint("MissingPermission", "DiscouragedPrivateApi")
    private fun bateria(direccion: String): Int {
        if (!permisoBt() || direccion.isEmpty()) return -1
        return runCatching {
            val bt = ctx.getSystemService(BluetoothManager::class.java).adapter.getRemoteDevice(direccion)
            BluetoothDevice::class.java.getMethod("getBatteryLevel").invoke(bt) as Int
        }.getOrDefault(-1).takeIf { it in 0..100 } ?: -1
    }

    private fun dispositivo(i: Intent): BluetoothDevice? =
        i.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)

    private companion object {
        const val ACCION_BATERIA_BT = "android.bluetooth.device.action.BATTERY_LEVEL_CHANGED"
        const val EXTRA_NIVEL_BT = "android.bluetooth.device.extra.BATTERY_LEVEL"
        const val ESPERA_SONIDO_MS = 250L
        const val IGNORAR_SONIDO_MS = 800L
        const val IGNORAR_INICIALES_MS = 1500L
        const val REPETIDO_MS = 5000L
        const val ESPERA_BATERIA_MS = 8000L
        const val ESPERA_DESBLOQUEO_MS = 4000L
        val BLUETOOTH = setOf(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_BLE_HEADSET)
        val AURICULARES = BLUETOOTH + setOf(
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_USB_HEADSET,
        )
    }
}
