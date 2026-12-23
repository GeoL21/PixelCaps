package com.geol.pixelcaps.servicio

import android.Manifest
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.core.content.edit
import com.geol.pixelcaps.config.Config
import com.geol.pixelcaps.estado.Dato
import java.util.Calendar

/**
 * Pasos del día con el contador de pasos del teléfono (un chip de bajo consumo que cuenta solo).
 * Ese contador suma desde que se encendió el teléfono, así que "hoy" se calcula restando el valor
 * de la medianoche: una alarma (no exacta, sin permisos extra) lo lee una vez al empezar el día.
 * Si esa lectura no llegó (teléfono apagado), cuenta desde la primera vez que se ve el dato hoy.
 * Si el teléfono se reinicia, se suma lo que ya llevaba el día.
 */
object Pasos {
    private const val PREFS = "pasos"
    private const val VENTANA_MS = 15 * 60_000L
    private const val ESPERA_SENSOR_MS = 5_000L

    class Lectura(val pasos: Long, /** Desde cuándo cuenta (inicio del día = desde la medianoche). */ val desde: Long)

    fun permitido(ctx: Context) =
        ctx.checkSelfPermission(Manifest.permission.ACTIVITY_RECOGNITION) == PackageManager.PERMISSION_GRANTED

    fun inicioHoy(): Long = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    private fun diaDe(ms: Long): Long = Calendar.getInstance().run {
        timeInMillis = ms
        get(Calendar.YEAR) * 1000L + get(Calendar.DAY_OF_YEAR)
    }

    private fun arranques(ctx: Context) = Settings.Global.getInt(ctx.contentResolver, Settings.Global.BOOT_COUNT, 0)

    /** Una lectura del contador: guarda lo necesario y devuelve los pasos de hoy. */
    fun registrar(ctx: Context, valor: Float, medianoche: Boolean = false): Lectura {
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val ahora = System.currentTimeMillis()
        val hoy = diaDe(ahora)
        val boot = arranques(ctx)
        var base = p.getFloat("base", 0f)
        var previo = p.getLong("previo", 0L)
        var desde = p.getLong("desde", 0L)
        val ultimo = p.getFloat("ultimo", 0f)
        when {
            medianoche || p.getLong("dia", -1L) != hoy -> {
                // Día nuevo: cuenta desde aquí (desde la medianoche si la alarma llegó a tiempo).
                base = valor; previo = 0L; desde = if (medianoche) inicioHoy() else ahora
            }
            p.getInt("boot", -1) != boot || valor < base -> {
                // Se reinició el teléfono: el contador volvió a cero; se guarda lo que ya iba del día.
                previo += (ultimo - base).toLong().coerceAtLeast(0L)
                base = 0f
            }
        }
        p.edit {
            putLong("dia", hoy); putFloat("base", base); putLong("previo", previo); putLong("desde", desde)
            putFloat("ultimo", valor); putInt("boot", boot)
        }
        return Lectura(previo + (valor - base).toLong().coerceAtLeast(0L), desde)
    }

    /** Lee el contador una vez (Android entrega el último valor al pedirlo) y lo suelta. */
    fun leerSensor(ctx: Context, listo: (Float?) -> Unit) {
        if (!permitido(ctx)) { listo(null); return }
        val sm = ctx.getSystemService(SensorManager::class.java)
        val sensor = sm?.getDefaultSensor(Sensor.TYPE_STEP_COUNTER) ?: run { listo(null); return }
        val h = Handler(Looper.getMainLooper())
        var hecho = false
        lateinit var oyente: SensorEventListener
        val tarde = Runnable { if (!hecho) { hecho = true; sm.unregisterListener(oyente); listo(null) } }
        oyente = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                if (hecho) return
                hecho = true
                h.removeCallbacks(tarde)
                sm.unregisterListener(this)
                listo(e.values[0])
            }
            override fun onAccuracyChanged(s: Sensor?, a: Int) = Unit
        }
        if (!sm.registerListener(oyente, sensor, SensorManager.SENSOR_DELAY_NORMAL, h)) { listo(null); return }
        h.postDelayed(tarde, ESPERA_SENSOR_MS)
    }

    private fun intento(ctx: Context) = PendingIntent.getBroadcast(
        ctx, 0, Intent(ctx, MedianochePasos::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** ¿Se usan los pasos? El dato encendido y el carrusel también. */
    fun enUso(a: com.geol.pixelcaps.config.Ajustes) = a.usarCarrusel && Dato.PASOS in a.datosActivos

    /** Alarma no exacta a la próxima medianoche (si el dato está encendido y con permiso). */
    fun programar(ctx: Context, activo: Boolean = enUso(Config.actual)) {
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        if (!permitido(ctx) || !activo) { am.cancel(intento(ctx)); return }
        val manana = Calendar.getInstance().apply {
            add(Calendar.DAY_OF_YEAR, 1)
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 5); set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        runCatching { am.setWindow(AlarmManager.RTC_WAKEUP, manana, VENTANA_MS, intento(ctx)) }
    }
}

/** Medianoche: una lectura del contador para empezar el día en cero, y la alarma de mañana. */
class MedianochePasos : BroadcastReceiver() {
    override fun onReceive(ctx: Context, i: Intent) {
        val app = ctx.applicationContext
        if (!Pasos.permitido(app)) return
        val fin = goAsync()
        Pasos.leerSensor(app) { v ->
            if (v != null) Pasos.registrar(app, v, medianoche = true)
            Pasos.programar(app)
            fin.finish()
        }
    }
}
