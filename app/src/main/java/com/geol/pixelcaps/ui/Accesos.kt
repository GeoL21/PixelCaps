package com.geol.pixelcaps.ui

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.VibrationEffect
import android.os.VibratorManager
import android.provider.Settings
import android.view.Gravity
import android.widget.FrameLayout
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import com.geol.pixelcaps.R
import com.geol.pixelcaps.config.Acceso
import com.geol.pixelcaps.config.Ajustes
import com.geol.pixelcaps.config.Recursos
import com.geol.pixelcaps.config.VibracionAccesos
import com.geol.pixelcaps.estado.Musica
import com.geol.pixelcaps.isla.AnfitrionPrevia
import com.geol.pixelcaps.isla.Geometria
import com.geol.pixelcaps.isla.Presentador
import com.geol.pixelcaps.isla.contenido.Acciones
import kotlin.math.roundToInt

// ---------------- Accesos de la isla ----------------

@Composable
fun PantallaAccesos(a: Ajustes, cambiar: Cambiar, revision: Int) {
    val res = androidx.compose.ui.platform.LocalResources.current
    FilaPrincipal(
        res.getString(R.string.accesos_usar),
        res.getString(if (a.usarAccesos) R.string.accesos_usar_si else R.string.accesos_usar_no), a.usarAccesos,
    ) { si -> cambiar { it.copy(usarAccesos = si) } }
    SegunInterruptor(a.usarAccesos) { ContenidoAccesosAjustes(a, cambiar, revision) }
}

@Composable
private fun ContenidoAccesosAjustes(a: Ajustes, cambiar: Cambiar, revision: Int) {
    val res = androidx.compose.ui.platform.LocalResources.current
    val c = LocalColores.current
    val ctx = LocalContext.current
    Text(
        res.getString(R.string.accesos_subtitulo), color = c.texto2, fontSize = 15.sp,
        modifier = Modifier.padding(start = 4.dp, bottom = 4.dp),
    )
    VistaPreviaAccesos(a)

    Encabezado(res.getString(R.string.accesos_barras))
    Grupo {
        for (b in Acceso.BARRAS) {
            FilaInterruptor(res.getString(b.nombre), res.getString(b.detalle), b in a.accesosActivos, b.icono) { si ->
                cambiar { it.copy(accesosActivos = if (si) it.accesosActivos + b else it.accesosActivos - b) }
            }
        }
    }

    // Botones: arriba los activos (máximo 4, en el orden de la isla); debajo los disponibles.
    val activos = a.botonesActivos
    val disponibles = a.ordenBotones.filter { it !in activos }
    val lleno = activos.size >= Acceso.MAX_BOTONES
    Encabezado(res.getString(R.string.accesos_botones_contador, activos.size, Acceso.MAX_BOTONES))
    Text(res.getString(R.string.accesos_ordenar_isla), color = c.texto2, fontSize = 15.sp, modifier = Modifier.padding(start = 4.dp, bottom = 8.dp))
    ListaOrdenable(
        activos,
        fila = { b -> FilaOrden(res.getString(b.nombre), res.getString(b.detalle), b.icono, activo = true, numero = activos.indexOf(b) + 1) },
        alOrdenar = { nuevo -> cambiar { it.copy(ordenBotones = nuevo + it.ordenBotones.filter { b -> b !in nuevo }) } },
    ) { b, _ ->
        // Apagar: baja al principio de los disponibles (mínimo 1 botón activo).
        if (activos.size <= 1) { aviso(ctx, R.string.accesos_minimo_boton); return@ListaOrdenable }
        cambiar { it.copy(accesosActivos = it.accesosActivos - b, ordenBotones = (activos - b) + b + disponibles) }
    }
    if (disponibles.isNotEmpty()) {
        Text(
            res.getString(R.string.accesos_disponibles), color = c.texto2, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(start = 4.dp, top = 16.dp, bottom = 8.dp),
        )
        ListaOrdenable(
            disponibles,
            fila = { b ->
                FilaOrden(
                    res.getString(b.nombre), if (lleno) res.getString(R.string.accesos_apaga_otro) else res.getString(b.detalle), b.icono,
                    activo = false, arrastrable = false, atenuada = lleno,
                )
            },
            alOrdenar = {},
        ) { b, _ ->
            // Encender: sube al final de los activos (si hay lugar).
            if (lleno) { aviso(ctx, R.string.accesos_ya_cuatro); return@ListaOrdenable }
            cambiar { it.copy(accesosActivos = it.accesosActivos + b, ordenBotones = activos + b + (disponibles - b)) }
        }
    }

    Encabezado(res.getString(R.string.accesos_isla_expandida))
    var verTexto by remember { mutableStateOf(false) }
    Grupo {
        Fila(
            res.getString(R.string.accesos_vibracion), res.getString(R.string.accesos_vibracion_det),
            alPulsar = {
                val siguiente = VibracionAccesos.entries[(a.vibracionAccesos.ordinal + 1) % VibracionAccesos.entries.size]
                probarVibracion(ctx, siguiente)
                cambiar { it.copy(vibracionAccesos = siguiente) }
            },
            icono = R.drawable.tb_device_mobile_vibration,
            derecha = { Text(res.getString(a.vibracionAccesos.nombre), color = c.acento, fontSize = 16.sp, fontWeight = FontWeight.Bold) },
        )
        Fila(
            res.getString(R.string.accesos_texto),
            res.getString(R.string.accesos_texto_det, numero(a.tamPorcentaje), numero(a.tamEtiqueta)),
            alPulsar = { verTexto = !verTexto },
            icono = R.drawable.tb_text_size,
            derecha = { Text(if (verTexto) "⌃" else "›", color = c.texto2, fontSize = 22.sp) },
        )
        if (verTexto) {
            Deslizador(res.getString(R.string.accesos_tam_pct), a.tamPorcentaje, 6f..14f, 0.5f, { "${numero(it)} sp" }) { v ->
                cambiar { it.copy(tamPorcentaje = v) }
            }
            Deslizador(res.getString(R.string.accesos_tam_etiq), a.tamEtiqueta, 7f..14f, 0.5f, { "${numero(it)} sp" }) { v ->
                cambiar { it.copy(tamEtiqueta = v) }
            }
        }
        // El ancho de los accesos se ajusta en "Tamaño de la isla" (con vista previa en vivo).
    }

    Encabezado(res.getString(R.string.accesos_permisos))
    @Suppress("UNUSED_VARIABLE") val rev = revision // se vuelven a leer al volver de Ajustes
    val acc = accesibilidadActiva(ctx)
    val ajustes = Settings.System.canWrite(ctx)
    var aviso by remember { mutableStateOf(false) }
    Grupo {
        Fila(
            res.getString(R.string.accesos_perm_acc), res.getString(R.string.accesos_perm_acc_det),
            icono = R.drawable.tb_accessible,
            derecha = { Concedido(acc) { aviso = true } },
        )
        Fila(
            res.getString(R.string.accesos_perm_ajustes), res.getString(R.string.accesos_perm_ajustes_det),
            icono = R.drawable.tb_settings,
            derecha = {
                Concedido(ajustes) {
                    runCatching { ctx.startActivity(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${ctx.packageName}"))) }
                }
            },
        )
    }
    if (aviso) {
        // En APK instaladas a mano, Android bloquea la accesibilidad hasta permitir la configuración restringida.
        Alerta(
            onDismissRequest = { aviso = false },
            title = { Text(res.getString(R.string.accesos_aviso_titulo)) },
            text = { Text(res.getString(R.string.accesos_aviso_texto)) },
            confirmButton = { TextButton(onClick = { aviso = false; abrirAccesibilidad(ctx) }) { Text(res.getString(R.string.accesos_abrir_acc)) } },
            dismissButton = { TextButton(onClick = { aviso = false; abrirInfoApp(ctx) }) { Text(res.getString(R.string.abrir_info_app)) } },
        )
    }
    Spacer(Modifier.height(24.dp))
}

/** Concedido: un check; si falta, el botón "Conceder". */
@Composable
private fun Concedido(si: Boolean, alConceder: () -> Unit) {
    val c = LocalColores.current
    if (si) {
        Box(
            Modifier.size(30.dp).clip(CircleShape).background(c.fondo).padding(2.dp),
            contentAlignment = Alignment.Center,
        ) { Text("✓", color = c.acento, fontSize = 20.sp, fontWeight = FontWeight.Bold) }
    } else {
        Button(
            onClick = alConceder,
            colors = ButtonDefaults.buttonColors(containerColor = c.acento, contentColor = c.sobreAcento),
        ) { Text(androidx.compose.ui.res.stringResource(R.string.conceder), fontWeight = FontWeight.SemiBold) }
    }
}

/** Aviso breve abajo de la pantalla. */
internal fun aviso(ctx: Context, @androidx.annotation.StringRes texto: Int) =
    android.widget.Toast.makeText(ctx, texto, android.widget.Toast.LENGTH_SHORT).show()

private fun numero(v: Float) = if (v % 1f == 0f) v.toInt().toString() else String.format(java.util.Locale.getDefault(), "%.1f", v)

/** Vibra con la intensidad elegida, para que se sienta al cambiarla. */
private fun probarVibracion(ctx: Context, v: VibracionAccesos) {
    val vib = ctx.getSystemService(VibratorManager::class.java).defaultVibrator
    val p = VibrationEffect.Composition.PRIMITIVE_TICK
    val e = if (vib.areAllPrimitivesSupported(p)) VibrationEffect.startComposition().addPrimitive(p, v.escala).compose()
    else VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK)
    runCatching { vib.vibrate(e) }
}

/**
 * Vista previa en vivo de la isla expandida (la misma isla de verdad, en miniatura). Cambia al
 * mover el ancho, el tamaño del texto o al activar y ordenar accesos.
 */
@Composable
private fun VistaPreviaAccesos(a: Ajustes) {
    val ctx = LocalContext.current
    val c = LocalColores.current
    var presentador by remember { mutableStateOf<Presentador?>(null) }
    Box(
        Modifier.fillMaxWidth().padding(vertical = 8.dp).height(150.dp)
            .clip(RoundedCornerShape(28.dp)).background(c.tarjeta),
    ) {
        AndroidView(
            factory = { cx ->
                val ancho = cx.resources.displayMetrics.widthPixels
                val anf = AnfitrionPrevia(cx, Geometria.medir(cx, a), conAccesos = true)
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
                presentador = Presentador(cx, anf, acc).also { it.previa = true }
                FrameLayout(cx).apply {
                    clipChildren = true
                    addView(anf, FrameLayout.LayoutParams(ancho, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL))
                    addOnLayoutChangeListener { contenedor, _, _, _, _, _, _, _, _ ->
                        val s = (contenedor.height * 0.94f) / anf.height.coerceAtLeast(1)
                        anf.pivotX = anf.width / 2f; anf.pivotY = 0f
                        anf.scaleX = s; anf.scaleY = s
                        anf.translationY = contenedor.height * 0.03f
                    }
                }
            },
            modifier = Modifier.fillMaxWidth().height(150.dp),
        )
    }
    LaunchedEffect(a, presentador) {
        val p = presentador ?: return@LaunchedEffect
        p.aplicar(Recursos(ctx, a), Geometria.medir(ctx, a))
    }
}
