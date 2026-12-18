package com.geol.pixelcaps.isla

import android.app.NotificationManager
import android.content.Context
import android.media.AudioManager
import android.os.SystemClock
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

/**
 * Toque suave de los avisos (cada destello de relámpago, cada choque de las ondas): 12 ms a
 * amplitud 60, o el "tick" del sistema si el motor no controla la amplitud. No vibra en
 * silencio ni con No molestar, y como vibración de notificación respeta la intensidad que el
 * usuario eligió en Ajustes de Android (si la apagó, no vibra).
 */
internal class VibraAviso(private val ctx: Context) {
    private val vibrador: Vibrator? = runCatching { ctx.getSystemService(VibratorManager::class.java)?.defaultVibrator }.getOrNull()
    private val audio = ctx.getSystemService(AudioManager::class.java)
    private val nm = ctx.getSystemService(NotificationManager::class.java)
    private val efecto: VibrationEffect? = vibrador?.let {
        if (it.hasAmplitudeControl()) VibrationEffect.createOneShot(DURACION_MS, AMPLITUD)
        else VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK)
    }
    private val atributos = VibrationAttributes.createForUsage(VibrationAttributes.USAGE_NOTIFICATION)
    private var ultimo = 0L

    /** Vibra si se puede. Devuelve true si el toque cuenta (aunque el sistema lo calle por ajustes). */
    fun toque(): Boolean {
        val v = vibrador ?: return false
        val e = efecto ?: return false
        val ahora = SystemClock.elapsedRealtime()
        if (ahora - ultimo < SEPARACION_MS) return false
        ultimo = ahora
        if (audio.ringerMode == AudioManager.RINGER_MODE_SILENT) return true
        val f = nm.currentInterruptionFilter
        if (f != NotificationManager.INTERRUPTION_FILTER_ALL && f != NotificationManager.INTERRUPTION_FILTER_UNKNOWN) return true
        runCatching { v.vibrate(e, atributos) }
        return true
    }

    private companion object {
        const val DURACION_MS = 12L
        const val AMPLITUD = 60
        /** Dos toques nunca más juntos que esto (no zumba). */
        const val SEPARACION_MS = 90L
    }
}
