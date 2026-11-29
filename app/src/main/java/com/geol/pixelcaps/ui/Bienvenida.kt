package com.geol.pixelcaps.ui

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
    val ctx = LocalContext.current
    val c = LocalColores.current
    @Suppress("UNUSED_VARIABLE") val r = revision // se vuelve a leer al volver de Ajustes
    val acc = accesibilidadActiva(ctx)
    val noti = notificacionesActivas(ctx)

    Text("Bienvenido a PixelCaps", color = c.texto, fontSize = 22.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 4.dp, top = 4.dp))
    Text(
        "Una isla dinámica sobre la cámara: música, mensajes, llamadas, temporizador y carga.",
        color = c.texto2, fontSize = 16.sp, modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
    )
    Grupo {
        Row(Modifier.padding(horizontal = 18.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("🔒", fontSize = 22.sp)
            Spacer(Modifier.width(12.dp))
            Text(
                "Sin internet: nada de lo que PixelCaps ve sale de tu teléfono.",
                color = c.texto, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
            )
        }
    }
    Spacer(Modifier.height(8.dp))

    Paso(
        numero = 1, hecho = acc, titulo = "Servicio de accesibilidad",
        texto = "Dibuja la isla sobre la cámara y la oculta en juegos y videos. No lee lo que hay en tu pantalla. " +
            "En la lista, toca PixelCaps (en \"Apps descargadas\") y actívalo.",
        boton = "Activar accesibilidad",
    ) { abrirAccesibilidad(ctx) }
    if (!acc) {
        Grupo {
            Column(Modifier.padding(horizontal = 18.dp, vertical = 14.dp)) {
                Text("Vas a ver un aviso de Android", color = c.texto, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(6.dp))
                Text(
                    "Al activar la accesibilidad, Android muestra \"Revisar app con acceso total a dispositivos\". " +
                        "Sale con cualquier app que use la accesibilidad para algo que no es una ayuda para personas " +
                        "con discapacidad (islas, gestos, automatización). PixelCaps la usa solo para dibujar la isla y " +
                        "saber si hay un juego o un video a pantalla completa: no lee lo que escribes, no toca nada por ti " +
                        "y no tiene internet. Puedes cerrar el aviso con la ✕.",
                    color = c.texto2, fontSize = 15.sp,
                )
            }
        }
        Spacer(Modifier.height(10.dp))
    }
    Paso(
        numero = 2, hecho = noti, titulo = "Acceso a notificaciones",
        texto = "Para mostrar la música, tus mensajes, las llamadas y el temporizador. No guarda el texto de tus mensajes.",
        boton = "Activar notificaciones",
    ) { abrirNotificaciones(ctx) }

    if (!acc || !noti) {
        Encabezado("¿El interruptor sale en gris?")
        Grupo {
            Column(Modifier.padding(horizontal = 18.dp, vertical = 12.dp)) {
                Text(
                    "Android bloquea estos permisos en apps instaladas fuera de una tienda (\"Ajuste restringido\"). " +
                        "Toca el interruptor en gris una vez, vuelve aquí y abre Info de la app → ⋮ (arriba a la derecha) → " +
                        "Permitir ajustes restringidos. Luego repite el paso.",
                    color = c.texto2, fontSize = 15.sp,
                )
            }
            FilaNavegar("Abrir Info de la app", null) { abrirInfoApp(ctx) }
        }
    }

    Spacer(Modifier.height(16.dp))
    if (acc && noti) {
        Button(
            onClick = alTerminar,
            modifier = Modifier.fillMaxWidth().height(56.dp),
            colors = ButtonDefaults.buttonColors(),
        ) { Text("Empezar", fontSize = 18.sp, fontWeight = FontWeight.Bold) }
    } else {
        TextButton(onClick = alTerminar, modifier = Modifier.fillMaxWidth()) {
            Text("Ahora no", color = c.texto2, fontSize = 16.sp)
        }
    }
}

@Composable
private fun Paso(numero: Int, hecho: Boolean, titulo: String, texto: String, boton: String, alPulsar: () -> Unit) {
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
                Text("Activo", color = c.acento, fontWeight = FontWeight.Bold, fontSize = 16.sp)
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

