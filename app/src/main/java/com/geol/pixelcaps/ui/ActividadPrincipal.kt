package com.geol.pixelcaps.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.compose.animation.togetherWith
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.ui.res.painterResource
import com.geol.pixelcaps.R
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import com.geol.pixelcaps.config.Ajustes
import com.geol.pixelcaps.config.Almacen
import com.geol.pixelcaps.config.Config
import com.geol.pixelcaps.config.ModoApp
import com.geol.pixelcaps.config.OrigenColor
import kotlinx.coroutines.launch

/** App de configuración de PixelCaps, al estilo de los Ajustes del Pixel (M3 Expressive). */
class ActividadPrincipal : ComponentActivity() {

    /** Sube al volver a la app (para releer el estado de los permisos). */
    private var revision by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        com.geol.pixelcaps.movimiento.Movimiento.leerReducido(this)
        val flujo = Almacen.flujo(this)
        volverStock(intent)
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
            // Solo depuración: abrir el asistente aunque los permisos estén activos (para revisarlo).
            val forzarAsistente = com.geol.pixelcaps.BuildConfig.DEBUG && intent.getBooleanExtra("asistente", false)
            TemaApp(esq) { Raiz(ajustes, cambiar, revision, forzarAsistente) }
        }
    }

    override fun onResume() {
        super.onResume()
        com.geol.pixelcaps.movimiento.Movimiento.leerReducido(this)
        revision++
        com.geol.pixelcaps.servicio.AvisoSeguridad.revisar(this)
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        volverStock(intent)
    }

    /** "Volver a Stock" desde el aviso de seguridad. */
    private fun volverStock(i: android.content.Intent?) {
        if (i?.getBooleanExtra(com.geol.pixelcaps.servicio.AvisoSeguridad.EXTRA_STOCK, false) != true) return
        i.removeExtra(com.geol.pixelcaps.servicio.AvisoSeguridad.EXTRA_STOCK)
        lifecycleScope.launch {
            Almacen.cambiar(this@ActividadPrincipal) { it.copy(modoNotificaciones = com.geol.pixelcaps.config.ModoNotificaciones.STOCK) }
            com.geol.pixelcaps.servicio.AvisoSeguridad.revisar(this@ActividadPrincipal)
        }
    }
}

private enum class Seccion(@androidx.annotation.StringRes val titulo: Int) {
    ESTADOS(R.string.sec_estados), COLORES(R.string.sec_colores), TIEMPOS(R.string.sec_tiempos),
    PRIORIDAD(R.string.sec_prioridad), POSICION(R.string.sec_posicion), PERMISOS(R.string.sec_permisos), RESPALDO(R.string.sec_respaldo), ACCESOS(R.string.sec_accesos),
    CARRUSEL(R.string.sec_carrusel),
    NOTIFICACIONES(R.string.sec_notificaciones),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Raiz(a: Ajustes, cambiar: Cambiar, revision: Int, forzarAsistente: Boolean = false) {
    val res = androidx.compose.ui.platform.LocalResources.current
    val c = LocalColores.current
    val ctx = LocalContext.current
    var seccion by rememberSaveable { mutableStateOf<Seccion?>(null) }
    BackHandler(enabled = seccion != null) { seccion = null }
    // "Estilo de la isla" se abre como hoja de vidrio sobre la pantalla principal.
    val difuminar = remember { androidx.compose.runtime.mutableIntStateOf(0) }
    val conDesenfoque = desenfoqueDisponible()
    val fuente = rememberFuenteVidrio()
    val capaBarra = androidx.compose.ui.graphics.rememberGraphicsLayer()

    // Asistente de bienvenida: mientras falte algún permiso (hasta que se toque res.getString(R.string.ahora_no)).
    var asistenteCerrado by rememberSaveable { mutableStateOf(false) }
    @Suppress("UNUSED_VARIABLE") val rev = revision
    val faltanPermisos = !accesibilidadActiva(ctx) || !notificacionesActivas(ctx)
    val enAsistente = (faltanPermisos || forzarAsistente) && !asistenteCerrado && seccion == null
    val previa = remember { EstadoPrevia(ctx) }

    // Título grande que se encoge a barra al hacer scroll (exitUntilCollapsed).
    val estadoBarra = rememberTopAppBarState()
    val comportamiento = TopAppBarDefaults.exitUntilCollapsedScrollBehavior(estadoBarra)
    val desplazamiento = rememberScrollState()
    LaunchedEffect(seccion, enAsistente) {
        desplazamiento.scrollTo(0)
        estadoBarra.heightOffset = 0f
        estadoBarra.contentOffset = 0f
    }
    val titulo = when {
        seccion != null -> res.getString(seccion!!.titulo)
        enAsistente -> res.getString(R.string.titulo_bienvenida)
        else -> res.getString(R.string.app_nombre)
    }

    val movimiento = MaterialTheme.motionScheme
    // Con una hoja o un diálogo abierto, toda la pantalla de atrás se difumina (con resorte).
    val radioFondo by androidx.compose.animation.core.animateDpAsState(
        if (difuminar.intValue > 0 && conDesenfoque) 24.dp else 0.dp, movimiento.defaultEffectsSpec(), label = "fondo",
    )
    // La barra se vuelve vidrio cuando la lista pasa por debajo.
    val vidrioBarra by androidx.compose.animation.core.animateFloatAsState(
        if (estadoBarra.overlappedFraction > 0.01f) 1f else 0f, movimiento.defaultEffectsSpec(), label = "barra",
    )
    val esqBarra = MaterialTheme.colorScheme
    androidx.compose.runtime.CompositionLocalProvider(LocalDifuminarFondo provides difuminar) {
    androidx.compose.foundation.layout.Box(Modifier.fillMaxSize()) {
    Scaffold(
        modifier = Modifier.fillMaxSize().blur(radioFondo.coerceAtLeast(0.dp)).nestedScroll(comportamiento.nestedScrollConnection),
        containerColor = c.fondo,
        topBar = {
            LargeTopAppBar(
                modifier = Modifier.vidrioDetras(
                    fuente, capaBarra, radio = 28.dp, solido = c.fondo,
                    // Teñida con el color del tema y translúcida.
                    tinte = androidx.compose.ui.graphics.lerp(c.fondo, esqBarra.surfaceContainer, 0.7f).copy(alpha = 0.84f),
                    fuerza = vidrioBarra, conDesenfoque = conDesenfoque,
                ),
                // En la pantalla principal, "PixelCaps" centrado y armándose letra por letra.
                title = { if (seccion == null) TituloAnimado(titulo) else Text(titulo, maxLines = 1) },
                // Menos aire sobre el título grande (el estándar son 152 dp); igual se encoge al hacer scroll.
                expandedHeight = if (seccion == null) 148.dp else 132.dp,
                navigationIcon = {
                    if (seccion != null) {
                        IconButton(onClick = { seccion = null }) {
                            Icon(painterResource(R.drawable.tb_arrow_left), contentDescription = res.getString(R.string.atras))
                        }
                    }
                },
                // El fondo lo dibuja el vidrio (vidrioDetras).
                colors = TopAppBarDefaults.topAppBarColors(containerColor = androidx.compose.ui.graphics.Color.Transparent, scrolledContainerColor = androidx.compose.ui.graphics.Color.Transparent),
                scrollBehavior = comportamiento,
            )
        },
    ) { relleno ->
        // La lista pasa por debajo de la barra (que la difumina): el espacio de arriba va dentro del scroll.
        Column(
            Modifier.fillMaxSize().fuenteVidrio(fuente, activa = conDesenfoque).background(c.fondo).verticalScroll(desplazamiento, flingBehavior = FlingIos),
        ) {
            Spacer(Modifier.height(relleno.calculateTopPadding()))
            // Entrar a una sección y volver: como el push/pop de iOS (438,65 sin rebote).
            androidx.compose.animation.AnimatedContent(
                seccion,
                transitionSpec = {
                    val entra = targetState != null
                    val pos = com.geol.pixelcaps.movimiento.Movimiento.pantalla<androidx.compose.ui.unit.IntOffset>(androidx.compose.ui.unit.IntOffset(1, 1))
                    val alfa = com.geol.pixelcaps.movimiento.Movimiento.pantalla<Float>(com.geol.pixelcaps.movimiento.Movimiento.UMBRAL_ESCALA)
                    (androidx.compose.animation.slideInHorizontally(pos) { if (entra) it else -it / 3 } + androidx.compose.animation.fadeIn(alfa))
                        .togetherWith(androidx.compose.animation.slideOutHorizontally(pos) { if (entra) -it / 3 else it } + androidx.compose.animation.fadeOut(alfa))
                        .using(androidx.compose.animation.SizeTransform(clip = false) { _, _ -> androidx.compose.animation.core.snap() })
                },
                label = "seccion",
            ) { s ->
            Column {
            when (s) {
                null -> if (enAsistente) {
                    Column(Modifier.padding(horizontal = 16.dp)) { Bienvenida(revision) { asistenteCerrado = true } }
                } else {
                    Inicio(a, cambiar, previa, revision, alAbrirAsistente = { asistenteCerrado = false }) {
                        seccion = it
                    }
                }
                else -> {
                    if (s == Seccion.COLORES) {
                        Spacer(Modifier.height(4.dp))
                        VistaPreviaCompacta(a, previa)
                        BotonesPrevia(previa)
                    }
                    Column(Modifier.padding(horizontal = 16.dp)) {
                        when (s) {
                            Seccion.ESTADOS -> PantallaEstados(a, cambiar)
                            Seccion.COLORES -> PantallaColores(a, cambiar)
                            Seccion.TIEMPOS -> PantallaTiempos(a, cambiar)
                            Seccion.PRIORIDAD -> PantallaPrioridad(a, cambiar)
                            Seccion.POSICION -> PantallaTamano(a, cambiar)
                            Seccion.PERMISOS -> PantallaPermisos(revision)
                            Seccion.RESPALDO -> PantallaRespaldo(a, cambiar)
                            Seccion.ACCESOS -> PantallaAccesos(a, cambiar, revision)
                            Seccion.CARRUSEL -> PantallaCarrusel(a, cambiar, revision)
                            Seccion.NOTIFICACIONES -> PantallaNotificaciones(a, cambiar, revision)
                        }
                    }
                }
            }
            }
            }
            Spacer(Modifier.height(24.dp))
            Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
        }
    }
    }
    }
}

@Composable
private fun Inicio(
    a: Ajustes,
    cambiar: Cambiar,
    previa: EstadoPrevia,
    revision: Int,
    alAbrirAsistente: () -> Unit,
    ir: (Seccion) -> Unit,
) {
    val res = androidx.compose.ui.platform.LocalResources.current
    val ctx = LocalContext.current
    @Suppress("UNUSED_VARIABLE") val r = revision
    val permisosOk = accesibilidadActiva(ctx) && notificacionesActivas(ctx)

    VistaPreviaCompacta(a, previa)
    BotonesPrevia(previa)

    // Tarjeta principal, como "Usar ahorro de batería" del Pixel.
    val encendida = a.activa && permisosOk
    val esq = MaterialTheme.colorScheme
    // La primera vez que se abre: tarjeta y grupos entran escalonados.
    val esc = recordarEscalonado()
    val fuente = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    Row(
        // Píldora completa (radio = mitad del alto).
        Modifier.padding(horizontal = 16.dp).escalonado(0, esc).escalaAlTocar(fuente).fillMaxWidth().clip(RoundedCornerShape(50))
            .background(esq.primaryContainer)
            .clickable(fuente, androidx.compose.foundation.LocalIndication.current) {
                if (!permisosOk) alAbrirAsistente() else cambiar { it.copy(activa = !it.activa) }
            }
            .padding(horizontal = 24.dp, vertical = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(res.getString(R.string.usar_pixelcaps), color = esq.onPrimaryContainer, fontSize = 20.sp, fontWeight = FontWeight.Medium)
            if (!permisosOk) Text(res.getString(R.string.faltan_permisos_toca), color = esq.onPrimaryContainer, fontSize = 14.sp)
        }
        Interruptor(encendida, alCambiar = { si ->
            if (!permisosOk) alAbrirAsistente() else cambiar { it.copy(activa = si) }
        })
    }

    Column(Modifier.padding(horizontal = 16.dp)) {
        Encabezado(res.getString(R.string.grupo_apariencia))
        Grupo(Modifier.escalonado(1, esc)) {
            FilaNavegar(res.getString(R.string.sec_colores), when {
                a.personalizados.isNotEmpty() -> res.getString(R.string.colores_personalizados)
                a.origenColor == OrigenColor.FAVORITO -> res.getString(R.string.colores_favorito)
                else -> res.getString(R.string.colores_fondo_pantalla)
            } + " · " + res.getString(a.modoApp.nombre), R.drawable.tb_palette) { ir(Seccion.COLORES) }
            FilaNavegar(res.getString(R.string.sec_posicion), if (a.desplazX == 0f && a.desplazY == 0f && a.anchoReposo == Ajustes.POR_DEFECTO.anchoReposo && a.grosorReposo == Ajustes.POR_DEFECTO.grosorReposo) res.getString(R.string.posicion_centrada) else res.getString(R.string.posicion_ajustada), R.drawable.tb_layout_align_top) { ir(Seccion.POSICION) }
        }
        Encabezado(res.getString(R.string.grupo_comportamiento))
        Grupo(Modifier.escalonado(2, esc)) {
            FilaNavegar(res.getString(R.string.sec_estados), (a.habilitados - com.geol.pixelcaps.estado.TipoEstado.MENSAJES).size.let { n -> res.getQuantityString(R.plurals.estados_activos, n, n) }, R.drawable.tb_apps) { ir(Seccion.ESTADOS) }
            FilaNavegar(res.getString(R.string.sec_tiempos), res.getString(R.string.inicio_tiempos_detalle, segundos(a.avisosMs.toFloat())), R.drawable.tb_clock) { ir(Seccion.TIEMPOS) }
            FilaNavegar(res.getString(R.string.sec_prioridad), res.getString(R.string.inicio_prioridad_detalle, res.getString(a.orden.first().nombre)), R.drawable.tb_arrows_sort) { ir(Seccion.PRIORIDAD) }
            val nAccesos = a.accesosActivos.size
            FilaNavegar(res.getString(R.string.sec_accesos), if (!a.usarAccesos) res.getString(R.string.desactivado) else res.getQuantityString(R.plurals.estados_activos, nAccesos, nAccesos), R.drawable.tb_adjustments_horizontal) { ir(Seccion.ACCESOS) }
            val nDatos = remember(a.datosActivos, revision) { a.datosActivos.count { com.geol.pixelcaps.config.PermisosDatos.listo(ctx, it) } }
            FilaNavegar(res.getString(R.string.sec_carrusel), if (!a.usarCarrusel) res.getString(R.string.desactivado) else res.getQuantityString(R.plurals.carrusel_datos, nDatos, nDatos), R.drawable.tb_carousel_horizontal) { ir(Seccion.CARRUSEL) }
            FilaNavegar(
                res.getString(R.string.sec_notificaciones),
                res.getString(if (a.modoNotificaciones == com.geol.pixelcaps.config.ModoNotificaciones.ISLA) R.string.notif_modo_isla else R.string.notif_modo_stock),
                R.drawable.tb_messages,
            ) { ir(Seccion.NOTIFICACIONES) }
        }
        Encabezado(res.getString(R.string.grupo_sistema))
        Grupo(Modifier.escalonado(3, esc)) {
            FilaNavegar(res.getString(R.string.sec_permisos), if (permisosOk) res.getString(R.string.permisos_todo_listo) else res.getString(R.string.permisos_falta), R.drawable.tb_shield_check) { ir(Seccion.PERMISOS) }
            FilaNavegar(res.getString(R.string.sec_respaldo), res.getString(R.string.respaldo_detalle), R.drawable.tb_cloud_upload) { ir(Seccion.RESPALDO) }
        }
        // Versión instalada, discreta al final (sirve para saber si hay que actualizar).
        Text(
            res.getString(R.string.version_app, com.geol.pixelcaps.BuildConfig.VERSION_NAME),
            Modifier.fillMaxWidth().padding(top = 20.dp, bottom = 8.dp),
            color = esq.onSurfaceVariant, fontSize = 13.sp,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
    }
}

