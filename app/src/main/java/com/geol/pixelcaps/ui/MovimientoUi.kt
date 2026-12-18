package com.geol.pixelcaps.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateDecay
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.foundation.OverscrollEffect
import androidx.compose.foundation.OverscrollFactory
import androidx.compose.foundation.gestures.FlingBehavior
import androidx.compose.foundation.gestures.ScrollScope
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import com.geol.pixelcaps.movimiento.Movimiento
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.sign

/*
 * Movimiento de iOS en la interfaz de la app. Los valores viven en [Movimiento]; aquí solo se usan.
 * Todo se anima en graphicsLayer / en la fase de colocación: nada recompone ni remide por cuadro.
 */

/** Tarjeta o fila que se hunde un poco al tocarla (resorte de botón, escala 0,97). */
@Composable
fun Modifier.escalaAlTocar(fuente: MutableInteractionSource, escala: Float = Movimiento.ESCALA_TARJETA): Modifier {
    val apretado by fuente.collectIsPressedAsState()
    val e by animateFloatAsState(if (apretado) escala else 1f, Movimiento.escala(), label = "toque")
    return graphicsLayer { scaleX = e; scaleY = e }
}

/** Diálogo que aparece como una alerta de iOS: escala 0,8 → 1 con el resorte de alerta. */
@Composable
fun Modifier.entradaAlerta(): Modifier {
    val e = remember { Animatable(Movimiento.ESCALA_ALERTA) }
    val a = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        launch { e.animateTo(1f, Movimiento.alerta(Movimiento.UMBRAL_ESCALA)) }
        launch { a.animateTo(1f, Movimiento.fundido()) }
    }
    return graphicsLayer { scaleX = e.value; scaleY = e.value; alpha = a.value }
}

/** Check de éxito: aparece desde 0,5 con el resorte de éxito de iOS. */
@Composable
fun Modifier.entradaExito(): Modifier {
    val e = remember { Animatable(0.5f) }
    LaunchedEffect(Unit) { e.animateTo(1f, Movimiento.exito(Movimiento.UMBRAL_ESCALA)) }
    return graphicsLayer { scaleX = e.value; scaleY = e.value }
}

/** La primera vez que se abre Ajustes, los grupos entran escalonados (30 ms entre uno y otro). */
private var escalonadoHecho = false

@Composable
fun recordarEscalonado(): Boolean = remember { !escalonadoHecho.also { escalonadoHecho = true } }

@Composable
fun Modifier.escalonado(i: Int, activo: Boolean): Modifier {
    if (!activo) return this
    val desde = with(LocalDensity.current) { 16.dp.toPx() }
    val t = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(i * Movimiento.ESCALONADO_GRUPO_MS)
        t.animateTo(1f, Movimiento.snappy(Movimiento.UMBRAL_ESCALA))
    }
    return graphicsLayer { alpha = t.value.coerceIn(0f, 1f); translationY = (1f - t.value) * desde }
}

// ---- Scroll: inercia de iOS (r = 0,998) y efecto liga en los bordes ----

/** Inercia de iOS: la velocidad cae r^t (t en ms). En Compose: fricción −4,2 × multiplicador. */
object FlingIos : FlingBehavior {
    private val decaimiento = exponentialDecay<Float>(frictionMultiplier = -ln(Movimiento.DECELERACION) * 1000f / 4.2f)

    override suspend fun ScrollScope.performFling(initialVelocity: Float): Float {
        if (abs(initialVelocity) < 1f) return initialVelocity
        var queda = initialVelocity
        var ultimo = 0f
        AnimationState(0f, initialVelocity).animateDecay(decaimiento) {
            val d = value - ultimo
            val usado = scrollBy(d)
            ultimo = value
            queda = velocity
            // Llegó al borde: lo que sobra de velocidad lo recibe el efecto liga.
            if (abs(d - usado) > 0.5f) cancelAnimation()
        }
        return queda
    }
}

/**
 * Efecto liga de iOS en lugar del estiramiento de Android: al pasarse del borde el contenido se
 * desplaza con b = (1 − 1 / (x · 0,55 / d + 1)) · d; al soltar vuelve con .snappy y la velocidad
 * del dedo (o la que le quedó al fling al chocar con el borde).
 */
class LigaOverscroll : OverscrollEffect {
    private val dx = mutableFloatStateOf(0f)
    private val dy = mutableFloatStateOf(0f)
    internal var ancho = 1f
    internal var alto = 1f
    internal val x get() = dx.floatValue
    internal val y get() = dy.floatValue

    override val isInProgress: Boolean get() = dx.floatValue != 0f || dy.floatValue != 0f

    /** Si el dedo vuelve hacia adentro, primero recoge lo estirado. Devuelve lo consumido. */
    private fun recoger(s: androidx.compose.runtime.MutableFloatState, d: Float, tam: Float): Float {
        val v = s.floatValue
        if (v == 0f || d == 0f || sign(d) == sign(v)) return 0f
        val exceso = Movimiento.ligaInversa(v, tam)
        val nuevo = exceso + d
        if (sign(nuevo) != sign(exceso)) { s.floatValue = 0f; return -exceso }
        s.floatValue = Movimiento.liga(nuevo, tam)
        return d
    }

    private fun estirar(s: androidx.compose.runtime.MutableFloatState, d: Float, tam: Float) {
        if (abs(d) < 0.5f) return
        s.floatValue = Movimiento.liga(Movimiento.ligaInversa(s.floatValue, tam) + d, tam)
    }

    override fun applyToScroll(delta: Offset, source: NestedScrollSource, performScroll: (Offset) -> Offset): Offset {
        val rx = recoger(dx, delta.x, ancho)
        val ry = recoger(dy, delta.y, alto)
        val resto = Offset(delta.x - rx, delta.y - ry)
        val usado = performScroll(resto)
        val sobra = resto - usado
        if (source == NestedScrollSource.UserInput) {
            estirar(dx, sobra.x, ancho)
            estirar(dy, sobra.y, alto)
            return delta
        }
        return Offset(rx, ry) + usado
    }

    override suspend fun applyToFling(velocity: Velocity, performFling: suspend (Velocity) -> Velocity) {
        // Se soltó estirado: vuelve con la velocidad del dedo, sin lanzar el contenido.
        if (isInProgress) { volver(velocity); return }
        val queda = performFling(velocity)
        if (abs(queda.x) > 1f || abs(queda.y) > 1f) volver(queda)
    }

    private suspend fun volver(v: Velocity) = coroutineScope {
        val tope = Movimiento.VEL_MAX_LIGA
        launch { animate(dx.floatValue, 0f, v.x.coerceIn(-tope, tope), Movimiento.snappy(Movimiento.UMBRAL_PX)) { a, _ -> dx.floatValue = a } }
        launch { animate(dy.floatValue, 0f, v.y.coerceIn(-tope, tope), Movimiento.snappy(Movimiento.UMBRAL_PX)) { a, _ -> dy.floatValue = a } }
    }

    override val node: DelegatableNode = NodoLiga(this)
}

/** Desplaza el contenido en la capa (solo la capa se actualiza por cuadro). */
private class NodoLiga(private val e: LigaOverscroll) : Modifier.Node(), LayoutModifierNode {
    override fun MeasureScope.measure(measurable: Measurable, constraints: Constraints): MeasureResult {
        val p = measurable.measure(constraints)
        e.ancho = p.width.toFloat().coerceAtLeast(1f)
        e.alto = p.height.toFloat().coerceAtLeast(1f)
        return layout(p.width, p.height) {
            p.placeWithLayer(0, 0) { translationX = e.x; translationY = e.y }
        }
    }
}

/** Todas las listas de la app usan el efecto liga. */
object FabricaLiga : OverscrollFactory {
    override fun createOverscrollEffect(): OverscrollEffect = LigaOverscroll()
    override fun hashCode(): Int = 1
    override fun equals(other: Any?): Boolean = other === this
}
