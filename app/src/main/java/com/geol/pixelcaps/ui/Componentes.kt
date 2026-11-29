package com.geol.pixelcaps.ui

import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.geol.pixelcaps.isla.barras.EstiloBarra
import com.geol.pixelcaps.isla.barras.PintorBarra
import java.util.Locale
import kotlin.math.roundToInt

val ES = Locale.forLanguageTag("es")

/** Vibración corta en cada paso de un deslizador (como Material 3 Expressive). */
fun android.view.View.tic() {
    performHapticFeedback(
        if (Build.VERSION.SDK_INT >= 34) HapticFeedbackConstants.SEGMENT_FREQUENT_TICK else HapticFeedbackConstants.CLOCK_TICK,
    )
}

@Composable
fun Titulo(texto: String, modifier: Modifier = Modifier) {
    Text(texto, color = LocalColores.current.texto, fontSize = 28.sp, fontWeight = FontWeight.Bold, modifier = modifier)
}

@Composable
fun Encabezado(texto: String) {
    Text(
        texto, color = LocalColores.current.acento, fontSize = 14.sp, fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(start = 8.dp, top = 18.dp, bottom = 8.dp),
    )
}

/** Tarjeta redondeada que agrupa filas. */
@Composable
fun Grupo(contenido: @Composable ColumnScope.() -> Unit) {
    val c = LocalColores.current
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(c.tarjeta).padding(vertical = 4.dp),
        content = contenido,
    )
}

@Composable
fun Fila(
    titulo: String,
    detalle: String? = null,
    alPulsar: (() -> Unit)? = null,
    izquierda: (@Composable () -> Unit)? = null,
    derecha: (@Composable () -> Unit)? = null,
) {
    val c = LocalColores.current
    Row(
        Modifier.fillMaxWidth()
            .then(if (alPulsar != null) Modifier.clickable(onClick = alPulsar) else Modifier)
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (izquierda != null) { izquierda(); Spacer(Modifier.width(14.dp)) }
        Column(Modifier.weight(1f)) {
            Text(titulo, color = c.texto, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            if (detalle != null) Text(detalle, color = c.texto2, fontSize = 14.sp)
        }
        if (derecha != null) { Spacer(Modifier.width(12.dp)); derecha() }
    }
}

@Composable
fun FilaNavegar(titulo: String, detalle: String? = null, alPulsar: () -> Unit) =
    Fila(titulo, detalle, alPulsar, derecha = { Text("›", color = LocalColores.current.texto2, fontSize = 26.sp) })

@Composable
fun FilaInterruptor(titulo: String, detalle: String? = null, valor: Boolean, alCambiar: (Boolean) -> Unit) {
    val c = LocalColores.current
    Fila(titulo, detalle, alPulsar = { alCambiar(!valor) }, derecha = {
        Switch(
            checked = valor, onCheckedChange = alCambiar,
            colors = SwitchDefaults.colors(
                checkedThumbColor = c.acentoFondo, checkedTrackColor = c.acento,
                uncheckedThumbColor = c.texto2, uncheckedTrackColor = Color(0xFF1A1A1A), uncheckedBorderColor = c.linea,
            ),
        )
    })
}

@Composable
fun Muestra(color: Int, tam: Int = 30) {
    Box(
        Modifier.size(tam.dp).clip(CircleShape)
            .background(Color(color))
            .border(1.dp, Color(0x33FFFFFF), CircleShape),
    )
}

@Composable
fun FilaColor(titulo: String, color: Int, alPulsar: () -> Unit) =
    Fila(titulo, "#%08X".format(color), alPulsar, derecha = { Muestra(color) })

/** Opciones en píldoras; la elegida va con el acento. */
@Composable
fun <T> Segmentado(opciones: List<Pair<T, String>>, elegida: T, alCambiar: (T) -> Unit) {
    val c = LocalColores.current
    val vista = LocalView.current
    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for ((valor, nombre) in opciones) {
            val si = valor == elegida
            Box(
                Modifier.weight(1f).height(44.dp).clip(RoundedCornerShape(22.dp))
                    .background(if (si) c.acento else Color(0xFF1A1A1A))
                    .clickable { if (!si) { vista.tic(); alCambiar(valor) } },
                contentAlignment = Alignment.Center,
            ) {
                Text(nombre, color = if (si) c.acentoFondo else c.texto, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            }
        }
    }
}

/**
 * Deslizador estilo Material 3 Expressive (como el volumen de Mornye), dibujado con el MISMO
 * PintorBarra de la isla: pista gruesa, indicador en píldora con hueco a cada lado y punto al
 * final. Al arrastrar, el indicador se adelgaza (con resorte) y vibra en cada paso.
 */
@Composable
fun Deslizador(
    titulo: String,
    valor: Float,
    rango: ClosedFloatingPointRange<Float>,
    paso: Float,
    formato: (Float) -> String,
    vibrar: Boolean = true,
    alCambiar: (Float) -> Unit,
) {
    val c = LocalColores.current
    val densidad = LocalDensity.current.density
    val vista = LocalView.current
    val pintor = remember { PintorBarra(densidad) }
    remember(c.acento, c.pista) {
        pintor.also { it.aplicar(
            EstiloBarra(
                grosorActivo = 16f, grosorInactivo = 16f, alturaOnda = 0f, anchoIndicador = 4f,
                altoIndicador = 40f, hueco = 6f, radioPunto = 2.5f,
                colorActivo = c.acento.toArgb(), colorInactivo = c.pista.toArgb(),
                colorIndicador = c.acento.toArgb(), colorPunto = c.acento.toArgb(),
            ),
        ) }
    }
    var arrastrando by remember { mutableStateOf(false) }
    val escala by animateFloatAsState(
        if (arrastrando) 0.5f else 1f, spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMediumLow), label = "indicador",
    )
    var ancho by remember { mutableIntStateOf(0) }
    val actual by rememberUpdatedState(valor)
    val cambio by rememberUpdatedState(alCambiar)
    fun cambiarEn(x: Float) {
        val f = pintor.fraccionEn(x)
        val crudo = rango.start + f * (rango.endInclusive - rango.start)
        val n = ((crudo - rango.start) / paso).roundToInt() * paso + rango.start
        val v = n.coerceIn(rango.start, rango.endInclusive)
        if (v != actual) { if (vibrar) vista.tic(); cambio(v) }
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 10.dp)) {
        Row(Modifier.fillMaxWidth()) {
            Text(titulo, color = c.texto, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Text(formato(valor), color = c.acento, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(6.dp))
        Canvas(
            Modifier.fillMaxWidth().height(44.dp)
                .onSizeChanged { ancho = it.width; pintor.medir(it.width, it.height) }
                .pointerInput(rango, paso) { detectTapGestures { cambiarEn(it.x) } }
                .pointerInput(rango, paso) {
                    detectHorizontalDragGestures(
                        onDragStart = { arrastrando = true; cambiarEn(it.x) },
                        onDragEnd = { arrastrando = false },
                        onDragCancel = { arrastrando = false },
                        onHorizontalDrag = { ch, _ -> ch.consume(); cambiarEn(ch.position.x) },
                    )
                },
        ) {
            val f = ((valor - rango.start) / (rango.endInclusive - rango.start)).coerceIn(0f, 1f)
            drawIntoCanvas { pintor.dibujar(it.nativeCanvas, f, 0f, 0f, escala) }
        }
    }
}

fun segundos(ms: Float) = String.format(ES, "%.1f s", ms / 1000f)
