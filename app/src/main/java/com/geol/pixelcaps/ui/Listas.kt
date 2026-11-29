package com.geol.pixelcaps.ui

import com.geol.pixelcaps.R
import android.content.Intent
import android.content.pm.PackageManager
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.core.graphics.drawable.toBitmap
import com.geol.pixelcaps.estado.TipoEstado
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Prioridad: mantener una fila y moverla. Al cruzar la mitad de la vecina se intercambian
 * (con una vibración). El de arriba gana.
 */
@Composable
fun ListaPrioridad(orden: List<TipoEstado>, alCambiar: (List<TipoEstado>) -> Unit) {
    val res = androidx.compose.ui.platform.LocalResources.current
    val c = LocalColores.current
    val vista = LocalView.current
    val lista = remember(orden) { orden.toMutableStateList() }
    var arrastrado by remember { mutableStateOf<TipoEstado?>(null) }
    var desplaz by remember { mutableFloatStateOf(0f) }
    val altoFila = with(LocalDensity.current) { 64.dp.toPx() }
    val cambio by rememberUpdatedState(alCambiar)
    Column(Modifier.fillMaxWidth()) {
        lista.forEachIndexed { i, t ->
            androidx.compose.runtime.key(t) {
                val activo = t == arrastrado
                Row(
                    Modifier.fillMaxWidth().height(64.dp).zIndex(if (activo) 1f else 0f)
                        .graphicsLayer {
                            translationY = if (activo) desplaz else 0f
                            scaleX = if (activo) 1.03f else 1f; scaleY = scaleX
                        }
                        .padding(vertical = 4.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(if (activo) c.contenedor else c.tarjeta)
                        .pointerInput(t) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = { arrastrado = t; desplaz = 0f; vista.tic() },
                                onDragEnd = { arrastrado = null; desplaz = 0f; cambio(lista.toList()) },
                                onDragCancel = { arrastrado = null; desplaz = 0f },
                                onDrag = { ch, d ->
                                    ch.consume()
                                    desplaz += d.y
                                    val idx = lista.indexOf(t)
                                    if (desplaz > altoFila / 2 && idx < lista.lastIndex) {
                                        lista.removeAt(idx); lista.add(idx + 1, t); desplaz -= altoFila; vista.tic()
                                    } else if (desplaz < -altoFila / 2 && idx > 0) {
                                        lista.removeAt(idx); lista.add(idx - 1, t); desplaz += altoFila; vista.tic()
                                    }
                                },
                            )
                        }
                        .padding(horizontal = 18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(30.dp).clip(CircleShape).background(c.contenedor), contentAlignment = Alignment.Center) {
                        Text("${i + 1}", color = c.sobreContenedor, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.width(14.dp))
                    Text(androidx.compose.ui.res.stringResource(t.nombre), color = c.texto, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    Text("≡", color = c.texto2, fontSize = 24.sp)
                }
            }
        }
    }
}

private class App(val paquete: String, val nombre: String, val icono: ImageBitmap?)

/** Apps instaladas (con ícono en el inicio), con buscador. Marca cuáles salen en la isla. */
@Composable
fun ElegirApps(elegidas: Set<String>, alCambiar: (Set<String>) -> Unit) {
    val res = androidx.compose.ui.platform.LocalResources.current
    val c = LocalColores.current
    val ctx = LocalContext.current
    val tamIcono = with(LocalDensity.current) { 40.dp.roundToPx() }
    val apps by produceState<List<App>?>(null) {
        value = withContext(Dispatchers.IO) {
            val pm = ctx.packageManager
            pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), PackageManager.MATCH_ALL)
                .map { it.activityInfo.applicationInfo }
                .distinctBy { it.packageName }
                .filter { it.packageName != ctx.packageName }
                .map { ai ->
                    App(ai.packageName, pm.getApplicationLabel(ai).toString(),
                        runCatching { pm.getApplicationIcon(ai).toBitmap(tamIcono, tamIcono).asImageBitmap() }.getOrNull())
                }
                .sortedBy { it.nombre.lowercase() }
        }
    }
    var buscar by remember { mutableStateOf("") }
    Column {
        OutlinedTextField(buscar, { buscar = it }, label = { Text(res.getString(R.string.buscar_app)) }, singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp))
        val lista = apps
        if (lista == null) {
            Text(res.getString(R.string.cargando_apps), color = c.texto2, modifier = Modifier.padding(18.dp))
            return@Column
        }
        val filtradas = lista.filter { buscar.isBlank() || it.nombre.contains(buscar, true) }
        LazyColumn(Modifier.fillMaxWidth().height(520.dp)) {
            items(filtradas, key = { it.paquete }) { app ->
                val si = app.paquete in elegidas
                Fila(app.nombre, app.paquete, alPulsar = { alCambiar(if (si) elegidas - app.paquete else elegidas + app.paquete) },
                    izquierda = {
                        if (app.icono != null) Image(app.icono, null, Modifier.size(40.dp))
                        else Box(Modifier.size(40.dp).clip(CircleShape).background(c.contenedor))
                    },
                    derecha = {
                        Checkbox(si, { alCambiar(if (si) elegidas - app.paquete else elegidas + app.paquete) })
                    })
            }
        }
    }
}
