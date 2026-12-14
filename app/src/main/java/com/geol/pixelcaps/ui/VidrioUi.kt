package com.geol.pixelcaps.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/*
 * Difuminado DENTRO de la app (estilo Android 17), solo con RenderEffect de Compose: la barra
 * superior difumina la lista que pasa por debajo, y las hojas y diálogos difuminan la pantalla
 * detrás. Nada de esto toca otras apps. Si el teléfono tiene el desenfoque apagado (por ejemplo,
 * con el ahorro de batería), se usan colores sólidos del tema.
 */

/** Lo que se dibuja detrás de la barra (la lista), grabado en una capa para volver a dibujarlo difuminado. */
class FuenteVidrio(val capa: GraphicsLayer) {
    var origen = Offset.Zero
    /** Radio con el que se creó el efecto de desenfoque de la barra. */
    internal var radioEfecto = -1f
}

@Composable
fun rememberFuenteVidrio(): FuenteVidrio {
    val capa = rememberGraphicsLayer()
    return remember(capa) { FuenteVidrio(capa) }
}

/**
 * Graba el contenido en [f] (y lo dibuja normal). Sin desenfoque ([activa] = false) no graba nada:
 * la barra usa un color sólido y la copia sería trabajo perdido en cada cuadro.
 */
fun Modifier.fuenteVidrio(f: FuenteVidrio, activa: Boolean = true): Modifier = if (!activa) this else this
    .onGloballyPositioned { f.origen = it.positionInRoot() }
    .drawWithContent {
        f.capa.record { this@drawWithContent.drawContent() }
        drawLayer(f.capa)
    }

/**
 * Fondo de vidrio: el contenido de [f] que queda debajo, difuminado ([radio]) y teñido con [tinte].
 * [fuerza] (0–1) mezcla desde [solido] (sin vidrio) hasta el vidrio completo.
 */
fun Modifier.vidrioDetras(
    f: FuenteVidrio,
    capaDifusa: GraphicsLayer,
    radio: Dp,
    solido: Color,
    tinte: Color,
    fuerza: Float,
    conDesenfoque: Boolean,
): Modifier {
    var yo = Offset.Zero
    return this
        .onGloballyPositioned { yo = it.positionInRoot() }
        .drawWithContent {
            if (fuerza <= 0.001f) {
                drawRect(solido)
            } else if (!conDesenfoque) {
                // Sin desenfoque: color sólido del tema (como la barra normal de Material 3).
                drawRect(androidx.compose.ui.graphics.lerp(solido, tinte.copy(alpha = 1f), fuerza))
            } else {
                // Se difumina una copia a 1/REDUCCION del tamaño (mismo aspecto, mucho menos trabajo)
                // y se dibuja ampliada: así la barra no le quita cuadros al scroll a 120 Hz.
                val k = 1f / REDUCCION
                val r = radio.toPx() * k
                // El efecto se crea solo si cambia el radio (no en cada cuadro del scroll).
                if (f.radioEfecto != r) { f.radioEfecto = r; capaDifusa.renderEffect = BlurEffect(r, r, TileMode.Clamp) }
                val desp = f.origen - yo
                val alto = size.height * k
                val difuminado = DESVANECER.toPx().coerceAtMost(size.height) * k
                val color = androidx.compose.ui.graphics.lerp(solido, tinte, fuerza)
                // Todo en la copia pequeña (que ya es una capa aparte por el desenfoque): la lista,
                // el color encima y el desvanecido al pie, sin otra capa a tamaño completo.
                capaDifusa.record(IntSize((size.width * k).roundToInt().coerceAtLeast(1), alto.roundToInt().coerceAtLeast(1))) {
                    scale(k, k, pivot = Offset.Zero) { translate(desp.x, desp.y) { drawLayer(f.capa) } }
                    drawRect(color)
                    // El vidrio se desvanece en su borde de abajo (sin franja ni corte recto), como en Android 17.
                    drawRect(
                        androidx.compose.ui.graphics.Brush.verticalGradient(
                            0f to Color.Black, 1f to Color.Transparent,
                            startY = alto - difuminado, endY = alto,
                        ),
                        blendMode = androidx.compose.ui.graphics.BlendMode.DstIn,
                    )
                }
                scale(REDUCCION, REDUCCION, pivot = Offset.Zero) { drawLayer(capaDifusa) }
            }
            drawContent()
        }
}

/** Alto del desvanecido al pie de la barra de vidrio. */
private val DESVANECER = 28.dp

/** Cuánto se reduce la copia que se difumina en la barra. */
private const val REDUCCION = 4f

/** Cuántas hojas o diálogos piden difuminar la pantalla de atrás (más de 0 = difuminar). */
val LocalDifuminarFondo = compositionLocalOf<MutableIntState> { mutableIntStateOf(0) }

/** Mientras esté en pantalla, la app se difumina detrás. */
@Composable
fun PedirFondoDifuminado() {
    val n = LocalDifuminarFondo.current
    DisposableEffect(n) {
        n.intValue++
        onDispose { n.intValue-- }
    }
}

/** Color de una superficie de vidrio (hoja o diálogo): translúcido con desenfoque, sólido sin él. */
@Composable
fun colorVidrio(base: Color): Color =
    if (desenfoqueDisponible()) base.copy(alpha = 0.78f) else base

/** Diálogo de Material 3 sobre vidrio: translúcido, y la pantalla de atrás se difumina. */
@Composable
fun Alerta(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: (@Composable () -> Unit)? = null,
    title: (@Composable () -> Unit)? = null,
    text: (@Composable () -> Unit)? = null,
) {
    PedirFondoDifuminado()
    AlertDialog(
        onDismissRequest = onDismissRequest,
        confirmButton = confirmButton,
        modifier = modifier,
        dismissButton = dismissButton,
        title = title,
        text = text,
        containerColor = colorVidrio(MaterialTheme.colorScheme.surfaceContainerHigh),
        properties = DialogProperties(),
    )
}

/**
 * Hoja inferior de vidrio: la pantalla de atrás se difumina y la hoja deja ver ese difuminado.
 * Se abre y se cierra con resorte; se cierra con atrás, tocando fuera o arrastrando hacia abajo.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun BoxScope.HojaVidrio(visible: Boolean, titulo: String, alCerrar: () -> Unit, contenido: @Composable ColumnScope.() -> Unit) {
    val movimiento = MaterialTheme.motionScheme
    val c = LocalColores.current
    if (visible) {
        PedirFondoDifuminado()
        BackHandler(onBack = alCerrar)
    }
    AnimatedVisibility(visible, enter = fadeIn(movimiento.defaultEffectsSpec()), exit = fadeOut(movimiento.fastEffectsSpec())) {
        Box(
            Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.32f))
                .clickable(remember { MutableInteractionSource() }, indication = null, onClick = alCerrar),
        )
    }
    val altoMax = with(androidx.compose.ui.platform.LocalDensity.current) { (androidx.compose.ui.platform.LocalWindowInfo.current.containerSize.height * 0.92f).toDp() }
    AnimatedVisibility(
        visible,
        modifier = Modifier.align(Alignment.BottomCenter),
        enter = slideInVertically(movimiento.defaultSpatialSpec()) { it },
        exit = slideOutVertically(movimiento.fastSpatialSpec()) { it },
    ) {
        var arrastre by remember { mutableFloatStateOf(0f) }
        val alcance = rememberCoroutineScope()
        val umbral = with(androidx.compose.ui.platform.LocalDensity.current) { 120.dp.toPx() }
        Column(
            Modifier.fillMaxWidth().heightIn(max = altoMax)
                .offset { IntOffset(0, arrastre.roundToInt()) }
                .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .background(colorVidrio(MaterialTheme.colorScheme.surfaceContainerLow))
                // Para que los toques no lleguen a la capa de atrás (que cierra la hoja).
                .clickable(remember { MutableInteractionSource() }, indication = null) {},
        ) {
            // Asa y título: se arrastran hacia abajo para cerrar.
            Column(
                Modifier.fillMaxWidth().pointerInput(Unit) {
                    detectVerticalDragGestures(
                        onDragEnd = {
                            if (arrastre > umbral) alCerrar()
                            else alcance.launch {
                                androidx.compose.animation.core.animate(arrastre, 0f, animationSpec = androidx.compose.animation.core.spring(0.6f, 500f)) { v, _ ->
                                    arrastre = v
                                }
                            }
                        },
                        onDragCancel = { arrastre = 0f },
                    ) { ch, d -> ch.consume(); arrastre = (arrastre + d).coerceAtLeast(0f) }
                },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(Modifier.height(12.dp))
                Box(Modifier.size(width = 32.dp, height = 4.dp).clip(CircleShape).background(c.texto2.copy(alpha = 0.4f)))
                Text(
                    titulo, style = MaterialTheme.typography.headlineSmall, color = c.texto,
                    modifier = Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 8.dp),
                )
            }
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
                contenido()
                Spacer(Modifier.height(16.dp))
                Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
            }
        }
    }
}
