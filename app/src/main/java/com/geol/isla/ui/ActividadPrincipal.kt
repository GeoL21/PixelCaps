package com.geol.isla.ui

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.geol.isla.servicio.IslaAccesibilidad

/** App de configuración. Por ahora: botones para probar la isla (la configuración llega en la etapa 7). */
class ActividadPrincipal : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            Column(
                Modifier.fillMaxSize().background(Color.Black).padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("Isla", color = Color(0xFFE8A0B4), fontSize = 32.sp, fontWeight = FontWeight.Bold)
                Text("Prueba de animaciones", color = Color(0xFFB8B8B8), fontSize = 16.sp)
                listOf(
                    "musica" to "Música", "telegram" to "Telegram", "whatsapp" to "WhatsApp",
                    "llamada" to "Llamada", "tiempo" to "Temporizador", "carga" to "Carga", "nada" to "Quitar todo",
                )
                    .forEach { (estado, nombre) -> Boton(nombre) { probar(estado) } }
                Boton("Pantalla completa (prueba)") { pantallaCompleta() }
                Boton("Girar (prueba)") { girar() }
            }
        }
    }

    private var completa = false

    /** Oculta/muestra las barras del sistema, como un video a pantalla completa. */
    private fun pantallaCompleta() {
        completa = !completa
        val c = window.insetsController ?: return
        if (completa) {
            c.systemBarsBehavior = android.view.WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            c.hide(android.view.WindowInsets.Type.systemBars())
        } else {
            c.show(android.view.WindowInsets.Type.systemBars())
        }
    }

    private fun girar() {
        requestedOrientation = if (requestedOrientation == android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE)
            android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        else android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
    }

    private fun probar(estado: String) {
        sendBroadcast(Intent(IslaAccesibilidad.ACCION_PRUEBA).setPackage(packageName).putExtra("estado", estado))
    }
}

@androidx.compose.runtime.Composable
private fun Boton(texto: String, alPulsar: () -> Unit) {
    Button(
        onClick = alPulsar,
        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF3A1622), contentColor = Color(0xFFE8A0B4)),
    ) { Text(texto, fontWeight = FontWeight.Bold) }
}
