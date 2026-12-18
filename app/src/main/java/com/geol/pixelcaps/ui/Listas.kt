package com.geol.pixelcaps.ui

import kotlinx.coroutines.launch
import com.geol.pixelcaps.R
import android.content.Intent
import android.content.pm.PackageManager
import androidx.compose.foundation.Image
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

/** Una fila de [ListaOrdenable]. */
class FilaOrden(
    val titulo: String,
    val detalle: String,
    @androidx.annotation.DrawableRes val icono: Int,
    val activo: Boolean,
    /** Número de puesto (los encendidos); null = sin número. */
    val numero: Int? = null,
    /** Se puede arrastrar para ordenar. */
    val arrastrable: Boolean = true,
    /** Atenuada (por ejemplo, no cabe porque ya hay 4 botones). */
    val atenuada: Boolean = false,
)

/**
 * Lista con filas redondeadas, como la de botones de los accesos: mantener presionada una fila
 * y moverla para ordenar (vibra al cruzar cada vecina); cada fila con su interruptor.
 */
@Composable
fun <T : Any> ListaOrdenable(
    elementos: List<T>,
    fila: (T) -> FilaOrden,
    alOrdenar: (List<T>) -> Unit,
    alActivar: (T, Boolean) -> Unit,
) {
    val c = LocalColores.current
    val vista = LocalView.current
    val lista = remember(elementos) { elementos.toMutableStateList() }
    var arrastrado by remember { mutableStateOf<T?>(null) }
    var desplaz by remember { mutableFloatStateOf(0f) }
    val altoFila = with(LocalDensity.current) { 82.dp.toPx() }
    val ordenar by rememberUpdatedState(alOrdenar)
    val alcance = androidx.compose.runtime.rememberCoroutineScope()
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))) {
        lista.forEachIndexed { i, e ->
            androidx.compose.runtime.key(e) {
                val f = fila(e)
                val activo = e == arrastrado
                // Las vecinas se corren con el resorte de microinteracción (desde donde estaban).
                val previo = remember { intArrayOf(i) }
                val vecina = remember { androidx.compose.animation.core.Animatable(0f) }
                androidx.compose.runtime.LaunchedEffect(i) {
                    val antes = previo[0]; previo[0] = i
                    if (antes != i && !activo) {
                        vecina.snapTo((antes - i) * altoFila + vecina.value)
                        vecina.animateTo(0f, com.geol.pixelcaps.movimiento.Movimiento.micro(com.geol.pixelcaps.movimiento.Movimiento.UMBRAL_PX))
                    }
                }
                val forma = when {
                    lista.size == 1 -> RoundedCornerShape(20.dp)
                    i == 0 -> RoundedCornerShape(20.dp, 20.dp, 5.dp, 5.dp)
                    i == lista.lastIndex -> RoundedCornerShape(5.dp, 5.dp, 20.dp, 20.dp)
                    else -> RoundedCornerShape(5.dp)
                }
                val fuenteFila = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                var m = Modifier.fillMaxWidth().height(80.dp).zIndex(if (activo) 1f else 0f).escalaAlTocar(fuenteFila)
                    .graphicsLayer { translationY = if (activo) desplaz else vecina.value; scaleX = if (activo) 1.02f else 1f; scaleY = scaleX }
                    .clip(forma)
                    .background(if (activo) c.contenedor else c.tarjeta)
                if (f.arrastrable) m = m.pointerInput(e) {
                    detectDragGesturesAfterLongPress(
                        onDragStart = { arrastrado = e; desplaz = 0f; vista.tic() },
                        onDragEnd = {
                            ordenar(lista.toList())
                            // Al soltar: a su lugar con el resorte interactivo.
                            alcance.launch {
                                androidx.compose.animation.core.animate(desplaz, 0f, animationSpec = com.geol.pixelcaps.movimiento.Movimiento.inter(com.geol.pixelcaps.movimiento.Movimiento.UMBRAL_PX)) { v, _ -> desplaz = v }
                                if (arrastrado == e) arrastrado = null
                            }
                        },
                        onDragCancel = { arrastrado = null; desplaz = 0f },
                        onDrag = { ch, d ->
                            ch.consume()
                            desplaz += d.y
                            val idx = lista.indexOf(e)
                            if (desplaz > altoFila / 2 && idx < lista.lastIndex) {
                                lista.removeAt(idx); lista.add(idx + 1, e); desplaz -= altoFila; vista.tic()
                            } else if (desplaz < -altoFila / 2 && idx > 0) {
                                lista.removeAt(idx); lista.add(idx - 1, e); desplaz += altoFila; vista.tic()
                            }
                        },
                    )
                }
                Row(
                    m.clickable(fuenteFila, androidx.compose.foundation.LocalIndication.current) { alActivar(e, !f.activo) }.padding(start = 10.dp, end = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    androidx.compose.material3.Icon(
                        androidx.compose.ui.res.painterResource(R.drawable.tb_grip_vertical), contentDescription = null,
                        tint = if (f.arrastrable) c.texto2 else Color.Transparent, modifier = Modifier.size(22.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Box(Modifier.width(22.dp), contentAlignment = Alignment.Center) {
                        if (f.numero != null) Text("${f.numero}", color = c.acento, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.width(4.dp))
                    Box(Modifier.graphicsLayer { alpha = if (f.atenuada) 0.45f else 1f }) { IconoTonal(f.icono) }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f).graphicsLayer { alpha = if (f.atenuada) 0.6f else 1f }) {
                        Text(f.titulo, color = c.texto, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                        Text(f.detalle, color = c.texto2, fontSize = 14.sp, lineHeight = 17.sp)
                    }
                    Spacer(Modifier.width(8.dp))
                    Box(Modifier.graphicsLayer { alpha = if (f.atenuada) 0.45f else 1f }) {
                        Interruptor(f.activo) { si -> alActivar(e, si) }
                    }
                }
                if (i < lista.lastIndex) Spacer(Modifier.height(2.dp))
            }
        }
    }
}
