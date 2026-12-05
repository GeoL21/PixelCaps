package com.geol.pixelcaps.estado

import android.os.Handler
import java.util.EnumMap

/**
 * Decide qué se ve. Reglas (elegidas por el usuario):
 *  - Estados fijos (llamada, temporizador, música): se ve el de más prioridad.
 *  - Temporales (Telegram, WhatsApp, carga): interrumpen unos segundos lo que haya y luego
 *    vuelve el estado anterior. Solo una llamada los bloquea. Si llegan varios, esperan en
 *    cola ordenados por prioridad.
 * Todo por eventos: el único temporizador es el fin del temporal actual (un postDelayed).
 */
class Arbitro(
    private val manejador: Handler,
    /** (principal, segunda): la segunda es la siguiente actividad fija, para la isla dividida. */
    private val salida: (Actividad?, Actividad?) -> Unit,
) {

    var orden: List<TipoEstado> = TipoEstado.ORDEN_POR_DEFECTO
        set(v) { field = v; decidir() }
    var habilitados: Set<TipoEstado> = TipoEstado.entries.toSet()
        set(v) { field = v; decidir() }
    var duracion: (TipoEstado) -> Long = { if (it == TipoEstado.CARGA) 3000L else 4000L }

    private val fijos = EnumMap<TipoEstado, Actividad>(TipoEstado::class.java)
    private var temporal: Actividad? = null
    private val cola = ArrayList<Actividad>()
    private var ultimo: Actividad? = null

    private val finTemporal = Runnable {
        temporal = null
        if (cola.isNotEmpty() && !llamadaActiva()) iniciarTemporal(cola.removeAt(0)) else decidir()
    }

    fun fijo(tipo: TipoEstado): Actividad? = fijos[tipo]

    /** Actividades en curso (no los avisos breves), de mayor a menor prioridad: el inicio del carrusel. */
    fun activas(): List<Actividad> =
        fijos.entries.filter { it.key in habilitados && !it.key.temporal }.sortedBy { indice(it.key) }.map { it.value }

    fun fijar(a: Actividad) {
        fijos[a.tipo] = a
        decidir()
    }

    fun quitar(tipo: TipoEstado) {
        if (fijos.remove(tipo) != null) decidir()
    }

    fun quitarTodo() {
        fijos.clear(); cola.clear(); temporal = null
        manejador.removeCallbacks(finTemporal)
        decidir()
    }

    fun temporal(a: Actividad) {
        if (a.tipo !in habilitados || llamadaActiva()) return
        val t = temporal
        if (t == null || t.tipo == a.tipo) {
            iniciarTemporal(a) // otro mensaje de la misma app: reemplaza y reinicia el tiempo
        } else {
            cola.removeAll { it.tipo == a.tipo }
            cola.add(a)
            cola.sortBy { indice(it.tipo) }
        }
    }

    /** El usuario abrió el aviso (para responder): se queda [ms] más antes de cerrarse. */
    fun extenderTemporal(ms: Long) {
        if (temporal == null) return
        manejador.removeCallbacks(finTemporal)
        manejador.postDelayed(finTemporal, ms)
    }

    /** Termina ya el temporal que se está viendo (por ejemplo, al tocarlo). */
    fun cerrarTemporal() {
        if (temporal == null) return
        manejador.removeCallbacks(finTemporal)
        finTemporal.run()
    }

    private fun iniciarTemporal(a: Actividad) {
        temporal = a
        manejador.removeCallbacks(finTemporal)
        manejador.postDelayed(finTemporal, duracion(a.tipo))
        decidir()
    }

    private fun llamadaActiva() = TipoEstado.LLAMADA in habilitados && fijos.containsKey(TipoEstado.LLAMADA)

    private fun indice(t: TipoEstado) = orden.indexOf(t).let { if (it < 0) Int.MAX_VALUE else it }

    fun decidir() {
        val t = temporal
        // Las fijas ordenadas por la prioridad del usuario: la primera va en la pastilla y la
        // segunda en la burbuja. Un temporal (aviso, mensaje) se muestra solo, encima de todo.
        var mejor: Actividad? = null
        var segunda: Actividad? = null
        for ((tipo, a) in fijos) {
            if (tipo !in habilitados) continue
            when {
                mejor == null || indice(tipo) < indice(mejor.tipo) -> { segunda = mejor; mejor = a }
                segunda == null || indice(tipo) < indice(segunda.tipo) -> segunda = a
            }
        }
        if (t != null && !llamadaActiva()) { mejor = t; segunda = null }
        ultimo = mejor
        salida(mejor, segunda)
    }
}
