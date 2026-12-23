package com.geol.pixelcaps.ui

import android.app.PendingIntent
import android.widget.FrameLayout
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.geol.pixelcaps.R
import com.geol.pixelcaps.config.Ajustes
import com.geol.pixelcaps.config.PermisosDatos
import com.geol.pixelcaps.config.Recursos
import com.geol.pixelcaps.estado.Dato
import com.geol.pixelcaps.estado.Musica
import com.geol.pixelcaps.isla.AnfitrionPrevia
import com.geol.pixelcaps.isla.Geometria
import com.geol.pixelcaps.isla.Presentador
import com.geol.pixelcaps.isla.contenido.Acciones
import com.geol.pixelcaps.servicio.Pasos
import kotlinx.coroutines.delay

/** Qué muestra cada dato (debajo de su nombre en la lista). */
private fun detalleDe(d: Dato) = when (d) {
    Dato.ALARMA -> R.string.dato_alarma_det
    Dato.EVENTO -> R.string.dato_evento_det
    Dato.BATERIA -> R.string.dato_bateria_det
    Dato.PASOS -> R.string.dato_pasos_det
    Dato.DATOS_MOVILES -> R.string.dato_datos_moviles_det
    Dato.PANTALLA -> R.string.dato_pantalla_det
    Dato.BLUETOOTH -> R.string.dato_bluetooth_det
    Dato.RED -> R.string.dato_red_det
    Dato.ALMACENAMIENTO -> R.string.dato_almacenamiento_det
}

// ---------------- Carrusel de la isla ----------------

/** Lo que se explica antes de pedir el permiso de un dato. */
private fun explicacionDe(d: Dato) = when (d) {
    Dato.EVENTO -> R.string.perm_explica_evento
    Dato.PASOS -> R.string.perm_explica_pasos
    Dato.DATOS_MOVILES -> R.string.perm_explica_datos
    Dato.PANTALLA -> R.string.perm_explica_pantalla
    else -> R.string.perm_explica_red
}

@Composable
fun PantallaCarrusel(a: Ajustes, cambiar: Cambiar, revision: Int) {
    val res = androidx.compose.ui.platform.LocalResources.current
    FilaPrincipal(
        res.getString(R.string.carrusel_usar),
        res.getString(if (a.usarCarrusel) R.string.carrusel_usar_si else R.string.carrusel_usar_no), a.usarCarrusel,
    ) { si -> cambiar { it.copy(usarCarrusel = si) } }
    SegunInterruptor(a.usarCarrusel) { ContenidoCarruselAjustes(a, cambiar, revision) }
}

@Composable
private fun ContenidoCarruselAjustes(a: Ajustes, cambiar: Cambiar, revision: Int) {
    val res = androidx.compose.ui.platform.LocalResources.current
    val c = LocalColores.current
    val ctx = LocalContext.current
    // Encendido de verdad = elegido y con su permiso (sin permiso se ve apagado y no sale en la isla).
    val listos = remember(revision, a.datosActivos) { Dato.entries.filter { PermisosDatos.listo(ctx, it) }.toSet() }
    fun encendido(d: Dato) = d in a.datosActivos && d in listos
    val activos = a.ordenDatos.filter { encendido(it) }

    /** Dato que espera la explicación o la respuesta de Android. */
    var explicar by remember { mutableStateOf<Dato?>(null) }
    var pidiendo by remember { mutableStateOf<Dato?>(null) }
    /** "Acceso al uso" se da en Ajustes: se revisa al volver. */
    var esperandoUso by rememberSaveable { mutableStateOf<String?>(null) }

    fun resultado(d: Dato) {
        if (PermisosDatos.opcional(d)) return // Red conectada sigue encendida con o sin el nombre del Wi‑Fi
        if (PermisosDatos.listo(ctx, d)) {
            cambiar { it.copy(datosActivos = it.datosActivos + d) }
            if (d == Dato.PASOS) Pasos.programar(ctx, activo = true)
        } else {
            // Sin permiso: el dato queda apagado (no se vuelve a pedir hasta que se encienda de nuevo).
            cambiar { it.copy(datosActivos = it.datosActivos - d) }
            aviso(ctx, R.string.perm_dato_negado)
        }
    }
    val pedir = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        val d = pidiendo ?: return@rememberLauncherForActivityResult
        pidiendo = null
        resultado(d)
    }
    LaunchedEffect(revision) {
        val n = esperandoUso ?: return@LaunchedEffect
        esperandoUso = null
        Dato.entries.firstOrNull { it.name == n }?.let { resultado(it) }
    }

    Text(
        res.getString(R.string.carrusel_subtitulo), color = c.texto2, fontSize = 15.sp,
        modifier = Modifier.padding(start = 4.dp, bottom = 4.dp),
    )
    VistaPreviaCarrusel(a, revision)

    Encabezado(res.getQuantityString(R.plurals.carrusel_datos_activos, activos.size, activos.size))
    Text(res.getString(R.string.carrusel_ordenar), color = c.texto2, fontSize = 15.sp, modifier = Modifier.padding(start = 4.dp, bottom = 8.dp))
    ListaOrdenable(
        a.ordenDatos,
        fila = { d ->
            val on = encendido(d)
            FilaOrden(res.getString(d.nombre), res.getString(detalleDe(d)), d.icono, on, numero = if (on) activos.indexOf(d) + 1 else null)
        },
        alOrdenar = { nuevo -> cambiar { it.copy(ordenDatos = nuevo) } },
    ) { d, si ->
        when {
            !si -> {
                // Debe quedar al menos un dato encendido.
                if (activos.size <= 1 && encendido(d)) { aviso(ctx, R.string.carrusel_minimo); return@ListaOrdenable }
                cambiar { it.copy(datosActivos = it.datosActivos - d) }
                if (d == Dato.PASOS) Pasos.programar(ctx, activo = false)
            }
            PermisosDatos.opcional(d) -> {
                cambiar { it.copy(datosActivos = it.datosActivos + d) }
                if (PermisosDatos.falta(ctx, d)) explicar = d
            }
            PermisosDatos.listo(ctx, d) -> {
                cambiar { it.copy(datosActivos = it.datosActivos + d) }
                if (d == Dato.PASOS) Pasos.programar(ctx, activo = true)
            }
            else -> explicar = d
        }
    }
    Text(
        res.getString(R.string.carrusel_nota), color = c.texto2, fontSize = 14.sp, lineHeight = 18.sp,
        modifier = Modifier.padding(start = 4.dp, top = 14.dp),
    )
    Spacer(Modifier.height(24.dp))

    explicar?.let { d ->
        Alerta(
            onDismissRequest = { explicar = null },
            title = { Text(res.getString(d.nombre)) },
            text = { Text(res.getString(explicacionDe(d))) },
            confirmButton = {
                TextButton(onClick = {
                    explicar = null
                    if (PermisosDatos.usaAccesoUso(d)) {
                        esperandoUso = d.name
                        PermisosDatos.abrirAccesoUso(ctx)
                    } else {
                        pidiendo = d
                        pedir.launch(PermisosDatos.de(d))
                    }
                }) { Text(res.getString(R.string.perm_continuar)) }
            },
            dismissButton = { TextButton(onClick = { explicar = null }) { Text(res.getString(R.string.ahora_no)) } },
        )
    }
}

/**
 * Vista previa en vivo: la isla de verdad, recorriendo los datos encendidos en el orden elegido
 * (con los valores reales del teléfono). Cambia al momento al ordenar o encender datos.
 */
@Composable
private fun VistaPreviaCarrusel(a: Ajustes, revision: Int) {
    val ctx = LocalContext.current
    val c = LocalColores.current
    var presentador by remember { mutableStateOf<Presentador?>(null) }
    Box(
        Modifier.fillMaxWidth().padding(vertical = 8.dp).height(112.dp)
            .clip(RoundedCornerShape(28.dp)).background(c.tarjeta),
    ) {
        AndroidView(
            factory = { cx ->
                val ancho = cx.resources.displayMetrics.widthPixels
                val anf = AnfitrionPrevia(cx, Geometria.medir(cx, a))
                val acc = object : Acciones {
                    override fun enviar(pi: PendingIntent?) = false
                    override fun abrirApp(paquete: String) = Unit
                    override fun pausarOReanudar(m: Musica) = Unit
                    override fun siguiente(m: Musica) = Unit
                    override fun anterior(m: Musica) = Unit
                    override fun abrirMusica(m: Musica) = Unit
                    override fun expandirMusica() = Unit
                    override fun cerrarTemporal() = Unit
                    override fun vibrar(largo: Boolean) = Unit
                }
                presentador = Presentador(cx, anf, acc).also { it.previa = true; it.previaAccesos = false }
                FrameLayout(cx).apply {
                    clipChildren = true
                    addView(anf, FrameLayout.LayoutParams(ancho, FrameLayout.LayoutParams.WRAP_CONTENT, android.view.Gravity.CENTER_HORIZONTAL))
                }
            },
            modifier = Modifier.fillMaxWidth().height(112.dp),
        )
    }
    // Ajustes nuevos: se aplican y el recorrido vuelve a empezar por el n.º 1.
    LaunchedEffect(a, presentador, revision) {
        val p = presentador ?: return@LaunchedEffect
        // Carrusel apagado: no se lee ningún dato ni avanza el recorrido.
        if (!a.usarCarrusel) p.cerrarCarrusel()
        p.aplicar(Recursos(ctx, a), Geometria.medir(ctx, a))
        if (!a.usarCarrusel) return@LaunchedEffect
        var i = 0
        while (true) {
            delay(if (i == 0) 350L else 1800L)
            p.previaCarrusel(i++)
        }
    }
}
