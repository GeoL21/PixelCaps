package com.geol.pixelcaps.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/**
 * Título centrado en la pantalla (no en el espacio que deja la barra) que se arma letra por
 * letra al abrir la app: empieza lento y acelera; cada letra sube, crece y aparece.
 */
@Composable
fun TituloAnimado(texto: String) {
    // Un solo avance para todas las letras: arranca lento y acelera (cada letra sale antes que la
    // anterior termine, y cada vez más seguido). Se lee en la capa gráfica: no recompone.
    // La barra tiene dos copias del título (grande y encogido) y solo se ve una a la vez: se anima
    // solo la grande; la encogida es un texto normal (una sola vista, sin animación).
    val base = LocalTextStyle.current
    val grande = base.fontSize.value > 30f
    val avance = remember(texto) { Animatable(if (grande) 0f else 1f) }
    LaunchedEffect(texto) {
        if (!grande) return@LaunchedEffect
        delay(ESPERA_MS)
        avance.animateTo(1f, tween(DURACION_MS, easing = CubicBezierEasing(0.55f, 0f, 0.8f, 0.45f)))
    }
    val n = texto.length
    val subida = with(LocalDensity.current) { 18.dp.toPx() }
    // Más grande en la barra expandida; en la encogida, el tamaño normal de la barra.
    val estilo = if (grande) base.copy(fontSize = 56.sp, lineHeight = 62.sp) else base
    // La "C" de PixelCaps lleva el color de acento del sistema (el del fondo de pantalla).
    val acento = saturado(MaterialTheme.colorScheme.primary)
    val iAcento = texto.indexOf('C')
    // Corrimiento para que el centro del título coincida con el centro de la pantalla.
    var corrimiento by remember { mutableFloatStateOf(0f) }
    Box(
        Modifier.fillMaxWidth().onPlaced { c ->
            val raiz = generateSequence(c) { it.parentLayoutCoordinates }.last()
            val centroCaja = c.positionInRoot().x + c.size.width / 2f
            corrimiento = raiz.size.width / 2f - centroCaja
        },
        contentAlignment = Alignment.Center,
    ) {
        if (!grande) {
            val conAcento = androidx.compose.ui.text.buildAnnotatedString {
                append(texto)
                if (iAcento >= 0) addStyle(androidx.compose.ui.text.SpanStyle(color = acento), iAcento, iAcento + 1)
            }
            Text(conAcento, maxLines = 1, style = estilo, modifier = Modifier.graphicsLayer { translationX = corrimiento })
            return@Box
        }
        Row(Modifier.graphicsLayer { translationX = corrimiento }) {
            texto.forEachIndexed { i, ch ->
                Text(
                    ch.toString(), maxLines = 1, style = estilo,
                    color = if (i == iAcento) acento else androidx.compose.ui.graphics.Color.Unspecified,
                    modifier = Modifier.graphicsLayer {
                        // Avance propio de la letra: entra en su tramo y se asienta suave.
                        val bruto = ((avance.value * (n + SOLAPE) - i) / SOLAPE).coerceIn(0f, 1f)
                        val p = FastOutSlowInEasing.transform(bruto)
                        alpha = p
                        translationY = (1f - p) * subida
                        val e = 0.6f + 0.4f * p
                        scaleX = e; scaleY = e
                        transformOrigin = TransformOrigin(0.5f, 1f)
                    },
                )
            }
        }
    }
}

/** Cuántas letras se mueven a la vez (cada letra tarda este tramo en entrar). */
private const val SOLAPE = 2.5f

/** Duración total del armado del título. */
private const val DURACION_MS = 1000

/** Espera inicial: que la ventana de la app termine de aparecer antes de armar el título. */
private const val ESPERA_MS = 180L

/**
 * El mismo tono del color de acento, pero más vivo: el acento de Material es apagado a propósito
 * (para fondos y botones); en una sola letra del título se ve gris. Se sube la saturación y la
 * luminosidad se lleva a un punto medio, para que el color se note sobre fondo claro u oscuro.
 */
private fun saturado(c: androidx.compose.ui.graphics.Color): androidx.compose.ui.graphics.Color {
    val hsl = FloatArray(3)
    androidx.core.graphics.ColorUtils.colorToHSL(c.toArgb(), hsl)
    hsl[1] = maxOf(hsl[1], 0.9f)
    hsl[2] = hsl[2].coerceIn(0.45f, 0.62f)
    return androidx.compose.ui.graphics.Color(androidx.core.graphics.ColorUtils.HSLToColor(hsl))
}
