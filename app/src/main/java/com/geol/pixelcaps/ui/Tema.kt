package com.geol.pixelcaps.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** Colores de la app de configuración: PixelUI negro con el acento elegido. */
data class ColoresApp(
    val fondo: Color = Color.Black,
    val tarjeta: Color = Color(0xFF111111),
    val linea: Color = Color(0xFF1F1F1F),
    val texto: Color = Color.White,
    val texto2: Color = Color(0xFFB3B3B3),
    val acento: Color = Color(0xFFE8A0B4),
    val acentoFondo: Color = Color(0xFF3A1622),
    val pista: Color = Color(0x52E8A0B4),
    val aviso: Color = Color(0xFFFFB4AB),
)

val LocalColores = staticCompositionLocalOf { ColoresApp() }

@Composable
fun TemaIsla(c: ColoresApp, contenido: @Composable () -> Unit) {
    val esquema = darkColorScheme(
        primary = c.acento,
        onPrimary = c.acentoFondo,
        primaryContainer = c.acentoFondo,
        onPrimaryContainer = c.acento,
        secondaryContainer = c.acentoFondo,
        onSecondaryContainer = c.acento,
        background = c.fondo,
        surface = c.tarjeta,
        surfaceContainer = c.tarjeta,
        surfaceContainerHigh = Color(0xFF181818),
        surfaceContainerHighest = Color(0xFF202020),
        onSurface = c.texto,
        onSurfaceVariant = c.texto2,
        outline = c.linea,
        outlineVariant = c.linea,
    )
    MaterialTheme(colorScheme = esquema) {
        androidx.compose.runtime.CompositionLocalProvider(LocalColores provides c, content = contenido)
    }
}
