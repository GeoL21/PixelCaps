package com.geol.pixelcaps.ui

import android.widget.Toast
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.geol.pixelcaps.R
import com.geol.pixelcaps.config.Ajustes
import com.geol.pixelcaps.servicio.ServicioAccesibilidad
import kotlin.math.roundToInt

/** Estados que se pueden ajustar (la clave es la que entiende la isla para la vista previa). */
private enum class EstadoTam(val clave: String, val nombre: Int, val detalle: Int) {
    COMPACTA("compacta", R.string.tam_compacta, R.string.tam_det_compacta),
    ACCESOS("accesos", R.string.tam_accesos, R.string.tam_det_desplegada),
    NOTIFICACION("notificacion", R.string.tam_notificacion, R.string.tam_det_desplegada),
    MUSICA("musica", R.string.tam_musica, R.string.tam_det_desplegada),
}

private fun previa(estado: String?) = ServicioAccesibilidad.instancia?.get()?.previaTamano(estado)

/**
 * Tamaño de la isla con vista previa en vivo: al elegir un estado (o mover una barra) la isla
 * real se queda en ese estado y cambia con cada movimiento. Termina con "Listo" o al salir.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PantallaTamano(a: Ajustes, cambiar: Cambiar) {
    val res = androidx.compose.ui.platform.LocalResources.current
    val ctx = LocalContext.current
    val c = LocalColores.current
    var elegido by rememberSaveable { mutableStateOf(EstadoTam.COMPACTA) }
    var enVivo by rememberSaveable { mutableStateOf(false) }
    // Ancho máximo: la pantalla real menos 4 dp por lado (se recalcula al girar o cambiar el tamaño).
    val conf = androidx.compose.ui.platform.LocalConfiguration.current
    val maximo = remember(conf.screenWidthDp, conf.orientation) {
        val m = ctx.getSystemService(android.view.WindowManager::class.java).maximumWindowMetrics.bounds
        (minOf(m.width(), m.height()) / ctx.resources.displayMetrics.density - 8f).roundToInt().toFloat()
    }

    fun vivo(e: EstadoTam = elegido) { elegido = e; enVivo = true; previa(e.clave) }
    LaunchedEffect(enVivo, elegido) { if (enVivo) previa(elegido.clave) }
    // Al salir de la sección (o de la app), la isla vuelve a la normalidad.
    val ciclo = LocalLifecycleOwner.current
    DisposableEffect(ciclo) {
        val o = LifecycleEventObserver { _, ev -> if (ev == Lifecycle.Event.ON_STOP) { enVivo = false; previa(null) } }
        ciclo.lifecycle.addObserver(o)
        onDispose { ciclo.lifecycle.removeObserver(o); previa(null) }
    }

    Grupo {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)) {
            Text(res.getString(R.string.tam_que), color = c.texto, fontSize = 17.sp, fontWeight = FontWeight.Medium)
            Text(res.getString(R.string.tam_que_det), color = c.texto2, fontSize = 14.sp)
            FlowRow(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (e in EstadoTam.entries) {
                    val si = e == elegido
                    FilterChip(
                        selected = si, onClick = { vivo(e) },
                        label = { Text(res.getString(e.nombre)) },
                        shape = if (si) CircleShape else RoundedCornerShape(12.dp),
                    )
                }
            }
            EnVivo(enVivo)
        }
        Column(Modifier.fillMaxWidth().padding(top = 14.dp)) {
            Text(
                res.getString(elegido.nombre), color = c.texto, fontSize = 17.sp, fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            Text(res.getString(elegido.detalle), color = c.texto2, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 16.dp))
            fun dp(v: Float) = "${v.roundToInt()} dp"
            fun pct(v: Float) = res.getString(R.string.formato_porcentaje, (v * 100).roundToInt())
            when (elegido) {
                EstadoTam.COMPACTA -> {
                    Deslizador(res.getString(R.string.tam_ancho), a.anchoReposo, 0.4f..1f, 0.05f, ::pct) { v -> vivo(); cambiar { it.copy(anchoReposo = v) } }
                    Deslizador(res.getString(R.string.tam_alto), a.grosorReposo, 0.7f..1f, 0.05f, ::pct) { v -> vivo(); cambiar { it.copy(grosorReposo = v) } }
                }
                EstadoTam.ACCESOS -> Deslizador(res.getString(R.string.tam_ancho), a.anchoAccesos.coerceIn(240f, maximo), 240f..maximo, 2f, ::dp) { v ->
                    vivo(); cambiar { it.copy(anchoAccesos = v) }
                }
                EstadoTam.NOTIFICACION -> Deslizador(res.getString(R.string.tam_ancho), a.anchoNotificacion.coerceIn(240f, maximo), 240f..maximo, 2f, ::dp) { v ->
                    vivo(); cambiar { it.copy(anchoNotificacion = v) }
                }
                EstadoTam.MUSICA -> Deslizador(res.getString(R.string.tam_ancho), a.anchoMusica.coerceIn(240f, maximo), 240f..maximo, 2f, ::dp) { v ->
                    vivo(); cambiar { it.copy(anchoMusica = v) }
                }
            }
            Text(
                res.getString(R.string.tam_alto_nota), color = c.texto2, fontSize = 13.sp,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
            )
        }
    }
    Spacer(Modifier.height(12.dp))
    Grupo {
        Column(Modifier.fillMaxWidth().padding(top = 14.dp)) {
            Text(
                res.getString(R.string.tam_ajuste_fino), color = c.texto, fontSize = 17.sp, fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            Text(res.getString(R.string.tam_ajuste_fino_det), color = c.texto2, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 16.dp))
            fun dp(v: Float) = (if (v > 0) "+" else "") + "${v.roundToInt()} dp"
            Deslizador(res.getString(R.string.vertical), a.desplazY.coerceIn(-6f, 6f), -6f..6f, 1f, ::dp) { v -> vivo(); cambiar { it.copy(desplazY = v) } }
            Deslizador(res.getString(R.string.horizontal), a.desplazX.coerceIn(-6f, 6f), -6f..6f, 1f, ::dp) { v -> vivo(); cambiar { it.copy(desplazX = v) } }
            Row(Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(onClick = {
                    val d = Ajustes.POR_DEFECTO
                    cambiar {
                        when (elegido) {
                            EstadoTam.COMPACTA -> it.copy(anchoReposo = d.anchoReposo, grosorReposo = d.grosorReposo, desplazX = 0f, desplazY = 0f)
                            EstadoTam.ACCESOS -> it.copy(anchoAccesos = d.anchoAccesos, desplazX = 0f, desplazY = 0f)
                            EstadoTam.NOTIFICACION -> it.copy(anchoNotificacion = d.anchoNotificacion, desplazX = 0f, desplazY = 0f)
                            EstadoTam.MUSICA -> it.copy(anchoMusica = d.anchoMusica, desplazX = 0f, desplazY = 0f)
                        }
                    }
                    Toast.makeText(ctx, res.getString(R.string.tam_restablecida, res.getString(elegido.nombre)), Toast.LENGTH_SHORT).show()
                }) {
                    Icon(painterResource(R.drawable.tb_restore), null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(res.getString(R.string.tam_restablecer))
                }
                Button(onClick = {
                    enVivo = false; previa(null)
                    Toast.makeText(ctx, res.getString(R.string.tam_guardado), Toast.LENGTH_SHORT).show()
                }) {
                    Icon(painterResource(R.drawable.tb_check), null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(res.getString(R.string.tam_listo))
                }
            }
        }
    }
}

/** "Vista previa en vivo" con un punto rojo que parpadea (solo mientras se ajusta). */
@Composable
private fun EnVivo(visible: Boolean) {
    val res = androidx.compose.ui.platform.LocalResources.current
    // El parpadeo solo corre mientras se ve (sin cuadros de más).
    val alfa = if (visible) {
        val t = rememberInfiniteTransition(label = "vivo")
        t.animateFloat(1f, 0.25f, infiniteRepeatable(tween(600), RepeatMode.Reverse), label = "punto").value
    } else 0f
    Row(
        Modifier.padding(top = 10.dp).alpha(if (visible) 1f else 0f),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(8.dp).alpha(alfa).background(Color(0xFFE94235), CircleShape))
        Spacer(Modifier.width(8.dp))
        Text(res.getString(R.string.tam_en_vivo), color = LocalColores.current.texto2, fontSize = 13.sp)
    }
}
