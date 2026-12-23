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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ToggleButtonShapes
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.toShape
import androidx.graphics.shapes.RoundedPolygon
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.annotation.DrawableRes
import androidx.compose.ui.res.painterResource
import com.geol.pixelcaps.R
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.sp
import com.geol.pixelcaps.isla.barras.EstiloBarra
import com.geol.pixelcaps.isla.barras.PintorBarra
import kotlin.math.roundToInt


/** Vibración corta en cada paso de un deslizador (como Material 3 Expressive). */
fun android.view.View.tic() {
    performHapticFeedback(
        if (Build.VERSION.SDK_INT >= 34) HapticFeedbackConstants.SEGMENT_FREQUENT_TICK else HapticFeedbackConstants.CLOCK_TICK,
    )
}

/** Encabezado de sección en el color primario, como en los Ajustes del Pixel (letra redondeada). */
@Composable
fun Encabezado(texto: String) {
    Text(
        texto, color = LocalColores.current.acento,
        style = androidx.compose.material3.MaterialTheme.typography.titleSmall.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
        modifier = Modifier.padding(start = 16.dp, top = 22.dp, bottom = 8.dp),
    )
}

private val RADIO_EXTERIOR = 28.dp
private val RADIO_INTERIOR = 10.dp
private val SEPARACION = 3.dp

/**
 * Formas de Material 3 Expressive para los íconos de las listas; se alternan fila a fila:
 * galleta de 9 lados, trébol de 4 hojas, flor, sol y píldora.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private val FORMAS_ICONO: List<RoundedPolygon> by lazy {
    listOf(
        MaterialShapes.Cookie9Sided, MaterialShapes.Clover4Leaf, MaterialShapes.Flower,
        MaterialShapes.Sunny, MaterialShapes.Pill,
    )
}

/** Forma propia de la fila "Estilo de la isla" (ráfaga suave, distinta de las que se alternan). */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
val FORMA_ESTILO: RoundedPolygon by lazy { MaterialShapes.SoftBurst }

/** Reparte las formas en orden dentro de un grupo. */
class ContadorFormas { var n = 0; fun siguiente(): RoundedPolygon = FORMAS_ICONO[n++ % FORMAS_ICONO.size] }

private val LocalContadorFormas = androidx.compose.runtime.staticCompositionLocalOf<ContadorFormas?> { null }

/**
 * Grupo de filas al estilo M3 Expressive: cada fila es su propia tarjeta, separadas por 3 dp;
 * el grupo tiene esquinas exteriores de 28 dp y uniones internas de 10 dp. Los fondos se dibujan
 * detrás de cada fila según su posición (primera, del medio, última).
 */
@Composable
fun Grupo(modifier: Modifier = Modifier, contenido: @Composable () -> Unit) {
    val fondo = LocalColores.current.tarjeta
    val franjas = remember { ArrayList<IntArray>() }
    val contador = remember { ContadorFormas() }
    Layout(
        content = { androidx.compose.runtime.CompositionLocalProvider(LocalContadorFormas provides contador, content = contenido) },
        // El recorte de afuera hace que el efecto al tocar siga las esquinas de 28 dp.
        modifier = modifier.fillMaxWidth().clip(RoundedCornerShape(RADIO_EXTERIOR)).drawBehind {
            val n = franjas.size
            for (i in 0 until n) {
                val (y, h) = franjas[i].let { it[0] to it[1] }
                val ext = RADIO_EXTERIOR.toPx(); val int = RADIO_INTERIOR.toPx()
                val arriba = if (i == 0) ext else int
                val abajo = if (i == n - 1) ext else int
                val forma = RoundedCornerShape(arriba, arriba, abajo, abajo)
                translate(0f, y.toFloat()) {
                    drawOutline(forma.createOutline(Size(size.width, h.toFloat()), layoutDirection, this), fondo)
                }
            }
        },
    ) { medibles, restr ->
        val sep = SEPARACION.roundToPx()
        val piezas = medibles.map { it.measure(restr.copy(minHeight = 0)) }
        val alto = piezas.sumOf { it.height } + sep * (piezas.size - 1).coerceAtLeast(0)
        layout(restr.maxWidth, alto) {
            franjas.clear()
            var y = 0
            for (p in piezas) {
                p.place(0, y)
                franjas.add(intArrayOf(y, p.height))
                y += p.height + sep
            }
        }
    }
}

/** Ícono sobre una forma tonal de M3 Expressive (secondaryContainer); dentro de un grupo, las formas se alternan. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun IconoTonal(@DrawableRes icono: Int, tam: Int = 40, forma: RoundedPolygon? = null) {
    val c = LocalColores.current
    val contador = LocalContadorFormas.current
    val poligono = forma ?: remember(contador) { contador?.siguiente() ?: FORMAS_ICONO[0] }
    val f = poligono.toShape()
    Box(Modifier.size(tam.dp).background(c.contenedor, f), contentAlignment = Alignment.Center) {
        Icon(painterResource(icono), null, tint = c.sobreContenedor, modifier = Modifier.size((tam * 0.55f).dp))
    }
}

@Composable
fun Fila(
    titulo: String,
    detalle: String? = null,
    alPulsar: (() -> Unit)? = null,
    izquierda: (@Composable () -> Unit)? = null,
    derecha: (@Composable () -> Unit)? = null,
    @DrawableRes icono: Int? = null,
    forma: RoundedPolygon? = null,
) {
    val c = LocalColores.current
    val fuente = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    Row(
        Modifier.fillMaxWidth()
            .then(if (alPulsar != null) Modifier.escalaAlTocar(fuente) else Modifier)
            .clip(RoundedCornerShape(RADIO_INTERIOR))
            .then(if (alPulsar != null) Modifier.clickable(fuente, androidx.compose.foundation.LocalIndication.current, onClick = alPulsar) else Modifier)
            .padding(horizontal = 16.dp, vertical = if (detalle != null) 14.dp else 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icono != null) { IconoTonal(icono, forma = forma); Spacer(Modifier.width(16.dp)) }
        if (izquierda != null) { izquierda(); Spacer(Modifier.width(14.dp)) }
        Column(Modifier.weight(1f)) {
            Text(titulo, color = c.texto, fontSize = 17.sp, fontWeight = FontWeight.Medium)
            if (detalle != null) Text(detalle, color = c.texto2, fontSize = 14.sp)
        }
        if (derecha != null) { Spacer(Modifier.width(12.dp)); derecha() }
    }
}

/** Fila que abre otra pantalla (sin flecha: en M3 Expressive toda la fila es el botón). */
@Composable
fun FilaNavegar(titulo: String, detalle: String? = null, @DrawableRes icono: Int? = null, forma: RoundedPolygon? = null, alPulsar: () -> Unit) =
    Fila(titulo, detalle, alPulsar, icono = icono, forma = forma)

/** Interruptor con el check dentro del círculo cuando está activado (como en los Ajustes del Pixel). */
@Composable
fun Interruptor(valor: Boolean, alCambiar: (Boolean) -> Unit) =
    Switch(
        checked = valor,
        onCheckedChange = alCambiar,
        thumbContent = if (valor) {
            { Icon(painterResource(R.drawable.tb_check), null, Modifier.size(SwitchDefaults.IconSize).entradaExito()) }
        } else null,
    )

@Composable
fun FilaInterruptor(titulo: String, detalle: String? = null, valor: Boolean, @DrawableRes icono: Int? = null, alCambiar: (Boolean) -> Unit) =
    Fila(titulo, detalle, alPulsar = { alCambiar(!valor) }, icono = icono, derecha = { Interruptor(valor, alCambiar) })

/** Interruptor principal de una pantalla ("Usar accesos"): píldora grande, como "Usar PixelCaps". */
@Composable
fun FilaPrincipal(titulo: String, detalle: String, valor: Boolean, alCambiar: (Boolean) -> Unit) {
    val esq = androidx.compose.material3.MaterialTheme.colorScheme
    val fuente = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    Row(
        Modifier.padding(top = 4.dp, bottom = 12.dp).escalaAlTocar(fuente).fillMaxWidth().clip(RoundedCornerShape(50))
            .background(esq.primaryContainer)
            .clickable(fuente, androidx.compose.foundation.LocalIndication.current) { alCambiar(!valor) }
            .padding(horizontal = 24.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(titulo, color = esq.onPrimaryContainer, fontSize = 20.sp, fontWeight = FontWeight.Medium)
            Text(detalle, color = esq.onPrimaryContainer, fontSize = 14.sp)
        }
        Spacer(Modifier.width(12.dp))
        Interruptor(valor, alCambiar)
    }
}

/** Lo que depende de un interruptor principal: apagado se ve atenuado y no se puede tocar (sí desplazar). */
@Composable
fun SegunInterruptor(encendido: Boolean, contenido: @Composable () -> Unit) {
    Box {
        Column(if (encendido) Modifier else Modifier.graphicsLayer { alpha = 0.4f }.clearAndSetSemantics { }) { contenido() }
        // Encima de todo: se queda con los toques.
        if (!encendido) Box(Modifier.matchParentSize().pointerInput(Unit) { })
    }
}

@Composable
fun Muestra(color: Int, tam: Int = 28) {
    Box(
        Modifier.size(tam.dp).clip(CircleShape)
            .background(Color(color))
            .border(1.dp, LocalColores.current.linea, CircleShape),
    )
}

/** Color con su muestra a la derecha (el código hexadecimal solo se ve dentro del selector). */
@Composable
fun FilaColor(titulo: String, color: Int, detalle: String? = null, alPulsar: () -> Unit) =
    Fila(titulo, detalle, alPulsar, derecha = { Muestra(color) })

/**
 * Botones conectados de Material 3 Expressive (ToggleButton): el elegido va relleno y en forma
 * de píldora; los demás, tonales con esquinas interiores pequeñas.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun <T> Segmentado(opciones: List<Pair<T, String>>, elegida: T, alCambiar: (T) -> Unit) {
    val vista = LocalView.current
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        opciones.forEach { (valor, nombre) ->
            ToggleButton(
                checked = valor == elegida,
                onCheckedChange = { if (valor != elegida) { vista.tic(); alCambiar(valor) } },
                modifier = Modifier.weight(1f),
                // Cápsulas separadas, redondas en ambos extremos (elegida o no).
                shapes = CircleShape.let { ToggleButtonShapes(it, it, it) },
            ) { Text(nombre, maxLines = 1, fontSize = 14.sp) }
        }
    }
}

/**
 * Deslizador estilo Material 3 Expressive, dibujado con el MISMO PintorBarra de la isla: pista
 * gruesa, indicador en píldora con hueco a cada lado y punto al final. Al arrastrar, el
 * indicador se adelgaza (con resorte) y vibra en cada paso.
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
        pintor.also {
            it.aplicar(
                EstiloBarra(
                    grosorActivo = 16f, grosorInactivo = 16f, alturaOnda = 0f, anchoIndicador = 4f,
                    altoIndicador = 40f, hueco = 6f, radioPunto = 2.5f,
                    colorActivo = c.acento.toArgb(), colorInactivo = c.pista.toArgb(),
                    colorIndicador = c.acento.toArgb(), colorPunto = c.acento.toArgb(),
                ),
            )
        }
    }
    var arrastrando by remember { mutableStateOf(false) }
    val escala by animateFloatAsState(
        if (arrastrando) 0.5f else 1f, com.geol.pixelcaps.movimiento.Movimiento.micro(com.geol.pixelcaps.movimiento.Movimiento.UMBRAL_ESCALA), label = "indicador",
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
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
        Row(Modifier.fillMaxWidth()) {
            Text(titulo, color = c.texto, fontSize = 17.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
            Text(formato(valor), color = c.acento, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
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

/** Segundos con el formato del teléfono (1.5 s / 1,5 s). */
fun segundos(ms: Float) = String.format(java.util.Locale.getDefault(), "%.1f s", ms / 1000f)
