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
            R.drawable.tb_hourglass to { c -> Ejemplos.tiempo() },
            R.drawable.tb_bolt to { c -> Ejemplos.carga() },
            R.drawable.tb_phone to { c -> Ejemplos.llamada(c) },
        )
        val NOMBRES = listOf(R.string.estado_musica, R.string.estado_temporizador, R.string.estado_carga, R.string.estado_llamadas)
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
                        val z = a.vista.zonaDeToque()
                        a.vista.alTocar?.invoke(e.x - z.left, e.y - z.top)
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
/** Unión interna de las pestañas conectadas (dp). */
private val UNION_PESTANA = 6.dp
private val REDONDA = androidx.compose.foundation.shape.CornerSize(50)

/**
 * Pestaña de un grupo conectado: esquinas de afuera redondas y uniones internas de 6 dp; la
 * elegida (y la que se presiona) se vuelve píldora completa. ToggleButton anima el cambio de
 * forma con el resorte del esquema de movimiento expresivo.
 */
private fun formasPestana(i: Int, total: Int): ToggleButtonShapes {
    val u = androidx.compose.foundation.shape.CornerSize(UNION_PESTANA)
    val izq = if (i == 0) REDONDA else u
    val der = if (i == total - 1) REDONDA else u
    val normal = androidx.compose.foundation.shape.RoundedCornerShape(izq, der, der, izq)
    val pildora = androidx.compose.foundation.shape.RoundedCornerShape(REDONDA, REDONDA, REDONDA, REDONDA)
    return ToggleButtonShapes(normal, pildora, pildora)
}

/** Grupo de botones conectados (solo íconos): el activo se separa como píldora completa. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun BotonesPrevia(estado: EstadoPrevia) {
    val vista = LocalView.current
    val total = EstadoPrevia.OPCIONES.size
    val resorte = androidx.compose.material3.MaterialTheme.motionScheme.fastSpatialSpec<androidx.compose.ui.unit.Dp>()
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        EstadoPrevia.OPCIONES.forEachIndexed { i, (icono, _) ->
            // La elegida se separa de sus vecinas (con resorte).
            val aparte by androidx.compose.animation.core.animateDpAsState(if (estado.opcion == i) 4.dp else 0.dp, resorte, label = "aparte")
            ToggleButton(
                checked = estado.opcion == i,
                onCheckedChange = { vista.tic(); estado.elegir(i) },
                // El resorte rebota y pasa un instante por debajo de 0: un margen negativo cierra la app.
                modifier = Modifier.weight(1f).padding(horizontal = aparte.coerceAtLeast(0.dp)).height(48.dp),
                shapes = formasPestana(i, total),
            ) { Icon(painterResource(icono), contentDescription = androidx.compose.ui.res.stringResource(EstadoPrevia.NOMBRES[i]), modifier = Modifier.size(22.dp)) }
        }
    }
}
