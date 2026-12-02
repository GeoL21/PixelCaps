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
import androidx.compose.material3.AlertDialog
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

    Encabezado(res.getString(R.string.accesos_botones))
    Text(res.getString(R.string.accesos_ordenar), color = c.texto2, fontSize = 15.sp, modifier = Modifier.padding(start = 4.dp, bottom = 8.dp))
    ListaBotones(a.ordenBotones, a.accesosActivos, alOrdenar = { nuevo -> cambiar { it.copy(ordenBotones = nuevo) } }) { b, si ->
        cambiar { it.copy(accesosActivos = if (si) it.accesosActivos + b else it.accesosActivos - b) }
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
        Deslizador(res.getString(R.string.accesos_ancho), a.anchoAccesos, 280f..380f, 5f, { "${it.roundToInt()} dp" }) { v ->
            cambiar { it.copy(anchoAccesos = v) }
        }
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
        AlertDialog(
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
 * Botones de la isla, ordenables: mantener presionada una fila y moverla. Cada uno con su
 * interruptor; el orden se refleja en la isla.
 */
@Composable
private fun ListaBotones(
    orden: List<Acceso>,
    activos: Set<Acceso>,
    alOrdenar: (List<Acceso>) -> Unit,
    alActivar: (Acceso, Boolean) -> Unit,
) {
    val res = androidx.compose.ui.platform.LocalResources.current
    val c = LocalColores.current
    val vista = LocalView.current
    val lista = remember(orden) { orden.toMutableStateList() }
    var arrastrado by remember { mutableStateOf<Acceso?>(null) }
    var desplaz by remember { mutableFloatStateOf(0f) }
    val altoFila = with(LocalDensity.current) { 82.dp.toPx() }
    val ordenar by rememberUpdatedState(alOrdenar)
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))) {
        lista.forEachIndexed { i, b ->
            androidx.compose.runtime.key(b) {
                val activo = b == arrastrado
                val forma = when {
                    lista.size == 1 -> RoundedCornerShape(20.dp)
                    i == 0 -> RoundedCornerShape(20.dp, 20.dp, 5.dp, 5.dp)
                    i == lista.lastIndex -> RoundedCornerShape(5.dp, 5.dp, 20.dp, 20.dp)
                    else -> RoundedCornerShape(5.dp)
                }
                Row(
                    Modifier.fillMaxWidth().height(80.dp).zIndex(if (activo) 1f else 0f)
                        .graphicsLayer { translationY = if (activo) desplaz else 0f; scaleX = if (activo) 1.02f else 1f; scaleY = scaleX }
                        .clip(forma)
                        .background(if (activo) c.contenedor else c.tarjeta)
                        .pointerInput(b) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = { arrastrado = b; desplaz = 0f; vista.tic() },
                                onDragEnd = { arrastrado = null; desplaz = 0f; ordenar(lista.toList()) },
                                onDragCancel = { arrastrado = null; desplaz = 0f },
                                onDrag = { ch, d ->
                                    ch.consume()
                                    desplaz += d.y
                                    val idx = lista.indexOf(b)
                                    if (desplaz > altoFila / 2 && idx < lista.lastIndex) {
                                        lista.removeAt(idx); lista.add(idx + 1, b); desplaz -= altoFila; vista.tic()
                                    } else if (desplaz < -altoFila / 2 && idx > 0) {
                                        lista.removeAt(idx); lista.add(idx - 1, b); desplaz += altoFila; vista.tic()
                                    }
                                },
                            )
                        }
                        .clickable { alActivar(b, b !in activos) }
                        .padding(start = 10.dp, end = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(painterResource(R.drawable.tb_grip_vertical), contentDescription = null, tint = c.texto2, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(10.dp))
                    IconoTonal(b.icono)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(res.getString(b.nombre), color = c.texto, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                        Text(res.getString(b.detalle), color = c.texto2, fontSize = 14.sp, lineHeight = 17.sp)
                    }
                    Spacer(Modifier.width(8.dp))
                    Interruptor(b in activos) { si -> alActivar(b, si) }
                }
                if (i < lista.lastIndex) Spacer(Modifier.height(2.dp))
            }
        }
    }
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
