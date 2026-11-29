package com.geol.isla.ui

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import com.geol.isla.config.Ajustes
import com.geol.isla.config.Colores
import com.geol.isla.config.ColoresIcono
import com.geol.isla.config.Fuente
import com.geol.isla.config.PaletaGuardada
import com.geol.isla.config.Recursos
import com.geol.isla.estado.TipoEstado
import com.geol.isla.isla.Resortes
import com.geol.isla.servicio.IslaAccesibilidad
import com.geol.isla.servicio.IslaNotificaciones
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
    Grupo { FilaNavegar("Elegir apps", "${a.apps.size} elegidas", alElegirApps) }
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

private class EdicionColor(val titulo: String, val actual: Int, val porDefecto: Int, val aplicar: (Ajustes, Int) -> Ajustes)

@Composable
fun PantallaColores(a: Ajustes, cambiar: Cambiar) {
    val ctx = LocalContext.current
    val d = Colores()
    val col = a.colores
    var editando by remember { mutableStateOf<EdicionColor?>(null) }
    var guardando by remember { mutableStateOf(false) }
    fun editar(t: String, actual: Int, pd: Int, f: (Colores, Int) -> Colores) {
        editando = EdicionColor(t, actual, pd) { aj, v -> aj.copy(colores = f(aj.colores, v)) }
    }

    Encabezado("Isla")
    Grupo {
        FilaColor("Fondo de la isla", col.fondo) { editar("Fondo de la isla", col.fondo, d.fondo) { c, v -> c.copy(fondo = v) } }
        FilaColor("Borde", col.borde) { editar("Borde", col.borde, d.borde) { c, v -> c.copy(borde = v) } }
        Deslizador("Grosor del borde", col.grosorBorde, 0f..3f, 0.5f, { if (it == 0f) "Sin borde" else String.format(ES, "%.1f px", it) }) { v ->
            cambiar { it.copy(colores = it.colores.copy(grosorBorde = v)) }
        }
    }

    Encabezado("Letras")
    val (t1, t2) = Recursos.coloresDelFondo(ctx)
    Grupo {
        Fila("Texto principal", if (a.textoDelFondo) "Del fondo de pantalla" else "Mi color", derecha = { Muestra(if (a.textoDelFondo) t1 else col.texto) })
        Segmentado(listOf(true to "Fondo de pantalla", false to "Mi color"), a.textoDelFondo) { v -> cambiar { it.copy(textoDelFondo = v) } }
        if (!a.textoDelFondo) FilaColor("Elegir color", col.texto) { editar("Texto principal", col.texto, d.texto) { c, v -> c.copy(texto = v) } }
        Fila("Texto secundario", if (a.texto2DelFondo) "Del fondo de pantalla" else "Mi color", derecha = { Muestra(if (a.texto2DelFondo) t2 else col.texto2) })
        Segmentado(listOf(true to "Fondo de pantalla", false to "Mi color"), a.texto2DelFondo) { v -> cambiar { it.copy(texto2DelFondo = v) } }
        if (!a.texto2DelFondo) FilaColor("Elegir color", col.texto2) { editar("Texto secundario", col.texto2, d.texto2) { c, v -> c.copy(texto2 = v) } }
    }

    Encabezado("Acento y barras")
    Grupo {
        FilaColor("Acento (íconos y parte activa)", col.acento) { editar("Acento", col.acento, d.acento) { c, v -> c.copy(acento = v) } }
        FilaColor("Pista inactiva", col.pista) { editar("Pista inactiva", col.pista, d.pista) { c, v -> c.copy(pista = v) } }
    }

    Encabezado("Íconos de cada estado")
    for (t in TipoEstado.entries) {
        val ci = col.icono(t)
        val pd = Colores.ICONOS_POR_DEFECTO.getValue(t)
        fun conIcono(c: Colores, nuevo: ColoresIcono) = c.copy(iconos = c.iconos + (t to nuevo))
        Grupo {
            Fila(t.nombre)
            if (t == TipoEstado.TELEGRAM || t == TipoEstado.WHATSAPP || t == TipoEstado.OTRAS) {
                FilaInterruptor("Usar color de marca", if (t == TipoEstado.OTRAS) "El color que trae cada app" else null, ci.marca) { v ->
                    cambiar { it.copy(colores = conIcono(it.colores, it.colores.icono(t).copy(marca = v))) }
                }
            }
            if (!ci.marca) {
                FilaColor("Fondo del ícono", ci.fondo) { editar("Fondo del ícono · ${t.nombre}", ci.fondo, pd.fondo) { c, v -> conIcono(c, c.icono(t).copy(fondo = v)) } }
                FilaColor("Color del ícono", ci.icono) { editar("Ícono · ${t.nombre}", ci.icono, pd.icono) { c, v -> conIcono(c, c.icono(t).copy(icono = v)) } }
            }
        }
        androidx.compose.foundation.layout.Spacer(Modifier.padding(4.dp))
    }

    Encabezado("Onda de las barras")
    Grupo {
        FilaInterruptor("Onda animada", "Apagada ahorra batería: la onda queda quieta", a.ondaAnimada) { v -> cambiar { it.copy(ondaAnimada = v) } }
        Deslizador("Altura", a.ondaAltura, 0f..8f, 0.5f, { String.format(ES, "%.1f dp", it) }) { v -> cambiar { it.copy(ondaAltura = v) } }
        Deslizador("Largo", a.ondaLargo, 8f..80f, 2f, { "${it.toInt()} dp" }) { v -> cambiar { it.copy(ondaLargo = v) } }
        Deslizador("Velocidad", a.ondaVelocidad, 0f..80f, 2f, { "${it.toInt()}" }) { v -> cambiar { it.copy(ondaVelocidad = v) } }
    }

    Encabezado("Paletas")
    Grupo {
        FilaNavegar("PixelUI AMOLED", "La de por defecto") { cambiar { it.copy(colores = Colores()) } }
        for (p in a.paletas) {
            Fila(p.nombre, "Tocar para usar", alPulsar = { cambiar { it.copy(colores = p.colores) } }, derecha = {
                TextButton(onClick = { cambiar { aj -> aj.copy(paletas = aj.paletas - p) } }) { Text("Borrar", color = LocalColores.current.aviso) }
            })
        }
        FilaNavegar("Guardar los colores actuales…", null) { guardando = true }
    }

    editando?.let { e ->
        SelectorColor(e.titulo, e.actual, e.porDefecto, alCerrar = { editando = null }) { v -> cambiar { e.aplicar(it, v) } }
    }
    if (guardando) {
        var nombre by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { guardando = false },
            title = { Text("Guardar paleta") },
            text = { OutlinedTextField(nombre, { nombre = it }, label = { Text("Nombre") }, singleLine = true) },
            confirmButton = {
                TextButton(onClick = {
                    val n = nombre.trim().ifEmpty { "Mi paleta" }
                    cambiar { it.copy(paletas = it.paletas.filter { p -> p.nombre != n } + PaletaGuardada(n, it.colores)) }
                    guardando = false
                }) { Text("Guardar") }
            },
            dismissButton = { TextButton(onClick = { guardando = false }) { Text("Cancelar") } },
        )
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
    ctx.contentResolver.openInputStream(uri)?.use { ent -> destino.outputStream().use { ent.copyTo(it) } } ?: return null
    val tf = android.graphics.Typeface.Builder(destino).build()
    if (tf == null || destino.length() < 1000) { destino.delete(); null } else destino.absolutePath
} catch (e: Exception) {
    null
}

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
    val nombre = ComponentName(ctx, IslaAccesibilidad::class.java)
    return activos.split(':').any { ComponentName.unflattenFromString(it) == nombre }
}

fun notificacionesActivas(ctx: Context) = ctx.packageName in NotificationManagerCompat.getEnabledListenerPackages(ctx)

@Composable
fun PantallaPermisos(revision: Int) {
    val ctx = LocalContext.current
    val c = LocalColores.current
    @Suppress("UNUSED_VARIABLE") val r = revision // se vuelve a leer al volver de Ajustes
    val acc = accesibilidadActiva(ctx)
    val noti = notificacionesActivas(ctx)
    fun abrir(i: Intent, respaldo: Intent) {
        try { ctx.startActivity(i) } catch (e: Exception) { ctx.startActivity(respaldo) }
    }
    Encabezado("Antes: ajustes restringidos")
    Grupo {
        Column(Modifier.padding(horizontal = 18.dp, vertical = 12.dp)) {
            Text(
                "Como Isla se instaló con adb, Android puede bloquear sus permisos y mostrarlos en gris (\"Ajuste restringido\"). " +
                    "Para desbloquearlos: Info de la app → ⋮ (arriba a la derecha) → Permitir ajustes restringidos. " +
                    "Si el menú ⋮ no muestra esa opción, no hace falta este paso.",
                color = c.texto2, fontSize = 15.sp,
            )
        }
        FilaNavegar("Abrir Info de la app", null) {
            ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}")))
        }
    }
    Encabezado("Permisos")
    Grupo {
        Fila(
            "Servicio de accesibilidad",
            if (acc) "Activo: dibuja la isla" else "Falta: sin esto no hay isla",
            alPulsar = {
                abrir(
                    Intent("android.settings.ACCESSIBILITY_DETAILS_SETTINGS")
                        .putExtra(Intent.EXTRA_COMPONENT_NAME, ComponentName(ctx, IslaAccesibilidad::class.java).flattenToString()),
                    Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS),
                )
            },
            derecha = { Text(if (acc) "✓" else "!", color = if (acc) c.acento else c.aviso, fontSize = 22.sp, fontWeight = FontWeight.Bold) },
        )
        Fila(
            "Acceso a notificaciones",
            if (noti) "Activo: mensajes, llamadas, música" else "Falta: sin esto solo hay carga",
            alPulsar = {
                abrir(
                    Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS).putExtra(
                        Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME,
                        ComponentName(ctx, IslaNotificaciones::class.java).flattenToString(),
                    ),
                    Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS),
                )
            },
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
            val texto = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() } ?: error("vacío")
            val nuevo = Ajustes.deJson(org.json.JSONObject(texto))
            cambiar { nuevo }
            "Configuración importada."
        } catch (e: Exception) { "Ese archivo no es un respaldo de Isla." }
    }
    Encabezado("Respaldo")
    Grupo {
        FilaNavegar("Exportar configuración", "Colores, fuentes, tiempos, prioridad, onda… (.json)") { exportar.launch("isla-configuracion.json") }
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

