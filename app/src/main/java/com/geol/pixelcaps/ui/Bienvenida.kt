package com.geol.pixelcaps.ui

import com.geol.pixelcaps.R
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Asistente de bienvenida: aparece mientras falte algún permiso. Explica para qué se usa cada
 * uno y lleva con un clic a la pantalla exacta. Cada paso se marca solo al volver a la app.
 */
@Composable
fun Bienvenida(revision: Int, alTerminar: () -> Unit) {
    val res = androidx.compose.ui.platform.LocalResources.current
    val ctx = LocalContext.current
    val c = LocalColores.current
    @Suppress("UNUSED_VARIABLE") val r = revision // se vuelve a leer al volver de Ajustes
    val acc = accesibilidadActiva(ctx)
    val noti = notificacionesActivas(ctx)

    Text(res.getString(R.string.bienvenido), color = c.texto, fontSize = 22.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 4.dp, top = 4.dp))
    Text(
        res.getString(R.string.bienvenido_texto),
        color = c.texto2, fontSize = 16.sp, modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
    )
    Grupo {
        Row(Modifier.padding(horizontal = 18.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("🔒", fontSize = 22.sp)
            Spacer(Modifier.width(12.dp))
            Text(
                res.getString(R.string.sin_internet),
                color = c.texto, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
            )
        }
    }
    Spacer(Modifier.height(8.dp))

    Paso(
        numero = 1, hecho = acc, titulo = res.getString(R.string.perm_accesibilidad),
        texto = res.getString(R.string.paso_acc_texto),
        boton = res.getString(R.string.activar_acc),
    ) { abrirAccesibilidad(ctx) }
    if (!acc) {
        Grupo {
            Column(Modifier.padding(horizontal = 18.dp, vertical = 14.dp)) {
                Text(res.getString(R.string.aviso_android_titulo), color = c.texto, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(6.dp))
                Text(
                    res.getString(R.string.aviso_android_texto),
                    color = c.texto2, fontSize = 15.sp,
                )
            }
        }
        Spacer(Modifier.height(10.dp))
    }
    Paso(
        numero = 2, hecho = noti, titulo = res.getString(R.string.perm_notificaciones),
        texto = res.getString(R.string.paso_noti_texto),
        boton = res.getString(R.string.activar_noti),
    ) { abrirNotificaciones(ctx) }

    // Paso 3: quitar la notificación emergente de WhatsApp y Telegram (si no, sale doble).
    Paso3Dobles()

    if (!acc || !noti) {
        Encabezado(res.getString(R.string.gris_titulo))
        Grupo {
            Column(Modifier.padding(horizontal = 18.dp, vertical = 12.dp)) {
                Text(
                    res.getString(R.string.gris_texto),
                    color = c.texto2, fontSize = 15.sp,
                )
            }
            FilaNavegar(res.getString(R.string.abrir_info_app), null) { abrirInfoApp(ctx) }
        }
    }

    Spacer(Modifier.height(16.dp))
    if (acc && noti) {
        Button(
            onClick = alTerminar,
            modifier = Modifier.fillMaxWidth().height(56.dp),
            colors = ButtonDefaults.buttonColors(),
        ) { Text(res.getString(R.string.empezar), fontSize = 18.sp, fontWeight = FontWeight.Bold) }
    } else {
        TextButton(onClick = alTerminar, modifier = Modifier.fillMaxWidth()) {
            Text(res.getString(R.string.ahora_no), color = c.texto2, fontSize = 16.sp)
        }
    }
}

@Composable
private fun Paso(numero: Int, hecho: Boolean, titulo: String, texto: String, boton: String, alPulsar: () -> Unit) {
    val res = androidx.compose.ui.platform.LocalResources.current
    val c = LocalColores.current
    Grupo {
        Column(Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(34.dp).clip(CircleShape).background(if (hecho) c.acento else c.contenedor),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(if (hecho) "✓" else "$numero", color = if (hecho) c.sobreAcento else c.sobreContenedor, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                }
                Spacer(Modifier.width(12.dp))
                Text(titulo, color = c.texto, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(8.dp))
            Text(texto, color = c.texto2, fontSize = 15.sp)
            Spacer(Modifier.height(12.dp))
            if (hecho) {
                Text(res.getString(R.string.activo), color = c.acento, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            } else {
                Button(
                    onClick = alPulsar,
                    shape = RoundedCornerShape(24.dp),
                    colors = ButtonDefaults.buttonColors(),
                ) { Text(boton, fontWeight = FontWeight.Bold, fontSize = 16.sp) }
            }
        }
    }
    Spacer(Modifier.height(10.dp))
}


@Composable
private fun Paso3Dobles() {
    val res = androidx.compose.ui.platform.LocalResources.current
    Encabezado("3 · " + androidx.compose.ui.res.stringResource(com.geol.pixelcaps.R.string.dobles_titulo))
    GrupoNotificacionesDobles()
    Spacer(Modifier.height(10.dp))
}
