package com.geol.pixelcaps.ui

import androidx.compose.foundation.background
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
        Encabezado(res.getString(R.string.notif_apps))
        Grupo {
            for (app in AppIsla.entries) {
                FilaInterruptor(res.getString(app.nombre), res.getString(detalleApp(app)), app in a.appsIsla, app.icono) { si ->
                    cambiar { it.copy(appsIsla = if (si) it.appsIsla + app else it.appsIsla - app) }
                }
            }
        }
        // Al volver de "Arreglar": si hay una notificación de esa app en la cortina, se confirma ya.
        androidx.compose.runtime.LaunchedEffect(revision) { com.geol.pixelcaps.servicio.Centro.revisarActivas() }
        Encabezado(res.getString(R.string.doble_revision))
        Grupo {
            for (app in AppIsla.entries.filter { it in a.appsIsla }) {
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
        Box(Modifier.size(26.dp).clip(CircleShape).background(color), contentAlignment = Alignment.Center) {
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
}
