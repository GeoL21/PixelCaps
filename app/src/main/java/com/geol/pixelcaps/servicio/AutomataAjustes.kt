package com.geol.pixelcaps.servicio

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.Handler
import android.provider.Settings
import android.util.Log
import android.view.accessibility.AccessibilityNodeInfo

/**
 * Wi‑Fi, datos móviles y NFC no tienen una forma pública de encenderse desde otra app.
 *
 * En el Pixel el mosaico "Wi‑Fi" de los ajustes rápidos es en realidad "Internet" (apaga Wi‑Fi y
 * datos juntos) y no hay mosaicos de datos ni de NFC. Por eso se usan los paneles de Android,
 * que se abren al instante y traen un interruptor para cada cosa: se abre el panel, se toca
 * SOLO el interruptor pedido y se cierra. Si no se encuentra, el panel queda abierto para el
 * usuario.
 *
 * Bluetooth, Ubicación y Modo avión (que en Android 17 ya no está en el panel de Internet): se
 * toca su mosaico en los ajustes rápidos y, si no está, se abre su pantalla de ajustes y se toca
 * el interruptor principal. Si tampoco aparece, la pantalla queda abierta para el usuario.
 *
 * Solo se leen los nombres de los interruptores del panel y solo cuando el usuario tocó el
 * acceso en la isla (o al apagar el NFC a los 5 minutos); nada se guarda.
 */
class AutomataAjustes(private val svc: AccessibilityService, private val h: Handler) {

    enum class Interruptor { WIFI, DATOS, NFC, AVION, BLUETOOTH, UBICACION }

    /** Dónde se busca el interruptor: un panel de Android, los ajustes rápidos o una pantalla de Ajustes. */
    private enum class Etapa { PANEL, MOSAICO, PANTALLA }
    private var etapa = Etapa.PANEL

    private var ocupado = false
    private var objetivo = Interruptor.WIFI
    private var fin: (() -> Unit)? = null
    private var intentos = 0

    fun alternar(i: Interruptor, alTerminar: (() -> Unit)? = null) {
        if (ocupado) return
        ocupado = true; objetivo = i; fin = alTerminar; intentos = 0
        if (i == Interruptor.BLUETOOTH || i == Interruptor.UBICACION || i == Interruptor.AVION) {
            etapa = Etapa.MOSAICO
            if (!svc.performGlobalAction(AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS)) { abrirPantalla(); return }
            h.postDelayed(paso, PRIMERA_MOSAICO_MS)
            return
        }
        etapa = Etapa.PANEL
        val panel = if (i == Interruptor.NFC) Settings.Panel.ACTION_NFC else Settings.Panel.ACTION_INTERNET_CONNECTIVITY
        val ok = runCatching { svc.startActivity(Intent(panel).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
        if (!ok) { ocupado = false; fin = null; return }
        h.postDelayed(paso, PRIMERA_MS)
    }

    /** Sin mosaico en los ajustes rápidos: la pantalla de Ajustes de Bluetooth, Ubicación o Modo avión. */
    private fun abrirPantalla() {
        etapa = Etapa.PANTALLA; intentos = 0
        val accion = when (objetivo) {
            Interruptor.BLUETOOTH -> Settings.ACTION_BLUETOOTH_SETTINGS
            Interruptor.AVION -> Settings.ACTION_AIRPLANE_MODE_SETTINGS
            else -> Settings.ACTION_LOCATION_SOURCE_SETTINGS
        }
        val ok = runCatching { svc.startActivity(Intent(accion).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
        if (!ok) { ocupado = false; fin = null; return }
        h.postDelayed(paso, PRIMERA_PANTALLA_MS)
    }

    private val paso = object : Runnable {
        override fun run() {
            if (etapa == Etapa.MOSAICO && intentos++ > MAX_INTENTOS_MOSAICO) {
                // El mosaico no está en los ajustes rápidos: se cierran y se va a la pantalla de Ajustes.
                svc.performGlobalAction(AccessibilityService.GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE)
                h.postDelayed({ abrirPantalla() }, CERRAR_MS)
                return
            }
            if (etapa != Etapa.MOSAICO && intentos++ > MAX_INTENTOS) {
                // No se encontró el interruptor: el panel o la pantalla quedan abiertos para tocarlo a mano.
                Log.w("PixelCaps", "Panel: no se encontró el interruptor de $objetivo ($etapa)")
                ocupado = false; fin = null
                return
            }
            val raices = runCatching { svc.windows.mapNotNull { it.root } }.getOrDefault(emptyList())
                .filter { it.packageName in PAQUETES }
            val nodo = raices.firstNotNullOfOrNull { buscar(it) }
            if (nodo == null || !nodo.performAction(AccessibilityNodeInfo.ACTION_CLICK)) { h.postDelayed(this, ESPERA_MS); return }
            // Tocado: se deja ver el cambio un instante y se cierra el panel.
            h.postDelayed({
                svc.performGlobalAction(
                    if (etapa == Etapa.MOSAICO) AccessibilityService.GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE
                    else AccessibilityService.GLOBAL_ACTION_BACK,
                )
                h.postDelayed({ ocupado = false; fin?.invoke(); fin = null }, AVISO_MS)
            }, CERRAR_MS)
        }
    }

    /** El interruptor pedido dentro del panel. */
    private fun buscar(raiz: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        val nodos = todos(raiz).toList()
        if (etapa == Etapa.MOSAICO) {
            // El mosaico: un elemento pulsable cuyo nombre empieza con "Bluetooth", "Ubicación" o "Modo avión".
            val nombres = when (objetivo) { Interruptor.BLUETOOTH -> BLUETOOTH; Interruptor.AVION -> AVION; else -> UBICACION }
            val candidatos = nodos.filter { n ->
                nombres.any { normal(n.contentDescription).startsWith(it) || normal(n.text) == it }
            }
            // Primero el que se toca directamente (el mosaico): el ícono de la barra de estado también
            // se llama "Modo avión." y tocarlo abriría "Internet y redes".
            return candidatos.firstOrNull { it.isClickable && it.viewIdResourceName?.contains("tile") == true }
                ?: candidatos.firstOrNull { it.isClickable }
                ?: candidatos.firstNotNullOfOrNull { pulsable(it) }
        }
        if (etapa == Etapa.PANTALLA) {
            // El interruptor principal ("Usar Bluetooth", "Usar ubicación", "Modo avión") o el primero de la pantalla.
            val nombres = when (objetivo) { Interruptor.BLUETOOTH -> USAR_BLUETOOTH; Interruptor.AVION -> AVION; else -> USAR_UBICACION }
            val texto = nodos.firstOrNull { n -> nombres.any { normal(n.text).startsWith(it) } }
            texto?.let { interruptorCerca(it) ?: pulsable(it) }?.let { return it }
            return nodos.firstOrNull { it.isCheckable }?.let { pulsable(it) ?: it }
        }
        when (objetivo) {
            Interruptor.WIFI -> {
                nodos.firstOrNull { it.viewIdResourceName?.endsWith("wifi_toggle") == true }?.let { return pulsable(it) ?: it }
                val texto = nodos.firstOrNull { n -> WIFI.any { normal(n.text) == it || normal(n.contentDescription) == it } }
                return texto?.let { interruptorCerca(it) }
            }
            Interruptor.DATOS -> {
                nodos.firstOrNull { it.viewIdResourceName?.endsWith("mobile_toggle") == true }?.let { return pulsable(it) ?: it }
                val texto = nodos.firstOrNull { n -> DATOS.any { normal(n.text).startsWith(it) || normal(n.contentDescription).startsWith(it) } }
                texto?.let { interruptorCerca(it) }?.let { return it }
                // Sin el texto: el interruptor que no es el del Wi‑Fi ni el del modo avión (la fila de la SIM).
                val wifi = nodos.firstOrNull { n -> WIFI.any { normal(n.text) == it } }?.let { interruptorCerca(it) }
                val avion = nodos.firstOrNull { n -> AVION.any { normal(n.text).startsWith(it) } }?.let { interruptorCerca(it) }
                return nodos.filter { it.isCheckable }.map { pulsable(it) ?: it }.firstOrNull { it != wifi && it != avion }
            }
            Interruptor.AVION, Interruptor.BLUETOOTH, Interruptor.UBICACION -> return null
            Interruptor.NFC -> {
                val texto = nodos.firstOrNull { n -> NFC.any { normal(n.text).contains(it) } }
                texto?.let { interruptorCerca(it) }?.let { return it }
                return nodos.firstOrNull { it.isCheckable }?.let { pulsable(it) ?: it }
            }
        }
    }

    /** El interruptor de la misma fila que un texto (busca hacia arriba hasta 3 niveles). */
    private fun interruptorCerca(n: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        if (n.isCheckable) return pulsable(n) ?: n
        var p: AccessibilityNodeInfo? = n
        repeat(3) {
            p = p?.parent ?: return null
            todos(p!!).firstOrNull { it.isCheckable }?.let { return pulsable(it) ?: it }
        }
        return null
    }

    private fun pulsable(n: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        var p: AccessibilityNodeInfo? = n
        while (p != null) { if (p.isClickable) return p; p = p.parent }
        return null
    }

    private fun todos(raiz: AccessibilityNodeInfo): Sequence<AccessibilityNodeInfo> = sequence {
        val pila = ArrayDeque<AccessibilityNodeInfo>(); pila.add(raiz)
        var vistos = 0
        while (pila.isNotEmpty() && vistos++ < 1500) {
            val n = pila.removeFirst(); yield(n)
            for (i in 0 until n.childCount) n.getChild(i)?.let { pila.add(it) }
        }
    }

    private fun normal(s: CharSequence?) =
        s?.toString()?.replace('‑', '-')?.replace(' ', ' ')?.trim()?.lowercase() ?: ""

    private companion object {
        /** El panel de Internet lo muestra la interfaz del sistema; el de NFC, Ajustes. */
        val PAQUETES = setOf("com.android.systemui", "com.android.settings", "com.google.android.settings")
        const val PRIMERA_MS = 120L
        const val ESPERA_MS = 120L
        const val CERRAR_MS = 250L
        const val AVISO_MS = 600L
        const val MAX_INTENTOS = 18
        /** Los ajustes rápidos tardan un poco más en abrirse que un panel. */
        const val PRIMERA_MOSAICO_MS = 300L
        const val MAX_INTENTOS_MOSAICO = 6
        const val PRIMERA_PANTALLA_MS = 400L
        val BLUETOOTH = listOf("bluetooth")
        val UBICACION = listOf("ubicación", "location")
        val USAR_BLUETOOTH = listOf("usar bluetooth", "use bluetooth", "bluetooth")
        val USAR_UBICACION = listOf("usar ubicación", "use location", "ubicación", "location")
        val WIFI = listOf("wi-fi", "wifi")
        val DATOS = listOf("datos móviles", "mobile data", "datos")
        val AVION = listOf("modo avión", "airplane mode")
        val NFC = listOf("nfc")
    }
}
