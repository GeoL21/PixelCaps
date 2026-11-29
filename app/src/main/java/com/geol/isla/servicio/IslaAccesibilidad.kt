package com.geol.isla.servicio

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.util.Log
import android.view.View
import android.view.accessibility.AccessibilityEvent
import com.geol.isla.BuildConfig
import com.geol.isla.isla.Forma
import com.geol.isla.isla.Resortes
import com.geol.isla.isla.VentanaIsla
import com.geol.isla.isla.contenido.ContenidoPrueba

/**
 * Servicio de accesibilidad que aloja la ventana de la isla (TYPE_ACCESSIBILITY_OVERLAY).
 * Etapa 2: ventana, forma y resortes, con estados de prueba.
 */
class IslaAccesibilidad : AccessibilityService() {

    private var ventana: VentanaIsla? = null
    private var pildora: View? = null
    private var mensaje: View? = null
    private var tarjeta: View? = null
    private var formaActual: Forma? = null

    private val receptorPrueba = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            i.getStringExtra("velocidad")?.let { v ->
                Resortes.entries.firstOrNull { it.name.equals(v, true) }?.let { ventana?.vista?.resortes = it }
            }
            if (i.hasExtra("pausa")) ContenidoPrueba.barra.activa = !i.getBooleanExtra("pausa", false)
            if (i.hasExtra("progreso")) ContenidoPrueba.barra.progreso = i.getFloatExtra("progreso", 0f)
            i.getStringExtra("estado")?.let { probar(it) }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        Log.i(TAG, "Servicio de accesibilidad conectado")
        val v = VentanaIsla(this)
        v.agregar()
        ventana = v
        pildora = ContenidoPrueba.pildora(this)
        mensaje = ContenidoPrueba.mensaje(this)
        tarjeta = ContenidoPrueba.tarjeta(this)
        v.vista.registrar(pildora!!, v.geo.pildora)
        v.vista.registrar(mensaje!!, v.geo.mensaje)
        v.vista.registrar(tarjeta!!, v.geo.tarjeta)
        v.vista.alTocar = {
            when (formaActual) {
                v.geo.pildora -> probar("tarjeta")
                null -> Unit
                else -> probar("pildora")
            }
        }
        v.vista.alMantener = { probar("nada") }
        // La onda solo se anima con la tarjeta expandida y visible.
        v.vista.alCambiarVisible = { vista, visible ->
            if (vista === tarjeta) ContenidoPrueba.barra.enPantalla = visible
        }
        if (BuildConfig.DEBUG) {
            registerReceiver(receptorPrueba, IntentFilter(ACCION_PRUEBA), RECEIVER_EXPORTED)
        }
    }

    private fun probar(estado: String) {
        val v = ventana ?: return
        val g = v.geo
        when (estado) {
            "pildora" -> { formaActual = g.pildora; v.vista.mostrar(g.pildora, pildora) }
            "mensaje" -> { formaActual = g.mensaje; v.vista.mostrar(g.mensaje, mensaje) }
            "tarjeta" -> { formaActual = g.tarjeta; v.vista.mostrar(g.tarjeta, tarjeta) }
            else -> { formaActual = null; v.vista.ocultar() }
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        if (BuildConfig.DEBUG) runCatching { unregisterReceiver(receptorPrueba) }
        ventana?.quitar()
        ventana = null
        super.onDestroy()
    }

    companion object {
        private const val TAG = "Isla"
        const val ACCION_PRUEBA = "com.geol.isla.PRUEBA"
    }
}
