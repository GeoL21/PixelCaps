package com.geol.pixelcaps.ui

import android.app.PendingIntent
import android.view.HapticFeedbackConstants
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.geol.pixelcaps.config.Ajustes
import com.geol.pixelcaps.config.Recursos
import com.geol.pixelcaps.estado.Actividad
import com.geol.pixelcaps.estado.Ejemplos
import com.geol.pixelcaps.estado.Musica
import com.geol.pixelcaps.isla.AnfitrionPrevia
import com.geol.pixelcaps.isla.Geometria
import com.geol.pixelcaps.isla.Presentador
import com.geol.pixelcaps.isla.contenido.Acciones

/**
 * Vista previa en vivo: la isla de verdad (Views nativas, mismos contenidos y animaciones),
 * con la configuración actual. Debajo, botones para ver cada estado.
 */
@Composable
fun VistaPrevia(ajustes: Ajustes) {
    val ctx = LocalContext.current
    val c = LocalColores.current
    var presentador by remember { mutableStateOf<Presentador?>(null) }
    var anfitrion by remember { mutableStateOf<AnfitrionPrevia?>(null) }
    var actividad by remember { mutableStateOf<Actividad?>(Ejemplos.musica()) }
    var anteriores by remember { mutableStateOf<Ajustes?>(null) }

    Column(Modifier.fillMaxWidth().background(c.fondo)) {
        AndroidView(
            factory = { cx ->
                val a = AnfitrionPrevia(cx, Geometria.medir(cx, ajustes))
                val acc = object : Acciones {
                    override fun enviar(pi: PendingIntent?) = false
                    override fun abrirApp(paquete: String) = Unit
                    override fun pausarOReanudar(m: Musica) {
                        actividad = Ejemplos.musica(!m.sonando)
                    }
                    override fun siguiente(m: Musica) = Unit
                    override fun abrirMusica(m: Musica) = Unit
                    override fun expandirMusica() { presentador?.expandirMusica() }
                    override fun cerrarTemporal() = Unit
                    override fun vibrar(largo: Boolean) {
                        a.performHapticFeedback(if (largo) HapticFeedbackConstants.LONG_PRESS else HapticFeedbackConstants.CONTEXT_CLICK)
                    }
                }
                val p = Presentador(cx, a, acc)
                // En la vista previa se toca la isla directamente (no hay ventana de toque).
                a.vista.setOnTouchListener { _, e ->
                    if (e.action == android.view.MotionEvent.ACTION_UP) {
                        a.vista.performClick() // también avisa a los lectores de pantalla
                        val izq = a.vista.centroX - a.vista.ancho / 2f
                        a.vista.alTocar?.invoke(e.x - izq, e.y - a.geo.arriba)
                    }
                    true
                }
                anfitrion = a
                presentador = p
                a
            },
            modifier = Modifier.fillMaxWidth(),
        )
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val opciones = listOf<Pair<String, () -> Actividad?>>(
                "Música" to { Ejemplos.musica() },
                "Telegram" to { Ejemplos.telegram() },
                "WhatsApp" to { Ejemplos.whatsapp() },
                "Otras" to { Ejemplos.otras() },
                "Llamada" to { Ejemplos.llamada() },
                "Temporizador" to { Ejemplos.tiempo() },
                "Carga" to { Ejemplos.carga() },
                "Ocultar" to { null },
            )
            for ((nombre, crear) in opciones) {
                Box(
                    Modifier.clip(RoundedCornerShape(18.dp)).background(c.contenedor)
                        .clickable { actividad = crear() }.padding(horizontal = 14.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) { Text(nombre, color = c.sobreContenedor, fontWeight = FontWeight.Bold, fontSize = 14.sp) }
            }
        }
    }

    // Configuración nueva → recursos preparados una vez → la previa se actualiza en vivo.
    LaunchedEffect(ajustes, presentador) {
        val p = presentador ?: return@LaunchedEffect
        val antes = anteriores
        val geo = if (antes == null || ajustes.cambiaGeometria(antes)) Geometria.medir(ctx, ajustes) else null
        anteriores = ajustes
        p.aplicar(Recursos(ctx, ajustes), geo)
    }
    LaunchedEffect(actividad, presentador) {
        val p = presentador ?: return@LaunchedEffect
        if (actividad is Musica) p.expandir()
        p.mostrar(actividad)
    }
    DisposableEffect(Unit) { onDispose { presentador = null } }
}
