package com.geol.pixelcaps.servicio

import android.content.Context
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.media.AudioRecordingConfiguration
import android.media.MediaRecorder
import android.os.Handler
import android.os.SystemClock
import com.geol.pixelcaps.estado.Arbitro
import com.geol.pixelcaps.estado.Camara
import com.geol.pixelcaps.estado.Microfono
import com.geol.pixelcaps.estado.TipoEstado

/**
 * Micrófono y cámara en uso por otras apps. Solo eventos del sistema (sin permisos ni sondeos):
 *  - AudioManager.AudioRecordingCallback: grabaciones activas (sin saber de qué app).
 *  - CameraManager.AvailabilityCallback: cámaras ocupadas.
 * Se espera un momento antes de mostrar algo: el desbloqueo facial usa la cámara un instante y
 * el asistente escucha el micrófono a ratos.
 */
class FuenteSensores(ctx: Context, private val arb: Arbitro, private val h: Handler) {

    private val audio = ctx.getSystemService(AudioManager::class.java)
    private val camaras = ctx.getSystemService(CameraManager::class.java)
    private val ocupadas = HashSet<String>()
    private var grabando = false

    private val mostrarMicrofono = Runnable {
        // En una llamada el micrófono es parte de la llamada: no se muestra aparte.
        if (grabando && arb.fijo(TipoEstado.LLAMADA) == null) arb.fijar(Microfono(SystemClock.elapsedRealtime()))
    }
    private val mostrarCamara = Runnable { if (ocupadas.isNotEmpty()) arb.fijar(Camara) }

    private val grabaciones = object : AudioManager.AudioRecordingCallback() {
        override fun onRecordingConfigChanged(lista: MutableList<AudioRecordingConfiguration>) = revisarMicrofono(lista)
    }

    private val disponibilidad = object : CameraManager.AvailabilityCallback() {
        override fun onCameraUnavailable(id: String) {
            if (!ocupadas.add(id)) return
            h.removeCallbacks(mostrarCamara)
            h.postDelayed(mostrarCamara, ESPERA_CAMARA_MS)
        }
        override fun onCameraAvailable(id: String) {
            // Al registrarse llegan todas como disponibles: no cambia nada.
            if (!ocupadas.remove(id) || ocupadas.isNotEmpty()) return
            h.removeCallbacks(mostrarCamara)
            arb.quitar(TipoEstado.CAMARA)
        }
    }

    private fun revisarMicrofono(lista: List<AudioRecordingConfiguration>) {
        val ahora = lista.any { !it.isClientSilenced && it.clientAudioSource in FUENTES }
        if (ahora == grabando) return
        grabando = ahora
        h.removeCallbacks(mostrarMicrofono)
        if (ahora) h.postDelayed(mostrarMicrofono, ESPERA_MICROFONO_MS) else arb.quitar(TipoEstado.MICROFONO)
    }

    fun iniciar() {
        audio.registerAudioRecordingCallback(grabaciones, h)
        revisarMicrofono(audio.activeRecordingConfigurations)
        camaras.registerAvailabilityCallback(disponibilidad, h)
    }

    fun detener() {
        audio.unregisterAudioRecordingCallback(grabaciones)
        camaras.unregisterAvailabilityCallback(disponibilidad)
        h.removeCallbacks(mostrarMicrofono); h.removeCallbacks(mostrarCamara)
    }

    private companion object {
        const val ESPERA_MICROFONO_MS = 800L
        const val ESPERA_CAMARA_MS = 1500L
        /** Grabar de verdad (no llamadas, que ya se ven como llamada, ni la escucha del asistente). */
        val FUENTES = setOf(
            MediaRecorder.AudioSource.DEFAULT, MediaRecorder.AudioSource.MIC, MediaRecorder.AudioSource.CAMCORDER,
            MediaRecorder.AudioSource.UNPROCESSED, MediaRecorder.AudioSource.VOICE_PERFORMANCE,
        )
    }
}
