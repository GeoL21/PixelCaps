package com.geol.pixelcaps.ui

import android.content.Context
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import com.geol.pixelcaps.config.Ajustes
import com.geol.pixelcaps.config.OrigenColor
import com.geol.pixelcaps.config.Tonos

/**
 * Colores de la app de configuración, sacados del esquema Material 3 (fondo de pantalla o color
 * favorito). Los componentes propios usan estos nombres.
 */
data class ColoresApp(
    val fondo: Color,
    val tarjeta: Color,
    val tarjetaAlta: Color,
    val linea: Color,
    val texto: Color,
    val texto2: Color,
    /** Color principal (botones, interruptores, parte activa) y el texto que va encima. */
    val acento: Color,
    val sobreAcento: Color,
    /** Contenedor tonal (chips, números, filas activas) y su texto. */
    val contenedor: Color,
    val sobreContenedor: Color,
    /** Pista inactiva de los deslizadores. */
    val pista: Color,
    val aviso: Color,
) {
    companion object {
        fun de(e: ColorScheme) = ColoresApp(
            fondo = e.surface,
            tarjeta = e.surfaceContainerHigh,
            tarjetaAlta = e.surfaceContainerHighest,
            linea = e.outlineVariant,
            texto = e.onSurface,
            // Un poco más cerca del texto principal que el gris de Material: se lee mejor (claro y oscuro).
            texto2 = androidx.compose.ui.graphics.lerp(e.onSurfaceVariant, e.onSurface, 0.25f),
            acento = e.primary,
            sobreAcento = e.onPrimary,
            contenedor = e.secondaryContainer,
            sobreContenedor = e.onSecondaryContainer,
            pista = e.secondaryContainer,
            aviso = e.error,
        )
    }
}

val LocalColores = staticCompositionLocalOf { ColoresApp.de(lightColorScheme()) }

/**
 * Esquema Material 3: del fondo de pantalla (Material You) o generado desde el color favorito.
 * En modo oscuro el fondo es negro puro (AMOLED); las tarjetas conservan su tono para verse.
 */
fun esquema(ctx: Context, a: Ajustes, oscuro: Boolean): ColorScheme {
    val base = esquemaBase(ctx, a, oscuro)
    return if (oscuro) base.copy(background = Color.Black, surface = Color.Black, surfaceContainerLowest = Color.Black) else base
}

private fun esquemaBase(ctx: Context, a: Ajustes, oscuro: Boolean): ColorScheme {
    if (a.origenColor == OrigenColor.FONDO) {
        return if (oscuro) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
    }
    val t = Tonos.desdeColor(a.colorFavorito)
    fun c(v: Int) = Color(v)
    return if (oscuro) darkColorScheme(
        primary = c(t.p(80)), onPrimary = c(t.p(20)), primaryContainer = c(t.p(30)), onPrimaryContainer = c(t.p(90)),
        secondary = c(t.s(80)), onSecondary = c(t.s(20)), secondaryContainer = c(t.s(30)), onSecondaryContainer = c(t.s(90)),
        background = c(t.n(6)), onBackground = c(t.n(90)), surface = c(t.n(6)), onSurface = c(t.n(90)),
        surfaceVariant = c(t.s(30)), onSurfaceVariant = c(t.s(80)),
        surfaceContainerLowest = c(t.n(4)), surfaceContainerLow = c(t.n(10)), surfaceContainer = c(t.n(12)),
        surfaceContainerHigh = c(t.n(17)), surfaceContainerHighest = c(t.n(22)),
        outline = c(t.s(60)), outlineVariant = c(t.s(30)),
    ) else lightColorScheme(
        primary = c(t.p(40)), onPrimary = c(t.p(100)), primaryContainer = c(t.p(90)), onPrimaryContainer = c(t.p(10)),
        secondary = c(t.s(40)), onSecondary = c(t.s(100)), secondaryContainer = c(t.s(90)), onSecondaryContainer = c(t.s(10)),
        background = c(t.n(98)), onBackground = c(t.n(10)), surface = c(t.n(98)), onSurface = c(t.n(10)),
        surfaceVariant = c(t.s(90)), onSurfaceVariant = c(t.s(30)),
        surfaceContainerLowest = c(t.n(100)), surfaceContainerLow = c(t.n(96)), surfaceContainer = c(t.n(94)),
        surfaceContainerHigh = c(t.n(92)), surfaceContainerHighest = c(t.n(90)),
        outline = c(t.s(50)), outlineVariant = c(t.s(80)),
    )
}

/**
 * Google Sans Flex (la única fuente de PixelCaps) en todos los estilos de Material 3.
 * Cada grosor se dibuja un escalón más grueso (+[REFUERZO]) para que se lea mejor: la fuente
 * es variable (eje 'wght' de 1 a 1000), así que no cambia el ancho de las letras.
 */
/** Escalón extra de grosor de toda la interfaz de ajustes. */
private const val REFUERZO = 130

/** Todo el texto de los ajustes un poco más grande (≈ +1 sp en los tamaños de siempre). */
private const val ESCALA_TEXTO = 1.06f

@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
private fun tipografia(assets: android.content.res.AssetManager): Typography {
    val familia = FontFamily(
        listOf(300, 400, 500, 600, 700, 800).map { w ->
            Font(
                "fuentes/GoogleSansFlex.ttf", assets, FontWeight(w),
                variationSettings = FontVariation.Settings(FontVariation.weight((w + REFUERZO).coerceAtMost(1000))),
            )
        },
    )
    // Título grande de la barra (headlineMedium): 36 sp en lugar de 28.
    // Títulos y encabezados: la misma fuente con el eje de redondez (ROND) al máximo.
    val redonda = FontFamily(
        listOf(300, 400, 500, 600, 700, 800).map { w ->
            Font(
                "fuentes/GoogleSansFlex.ttf", assets, FontWeight(w),
                variationSettings = FontVariation.Settings(
                    FontVariation.weight((w + REFUERZO).coerceAtMost(1000)),
                    FontVariation.Setting("ROND", 100f),
                ),
            )
        },
    )
    val t = Typography()
    fun f(e: TextStyle) = e.copy(fontFamily = familia)
    fun r(e: TextStyle) = e.copy(fontFamily = redonda)
    return Typography(
        displayLarge = r(t.displayLarge), displayMedium = r(t.displayMedium), displaySmall = r(t.displaySmall),
        headlineLarge = r(t.headlineLarge), headlineMedium = r(t.headlineMedium).copy(fontSize = androidx.compose.ui.unit.TextUnit(36f, androidx.compose.ui.unit.TextUnitType.Sp), lineHeight = androidx.compose.ui.unit.TextUnit(44f, androidx.compose.ui.unit.TextUnitType.Sp)), headlineSmall = r(t.headlineSmall),
        titleLarge = r(t.titleLarge), titleMedium = f(t.titleMedium), titleSmall = r(t.titleSmall),
        bodyLarge = f(t.bodyLarge), bodyMedium = f(t.bodyMedium), bodySmall = f(t.bodySmall),
        labelLarge = f(t.labelLarge), labelMedium = f(t.labelMedium), labelSmall = f(t.labelSmall),
    )
}

@Composable
fun TemaApp(esquema: ColorScheme, contenido: @Composable () -> Unit) {
    val assets = androidx.compose.ui.platform.LocalContext.current.assets
    val tipo = androidx.compose.runtime.remember(assets) { tipografia(assets) }
    // Movimiento de iOS 27 (movimiento/Movimiento.kt): todos los componentes de Material 3 usan sus resortes.
    val reducido = com.geol.pixelcaps.movimiento.Movimiento.reducido
    val movimiento = androidx.compose.runtime.remember(reducido) { com.geol.pixelcaps.movimiento.Movimiento.esquema() }
    MaterialTheme(colorScheme = esquema, motionScheme = movimiento, typography = tipo) {
        val dens = androidx.compose.ui.platform.LocalDensity.current
        CompositionLocalProvider(
            androidx.compose.ui.platform.LocalDensity provides
                androidx.compose.ui.unit.Density(dens.density, dens.fontScale * ESCALA_TEXTO),
            LocalColores provides ColoresApp.de(esquema),
            // Efecto liga de iOS en lugar del estiramiento de Android.
            androidx.compose.foundation.LocalOverscrollFactory provides FabricaLiga,
            content = contenido,
        )
    }
}
