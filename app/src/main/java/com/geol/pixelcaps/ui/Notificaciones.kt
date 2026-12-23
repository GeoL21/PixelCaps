package com.geol.pixelcaps.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.geol.pixelcaps.servicio.RevisionDoble
import com.geol.pixelcaps.R
import com.geol.pixelcaps.config.Ajustes
import com.geol.pixelcaps.config.AppIsla
import com.geol.pixelcaps.config.ModoNotificaciones
import com.geol.pixelcaps.config.ModoExpansion
import com.geol.pixelcaps.config.EstiloAviso
import com.geol.pixelcaps.config.CierreMensajes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width

/** Ajustes → Notificaciones: Stock o "Todo en la isla", y qué apps salen en la isla. */
@Composable
fun PantallaNotificaciones(a: Ajustes, cambiar: Cambiar, revision: Int) {
    val res = androidx.compose.ui.platform.LocalResources.current
    val ctx = LocalContext.current
    // Se redibuja sola cuando el lector detecta un cambio de canal, y al volver a la app.
    val version by RevisionDoble.version.collectAsState()
    val pedirAvisos = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission(),
    ) { }
    Encabezado(res.getString(R.string.notif_modo))
    Grupo {
        Segmentado(
            listOf(ModoNotificaciones.STOCK to res.getString(R.string.notif_modo_stock), ModoNotificaciones.ISLA to res.getString(R.string.notif_modo_isla)),
            a.modoNotificaciones,
        ) { m ->
            cambiar { it.copy(modoNotificaciones = m) }
            // En "Todo en la isla" el aviso de seguridad necesita poder mostrarse.
            if (m == ModoNotificaciones.ISLA && ctx.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                pedirAvisos.launch(android.Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        Text(
            res.getString(if (a.modoNotificaciones == ModoNotificaciones.STOCK) R.string.notif_nota_stock else R.string.notif_nota_isla),
            color = LocalColores.current.texto2, fontSize = 14.sp,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
        )
    }
    if (a.modoNotificaciones == ModoNotificaciones.ISLA) {
        SeccionAviso(a, cambiar)
        Encabezado(res.getString(R.string.notif_apps))
        Grupo {
            for (app in AppIsla.FIJAS.filter { it != AppIsla.LLAMADAS }) {
                FilaInterruptor(res.getString(app.nombre), res.getString(detalleApp(app)), app in a.appsIsla, app.icono) { si ->
                    cambiar { it.copy(appsIsla = if (si) it.appsIsla + app else it.appsIsla - app) }
                }
            }
            // Apps agregadas: al apagarlas se quitan de la lista.
            for (p in a.appsExtra.sortedBy { com.geol.pixelcaps.config.AppsExtra.nombre(ctx, it).lowercase() }) {
                Fila(
                    com.geol.pixelcaps.config.AppsExtra.nombre(ctx, p), res.getString(R.string.notif_extra_det),
                    alPulsar = { cambiar { it.copy(appsExtra = it.appsExtra - p) } },
                    izquierda = { IconoPaquete(p) },
                    derecha = { Interruptor(true) { cambiar { it.copy(appsExtra = it.appsExtra - p) } } },
                )
            }
            var eligiendo by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
            Fila(
                res.getString(R.string.notif_agregar), res.getString(R.string.notif_agregar_det),
                alPulsar = { eligiendo = true }, icono = R.drawable.tb_plus,
            )
            if (eligiendo) ElegirApp(a.appsExtra, alCerrar = { eligiendo = false }) { p ->
                eligiendo = false
                cambiar { it.copy(appsExtra = it.appsExtra + p) }
            }
        }
        // Al volver de "Arreglar": si hay una notificación de esa app en la cortina, se confirma ya.
        androidx.compose.runtime.LaunchedEffect(revision) { com.geol.pixelcaps.servicio.Centro.revisarActivas() }
        Encabezado(res.getString(R.string.doble_revision))
        Grupo {
            for (app in AppIsla.FIJAS.filter { it in a.appsIsla && it != AppIsla.LLAMADAS }) {
                val e = remember(version, revision, app) { RevisionDoble.estado(ctx, app) }
                Fila(
                    res.getString(app.nombre),
                    when (e) {
                        is RevisionDoble.Estado.Listo -> res.getString(R.string.doble_solo_isla)
                        is RevisionDoble.Estado.Doble -> res.getString(R.string.doble_puede_canal, e.canal)
                        is RevisionDoble.Estado.Revisado -> res.getString(R.string.doble_revisado_det)
                        is RevisionDoble.Estado.SinComprobar -> res.getString(R.string.doble_sin_comprobar)
                    },
                    izquierda = { IconoApp(app) },
                    // "Revisado" se puede tocar para volver a abrir el ajuste.
                    alPulsar = if (e is RevisionDoble.Estado.Revisado) ({ RevisionDoble.arreglar(ctx, app) }) else null,
                    derecha = {
                        when (e) {
                            is RevisionDoble.Estado.Listo -> Listo(res.getString(R.string.doble_listo), VERDE)
                            is RevisionDoble.Estado.Revisado -> Listo(res.getString(R.string.doble_revisado), LocalColores.current.acento)
                            else -> BotonLila(res.getString(R.string.doble_arreglar)) { RevisionDoble.arreglar(ctx, app) }
                        }
                    },
                )
            }
        }
        Text(
            res.getString(R.string.doble_explica),
            color = LocalColores.current.texto2, fontSize = 14.sp, modifier = Modifier.padding(8.dp),
        )
    } else {
        // De vuelta en Stock: los canales que se cambiaron, para volver a encender "Mostrar en pantalla".
        val cambiados = remember(version, revision) { RevisionDoble.cambiados(ctx) }
        if (cambiados.isNotEmpty()) {
            Encabezado(res.getString(R.string.doble_reactivar))
            Grupo {
                for (c in cambiados) {
                    Fila(
                        res.getString(c.app.nombre),
                        if (c.id.isEmpty()) res.getString(R.string.doble_reactivar_app) else res.getString(R.string.doble_reactivar_det, c.nombre),
                        izquierda = { IconoApp(c.app) },
                        derecha = { BotonLila(res.getString(R.string.doble_abrir)) { RevisionDoble.reactivar(ctx, c) } },
                    )
                }
            }
        }
    }
}

private val LILA = Color(0xFFCFBEF7)
private val TINTA = Color(0xFF21182F)
private val VERDE = Color(0xFF1FAA59)

/** Ícono de la app en su color (como en la isla). */
@Composable
private fun IconoApp(app: AppIsla) {
    Box(Modifier.size(40.dp).clip(CircleShape).background(Color(app.color)), contentAlignment = Alignment.Center) {
        Icon(painterResource(app.icono), null, tint = Color.White, modifier = Modifier.size(22.dp))
    }
}

/** "Listo" con un círculo verde y un check blanco. */
@Composable
private fun Listo(texto: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(texto, color = color, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        Box(Modifier.size(26.dp).entradaExito().clip(CircleShape).background(color), contentAlignment = Alignment.Center) {
            Icon(painterResource(R.drawable.tb_check), null, tint = Color.White, modifier = Modifier.size(16.dp))
        }
    }
}

@Composable
private fun BotonLila(texto: String, alPulsar: () -> Unit) =
    Button(onClick = alPulsar, colors = ButtonDefaults.buttonColors(containerColor = LILA, contentColor = TINTA)) {
        Text(texto, fontWeight = FontWeight.Medium)
    }

private fun detalleApp(a: AppIsla): Int = when (a) {
    AppIsla.WHATSAPP, AppIsla.TELEGRAM -> R.string.notif_det_mensajes
    AppIsla.LLAMADAS -> R.string.notif_det_llamadas
    AppIsla.OTRA -> R.string.notif_agregar_det
}

/** Ícono real de una app instalada, en círculo. */
@Composable
private fun IconoPaquete(paquete: String, tam: Int = 40) {
    val ctx = LocalContext.current
    val img = remember(paquete) {
        com.geol.pixelcaps.config.AppsExtra.icono(ctx, paquete)?.let {
            it.toBitmap(96, 96).asImageBitmap()
        }
    }
    if (img != null) androidx.compose.foundation.Image(img, null, Modifier.size(tam.dp).clip(CircleShape))
    else Box(Modifier.size(tam.dp).clip(CircleShape).background(Color(AppIsla.OTRA.color)))
}

/** Lista de apps instaladas (con ícono en el lanzador) para agregar a la isla, con buscador. */
@Composable
private fun ElegirApp(ya: Set<String>, alCerrar: () -> Unit, alElegir: (String) -> Unit) {
    val res = androidx.compose.ui.platform.LocalResources.current
    val ctx = LocalContext.current
    val c = LocalColores.current
    val apps = remember {
        val pm = ctx.packageManager
        val i = android.content.Intent(android.content.Intent.ACTION_MAIN).addCategory(android.content.Intent.CATEGORY_LAUNCHER)
        val fijas = AppIsla.FIJAS.flatMap { it.paquetes }.toSet()
        pm.queryIntentActivities(i, 0).map { it.activityInfo.packageName }.distinct()
            .filter { it != ctx.packageName && it !in fijas }
            .map { it to com.geol.pixelcaps.config.AppsExtra.nombre(ctx, it) }
            .sortedBy { it.second.lowercase() }
    }
    var filtro by remember { androidx.compose.runtime.mutableStateOf("") }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = alCerrar,
        modifier = Modifier.entradaAlerta(),
        title = { Text(res.getString(R.string.notif_elegir_app)) },
        text = {
            Column {
                androidx.compose.material3.OutlinedTextField(
                    filtro, { filtro = it }, singleLine = true,
                    placeholder = { Text(res.getString(R.string.notif_buscar)) },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                androidx.compose.foundation.lazy.LazyColumn(Modifier.height(380.dp), flingBehavior = FlingIos) {
                    val lista = apps.filter { (p, n) -> p !in ya && (filtro.isBlank() || n.contains(filtro.trim(), ignoreCase = true)) }
                    items(lista.size, key = { lista[it].first }) { k ->
                        val (p, n) = lista[k]
                        Row(
                            Modifier.fillMaxWidth().clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                                .clickable { alElegir(p) }.padding(horizontal = 8.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconoPaquete(p, 36)
                            Spacer(Modifier.width(14.dp))
                            Text(n, color = c.texto, fontSize = 16.sp)
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { androidx.compose.material3.TextButton(onClick = alCerrar) { Text(res.getString(R.string.notif_cancelar)) } },
    )
}

/** Mensaje de ejemplo en la isla real (si el servicio está en marcha). */
private fun probarAviso(app: AppIsla, reemplazar: Boolean) {
    com.geol.pixelcaps.servicio.ServicioAccesibilidad.instancia?.get()?.probarAviso(app, reemplazar)
}

/** "Al llegar un mensaje": Al tocar / Automática, animación de aviso, estilo, velocidad y Probar. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun SeccionAviso(a: Ajustes, cambiar: Cambiar) {
    val res = androidx.compose.ui.platform.LocalResources.current
    val c = LocalColores.current
    val alTocar = a.modoExpansion == ModoExpansion.AL_TOCAR
    // El chip cambia el ajuste y, un momento después (ya guardado), la isla muestra el ejemplo.
    var pruebaEstilo by androidx.compose.runtime.remember { androidx.compose.runtime.mutableIntStateOf(0) }
    androidx.compose.runtime.LaunchedEffect(pruebaEstilo) {
        if (pruebaEstilo == 0) return@LaunchedEffect
        kotlinx.coroutines.delay(250)
        probarAviso(AppIsla.WHATSAPP, reemplazar = true)
    }
    Encabezado(res.getString(R.string.notif_aviso_titulo))
    Grupo {
        Fila(
            res.getString(R.string.notif_expansion),
            res.getString(if (alTocar) R.string.notif_exp_tocar_det else R.string.notif_exp_auto_det),
            icono = R.drawable.tb_hand_finger,
        )
        Segmentado(
            listOf(ModoExpansion.AL_TOCAR to res.getString(R.string.notif_exp_tocar), ModoExpansion.AUTOMATICA to res.getString(R.string.notif_exp_auto)),
            a.modoExpansion,
        ) { m -> cambiar { it.copy(modoExpansion = m) } }
        val manual = a.cierreMensajes == CierreMensajes.MANUAL
        Fila(
            res.getString(R.string.notif_cierre),
            res.getString(if (manual) R.string.notif_cierre_manual_det else R.string.notif_cierre_auto_det),
            icono = R.drawable.tb_x,
        )
        Segmentado(
            listOf(CierreMensajes.MANUAL to res.getString(R.string.notif_cierre_manual), CierreMensajes.AUTOMATICO to res.getString(R.string.notif_cierre_auto)),
            a.cierreMensajes,
        ) { m -> cambiar { it.copy(cierreMensajes = m) } }
    }
    if (!alTocar) return
    Spacer(Modifier.height(12.dp))
    Grupo {
        FilaInterruptor(
            res.getString(R.string.aviso_animacion), res.getString(R.string.aviso_animacion_det),
            a.animacionAviso, R.drawable.tb_sparkles,
        ) { si -> cambiar { it.copy(animacionAviso = si) } }
        if (a.animacionAviso) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                Text(res.getString(R.string.aviso_estilo), color = c.texto, fontSize = 17.sp, fontWeight = FontWeight.Medium)
                Text(res.getString(a.estiloAviso.detalle), color = c.texto2, fontSize = 14.sp)
                androidx.compose.foundation.layout.FlowRow(
                    Modifier.padding(top = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    for (e in EstiloAviso.entries) {
                        val elegido = e == a.estiloAviso
                        androidx.compose.material3.FilterChip(
                            selected = elegido,
                            onClick = { cambiar { it.copy(estiloAviso = e) }; pruebaEstilo++ },
                            label = { Text(res.getString(e.nombre)) },
                            // El activo se vuelve píldora y toma el color de acento (se distingue de un vistazo).
                            shape = if (elegido) CircleShape else androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
                            colors = androidx.compose.material3.FilterChipDefaults.filterChipColors(
                                labelColor = c.texto,
                                selectedContainerColor = c.acento,
                                selectedLabelColor = c.sobreAcento,
                            ),
                        )
                    }
                }
            }
            val nombres = listOf(R.string.aviso_vel_1, R.string.aviso_vel_2, R.string.aviso_vel_3, R.string.aviso_vel_4, R.string.aviso_vel_5)
            Deslizador(
                res.getString(R.string.aviso_velocidad), a.velocidadAviso.toFloat(), 1f..5f, 1f,
                { res.getString(nombres[(it.toInt() - 1).coerceIn(0, 4)]) },
            ) { v -> cambiar { it.copy(velocidadAviso = v.toInt()) } }
        }
        Fila(res.getString(R.string.aviso_gestos), res.getString(if (a.usarAccesos) R.string.aviso_gestos_det else R.string.aviso_gestos_det_sin), icono = R.drawable.tb_hand_click)
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
            Text(res.getString(R.string.aviso_probar), color = c.texto, fontSize = 17.sp, fontWeight = FontWeight.Medium)
            Text(res.getString(R.string.aviso_probar_det), color = c.texto2, fontSize = 14.sp)
            Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (app in listOf(AppIsla.WHATSAPP, AppIsla.TELEGRAM)) {
                    Button(
                        onClick = { probarAviso(app, reemplazar = false) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(app.color),
                            contentColor = if (app == AppIsla.WHATSAPP) Color(0xFF04361A) else Color(0xFF032A40),
                        ),
                    ) {
                        Icon(painterResource(app.icono), null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(res.getString(app.nombre), fontWeight = FontWeight.Medium)
                    }
                }
            }
            // Las apps agregadas también se pueden probar.
            if (a.appsExtra.isNotEmpty()) {
                val ctx = LocalContext.current
                androidx.compose.foundation.layout.FlowRow(
                    Modifier.padding(top = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    for (p in a.appsExtra.sortedBy { com.geol.pixelcaps.config.AppsExtra.nombre(ctx, it).lowercase() }) {
                        val col = Color(com.geol.pixelcaps.config.AppsExtra.color(ctx, p))
                        Button(
                            onClick = { com.geol.pixelcaps.servicio.ServicioAccesibilidad.instancia?.get()?.probarAvisoExtra(p) },
                            colors = ButtonDefaults.buttonColors(containerColor = col, contentColor = Color.White),
                        ) {
                            IconoPaquete(p, 18)
                            Spacer(Modifier.width(6.dp))
                            Text(com.geol.pixelcaps.config.AppsExtra.nombre(ctx, p), fontWeight = FontWeight.Medium, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}
