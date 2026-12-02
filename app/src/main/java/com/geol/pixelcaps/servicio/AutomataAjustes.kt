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
 * Solo se leen los nombres de los interruptores del panel y solo cuando el usuario tocó el
 * acceso en la isla (o al apagar el NFC a los 5 minutos); nada se guarda.
 */
class AutomataAjustes(private val svc: AccessibilityService, private val h: Handler) {

    enum class Interruptor { WIFI, DATOS, NFC }

    private var ocupado = false
    private var objetivo = Interruptor.WIFI
    private var fin: (() -> Unit)? = null
    private var intentos = 0

    fun alternar(i: Interruptor, alTerminar: (() -> Unit)? = null) {
        if (ocupado) return
        ocupado = true; objetivo = i; fin = alTerminar; intentos = 0
        val panel = if (i == Interruptor.NFC) Settings.Panel.ACTION_NFC else Settings.Panel.ACTION_INTERNET_CONNECTIVITY
        val ok = runCatching { svc.startActivity(Intent(panel).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
        if (!ok) { ocupado = false; fin = null; return }
        h.postDelayed(paso, PRIMERA_MS)
    }

    private val paso = object : Runnable {
        override fun run() {
            if (intentos++ > MAX_INTENTOS) {
                // No se encontró el interruptor: el panel queda abierto para tocarlo a mano.
                Log.w("PixelCaps", "Panel: no se encontró el interruptor de $objetivo")
                ocupado = false; fin = null
                return
            }
            val raices = runCatching { svc.windows.mapNotNull { it.root } }.getOrDefault(emptyList())
                .filter { it.packageName in PAQUETES }
            val nodo = raices.firstNotNullOfOrNull { buscar(it) }
            if (nodo == null || !nodo.performAction(AccessibilityNodeInfo.ACTION_CLICK)) { h.postDelayed(this, ESPERA_MS); return }
            // Tocado: se deja ver el cambio un instante y se cierra el panel.
            h.postDelayed({
                svc.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
                h.postDelayed({ ocupado = false; fin?.invoke(); fin = null }, AVISO_MS)
            }, CERRAR_MS)
        }
    }

    /** El interruptor pedido dentro del panel. */
    private fun buscar(raiz: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        val nodos = todos(raiz).toList()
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
        val WIFI = listOf("wi-fi", "wifi")
        val DATOS = listOf("datos móviles", "mobile data", "datos")
        val AVION = listOf("modo avión", "airplane mode")
        val NFC = listOf("nfc")
    }
}
