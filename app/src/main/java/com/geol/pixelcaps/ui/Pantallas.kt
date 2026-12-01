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
import androidx.compose.ui.res.stringResource
import kotlin.math.roundToInt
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
    val res = androidx.compose.ui.platform.LocalResources.current
    Encabezado(res.getString(R.string.mensajes_titulo))
    Grupo {
        Segmentado(
            listOf(false to res.getString(R.string.mensajes_stock), true to res.getString(R.string.mensajes_isla)),
            a.mensajesEnIsla,
        ) { v -> cambiar { it.copy(mensajesEnIsla = v) } }
        Text(
            res.getString(if (a.mensajesEnIsla) R.string.mensajes_isla_det else R.string.mensajes_stock_det),
            color = LocalColores.current.texto2, fontSize = 15.sp,
            modifier = Modifier.padding(start = 18.dp, end = 18.dp, bottom = 14.dp, top = 4.dp),
        )
    }
    // En la isla: atajos para quitar la ventana emergente de Android y no ver el mensaje dos veces.
    if (a.mensajesEnIsla) {
        GrupoNotificacionesDobles(conTexto = false)
        ChatsConVentana()
    }
    Encabezado(res.getString(R.string.estados_encabezado))
    Grupo {
        for (t in TipoEstado.entries) {
            // En modo stock, los estados de mensajes no aplican.
            if (!a.mensajesEnIsla && t in MENSAJES) continue
            FilaInterruptor(res.getString(t.nombre), res.getString(detalleEstado(t)), t in a.habilitados) { si ->
                cambiar { it.copy(habilitados = if (si) it.habilitados + t else it.habilitados - t) }
            }
        }
    }
    if (a.mensajesEnIsla) Encabezado(res.getString(R.string.estado_otras))
    if (a.mensajesEnIsla) Grupo { FilaNavegar(res.getString(R.string.sec_apps), res.getQuantityString(R.plurals.apps_elegidas, a.apps.size, a.apps.size), alPulsar = alElegirApps) }
}

private val MENSAJES = setOf(TipoEstado.TELEGRAM, TipoEstado.WHATSAPP, TipoEstado.OTRAS)

@androidx.annotation.StringRes
private fun detalleEstado(t: TipoEstado): Int = when (t) {
    TipoEstado.LLAMADA -> R.string.det_llamada
    TipoEstado.TEMPORIZADOR -> R.string.det_temporizador
    TipoEstado.MUSICA -> R.string.det_musica
    TipoEstado.TELEGRAM -> R.string.det_telegram
    TipoEstado.WHATSAPP -> R.string.det_whatsapp
    TipoEstado.OTRAS -> R.string.det_otras
    TipoEstado.CARGA -> R.string.det_carga
    TipoEstado.SONIDO -> R.string.det_sonido
    TipoEstado.NO_MOLESTAR -> R.string.det_no_molestar
    TipoEstado.AURICULARES -> R.string.det_auriculares
    TipoEstado.DESBLOQUEO -> R.string.det_desbloqueo
    TipoEstado.ARCHIVOS -> R.string.det_archivos
    TipoEstado.NAVEGACION -> R.string.det_navegacion
    TipoEstado.GRABACION -> R.string.det_grabacion
    TipoEstado.MICROFONO -> R.string.det_microfono
    TipoEstado.CAMARA -> R.string.det_camara
}

// ---------------- 2. Colores ----------------

/** Estilos rápidos predefinidos: color semilla (null = fondo de pantalla). */
private val ESTILOS: List<Pair<Int, Int?>> = listOf(
    R.string.colores_fondo_pantalla to null,
    R.string.estilo_rosa to 0xFFE8A0B4.toInt(),
    R.string.estilo_azul to 0xFF8AB4F8.toInt(),
    R.string.estilo_blanco to 0xFFFFFFFF.toInt(),
)

/** Círculo de estilo: mitad el color de la paleta, mitad el fondo de la isla; anillo si está elegido. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CirculoEstilo(texto: Int, fondo: Int, elegido: Boolean, descripcion: String, alPulsar: () -> Unit, alMantener: (() -> Unit)? = null) {
    val res = androidx.compose.ui.platform.LocalResources.current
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
    val res = androidx.compose.ui.platform.LocalResources.current
    val ctx = LocalContext.current
    val c = LocalColores.current
    val d = Colores()
    // Lo que se ve de verdad en la isla: la paleta + lo fijado a mano.
    val ef = Recursos.coloresIsla(ctx, a)
    val m = a.personalizados
    var editando by remember { mutableStateOf<EdicionColor?>(null) }
    var borrarPaleta by remember { mutableStateOf<PaletaGuardada?>(null) }

    /** Un color que sigue la paleta salvo que el usuario lo fije; res.getString(R.string.restaurar) lo devuelve a la paleta. */
    fun dinamico(t: String, clave: String, actual: Int, f: (Colores, Int) -> Colores) {
        editando = EdicionColor(t, actual,
            fijar = { aj, v -> aj.copy(colores = f(aj.colores, v), personalizados = aj.personalizados + clave) },
            restaurar = { aj -> aj.copy(personalizados = aj.personalizados - clave) })
    }
    /** Un color fijo (fondo y borde de la isla); res.getString(R.string.restaurar) vuelve al valor por defecto. */
    fun fijo(t: String, actual: Int, pd: Int, f: (Colores, Int) -> Colores) {
        editando = EdicionColor(t, actual,
            fijar = { aj, v -> aj.copy(colores = f(aj.colores, v)) },
            restaurar = { aj -> aj.copy(colores = f(aj.colores, pd)) })
    }
    fun estado(clave: String) = if (clave in m) res.getString(R.string.color_fijado) else res.getString(R.string.color_sigue)

    // ---- Estilos rápidos ----
    Encabezado(res.getString(R.string.estilos_rapidos))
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
                CirculoEstilo(Recursos.paletaIsla(ctx, opcion).acento, a.colores.fondo, elegido, res.getString(nombre), { cambiar { opcion.copy(modoApp = it.modoApp, colores = it.colores) } })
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
                        editando = EdicionColor(res.getString(R.string.tu_color), a.colorFavorito,
                            fijar = { aj, v -> aj.copy(origenColor = OrigenColor.FAVORITO, colorFavorito = v, personalizados = emptySet()) },
                            restaurar = { aj -> aj.copy(origenColor = OrigenColor.FONDO, personalizados = emptySet()) })
                    },
                contentAlignment = androidx.compose.ui.Alignment.Center,
            ) {
                androidx.compose.material3.Icon(
                    painterResource(R.drawable.tb_plus), contentDescription = res.getString(R.string.crear_estilo),
                    tint = if (propio) c.sobreAcento else c.sobreContenedor,
                )
            }
        }
    }

    // ---- Isla ----
    Encabezado(res.getString(R.string.enc_isla))
    Grupo {
        FilaColor(res.getString(R.string.fondo), a.colores.fondo) { fijo(res.getString(R.string.fondo_isla), a.colores.fondo, d.fondo) { cc, v -> cc.copy(fondo = v) } }
        FilaColor(res.getString(R.string.borde), a.colores.borde) { fijo(res.getString(R.string.borde), a.colores.borde, d.borde) { cc, v -> cc.copy(borde = v) } }
        Deslizador(res.getString(R.string.grosor_borde), a.colores.grosorBorde, 0f..3f, 0.5f, { if (it == 0f) res.getString(R.string.sin_borde) else String.format("%.1f px", it) }) { v ->
            cambiar { it.copy(colores = it.colores.copy(grosorBorde = v)) }
        }
    }

    // ---- Texto ----
    Encabezado(res.getString(R.string.enc_texto))
    Grupo {
        TextoConOrigen(res.getString(R.string.principal), Clave.TEXTO, ef.texto, a, cambiar) { dinamico(res.getString(R.string.texto_principal), Clave.TEXTO, ef.texto) { cc, v -> cc.copy(texto = v) } }
        TextoConOrigen(res.getString(R.string.secundario), Clave.TEXTO2, ef.texto2, a, cambiar) { dinamico(res.getString(R.string.texto_secundario), Clave.TEXTO2, ef.texto2) { cc, v -> cc.copy(texto2 = v) } }
    }

    // ---- Tema de la app ----
    Encabezado(res.getString(R.string.tema_app))
    Grupo {
        Segmentado(listOf(ModoApp.CLARO to res.getString(R.string.modo_claro), ModoApp.OSCURO to res.getString(R.string.modo_oscuro), ModoApp.SISTEMA to res.getString(R.string.grupo_sistema)), a.modoApp) { v ->
            cambiar { it.copy(modoApp = v) }
        }
    }

    // ---- Acento y barras ----
    Encabezado(res.getString(R.string.acento_barras))
    Grupo {
        FilaColor(res.getString(R.string.acento), ef.acento, estado(Clave.ACENTO)) { dinamico(res.getString(R.string.acento), Clave.ACENTO, ef.acento) { cc, v -> cc.copy(acento = v) } }
        FilaColor(res.getString(R.string.pista_inactiva), ef.pista, estado(Clave.PISTA)) { dinamico(res.getString(R.string.pista_inactiva), Clave.PISTA, ef.pista) { cc, v -> cc.copy(pista = v) } }
    }

    // ---- Íconos ----
    Encabezado(res.getString(R.string.iconos_estado))
    // Los mensajes llevan una insignia igual en todos (color de acento), así que aquí solo van
    // los estados con ícono propio en la isla.
    for (t in listOf(TipoEstado.LLAMADA, TipoEstado.TEMPORIZADOR, TipoEstado.MUSICA, TipoEstado.CARGA)) {
        val ci = ef.icono(t)
        fun conIcono(cc: Colores, nuevo: ColoresIcono) = cc.copy(iconos = cc.iconos + (t to nuevo))
        Grupo {
            Fila(res.getString(t.nombre))
            FilaColor(res.getString(R.string.fondo_icono), ci.fondo, estado(Clave.iconoFondo(t))) {
                dinamico(res.getString(R.string.fondo_icono_de, res.getString(t.nombre)), Clave.iconoFondo(t), ci.fondo) { cc, v -> conIcono(cc, cc.icono(t).copy(fondo = v)) }
            }
            FilaColor(res.getString(R.string.color_icono), ci.icono, estado(Clave.iconoColor(t))) {
                dinamico(res.getString(R.string.icono_de, res.getString(t.nombre)), Clave.iconoColor(t), ci.icono) { cc, v -> conIcono(cc, cc.icono(t).copy(icono = v)) }
            }
        }
        Spacer(Modifier.height(8.dp))
    }

    // ---- Onda ----
    Encabezado(res.getString(R.string.onda_barras))
    Grupo {
        FilaInterruptor(res.getString(R.string.onda_animada), res.getString(R.string.onda_animada_det), a.ondaAnimada) { v -> cambiar { it.copy(ondaAnimada = v) } }
        Deslizador(res.getString(R.string.altura), a.ondaAltura, 0f..8f, 0.5f, { String.format("%.1f dp", it) }) { v -> cambiar { it.copy(ondaAltura = v) } }
        Deslizador(res.getString(R.string.largo), a.ondaLargo, 8f..80f, 2f, { "${it.toInt()} dp" }) { v -> cambiar { it.copy(ondaLargo = v) } }
        Deslizador(res.getString(R.string.velocidad), a.ondaVelocidad, 0f..80f, 2f, { "${it.toInt()}" }) { v -> cambiar { it.copy(ondaVelocidad = v) } }
    }

    Encabezado(res.getString(R.string.guardar))
    var guardando by remember { mutableStateOf(false) }
    Grupo { FilaNavegar(res.getString(R.string.guardar_estilo_fila), res.getString(R.string.guardar_estilo_det)) { guardando = true } }

    editando?.let { e ->
        SelectorColor(e.titulo, e.actual, alRestaurar = { cambiar { e.restaurar(it) } }, alCerrar = { editando = null }) { v -> cambiar { e.fijar(it, v) } }
    }
    borrarPaleta?.let { p ->
        AlertDialog(
            onDismissRequest = { borrarPaleta = null },
            title = { Text(res.getString(R.string.borrar_estilo_titulo, p.nombre)) },
            confirmButton = { TextButton(onClick = { cambiar { it.copy(paletas = it.paletas - p) }; borrarPaleta = null }) { Text(res.getString(R.string.borrar)) } },
            dismissButton = { TextButton(onClick = { borrarPaleta = null }) { Text(res.getString(R.string.comun_cancelar)) } },
        )
    }
    if (guardando) {
        var nombre by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { guardando = false },
            title = { Text(res.getString(R.string.guardar_estilo)) },
            text = { OutlinedTextField(nombre, { nombre = it }, label = { Text(res.getString(R.string.nombre)) }, singleLine = true) },
            confirmButton = {
                TextButton(onClick = {
                    val n = nombre.trim().ifEmpty { res.getString(R.string.mi_estilo) }
                    // Se guardan los colores que se ven ahora (paleta + lo fijado a mano).
                    cambiar { it.copy(paletas = it.paletas.filter { p -> p.nombre != n } + PaletaGuardada(n, Recursos.coloresIsla(ctx, it))) }
                    guardando = false
                }) { Text(res.getString(R.string.guardar)) }
            },
            dismissButton = { TextButton(onClick = { guardando = false }) { Text(res.getString(R.string.comun_cancelar)) } },
        )
    }
}

/** Texto principal o secundario: muestra a la derecha y "Fondo de pantalla | Mi color" debajo. */
@Composable
private fun TextoConOrigen(titulo: String, clave: String, color: Int, a: Ajustes, cambiar: Cambiar, alElegir: () -> Unit) {
    val res = androidx.compose.ui.platform.LocalResources.current
    Column {
        Fila(titulo, null, alPulsar = alElegir, derecha = { Muestra(color) })
        Segmentado(listOf(false to res.getString(R.string.colores_fondo_pantalla), true to res.getString(R.string.mi_color)), clave in a.personalizados) { mio ->
            if (mio) alElegir() else cambiar { it.copy(personalizados = it.personalizados - clave) }
        }
    }
}

/** Un respaldo real ocupa unos pocos KB: se rechazan archivos mayores. */
private const val MAX_RESPALDO = 256 * 1024

// ---------------- 4. Tiempos ----------------

@Composable
fun PantallaTiempos(a: Ajustes, cambiar: Cambiar) {
    val res = androidx.compose.ui.platform.LocalResources.current
    Encabezado(res.getString(R.string.tiempos_encabezado))
    Grupo {
        Deslizador(res.getString(R.string.estado_telegram), a.telegramMs.toFloat(), 1000f..10000f, 500f, ::segundos) { v -> cambiar { it.copy(telegramMs = v.toLong()) } }
        Deslizador(res.getString(R.string.estado_whatsapp), a.whatsappMs.toFloat(), 1000f..10000f, 500f, ::segundos) { v -> cambiar { it.copy(whatsappMs = v.toLong()) } }
        Deslizador(res.getString(R.string.estado_otras), a.otrasMs.toFloat(), 1000f..10000f, 500f, ::segundos) { v -> cambiar { it.copy(otrasMs = v.toLong()) } }
        Deslizador(res.getString(R.string.estado_carga), a.cargaMs.toFloat(), 1000f..10000f, 500f, ::segundos) { v -> cambiar { it.copy(cargaMs = v.toLong()) } }
        Deslizador(res.getString(R.string.tiempo_avisos), a.avisosMs.toFloat(), 1000f..10000f, 500f, ::segundos) { v -> cambiar { it.copy(avisosMs = v.toLong()) } }
    }
    Encabezado(res.getString(R.string.enc_musica))
    Grupo {
        Deslizador(res.getString(R.string.tarjeta_antes_pildora), a.musicaTarjetaMs.toFloat(), 1000f..10000f, 500f, ::segundos) { v ->
            cambiar { it.copy(musicaTarjetaMs = v.toLong()) }
        }
    }
    Encabezado(res.getString(R.string.enc_animacion))
    Grupo {
        Fila(res.getString(R.string.velocidad_rebote), res.getString(R.string.siempre_120))
        Segmentado(listOf(Resortes.SUAVE to res.getString(R.string.velocidad_suave), Resortes.NORMAL to res.getString(R.string.velocidad_normal), Resortes.RAPIDO to res.getString(R.string.velocidad_rapida)), a.velocidad) { v ->
            cambiar { it.copy(velocidad = v) }
        }
    }
}

// ---------------- 5. Prioridad ----------------

@Composable
fun PantallaPrioridad(a: Ajustes, cambiar: Cambiar) {
    val res = androidx.compose.ui.platform.LocalResources.current
    Encabezado(res.getString(R.string.prioridad_encabezado))
    ListaPrioridad(a.orden) { nuevo -> cambiar { it.copy(orden = nuevo) } }
    Text(
        res.getString(R.string.prioridad_explica),
        color = LocalColores.current.texto2, fontSize = 14.sp, modifier = Modifier.padding(8.dp),
    )
    Grupo { FilaNavegar(res.getString(R.string.restaurar_orden), null) { cambiar { it.copy(orden = TipoEstado.ORDEN_POR_DEFECTO) } } }
}

// ---------------- 6. Posición ----------------

@Composable
fun PantallaPosicion(a: Ajustes, cambiar: Cambiar) {
    val res = androidx.compose.ui.platform.LocalResources.current
    Encabezado(res.getString(R.string.posicion_encabezado))
    Grupo {
        Deslizador(res.getString(R.string.horizontal), a.desplazX, -40f..40f, 1f, { "${it.toInt()} dp" }) { v -> cambiar { it.copy(desplazX = v) } }
        Deslizador(res.getString(R.string.vertical), a.desplazY, -20f..40f, 1f, { "${it.toInt()} dp" }) { v -> cambiar { it.copy(desplazY = v) } }
        Deslizador(res.getString(R.string.tam_reposo), a.escalaReposo, 0.7f..1.4f, 0.05f, { res.getString(R.string.formato_porcentaje, (it * 100).roundToInt()) }) { v -> cambiar { it.copy(escalaReposo = v) } }
        FilaNavegar(res.getString(R.string.restaurar_posicion), res.getString(R.string.restaurar_posicion_det)) {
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

/**
 * Un clic: los ajustes de notificaciones de otra app (para quitar su ventana emergente).
 * Si la app tiene su propia pantalla de notificaciones (WhatsApp: "Notificaciones en alta
 * prioridad"), se abre esa; si no, la de Android para esa app.
 */
fun abrirNotificacionesDe(ctx: Context, paquete: String) {
    // La pantalla se anuncia sin la categoría DEFAULT (es para el sistema): se busca su nombre
    // exacto y se abre directo.
    val busca = Intent(Intent.ACTION_MAIN).addCategory(android.app.Notification.INTENT_CATEGORY_NOTIFICATION_PREFERENCES).setPackage(paquete)
    val act = ctx.packageManager.queryIntentActivities(busca, 0).firstOrNull()?.activityInfo
    if (act != null && act.exported) {
        val propia = Intent(busca).setClassName(act.packageName, act.name).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (runCatching { ctx.startActivity(propia) }.isSuccess) return
    }
    abrirNotificacionesAndroid(ctx, paquete)
}

private fun abrirNotificacionesAndroid(ctx: Context, paquete: String) = abrir(
    ctx,
    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, paquete)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$paquete")),
)

private fun instalada(ctx: Context, paquete: String) =
    runCatching { ctx.packageManager.getApplicationInfo(paquete, 0) }.isSuccess

/**
 * "Evitar notificaciones dobles": la notificación emergente de Android sale a la vez que la isla
 * y queda medio tapada. Lleva a los ajustes de WhatsApp y Telegram para quitar la emergente.
 */
@Composable
fun GrupoNotificacionesDobles(conTexto: Boolean = true) {
    val res = androidx.compose.ui.platform.LocalResources.current
    val ctx = LocalContext.current
    Grupo {
        // El título va en el encabezado de la sección; aquí solo la explicación.
        if (conTexto) Text(
            stringResource(R.string.dobles_texto), color = LocalColores.current.texto2, fontSize = 15.sp,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
        )
        for ((paquete, titulo, icono, pista) in listOf(
            listOf("com.whatsapp", R.string.dobles_whatsapp, R.drawable.tb_brand_whatsapp, R.string.dobles_whatsapp_pista),
            listOf("org.telegram.messenger", R.string.dobles_telegram, R.drawable.tb_brand_telegram, R.string.dobles_telegram_pista),
        )) {
            paquete as String; titulo as Int; icono as Int; pista as Int
            val hay = instalada(ctx, paquete)
            Fila(
                stringResource(titulo),
                stringResource(if (hay) pista else R.string.dobles_no_instalada),
                alPulsar = if (hay) ({ abrirNotificacionesDe(ctx, paquete) }) else null,
                icono = icono,
            )
        }
    }
}

/**
 * Chats que todavía sacan la ventana emergente de Android (los de notificación personalizada
 * no cambian con el ajuste general). Cada fila abre directo el ajuste de ese chat.
 */
@Composable
fun ChatsConVentana() {
    val ctx = LocalContext.current
    val res = androidx.compose.ui.platform.LocalResources.current
    var chats by remember { mutableStateOf(com.geol.pixelcaps.servicio.Ventanas.leer(ctx)) }
    androidx.compose.runtime.DisposableEffect(ctx) {
        val p = com.geol.pixelcaps.servicio.Ventanas.prefs(ctx)
        val oyente = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
            chats = com.geol.pixelcaps.servicio.Ventanas.leer(ctx)
        }
        p.registerOnSharedPreferenceChangeListener(oyente)
        onDispose { p.unregisterOnSharedPreferenceChangeListener(oyente) }
    }
    if (chats.isEmpty()) return
    Encabezado(res.getString(R.string.ventanas_titulo))
    Grupo {
        Text(
            res.getString(R.string.ventanas_texto), color = LocalColores.current.texto2, fontSize = 15.sp,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
        )
        for (c in chats) {
            val icono = if (c.paquete.startsWith("org.telegram")) R.drawable.tb_brand_telegram else R.drawable.tb_brand_whatsapp
            Fila(c.nombre, res.getString(R.string.ventanas_fila), alPulsar = {
                com.geol.pixelcaps.servicio.Ventanas.quitar(ctx, c)
                abrir(
                    ctx,
                    Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, c.paquete)
                        .putExtra(Settings.EXTRA_CHANNEL_ID, c.canal),
                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, c.paquete),
                )
            }, icono = icono)
        }
    }
}

/** Un clic: Info de la app (para "Permitir ajustes restringidos"). */
fun abrirInfoApp(ctx: Context) =
    ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}")))

@Composable
fun PantallaPermisos(revision: Int) {
    val res = androidx.compose.ui.platform.LocalResources.current
    val ctx = LocalContext.current
    val c = LocalColores.current
    @Suppress("UNUSED_VARIABLE") val r = revision // se vuelve a leer al volver de Ajustes
    val acc = accesibilidadActiva(ctx)
    val noti = notificacionesActivas(ctx)
    Encabezado(res.getString(R.string.privacidad))
    Grupo {
        Text(
            res.getString(R.string.privacidad_texto),
            color = c.texto2, fontSize = 15.sp, modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
        )
    }
    Encabezado(res.getString(R.string.restringidos_titulo))
    Grupo {
        Column(Modifier.padding(horizontal = 18.dp, vertical = 12.dp)) {
            Text(
                res.getString(R.string.restringidos_texto),
                color = c.texto2, fontSize = 15.sp,
            )
        }
        FilaNavegar(res.getString(R.string.abrir_info_app), null) { abrirInfoApp(ctx) }
    }
    Encabezado(res.getString(R.string.sec_permisos))
    Grupo {
        Fila(
            res.getString(R.string.perm_accesibilidad),
            if (acc) res.getString(R.string.perm_acc_ok) else res.getString(R.string.perm_acc_no),
            alPulsar = { abrirAccesibilidad(ctx) },
            derecha = { Text(if (acc) "✓" else "!", color = if (acc) c.acento else c.aviso, fontSize = 22.sp, fontWeight = FontWeight.Bold) },
        )
        Fila(
            res.getString(R.string.perm_notificaciones),
            if (noti) res.getString(R.string.perm_noti_ok) else res.getString(R.string.perm_noti_no),
            alPulsar = { abrirNotificaciones(ctx) },
            derecha = { Text(if (noti) "✓" else "!", color = if (noti) c.acento else c.aviso, fontSize = 22.sp, fontWeight = FontWeight.Bold) },
        )
        // Opcional: sin este permiso los auriculares igual se avisan, solo que sin batería.
        var cercanos by remember(revision) {
            mutableStateOf(ctx.checkSelfPermission(android.Manifest.permission.BLUETOOTH_CONNECT) == android.content.pm.PackageManager.PERMISSION_GRANTED)
        }
        val pedir = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { si ->
            cercanos = si
            if (!si) abrirInfoApp(ctx) // si Android ya no muestra el diálogo, se activa desde Info de la app
        }
        Fila(
            res.getString(R.string.perm_cercanos),
            res.getString(if (cercanos) R.string.perm_cercanos_ok else R.string.perm_cercanos_no),
            alPulsar = { if (!cercanos) pedir.launch(android.Manifest.permission.BLUETOOTH_CONNECT) else abrirInfoApp(ctx) },
            derecha = { Text(if (cercanos) "✓" else "+", color = c.acento, fontSize = 22.sp, fontWeight = FontWeight.Bold) },
        )
    }
    Encabezado(stringResource(R.string.dobles_titulo))
    GrupoNotificacionesDobles()
}

// ---------------- 8. Respaldo ----------------

@Composable
fun PantallaRespaldo(a: Ajustes, cambiar: Cambiar) {
    val res = androidx.compose.ui.platform.LocalResources.current
    val ctx = LocalContext.current
    var mensaje by remember { mutableStateOf<String?>(null) }
    var confirmar by remember { mutableStateOf(false) }
    val exportar = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        mensaje = try {
            ctx.contentResolver.openOutputStream(uri)?.use { it.write(a.aJson().toString(2).toByteArray()) }
            res.getString(R.string.exportado)
        } catch (e: Exception) { res.getString(R.string.no_guardar) }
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
            val leido = Ajustes.deJson(org.json.JSONObject(texto))
            cambiar { leido }
            res.getString(R.string.importado)
        } catch (e: Exception) { res.getString(R.string.no_respaldo) }
    }
    Encabezado(res.getString(R.string.sec_respaldo))
    Grupo {
        FilaNavegar(res.getString(R.string.exportar), res.getString(R.string.exportar_det)) { exportar.launch(res.getString(R.string.archivo_respaldo)) }
        FilaNavegar(res.getString(R.string.importar), res.getString(R.string.importar_det)) { importar.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }
    }
    Encabezado(res.getString(R.string.empezar_cero))
    Grupo { FilaNavegar(res.getString(R.string.restaurar_todo), res.getString(R.string.restaurar_todo_det)) { confirmar = true } }
    if (confirmar) {
        AlertDialog(
            onDismissRequest = { confirmar = false },
            title = { Text(res.getString(R.string.restaurar_todo_titulo)) },
            text = { Text(res.getString(R.string.restaurar_todo_texto)) },
            confirmButton = { TextButton(onClick = { cambiar { Ajustes(paletas = it.paletas) }; confirmar = false }) { Text(res.getString(R.string.restaurar)) } },
            dismissButton = { TextButton(onClick = { confirmar = false }) { Text(res.getString(R.string.comun_cancelar)) } },
        )
    }
    mensaje?.let {
        AlertDialog(onDismissRequest = { mensaje = null }, text = { Text(it) },
            confirmButton = { TextButton(onClick = { mensaje = null }) { Text(res.getString(R.string.entendido)) } })
    }
}

