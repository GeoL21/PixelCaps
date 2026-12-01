package com.geol.pixelcaps.servicio

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.Handler
import android.provider.Settings
import android.util.Log
import android.view.accessibility.AccessibilityNodeInfo

/**
 * Wi‑Fi, datos móviles y NFC no tienen una forma pública de encenderse desde otra app. Igual que
 * haría el usuario: abre los ajustes rápidos, toca el interruptor y los cierra. Si no lo
 * encuentra (o algo falla), abre el panel de Android como respaldo.
 *
 * Solo se leen los nombres de los interruptores de los ajustes rápidos y solo cuando el usuario
 * tocó el acceso en la isla; nada se guarda.
 */
class AutomataAjustes(private val svc: AccessibilityService, private val h: Handler) {

    enum class Interruptor { WIFI, DATOS, NFC }

    private var ocupado = false
    private var objetivo = Interruptor.WIFI
    private var fin: (() -> Unit)? = null
    private var intentos = 0
    /** Ya se tocó el mosaico "Internet": ahora se busca el interruptor en su panel. */
    private var enPanel = false

    fun alternar(i: Interruptor, alTerminar: (() -> Unit)? = null) {
        if (ocupado) return
        ocupado = true; objetivo = i; fin = alTerminar; intentos = 0; enPanel = false
        if (!svc.performGlobalAction(AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS)) { fallar(); return }
        h.postDelayed(paso, ESPERA_MS)
    }

    private val paso = object : Runnable {
        override fun run() {
            if (intentos++ > MAX_INTENTOS) { fallar(); return }
            val raices = runCatching { svc.windows.mapNotNull { it.root } }.getOrDefault(emptyList())
                .filter { it.packageName == SYSTEMUI }
            val nodo = raices.firstNotNullOfOrNull { buscar(it) }
            if (nodo == null) { h.postDelayed(this, ESPERA_MS); return }
            if (!tocar(nodo)) { fallar(); return }
            if (nodo.second) {
                // Era el mosaico "Internet": se abre su panel y ahí está el interruptor.
                enPanel = true; intentos = 0
                h.postDelayed(this, ESPERA_MS * 2)
                return
            }
            h.postDelayed({ cerrar(); terminar() }, CERRAR_MS)
        }
    }

    /** Devuelve el nodo a tocar y si es el mosaico "Internet" (hace falta un segundo paso). */
    private fun buscar(raiz: AccessibilityNodeInfo): Pair<AccessibilityNodeInfo, Boolean>? {
        val etiquetas = when (objetivo) {
            Interruptor.WIFI -> WIFI
            Interruptor.DATOS -> DATOS
            Interruptor.NFC -> listOf("nfc")
        }
        if (enPanel) {
            // Panel de Internet: interruptor por id (AOSP) o el interruptor junto a su texto.
            val id = if (objetivo == Interruptor.WIFI) "wifi_toggle" else "mobile_toggle"
            todos(raiz).firstOrNull { it.viewIdResourceName?.endsWith(id) == true }?.let { return it to false }
            val texto = todos(raiz).firstOrNull { n -> etiquetas.any { normal(n.text ?: n.contentDescription) == it } }
            val interruptor = texto?.let { interruptorCerca(it) }
            return interruptor?.let { it to false }
        }
        // 1) Mosaico propio (Wi‑Fi, Datos móviles, NFC), si el usuario lo tiene.
        todos(raiz).firstOrNull { n -> etiquetas.any { e -> normal(n.text).startsWith(e) || normal(n.contentDescription).startsWith(e) } }
            ?.let { pulsable(it) }?.let { return it to false }
        // 2) Pixel: Wi‑Fi y datos están juntos en el mosaico "Internet".
        if (objetivo != Interruptor.NFC) {
            todos(raiz).firstOrNull { n -> INTERNET.any { e -> normal(n.text).startsWith(e) || normal(n.contentDescription).startsWith(e) } }
                ?.let { pulsable(it) }?.let { return it to true }
        }
        return null
    }

    private fun interruptorCerca(n: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        var p: AccessibilityNodeInfo? = n
        repeat(3) {
            p = p?.parent ?: return null
            todos(p!!).firstOrNull { it.isCheckable }?.let { return pulsable(it) ?: it }
        }
        return pulsable(n)
    }

    private fun pulsable(n: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        var p: AccessibilityNodeInfo? = n
        while (p != null) { if (p.isClickable) return p; p = p.parent }
        return null
    }

    private fun tocar(par: Pair<AccessibilityNodeInfo, Boolean>) = par.first.performAction(AccessibilityNodeInfo.ACTION_CLICK)

    private fun todos(raiz: AccessibilityNodeInfo): Sequence<AccessibilityNodeInfo> = sequence {
        val pila = ArrayDeque<AccessibilityNodeInfo>(); pila.add(raiz)
        var vistos = 0
        while (pila.isNotEmpty() && vistos++ < 2000) {
            val n = pila.removeLast(); yield(n)
            for (i in n.childCount - 1 downTo 0) n.getChild(i)?.let { pila.add(it) }
        }
    }

    private fun normal(s: CharSequence?) =
        s?.toString()?.replace('‑', '-')?.replace(' ', ' ')?.trim()?.lowercase() ?: ""

    private fun cerrar() {
        if (enPanel) svc.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
        h.postDelayed({ svc.performGlobalAction(AccessibilityService.GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE) }, 120)
    }

    private fun terminar() {
        // El sistema tarda un momento en aplicar el cambio: se avisa después.
        h.postDelayed({ ocupado = false; fin?.invoke(); fin = null }, 900)
    }

    /** No se encontró el interruptor: se cierra la cortina y se abre el panel de Android. */
    private fun fallar() {
        Log.w("PixelCaps", "Ajustes rápidos: no se encontró $objetivo; se abre el panel")
        h.removeCallbacks(paso)
        svc.performGlobalAction(AccessibilityService.GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE)
        val panel = if (objetivo == Interruptor.NFC) Settings.Panel.ACTION_NFC else Settings.Panel.ACTION_INTERNET_CONNECTIVITY
        h.postDelayed({
            runCatching { svc.startActivity(Intent(panel).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            ocupado = false; fin = null
        }, 250)
    }

    private companion object {
        const val SYSTEMUI = "com.android.systemui"
        const val ESPERA_MS = 150L
        const val CERRAR_MS = 350L
        const val MAX_INTENTOS = 16
        val WIFI = listOf("wi-fi", "wifi")
        val DATOS = listOf("datos móviles", "mobile data", "datos")
        val INTERNET = listOf("internet")
    }
}
