package com.geol.pixelcaps.ui

import android.app.PendingIntent
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.widget.FrameLayout
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ToggleButtonShapes
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.ToggleButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import com.geol.pixelcaps.R
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.geol.pixelcaps.config.Ajustes
import com.geol.pixelcaps.config.Recursos
import com.geol.pixelcaps.estado.Actividad
import com.geol.pixelcaps.estado.Ejemplos
import com.geol.pixelcaps.estado.Musica
import com.geol.pixelcaps.isla.AnfitrionPrevia
import com.geol.pixelcaps.isla.Geometria
import com.geol.pixelcaps.isla.Presentador
import com.geol.pixelcaps.isla.contenido.Acciones

/** Qué estado muestra la vista previa (lo eligen los botones de íconos). */
class EstadoPrevia(private val ctx: android.content.Context) {
    var opcion by mutableStateOf(0)
    var actividad by mutableStateOf<Actividad?>(Ejemplos.musica(ctx))

    fun elegir(i: Int) {
        opcion = i
        actividad = OPCIONES[i].second(ctx)
    }

    companion object {
        /** Íconos de Tabler (de línea) y el ejemplo que muestra cada botón. */
        val OPCIONES: List<Pair<Int, (android.content.Context) -> Actividad?>> = listOf(
            R.drawable.tb_music to { c -> Ejemplos.musica(c) },
            R.drawable.tb_brand_telegram to { c -> Ejemplos.telegram(c) },
            R.drawable.tb_brand_whatsapp to { c -> Ejemplos.whatsapp(c) },
            R.drawable.tb_bell to { c -> Ejemplos.otras(c) },
            R.drawable.tb_phone to { c -> Ejemplos.llamada(c) },
        )
        val NOMBRES = listOf(R.string.estado_musica, R.string.estado_telegram, R.string.estado_whatsapp, R.string.estado_otras, R.string.estado_llamadas)
    }
}

/**
 * Vista previa compacta: tarjeta de 28 dp de radio y ~90 dp de alto con la isla de verdad
 * (Views nativas, mismas animaciones) reducida en miniatura.
 */
@Composable
fun VistaPreviaCompacta(ajustes: Ajustes, estado: EstadoPrevia) {
    val ctx = LocalContext.current
    val c = LocalColores.current
    var presentador by remember { mutableStateOf<Presentador?>(null) }
    var anteriores by remember { mutableStateOf<Ajustes?>(null) }

    Box(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(96.dp)
            .clip(RoundedCornerShape(28.dp)).background(c.tarjeta),
    ) {
        AndroidView(
            factory = { cx ->
                val ancho = cx.resources.displayMetrics.widthPixels
                val a = AnfitrionPrevia(cx, Geometria.medir(cx, ajustes))
                val acc = object : Acciones {
                    override fun enviar(pi: PendingIntent?) = false
                    override fun abrirApp(paquete: String) = Unit
                    override fun pausarOReanudar(m: Musica) { estado.actividad = Ejemplos.musica(cx, !m.sonando) }
                    override fun siguiente(m: Musica) = Unit
                    override fun anterior(m: Musica) = Unit
                    override fun abrirMensaje() { presentador?.abrirMensaje() }
                    override fun responder(m: com.geol.pixelcaps.estado.Mensaje) = Unit
                    override fun marcarLeido(m: com.geol.pixelcaps.estado.Mensaje) = Unit
                    override fun abrirMusica(m: Musica) = Unit
                    override fun expandirMusica() { presentador?.expandirMusica() }
                    override fun cerrarTemporal() = Unit
                    override fun vibrar(largo: Boolean) {
                        a.performHapticFeedback(if (largo) HapticFeedbackConstants.LONG_PRESS else HapticFeedbackConstants.CONTEXT_CLICK)
                    }
                }
                presentador = Presentador(cx, a, acc)
                a.vista.setOnTouchListener { v, e ->
                    if (e.action == MotionEvent.ACTION_UP) {
                        v.performClick()
                        val izq = a.vista.centroX - a.vista.ancho / 2f
                        a.vista.alTocar?.invoke(e.x - izq, e.y - a.geo.arriba)
                    }
                    true
                }
                // La isla mide el ancho de la pantalla; se reduce para que quepa en la tarjeta.
                FrameLayout(cx).apply {
                    clipChildren = true
                    addView(a, FrameLayout.LayoutParams(ancho, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL))
                    addOnLayoutChangeListener { contenedor, _, _, _, _, _, _, _, _ ->
                        val s = (contenedor.height * 0.92f) / a.height.coerceAtLeast(1)
                        a.pivotX = a.width / 2f; a.pivotY = 0f
                        a.scaleX = s; a.scaleY = s
                        a.translationY = contenedor.height * 0.06f
                    }
                }
            },
            modifier = Modifier.fillMaxWidth().height(96.dp),
        )
    }

    // Configuración nueva → recursos preparados una vez → la previa se actualiza en vivo.
    LaunchedEffect(ajustes, presentador) {
        val p = presentador ?: return@LaunchedEffect
        val antes = anteriores
        val geo = if (antes == null || ajustes.cambiaGeometria(antes)) Geometria.medir(ctx, ajustes) else null
        anteriores = ajustes
        p.aplicar(Recursos(ctx, ajustes), geo)
    }
    LaunchedEffect(estado.actividad, presentador) {
        val p = presentador ?: return@LaunchedEffect
        if (estado.actividad is Musica) p.expandir()
        p.mostrar(estado.actividad)
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private val FORMA_BOTON_PREVIA = RoundedCornerShape(16.dp).let { ToggleButtonShapes(it, RoundedCornerShape(12.dp), it) }

/** Grupo de botones conectados (solo íconos), todos iguales: el activo solo va relleno. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun BotonesPrevia(estado: EstadoPrevia) {
    val vista = LocalView.current
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
    ) {
        EstadoPrevia.OPCIONES.forEachIndexed { i, (icono, _) ->
            ToggleButton(
                checked = estado.opcion == i,
                onCheckedChange = { vista.tic(); estado.elegir(i) },
                modifier = Modifier.weight(1f).height(48.dp),
                // Todas con la misma forma (como en el bosquejo): la elegida solo cambia de color.
                shapes = FORMA_BOTON_PREVIA,
            ) { Icon(painterResource(icono), contentDescription = androidx.compose.ui.res.stringResource(EstadoPrevia.NOMBRES[i]), modifier = Modifier.size(22.dp)) }
        }
    }
}
