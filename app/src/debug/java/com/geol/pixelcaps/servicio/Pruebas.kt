package com.geol.pixelcaps.servicio

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.util.Log
import com.geol.pixelcaps.config.Ajustes
import com.geol.pixelcaps.isla.Resortes
import org.json.JSONObject

/**
 * SOLO EN LA VERSIÓN DE DEPURACIÓN (src/debug): receptor para probar la isla por adb.
 * La versión final usa src/release/…/Pruebas.kt, que no hace nada: allí no existe ningún
 * receptor que otra app pueda llamar.
 *
 *   adb shell am broadcast -a com.geol.pixelcaps.PRUEBA --es estado musica|llamada|tiempo|…|nada
 *   adb shell am broadcast -a com.geol.pixelcaps.PRUEBA --es velocidad suave|normal|rapido
 *   adb shell "am broadcast -a com.geol.pixelcaps.PRUEBA --es ajustes '{\"ondaAltura\":5}'"
 *   adb shell am broadcast -a com.geol.pixelcaps.PRUEBA --ez restaurar true
 *   adb shell am broadcast -a com.geol.pixelcaps.PRUEBA --es mensaje "Laura|¿Ya saliste?"
 */
object Pruebas {
    private const val ACCION = "com.geol.pixelcaps.PRUEBA"

    fun conectar(s: ServicioAccesibilidad): () -> Unit {
        val receptor = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                i.getStringExtra("velocidad")?.let { v ->
                    Resortes.entries.firstOrNull { it.name.equals(v, true) }?.let { s.pruebaVelocidad(it) }
                }
                i.getStringExtra("ajustes")?.let { parche ->
                    val p = runCatching { JSONObject(parche) }.getOrNull()
                    if (p == null) { Log.w("PixelCaps", "Prueba: JSON inválido"); return@let }
                    s.pruebaAjustes { a ->
                        val base = a.aJson()
                        for (k in p.keys()) {
                            val v = p.get(k)
                            val actual = base.optJSONObject(k)
                            if (v is JSONObject && actual != null) for (k2 in v.keys()) actual.put(k2, v.get(k2))
                            else base.put(k, v)
                        }
                        Ajustes.deJson(base)
                    }
                }
                if (i.getBooleanExtra("restaurar", false)) s.pruebaAjustes { Ajustes.POR_DEFECTO }
                if (i.getBooleanExtra("info", false)) Log.i("PixelCaps", "Diagnóstico: ${s.diagnostico()}")
                i.getStringExtra("estado")?.let { s.probar(it) }
                // Mensaje simulado tipo WhatsApp (con respuesta): --es mensaje "Nombre|texto"
                i.getStringExtra("mensaje")?.let { MensajePrueba.publicar(c, it) }
            }
        }
        s.registerReceiver(receptor, IntentFilter(ACCION), Context.RECEIVER_EXPORTED)
        return { runCatching { s.unregisterReceiver(receptor) } }
    }
}
