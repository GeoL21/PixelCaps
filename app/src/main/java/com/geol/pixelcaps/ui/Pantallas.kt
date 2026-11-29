package com.geol.pixelcaps.ui

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.res.painterResource
import com.geol.pixelcaps.R
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import com.geol.pixelcaps.config.Ajustes
import com.geol.pixelcaps.config.Colores
import com.geol.pixelcaps.config.ColoresIcono
import com.geol.pixelcaps.config.Clave
import com.geol.pixelcaps.config.Fuente
import com.geol.pixelcaps.config.ModoApp
import com.geol.pixelcaps.config.OrigenColor
import com.geol.pixelcaps.config.PaletaGuardada
import com.geol.pixelcaps.config.Recursos
import com.geol.pixelcaps.estado.TipoEstado
import com.geol.pixelcaps.isla.Resortes
import com.geol.pixelcaps.servicio.ServicioAccesibilidad
import com.geol.pixelcaps.servicio.ServicioNotificaciones
import java.io.File

typealias Cambiar = ((Ajustes) -> Ajustes) -> Unit

// ---------------- 1. Estados ----------------

@Composable
fun PantallaEstados(a: Ajustes, cambiar: Cambiar, alElegirApps: () -> Unit) {
    Encabezado("Qué aparece en la isla")
    Grupo {
        for (t in TipoEstado.entries) {
            FilaInterruptor(t.nombre, detalleEstado(t), t in a.habilitados) { si ->
                cambiar { it.copy(habilitados = if (si) it.habilitados + t else it.habilitados - t) }
            }
        }
    }
    Encabezado("Otras apps")
    Grupo { FilaNavegar("Elegir apps", "${a.apps.size} elegidas", alPulsar = alElegirApps) }
}

private fun detalleEstado(t: TipoEstado) = when (t) {
    TipoEstado.LLAMADA -> "Tiempo en curso y botón para colgar"
    TipoEstado.TEMPORIZADOR -> "Temporizador y cronómetro del Reloj"
    TipoEstado.MUSICA -> "Cualquier app con controles de música"
    TipoEstado.TELEGRAM -> "Nombre y una línea del mensaje"
    TipoEstado.WHATSAPP -> "WhatsApp y WhatsApp Business"
    TipoEstado.OTRAS -> "Notificaciones de las apps que elijas"
    TipoEstado.CARGA -> "Al conectar el cargador"
}

// ---------------- 2. Colores ----------------

/** Estilos rápidos predefinidos: color semilla (null = fondo de pantalla). */
private val ESTILOS: List<Pair<String, Int?>> = listOf(
    "Fondo de pantalla" to null,
    "Rosa" to 0xFFE8A0B4.toInt(),
    "Azul" to 0xFF8AB4F8.toInt(),
    "Blanco" to 0xFFFFFFFF.toInt(),
)

/** Círculo de estilo: mitad el color de la paleta, mitad el fondo de la isla; anillo si está elegido. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CirculoEstilo(texto: Int, fondo: Int, elegido: Boolean, descripcion: String, alPulsar: () -> Unit, alMantener: (() -> Unit)? = null) {
    val c = LocalColores.current
    androidx.compose.foundation.layout.Box(
        Modifier.size(52.dp).clip(androidx.compose.foundation.shape.CircleShape)
            .then(if (elegido) Modifier.border(3.dp, c.acento, androidx.compose.foundation.shape.CircleShape) else Modifier)
            .padding(if (elegido) 6.dp else 0.dp)
            .combinedClickable(onClick = alPulsar, onLongClick = alMantener, onClickLabel = descripcion),
    ) {
        Canvas(Modifier.fillMaxSize()) {
            drawArc(androidx.compose.ui.graphics.Color(texto), 90f, 180f, useCenter = true)
            drawArc(androidx.compose.ui.graphics.Color(fondo), 270f, 180f, useCenter = true)
        }
    }
}

private class EdicionColor(
    val titulo: String,
    val actual: Int,
    val fijar: (Ajustes, Int) -> Ajustes,
    val restaurar: (Ajustes) -> Ajustes,
)

@Composable
fun PantallaColores(a: Ajustes, cambiar: Cambiar) {
    val ctx = LocalContext.current
    val c = LocalColores.current
    val d = Colores()
    // Lo que se ve de verdad en la isla: la paleta + lo fijado a mano.
    val ef = Recursos.coloresIsla(ctx, a)
    val m = a.personalizados
    var editando by remember { mutableStateOf<EdicionColor?>(null) }
    var borrarPaleta by remember { mutableStateOf<PaletaGuardada?>(null) }

    /** Un color que sigue la paleta salvo que el usuario lo fije; "Restaurar" lo devuelve a la paleta. */
    fun dinamico(t: String, clave: String, actual: Int, f: (Colores, Int) -> Colores) {
        editando = EdicionColor(t, actual,
            fijar = { aj, v -> aj.copy(colores = f(aj.colores, v), personalizados = aj.personalizados + clave) },
            restaurar = { aj -> aj.copy(personalizados = aj.personalizados - clave) })
    }
    /** Un color fijo (fondo y borde de la isla); "Restaurar" vuelve al valor por defecto. */
    fun fijo(t: String, actual: Int, pd: Int, f: (Colores, Int) -> Colores) {
        editando = EdicionColor(t, actual,
            fijar = { aj, v -> aj.copy(colores = f(aj.colores, v)) },
            restaurar = { aj -> aj.copy(colores = f(aj.colores, pd)) })
    }
    fun estado(clave: String) = if (clave in m) "Fijado a mano" else "Sigue la paleta"

    // ---- Estilos rápidos ----
    Encabezado("Estilos rápidos")
    Grupo {
        androidx.compose.foundation.layout.Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            for ((nombre, semilla) in ESTILOS) {
                val opcion = if (semilla == null) a.copy(origenColor = OrigenColor.FONDO, personalizados = emptySet())
                else a.copy(origenColor = OrigenColor.FAVORITO, colorFavorito = semilla, personalizados = emptySet())
                val elegido = m.isEmpty() && (if (semilla == null) a.origenColor == OrigenColor.FONDO
                    else a.origenColor == OrigenColor.FAVORITO && a.colorFavorito == semilla)
                CirculoEstilo(Recursos.paletaIsla(ctx, opcion).acento, a.colores.fondo, elegido, nombre, { cambiar { opcion.copy(modoApp = it.modoApp, colores = it.colores) } })
            }
            // Paletas guardadas (mantener para borrar)
            for (p in a.paletas) {
                val elegido = m == Clave.TODAS && a.colores == p.colores
                CirculoEstilo(p.colores.acento, p.colores.fondo, elegido, p.nombre,
                    alPulsar = { cambiar { it.copy(colores = p.colores, personalizados = Clave.TODAS) } },
                    alMantener = { borrarPaleta = p })
            }
            // Un estilo propio: color favorito elegido en la rueda
            val propio = m.isEmpty() && a.origenColor == OrigenColor.FAVORITO && ESTILOS.none { it.second == a.colorFavorito }
            androidx.compose.foundation.layout.Box(
                Modifier.size(52.dp).clip(androidx.compose.foundation.shape.CircleShape)
                    .background(if (propio) c.acento else c.contenedor)
                    .clickable {
                        editando = EdicionColor("Tu color", a.colorFavorito,
                            fijar = { aj, v -> aj.copy(origenColor = OrigenColor.FAVORITO, colorFavorito = v, personalizados = emptySet()) },
                            restaurar = { aj -> aj.copy(origenColor = OrigenColor.FONDO, personalizados = emptySet()) })
                    },
                contentAlignment = androidx.compose.ui.Alignment.Center,
            ) {
                androidx.compose.material3.Icon(
                    painterResource(R.drawable.tb_plus), contentDescription = "Crear un estilo con tu color",
                    tint = if (propio) c.sobreAcento else c.sobreContenedor,
                )
            }
        }
    }

    // ---- Isla ----
    Encabezado("Isla")
    Grupo {
        FilaColor("Fondo", a.colores.fondo) { fijo("Fondo de la isla", a.colores.fondo, d.fondo) { cc, v -> cc.copy(fondo = v) } }
        FilaColor("Borde", a.colores.borde) { fijo("Borde", a.colores.borde, d.borde) { cc, v -> cc.copy(borde = v) } }
        Deslizador("Grosor del borde", a.colores.grosorBorde, 0f..3f, 0.5f, { if (it == 0f) "Sin borde" else String.format(ES, "%.1f px", it) }) { v ->
            cambiar { it.copy(colores = it.colores.copy(grosorBorde = v)) }
        }
    }

    // ---- Texto ----
    Encabezado("Texto")
    Grupo {
        TextoConOrigen("Principal", Clave.TEXTO, ef.texto, a, cambiar) { dinamico("Texto principal", Clave.TEXTO, ef.texto) { cc, v -> cc.copy(texto = v) } }
        TextoConOrigen("Secundario", Clave.TEXTO2, ef.texto2, a, cambiar) { dinamico("Texto secundario", Clave.TEXTO2, ef.texto2) { cc, v -> cc.copy(texto2 = v) } }
    }

    // ---- Tema de la app ----
    Encabezado("Tema de la app")
    Grupo {
        Segmentado(listOf(ModoApp.CLARO to "Claro", ModoApp.OSCURO to "Oscuro", ModoApp.SISTEMA to "Sistema"), a.modoApp) { v ->
            cambiar { it.copy(modoApp = v) }
        }
    }

    // ---- Acento y barras ----
    Encabezado("Acento y barras")
    Grupo {
        FilaColor("Acento", ef.acento, estado(Clave.ACENTO)) { dinamico("Acento", Clave.ACENTO, ef.acento) { cc, v -> cc.copy(acento = v) } }
        FilaColor("Pista inactiva", ef.pista, estado(Clave.PISTA)) { dinamico("Pista inactiva", Clave.PISTA, ef.pista) { cc, v -> cc.copy(pista = v) } }
    }

    // ---- Íconos ----
    Encabezado("Íconos de cada estado")
    for (t in TipoEstado.entries) {
        val ci = ef.icono(t)
        fun conIcono(cc: Colores, nuevo: ColoresIcono) = cc.copy(iconos = cc.iconos + (t to nuevo))
        Grupo {
            Fila(t.nombre)
            if (t == TipoEstado.TELEGRAM || t == TipoEstado.WHATSAPP || t == TipoEstado.OTRAS) {
                FilaInterruptor("Usar color de marca", if (t == TipoEstado.OTRAS) "El color que trae cada app" else null, ci.marca) { v ->
                    cambiar { it.copy(colores = conIcono(it.colores, it.colores.icono(t).copy(marca = v))) }
                }
            }
            if (!ci.marca) {
                FilaColor("Fondo del ícono", ci.fondo, estado(Clave.iconoFondo(t))) {
                    dinamico("Fondo del ícono · ${t.nombre}", Clave.iconoFondo(t), ci.fondo) { cc, v -> conIcono(cc, cc.icono(t).copy(fondo = v)) }
                }
                FilaColor("Color del ícono", ci.icono, estado(Clave.iconoColor(t))) {
                    dinamico("Ícono · ${t.nombre}", Clave.iconoColor(t), ci.icono) { cc, v -> conIcono(cc, cc.icono(t).copy(icono = v)) }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
    }

    // ---- Onda ----
    Encabezado("Onda de las barras")
    Grupo {
        FilaInterruptor("Onda animada", "Apagada ahorra batería: la onda queda quieta", a.ondaAnimada) { v -> cambiar { it.copy(ondaAnimada = v) } }
        Deslizador("Altura", a.ondaAltura, 0f..8f, 0.5f, { String.format(ES, "%.1f dp", it) }) { v -> cambiar { it.copy(ondaAltura = v) } }
        Deslizador("Largo", a.ondaLargo, 8f..80f, 2f, { "${it.toInt()} dp" }) { v -> cambiar { it.copy(ondaLargo = v) } }
        Deslizador("Velocidad", a.ondaVelocidad, 0f..80f, 2f, { "${it.toInt()}" }) { v -> cambiar { it.copy(ondaVelocidad = v) } }
    }

    Encabezado("Guardar")
    var guardando by remember { mutableStateOf(false) }
    Grupo { FilaNavegar("Guardar los colores actuales como estilo", "Aparece en Estilos rápidos (mantén para borrarlo)") { guardando = true } }

    editando?.let { e ->
        SelectorColor(e.titulo, e.actual, alRestaurar = { cambiar { e.restaurar(it) } }, alCerrar = { editando = null }) { v -> cambiar { e.fijar(it, v) } }
    }
    borrarPaleta?.let { p ->
        AlertDialog(
            onDismissRequest = { borrarPaleta = null },
            title = { Text("¿Borrar \"${p.nombre}\"?") },
            confirmButton = { TextButton(onClick = { cambiar { it.copy(paletas = it.paletas - p) }; borrarPaleta = null }) { Text("Borrar") } },
            dismissButton = { TextButton(onClick = { borrarPaleta = null }) { Text("Cancelar") } },
        )
    }
    if (guardando) {
        var nombre by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { guardando = false },
            title = { Text("Guardar estilo") },
            text = { OutlinedTextField(nombre, { nombre = it }, label = { Text("Nombre") }, singleLine = true) },
            confirmButton = {
                TextButton(onClick = {
                    val n = nombre.trim().ifEmpty { "Mi estilo" }
                    // Se guardan los colores que se ven ahora (paleta + lo fijado a mano).
                    cambiar { it.copy(paletas = it.paletas.filter { p -> p.nombre != n } + PaletaGuardada(n, Recursos.coloresIsla(ctx, it))) }
                    guardando = false
                }) { Text("Guardar") }
            },
            dismissButton = { TextButton(onClick = { guardando = false }) { Text("Cancelar") } },
        )
    }
}

/** Texto principal o secundario: muestra a la derecha y "Fondo de pantalla | Mi color" debajo. */
@Composable
private fun TextoConOrigen(titulo: String, clave: String, color: Int, a: Ajustes, cambiar: Cambiar, alElegir: () -> Unit) {
    Column {
        Fila(titulo, null, alPulsar = alElegir, derecha = { Muestra(color) })
        Segmentado(listOf(false to "Fondo de pantalla", true to "Mi color"), clave in a.personalizados) { mio ->
            if (mio) alElegir() else cambiar { it.copy(personalizados = it.personalizados - clave) }
        }
    }
}

// ---------------- 3. Fuente ----------------

private val GROSORES = listOf(400 to "Normal", 500 to "Medio", 700 to "Negrita")

@Composable
fun PantallaFuente(a: Ajustes, cambiar: Cambiar) {
    val ctx = LocalContext.current
    var error by remember { mutableStateOf<String?>(null) }
    val importar = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        val ruta = importarFuente(ctx, uri)
        if (ruta == null) error = "Ese archivo no parece una fuente .ttf u .otf válida."
        else cambiar { it.copy(fuente = Fuente.PROPIA, fuentePropia = ruta) }
    }
    Encabezado("Fuente")
    Grupo {
        for (f in Fuente.entries) {
            if (f == Fuente.PROPIA && a.fuentePropia == null) continue
            val tf = Recursos.fuente(ctx, a.copy(fuente = f), 700)
            Fila(
                if (f == Fuente.PROPIA) "Importada" else f.nombre,
                null,
                alPulsar = { cambiar { it.copy(fuente = f) } },
                derecha = { if (f == a.fuente) Text("✓", color = LocalColores.current.acento, fontSize = 22.sp, fontWeight = FontWeight.Bold) },
                izquierda = {
                    Text("Aa 0:42", fontFamily = FontFamily(androidx.compose.ui.text.font.Typeface(tf)), fontSize = 20.sp, color = LocalColores.current.texto)
                },
            )
        }
        FilaNavegar("Importar fuente…", ".ttf u .otf desde el teléfono") {
            importar.launch(arrayOf("font/ttf", "font/otf", "font/sfnt", "application/x-font-ttf", "application/x-font-otf", "application/octet-stream"))
        }
    }
    Encabezado("Texto principal")
    Grupo {
        Segmentado(GROSORES, a.grosorPrincipal.let { g -> GROSORES.minBy { kotlin.math.abs(it.first - g) }.first }) { g -> cambiar { it.copy(grosorPrincipal = g) } }
        Deslizador("Tamaño", a.tamPrincipal, 12f..22f, 0.5f, { String.format(ES, "%.1f sp", it) }) { v -> cambiar { it.copy(tamPrincipal = v) } }
    }
    Encabezado("Texto secundario")
    Grupo {
        Segmentado(GROSORES, a.grosorSecundario.let { g -> GROSORES.minBy { kotlin.math.abs(it.first - g) }.first }) { g -> cambiar { it.copy(grosorSecundario = g) } }
        Deslizador("Tamaño", a.tamSecundario, 10f..20f, 0.5f, { String.format(ES, "%.1f sp", it) }) { v -> cambiar { it.copy(tamSecundario = v) } }
    }
    error?.let {
        AlertDialog(onDismissRequest = { error = null }, title = { Text("No se pudo importar") }, text = { Text(it) },
            confirmButton = { TextButton(onClick = { error = null }) { Text("Entendido") } })
    }
}

/** Copia la fuente elegida a la carpeta privada de la app y comprueba que se pueda usar. */
private fun importarFuente(ctx: Context, uri: Uri): String? = try {
    val dir = File(ctx.filesDir, "fuentes").apply { mkdirs() }
    val destino = File(dir, "propia.ttf")
    // Máximo 20 MB: una fuente real pesa mucho menos; así un archivo enorme no llena el teléfono.
    ctx.contentResolver.openInputStream(uri)?.use { ent ->
        destino.outputStream().use { sal ->
            val buf = ByteArray(64 * 1024); var total = 0L
            while (true) {
                val n = ent.read(buf); if (n < 0) break
                total += n; if (total > MAX_FUENTE) { sal.close(); destino.delete(); return null }
                sal.write(buf, 0, n)
            }
        }
    } ?: return null
    val tf = android.graphics.Typeface.Builder(destino).build()
    if (tf == null || destino.length() < 1000) { destino.delete(); null } else destino.absolutePath
} catch (e: Exception) {
    null
}

private const val MAX_FUENTE = 20L * 1024 * 1024
private const val MAX_RESPALDO = 256 * 1024

// ---------------- 4. Tiempos ----------------

@Composable
fun PantallaTiempos(a: Ajustes, cambiar: Cambiar) {
    Encabezado("Cuánto dura cada aviso")
    Grupo {
        Deslizador("Telegram", a.telegramMs.toFloat(), 1000f..10000f, 500f, ::segundos) { v -> cambiar { it.copy(telegramMs = v.toLong()) } }
        Deslizador("WhatsApp", a.whatsappMs.toFloat(), 1000f..10000f, 500f, ::segundos) { v -> cambiar { it.copy(whatsappMs = v.toLong()) } }
        Deslizador("Otras apps", a.otrasMs.toFloat(), 1000f..10000f, 500f, ::segundos) { v -> cambiar { it.copy(otrasMs = v.toLong()) } }
        Deslizador("Carga", a.cargaMs.toFloat(), 1000f..10000f, 500f, ::segundos) { v -> cambiar { it.copy(cargaMs = v.toLong()) } }
    }
    Encabezado("Música")
    Grupo {
        Deslizador("Tarjeta grande antes de pasar a píldora", a.musicaTarjetaMs.toFloat(), 1000f..10000f, 500f, ::segundos) { v ->
            cambiar { it.copy(musicaTarjetaMs = v.toLong()) }
        }
    }
    Encabezado("Animación")
    Grupo {
        Fila("Velocidad y rebote", "Siempre a 120 Hz")
        Segmentado(listOf(Resortes.SUAVE to "Suave", Resortes.NORMAL to "Normal", Resortes.RAPIDO to "Rápido"), a.velocidad) { v ->
            cambiar { it.copy(velocidad = v) }
        }
    }
}

// ---------------- 5. Prioridad ----------------

@Composable
fun PantallaPrioridad(a: Ajustes, cambiar: Cambiar) {
    Encabezado("Mantén una fila y muévela. El de arriba gana.")
    ListaPrioridad(a.orden) { nuevo -> cambiar { it.copy(orden = nuevo) } }
    Text(
        "Los mensajes y la carga interrumpen unos segundos lo que se esté viendo; solo una llamada los bloquea. Si llegan varios a la vez, esperan en este orden.",
        color = LocalColores.current.texto2, fontSize = 14.sp, modifier = Modifier.padding(8.dp),
    )
    Grupo { FilaNavegar("Restaurar orden por defecto", null) { cambiar { it.copy(orden = TipoEstado.ORDEN_POR_DEFECTO) } } }
}

// ---------------- 6. Posición ----------------

@Composable
fun PantallaPosicion(a: Ajustes, cambiar: Cambiar) {
    Encabezado("Ajuste fino sobre la cámara")
    Grupo {
        Deslizador("Horizontal (X)", a.desplazX, -40f..40f, 1f, { "${it.toInt()} dp" }) { v -> cambiar { it.copy(desplazX = v) } }
        Deslizador("Vertical (Y)", a.desplazY, -20f..40f, 1f, { "${it.toInt()} dp" }) { v -> cambiar { it.copy(desplazY = v) } }
        Deslizador("Tamaño en reposo", a.escalaReposo, 0.7f..1.4f, 0.05f, { "${(it * 100).toInt()} %" }) { v -> cambiar { it.copy(escalaReposo = v) } }
        FilaNavegar("Restaurar posición y tamaño", "Centrada sobre la cámara, 100 %") {
            cambiar { it.copy(desplazX = 0f, desplazY = 0f, escalaReposo = 1f) }
        }
    }
}

// ---------------- 7. Permisos ----------------

fun accesibilidadActiva(ctx: Context): Boolean {
    val activos = Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
    val nombre = ComponentName(ctx, ServicioAccesibilidad::class.java)
    return activos.split(':').any { ComponentName.unflattenFromString(it) == nombre }
}

fun notificacionesActivas(ctx: Context) = ctx.packageName in NotificationManagerCompat.getEnabledListenerPackages(ctx)

/** Abre una pantalla de Ajustes; si este Android no la tiene, abre la general. */
private fun abrir(ctx: Context, i: Intent, respaldo: Intent) {
    try { ctx.startActivity(i) } catch (e: Exception) { ctx.startActivity(respaldo) }
}

/** Un clic: la pantalla de PixelCaps dentro de Accesibilidad. */
fun abrirAccesibilidad(ctx: Context) = abrir(
    ctx,
    Intent("android.settings.ACCESSIBILITY_DETAILS_SETTINGS")
        .putExtra(Intent.EXTRA_COMPONENT_NAME, ComponentName(ctx, ServicioAccesibilidad::class.java).flattenToString()),
    Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS),
)

/** Un clic: la pantalla de PixelCaps dentro del acceso a notificaciones. */
fun abrirNotificaciones(ctx: Context) = abrir(
    ctx,
    Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS).putExtra(
        Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME,
        ComponentName(ctx, ServicioNotificaciones::class.java).flattenToString(),
    ),
    Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS),
)

/** Un clic: Info de la app (para "Permitir ajustes restringidos"). */
fun abrirInfoApp(ctx: Context) =
    ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}")))

@Composable
fun PantallaPermisos(revision: Int) {
    val ctx = LocalContext.current
    val c = LocalColores.current
    @Suppress("UNUSED_VARIABLE") val r = revision // se vuelve a leer al volver de Ajustes
    val acc = accesibilidadActiva(ctx)
    val noti = notificacionesActivas(ctx)
    Encabezado("Privacidad")
    Grupo {
        Text(
            "PixelCaps no tiene permiso de internet: nada de lo que ve sale de tu teléfono. No guarda el texto de tus mensajes ni lo que aparece en la pantalla.",
            color = c.texto2, fontSize = 15.sp, modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
        )
    }
    Encabezado("Si un permiso sale en gris: ajustes restringidos")
    Grupo {
        Column(Modifier.padding(horizontal = 18.dp, vertical = 12.dp)) {
            Text(
                "Como PixelCaps se instaló con adb, Android puede bloquear sus permisos y mostrarlos en gris (\"Ajuste restringido\"). " +
                    "Para desbloquearlos: Info de la app → ⋮ (arriba a la derecha) → Permitir ajustes restringidos. " +
                    "Si el menú ⋮ no muestra esa opción, no hace falta este paso.",
                color = c.texto2, fontSize = 15.sp,
            )
        }
        FilaNavegar("Abrir Info de la app", null) { abrirInfoApp(ctx) }
    }
    Encabezado("Permisos")
    Grupo {
        Fila(
            "Servicio de accesibilidad",
            if (acc) "Activo: dibuja la isla" else "Falta: sin esto no hay isla",
            alPulsar = { abrirAccesibilidad(ctx) },
            derecha = { Text(if (acc) "✓" else "!", color = if (acc) c.acento else c.aviso, fontSize = 22.sp, fontWeight = FontWeight.Bold) },
        )
        Fila(
            "Acceso a notificaciones",
            if (noti) "Activo: mensajes, llamadas, música" else "Falta: sin esto solo hay carga",
            alPulsar = { abrirNotificaciones(ctx) },
            derecha = { Text(if (noti) "✓" else "!", color = if (noti) c.acento else c.aviso, fontSize = 22.sp, fontWeight = FontWeight.Bold) },
        )
    }
}

// ---------------- 8. Respaldo ----------------

@Composable
fun PantallaRespaldo(a: Ajustes, cambiar: Cambiar) {
    val ctx = LocalContext.current
    var mensaje by remember { mutableStateOf<String?>(null) }
    var confirmar by remember { mutableStateOf(false) }
    val exportar = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        mensaje = try {
            ctx.contentResolver.openOutputStream(uri)?.use { it.write(a.aJson().toString(2).toByteArray()) }
            "Configuración exportada."
        } catch (e: Exception) { "No se pudo guardar el archivo." }
    }
    val importar = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        mensaje = try {
            // Un respaldo real ocupa unos pocos KB: se rechazan archivos grandes.
            val texto = ctx.contentResolver.openInputStream(uri)?.use { ent ->
                val b = ent.readNBytes(MAX_RESPALDO + 1)
                if (b.size > MAX_RESPALDO) error("demasiado grande")
                b.decodeToString()
            } ?: error("vacío")
            // La fuente importada es un archivo de ESTE teléfono: no viaja en el respaldo. Se
            // conserva la que ya hay; si el respaldo pedía una importada y aquí no hay, va la del sistema.
            val leido = Ajustes.deJson(org.json.JSONObject(texto))
            cambiar { actual ->
                leido.copy(
                    fuentePropia = actual.fuentePropia,
                    fuente = if (leido.fuente == Fuente.PROPIA && actual.fuentePropia == null) Fuente.SISTEMA else leido.fuente,
                )
            }
            "Configuración importada."
        } catch (e: Exception) { "Ese archivo no es un respaldo de PixelCaps." }
    }
    Encabezado("Respaldo")
    Grupo {
        FilaNavegar("Exportar configuración", "Colores, fuentes, tiempos, prioridad, onda… (.json)") { exportar.launch("pixelcaps-configuracion.json") }
        FilaNavegar("Importar configuración", "Desde un archivo .json") { importar.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }
    }
    Encabezado("Empezar de cero")
    Grupo { FilaNavegar("Restaurar todo", "Vuelve a PixelUI AMOLED y a los valores por defecto") { confirmar = true } }
    if (confirmar) {
        AlertDialog(
            onDismissRequest = { confirmar = false },
            title = { Text("¿Restaurar todo?") },
            text = { Text("Se pierden tus colores, fuentes, tiempos y prioridad. Las paletas guardadas se conservan.") },
            confirmButton = { TextButton(onClick = { cambiar { Ajustes(paletas = it.paletas) }; confirmar = false }) { Text("Restaurar") } },
            dismissButton = { TextButton(onClick = { confirmar = false }) { Text("Cancelar") } },
        )
    }
    mensaje?.let {
        AlertDialog(onDismissRequest = { mensaje = null }, text = { Text(it) },
            confirmButton = { TextButton(onClick = { mensaje = null }) { Text("Entendido") } })
    }
}

