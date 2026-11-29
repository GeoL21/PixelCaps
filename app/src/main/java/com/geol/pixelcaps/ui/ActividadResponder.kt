package com.geol.pixelcaps.ui

import android.app.Notification
import android.app.RemoteInput
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.geol.pixelcaps.R
import com.geol.pixelcaps.config.Config
import com.geol.pixelcaps.config.ModoApp

/**
 * Respuesta rápida a un mensaje desde la isla: un cuadro abajo con el teclado. La respuesta se
 * envía por la acción de la notificación (RemoteInput), igual que desde la notificación de Android.
 */
class ActividadResponder : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val accion = intent.getParcelableExtra(ACCION, Notification.Action::class.java)
        val nombre = intent.getStringExtra(NOMBRE) ?: ""
        if (accion == null || accion.remoteInputs.isNullOrEmpty()) { finish(); return }
        setContent {
            val a = Config.actual
            val oscuro = when (a.modoApp) { ModoApp.CLARO -> false; ModoApp.OSCURO -> true; ModoApp.SISTEMA -> isSystemInDarkTheme() }
            TemaApp(esquema(this, a, oscuro)) {
                val c = LocalColores.current
                var texto by remember { mutableStateOf("") }
                val foco = remember { FocusRequester() }
                LaunchedEffect(Unit) { foco.requestFocus() }
                Box(
                    Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.4f)).clickable { finish() },
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    Column(
                        Modifier.fillMaxWidth().imePadding().navigationBarsPadding().padding(12.dp)
                            .background(c.tarjeta, RoundedCornerShape(28.dp))
                            .clickable(enabled = false) {}
                            .padding(20.dp),
                    ) {
                        Text(stringResource(R.string.responder_titulo, nombre), color = c.texto, fontSize = 18.sp, fontWeight = FontWeight.Medium)
                        OutlinedTextField(
                            texto, { texto = it },
                            placeholder = { Text(stringResource(R.string.responder_pista)) },
                            modifier = Modifier.fillMaxWidth().padding(top = 12.dp).focusRequester(foco),
                        )
                        Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.End) {
                            TextButton(onClick = { finish() }) { Text(stringResource(R.string.comun_cancelar)) }
                            Button(onClick = { enviar(accion, texto) }, enabled = texto.isNotBlank()) {
                                Text(stringResource(R.string.responder_enviar))
                            }
                        }
                    }
                }
            }
        }
    }

    private fun enviar(accion: Notification.Action, texto: String) {
        val entradas = accion.remoteInputs
        val resultados = Bundle().apply { for (r in entradas) putCharSequence(r.resultKey, texto) }
        val relleno = Intent()
        RemoteInput.addResultsToIntent(entradas, relleno, resultados)
        val ok = runCatching { accion.actionIntent?.send(this, 0, relleno) ?: error("sin intent") }.isSuccess
        if (!ok) Toast.makeText(this, R.string.responder_error, Toast.LENGTH_SHORT).show()
        finish()
    }

    companion object {
        const val ACCION = "accion"
        const val NOMBRE = "nombre"
    }
}
