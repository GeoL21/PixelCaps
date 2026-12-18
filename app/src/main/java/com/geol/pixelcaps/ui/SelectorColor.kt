package com.geol.pixelcaps.ui

import com.geol.pixelcaps.R
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.geol.pixelcaps.config.hexAColor
import kotlin.math.atan2
import kotlin.math.roundToInt
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

/**
 * Selector de color: disco HSV (tono alrededor, saturación hacia el centro), brillo, opacidad,
 * campo hexadecimal y res.getString(R.string.restaurar_color). Devuelve el color al aceptar.
 */
@Composable
fun SelectorColor(
    titulo: String,
    inicial: Int,
    /** res.getString(R.string.restaurar_color): vuelve a seguir la paleta (o a su valor por defecto). */
    alRestaurar: () -> Unit,
    alCerrar: () -> Unit,
    alAceptar: (Int) -> Unit,
) {
    val res = androidx.compose.ui.platform.LocalResources.current
    val c = LocalColores.current
    val hsv0 = remember { FloatArray(3).also { android.graphics.Color.colorToHSV(inicial, it) } }
    var tono by remember { mutableFloatStateOf(hsv0[0]) }
    var sat by remember { mutableFloatStateOf(hsv0[1]) }
    var brillo by remember { mutableFloatStateOf(hsv0[2]) }
    var alfa by remember { mutableFloatStateOf(android.graphics.Color.alpha(inicial) / 255f) }
    fun actual(): Int = android.graphics.Color.HSVToColor((alfa * 255).toInt(), floatArrayOf(tono, sat, brillo))
    var hex by remember { mutableStateOf("#%08X".format(inicial)) }
    fun fijar(col: Int) {
        val h = FloatArray(3); android.graphics.Color.colorToHSV(col, h)
        tono = h[0]; sat = h[1]; brillo = h[2]; alfa = android.graphics.Color.alpha(col) / 255f
        hex = "#%08X".format(col)
    }
    fun sincronizarHex() { hex = "#%08X".format(actual()) }

    PedirFondoDifuminado()
    val fondoVidrio = colorVidrio(LocalColores.current.tarjeta)
    Dialog(onDismissRequest = alCerrar) {
        Column(
            Modifier.entradaAlerta().clip(RoundedCornerShape(28.dp)).background(fondoVidrio)
                .verticalScroll(rememberScrollState(), flingBehavior = FlingIos).padding(vertical = 18.dp),
        ) {
            Text(titulo, color = c.texto, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 22.dp))
            Spacer(Modifier.height(12.dp))
            // Disco de tono y saturación
            Box(Modifier.fillMaxWidth().padding(horizontal = 40.dp).aspectRatio(1f)) {
                Canvas(
                    Modifier.fillMaxWidth().aspectRatio(1f)
                        .pointerInput(Unit) {
                            fun en(o: Offset) {
                                val cx = size.width / 2f; val cy = size.height / 2f
                                val r = min(cx, cy)
                                val dx = o.x - cx; val dy = o.y - cy
                                tono = ((Math.toDegrees(atan2(dy, dx).toDouble()) + 360) % 360).toFloat()
                                sat = (hypot(dx, dy) / r).coerceIn(0f, 1f)
                                sincronizarHex()
                            }
                            detectDragGestures(onDragStart = { en(it) }) { ch, _ -> ch.consume(); en(ch.position) }
                        }
                        .pointerInput(Unit) {
                            detectTapGestures { o ->
                                val cx = size.width / 2f; val cy = size.height / 2f
                                val dx = o.x - cx; val dy = o.y - cy
                                tono = ((Math.toDegrees(atan2(dy, dx).toDouble()) + 360) % 360).toFloat()
                                sat = (hypot(dx, dy) / min(cx, cy)).coerceIn(0f, 1f)
                                sincronizarHex()
                            }
                        },
                ) {
                    val r = size.minDimension / 2f
                    val tonos = (0..12).map { Color.hsv((it * 30f) % 360f, 1f, 1f) }
                    drawCircle(Brush.sweepGradient(tonos, center), r)
                    drawCircle(Brush.radialGradient(listOf(Color.White, Color.Transparent), center, r), r)
                    drawCircle(Color.Black.copy(alpha = 1f - brillo), r)
                    val ang = Math.toRadians(tono.toDouble())
                    val p = Offset(center.x + cos(ang).toFloat() * sat * r, center.y + sin(ang).toFloat() * sat * r)
                    drawCircle(Color(actual()).copy(alpha = 1f), 14.dp.toPx(), p)
                    drawCircle(Color.White, 14.dp.toPx(), p, style = Stroke(3.dp.toPx()))
                }
            }
            Spacer(Modifier.height(8.dp))
            Deslizador(res.getString(R.string.brillo), brillo, 0f..1f, 0.01f, { res.getString(R.string.formato_porcentaje, (it * 100).roundToInt()) }, vibrar = false) { brillo = it; sincronizarHex() }
            Deslizador(res.getString(R.string.opacidad), alfa, 0f..1f, 0.01f, { res.getString(R.string.formato_porcentaje, (it * 100).roundToInt()) }, vibrar = false) { alfa = it; sincronizarHex() }
            Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = hex,
                    onValueChange = { t ->
                        hex = t.uppercase()
                        val limpio = t.trim().removePrefix("#")
                        if (limpio.length == 6 || limpio.length == 8) {
                            val col = hexAColor(limpio, Int.MIN_VALUE)
                            if (col != Int.MIN_VALUE || limpio.equals("80000000", true)) {
                                val h = FloatArray(3); android.graphics.Color.colorToHSV(col, h)
                                tono = h[0]; sat = h[1]; brillo = h[2]; alfa = android.graphics.Color.alpha(col) / 255f
                            }
                        }
                    },
                    label = { Text(res.getString(R.string.hexadecimal)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                    modifier = Modifier.weight(1f),
                )
                Column {
                    Spacer(Modifier.height(8.dp))
                    Row {
                        Muestra(inicial, 26)
                        Spacer(Modifier.width(6.dp))
                        Muestra(actual(), 26)
                    }
                    Text(res.getString(R.string.antes_ahora), color = c.texto2, fontSize = 11.sp)
                }
            }
            TextButton(onClick = { alRestaurar(); alCerrar() }, modifier = Modifier.padding(horizontal = 8.dp)) {
                Text(res.getString(R.string.restaurar_color), color = c.acento, fontWeight = FontWeight.Bold)
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = alCerrar) { Text(res.getString(R.string.comun_cancelar), color = c.texto2) }
                TextButton(onClick = { alAceptar(actual()); alCerrar() }) { Text(res.getString(R.string.aceptar), color = c.acento, fontWeight = FontWeight.Bold) }
            }
        }
    }
}
