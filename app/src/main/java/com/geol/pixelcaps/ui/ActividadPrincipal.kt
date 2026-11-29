package com.geol.pixelcaps.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import com.geol.pixelcaps.config.ModoApp
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import com.geol.pixelcaps.config.Ajustes
import com.geol.pixelcaps.config.Almacen
import com.geol.pixelcaps.config.Config
import com.geol.pixelcaps.config.Fuente
import com.geol.pixelcaps.isla.Resortes
import kotlinx.coroutines.launch

/** App de configuración de PixelCaps: PixelUI negro, vista previa en vivo arriba y ocho secciones. */
class ActividadPrincipal : ComponentActivity() {

    /** Sube al volver a la app (para releer el estado de los permisos). */
    private var revision by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val flujo = Almacen.flujo(this)
        val cambiar: Cambiar = { f -> lifecycleScope.launch { Almacen.cambiar(this@ActividadPrincipal, f) } }
        setContent {
            val ajustes by flujo.collectAsState(initial = Config.actual)
            val oscuro = when (ajustes.modoApp) {
                ModoApp.CLARO -> false
                ModoApp.OSCURO -> true
                ModoApp.SISTEMA -> isSystemInDarkTheme()
            }
            // Barras del sistema transparentes, con íconos que se leen en cada modo.
            LaunchedEffect(oscuro) {
                val t = android.graphics.Color.TRANSPARENT
                val estilo = if (oscuro) SystemBarStyle.dark(t) else SystemBarStyle.light(t, t)
                enableEdgeToEdge(statusBarStyle = estilo, navigationBarStyle = estilo)
            }
            val esq = remember(ajustes.origenColor, ajustes.colorFavorito, oscuro, revision) { esquema(this, ajustes, oscuro) }
            TemaApp(esq) { Raiz(ajustes, cambiar, revision) }
        }
    }

    override fun onResume() {
        super.onResume()
        revision++
    }
}

private enum class Seccion(val titulo: String) {
    ESTADOS("Estados"), COLORES("Colores"), FUENTE("Fuente"), TIEMPOS("Tiempos"),
    PRIORIDAD("Prioridad"), POSICION("Posición"), PERMISOS("Permisos"), RESPALDO("Respaldo"), APPS("Elegir apps"),
}

@Composable
private fun Raiz(a: Ajustes, cambiar: Cambiar, revision: Int) {
    val c = LocalColores.current
    var seccion by rememberSaveable { mutableStateOf<Seccion?>(null) }
    val ctx = LocalContext.current
    // Asistente de bienvenida: mientras falte algún permiso (hasta que se toque "Ahora no").
    var asistenteCerrado by rememberSaveable { mutableStateOf(false) }
    @Suppress("UNUSED_VARIABLE") val rev = revision
    val faltanPermisos = !accesibilidadActiva(ctx) || !notificacionesActivas(ctx)
    val enAsistente = faltanPermisos && !asistenteCerrado && seccion == null
    BackHandler(enabled = seccion != null) { seccion = if (seccion == Seccion.APPS) Seccion.ESTADOS else null }

    val desplazamiento = rememberScrollState()
    // Cada sección empieza arriba (si no, se hereda el desplazamiento de la anterior).
    androidx.compose.runtime.LaunchedEffect(seccion, enAsistente) { desplazamiento.scrollTo(0) }
    Column(Modifier.fillMaxSize().background(c.fondo)) {
        Spacer(Modifier.windowInsetsTopHeight(WindowInsets.statusBars))
        VistaPrevia(a)
        Column(
            Modifier.fillMaxWidth().weight(1f).verticalScroll(desplazamiento).padding(horizontal = 14.dp),
        ) {
            Spacer(Modifier.height(10.dp))
            when (val s = seccion) {
                null -> if (enAsistente) Bienvenida(revision) { asistenteCerrado = true } else Inicio(a, revision) { seccion = it }
                else -> {
                    Titulo(s.titulo, Modifier.padding(start = 8.dp, top = 4.dp))
                    when (s) {
                        Seccion.ESTADOS -> PantallaEstados(a, cambiar) { seccion = Seccion.APPS }
                        Seccion.COLORES -> PantallaColores(a, cambiar)
                        Seccion.FUENTE -> PantallaFuente(a, cambiar)
                        Seccion.TIEMPOS -> PantallaTiempos(a, cambiar)
                        Seccion.PRIORIDAD -> PantallaPrioridad(a, cambiar)
                        Seccion.POSICION -> PantallaPosicion(a, cambiar)
                        Seccion.PERMISOS -> PantallaPermisos(revision)
                        Seccion.RESPALDO -> PantallaRespaldo(a, cambiar)
                        Seccion.APPS -> ElegirApps(a.apps) { nuevas -> cambiar { it.copy(apps = nuevas) } }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
            Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
        }
    }
}

@Composable
private fun Inicio(a: Ajustes, revision: Int, ir: (Seccion) -> Unit) {
    val ctx = LocalContext.current
    val c = LocalColores.current
    @Suppress("UNUSED_VARIABLE") val r = revision
    val faltan = listOf(accesibilidadActiva(ctx), notificacionesActivas(ctx)).count { !it }
    Row(Modifier.padding(start = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Titulo("PixelCaps")
    }
    Text(
        if (faltan == 0) "● Servicio activo" else "● Falta${if (faltan > 1) "n" else ""} $faltan permiso${if (faltan > 1) "s" else ""}",
        color = if (faltan == 0) c.acento else c.aviso, fontWeight = FontWeight.Bold, fontSize = 15.sp,
        modifier = Modifier.padding(start = 8.dp, bottom = 6.dp),
    )
    Grupo {
        FilaNavegar("Estados", "${a.habilitados.size} activos") { ir(Seccion.ESTADOS) }
        FilaNavegar("Colores", when {
            a.personalizados.isNotEmpty() -> "Personalizados"
            a.origenColor == com.geol.pixelcaps.config.OrigenColor.FAVORITO -> "Color favorito"
            else -> "Fondo de pantalla"
        } + " · " + a.modoApp.nombre) { ir(Seccion.COLORES) }
        FilaNavegar("Fuente", "${if (a.fuente == Fuente.PROPIA) "Importada" else a.fuente.nombre} · ${nombreGrosor(a.grosorPrincipal)}") { ir(Seccion.FUENTE) }
        FilaNavegar("Tiempos", "Mensajes ${segundos(a.telegramMs.toFloat())} · ${nombreVelocidad(a.velocidad)}") { ir(Seccion.TIEMPOS) }
        FilaNavegar("Prioridad", "${a.orden.first().nombre} primero") { ir(Seccion.PRIORIDAD) }
        FilaNavegar("Posición", if (a.desplazX == 0f && a.desplazY == 0f && a.escalaReposo == 1f) "Centrada" else "Ajustada") { ir(Seccion.POSICION) }
        FilaNavegar("Permisos", if (faltan == 0) "Todo listo" else "⚠ Falta${if (faltan > 1) "n" else ""} $faltan") { ir(Seccion.PERMISOS) }
        FilaNavegar("Respaldo", "Exportar, importar, restaurar") { ir(Seccion.RESPALDO) }
    }
}

private fun nombreGrosor(g: Int) = when { g >= 650 -> "Negrita"; g >= 480 -> "Medio"; else -> "Normal" }
private fun nombreVelocidad(r: Resortes) = when (r) { Resortes.SUAVE -> "Suave"; Resortes.NORMAL -> "Normal"; Resortes.RAPIDO -> "Rápido" }
