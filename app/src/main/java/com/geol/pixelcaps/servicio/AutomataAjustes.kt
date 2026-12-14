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
        set(v) { if (field != v) { field = v; alCambiarOcupado?.invoke(v) } }
    private var objetivo = Interruptor.WIFI
    private var fin: (() -> Unit)? = null
    private var intentos = 0

    /** Avisa mientras se está aplicando algo (la isla se queda abierta aunque falte la barra de estado). */
    var alCambiarOcupado: ((Boolean) -> Unit)? = null

    /** Lo que se tocó en la isla mientras se aplicaba otra cosa: se aplica después, en orden. */
    private val enCola = ArrayDeque<Pair<Interruptor, (() -> Unit)?>>()

    /** Wi‑Fi y datos están en el mismo panel de Internet: se cambian los dos sin cerrarlo. */
    private fun mismoPanel(a: Interruptor, b: Interruptor) =
        a in PANEL_INTERNET && b in PANEL_INTERNET

    fun alternar(i: Interruptor, alTerminar: (() -> Unit)? = null) {
        if (ocupado) {
            // Tocar dos veces lo mismo mientras espera se anula (queda como estaba).
            val antes = enCola.indexOfFirst { it.first == i }
            if (antes >= 0) enCola.removeAt(antes) else enCola.addLast(i to alTerminar)
            return
        }
        ocupado = true; objetivo = i; fin = alTerminar; intentos = 0
        h.removeCallbacks(destapar)
        h.postDelayed(destapar, MAX_CUBIERTA_MS)
        // Primero se tapa la pantalla con una captura de sí misma: el panel no se ve.
        cubrir { iniciar(i) }
    }

    /** Pase lo que pase, la captura no se queda más de [MAX_CUBIERTA_MS] tapando la pantalla. */
    private val destapar = Runnable { com.geol.pixelcaps.isla.Cubierta.actual?.ocultar() }

    /** Termina: se quita la captura y se libera el autómata. */
    private fun soltar() {
        h.removeCallbacks(destapar)
        com.geol.pixelcaps.isla.Cubierta.actual?.ocultar()
        ocupado = false
    }

    /**
     * Captura la pantalla tal como está (con la isla) y la pone encima de todo menos de la isla;
     * luego [seguir]. Si no hay cubierta o Android no da la captura, se sigue sin ella.
     */
    private fun cubrir(seguir: () -> Unit) {
        val c = com.geol.pixelcaps.isla.Cubierta.actual
        if (c == null || c.visible) { seguir(); return }
        val ok = runCatching {
            svc.takeScreenshot(
                android.view.Display.DEFAULT_DISPLAY, svc.mainExecutor,
                object : AccessibilityService.TakeScreenshotCallback {
                    override fun onSuccess(r: AccessibilityService.ScreenshotResult) {
                        h.post { c.mostrar(r.hardwareBuffer, r.colorSpace) { seguir() } }
                    }
                    override fun onFailure(codigo: Int) {
                        Log.w("PixelCaps", "Cubierta: sin captura ($codigo)")
                        h.post(seguir)
                    }
                },
            )
        }.isSuccess
        if (!ok) seguir()
    }

    /** Ventanas que había antes de abrir el panel: al cerrarlo se espera solo a que se vayan las nuevas. */
    private var ventanasAntes: Set<Int> = emptySet()

    private fun idsVentanas(): Set<Int> = runCatching { svc.windows.map { it.id }.toSet() }.getOrDefault(emptySet())

    /** ¿Sigue en pantalla alguna ventana que apareció con el panel (sin contar las de PixelCaps)? */
    private fun quedaPanel(): Boolean = runCatching {
        svc.windows.any { it.id !in ventanasAntes && it.type != android.view.accessibility.AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY }
    }.getOrDefault(false)

    private fun iniciar(i: Interruptor) {
        ventanasAntes = idsVentanas()
        if (i == Interruptor.BLUETOOTH || i == Interruptor.UBICACION || i == Interruptor.AVION) {
            etapa = Etapa.MOSAICO
            if (!svc.performGlobalAction(AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS)) { abrirPantalla(); return }
            h.postDelayed(paso, PRIMERA_MOSAICO_MS)
            return
        }
        etapa = Etapa.PANEL
        val panel = if (i == Interruptor.NFC) Settings.Panel.ACTION_NFC else Settings.Panel.ACTION_INTERNET_CONNECTIVITY
        val ok = runCatching { svc.startActivity(Intent(panel).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
        if (!ok) { soltar(); fin = null; return }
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
        if (!ok) { soltar(); fin = null; return }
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
                enCola.clear()
                soltar(); fin = null
                return
            }
            val raices = runCatching { svc.windows.mapNotNull { it.root } }.getOrDefault(emptyList())
                .filter { it.packageName in PAQUETES }
            val nodo = raices.firstNotNullOfOrNull { buscar(it) }
            if (nodo == null || !nodo.performAction(AccessibilityNodeInfo.ACTION_CLICK)) { h.postDelayed(this, ESPERA_MS); return }
            // Lo siguiente en la cola está en este mismo panel (Wi‑Fi → datos): se toca sin cerrarlo.
            val sigue = enCola.firstOrNull()
            if (etapa == Etapa.PANEL && sigue != null && mismoPanel(objetivo, sigue.first)) {
                enCola.removeFirst()
                val antes = fin
                fin = { antes?.invoke(); sigue.second?.invoke() }
                objetivo = sigue.first; intentos = 0
                // Se deja que Android aplique el primer cambio (el interruptor se bloquea un momento).
                h.postDelayed(this, ESPERA_MISMO_PANEL_MS)
                return
            }
            // Tocado: se deja ver el cambio un instante y se cierra el panel.
            h.postDelayed({
                svc.performGlobalAction(
                    if (etapa == Etapa.MOSAICO) AccessibilityService.GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE
                    else AccessibilityService.GLOBAL_ACTION_BACK,
                )
                val terminar = {
                    val f = fin; fin = null
                    val siguiente = enCola.removeFirstOrNull()
                    if (siguiente == null) soltar()
                    f?.invoke()
                    // Lo que quedó en cola (por ejemplo, Bluetooth después del Wi‑Fi) sigue enseguida
                    // con la misma captura encima.
                    if (siguiente != null) { ocupado = false; alternar(siguiente.first, siguiente.second) }
                }
                // Los ajustes rápidos son la misma ventana de siempre (se pliega): tiempo fijo.
                // Un panel o pantalla de Ajustes es una ventana nueva: se quita la captura apenas se
                // va (más un margen para su animación de salida), sin esperar el tiempo completo.
                if (etapa == Etapa.MOSAICO) h.postDelayed(terminar, AVISO_MS)
                else esperarCierre(android.os.SystemClock.uptimeMillis(), terminar)
            }, if (com.geol.pixelcaps.isla.Cubierta.actual?.visible == true) CERRAR_CUBIERTA_MS else CERRAR_MS)
        }
    }

    private fun esperarCierre(desde: Long, terminar: () -> Unit) {
        val transcurrido = android.os.SystemClock.uptimeMillis() - desde
        if (!quedaPanel() || transcurrido >= AVISO_MS) { h.postDelayed(terminar, if (transcurrido >= AVISO_MS) 0L else MARGEN_SALIDA_MS); return }
        h.postDelayed({ esperarCierre(desde, terminar) }, REVISAR_CIERRE_MS)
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
        val PANEL_INTERNET = setOf(Interruptor.WIFI, Interruptor.DATOS)
        val PAQUETES = setOf("com.android.systemui", "com.android.settings", "com.google.android.settings")
        const val PRIMERA_MS = 120L
        const val ESPERA_MS = 120L
        const val CERRAR_MS = 250L
        const val AVISO_MS = 600L
        /** Con la captura encima nadie ve el panel: basta un instante para que Android tome el toque. */
        const val CERRAR_CUBIERTA_MS = 80L
        /** Cada cuánto se mira si el panel ya se fue. */
        const val REVISAR_CIERRE_MS = 40L
        /** Margen para la animación de salida del panel, después de que su ventana se va. */
        const val MARGEN_SALIDA_MS = 120L
        /** Tope de seguridad para la captura que tapa el panel. */
        const val MAX_CUBIERTA_MS = 6000L
        const val ESPERA_MISMO_PANEL_MS = 600L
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
