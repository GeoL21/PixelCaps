package com.geol.pixelcaps.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.geol.pixelcaps.R
import com.geol.pixelcaps.config.Ajustes
import com.geol.pixelcaps.config.EstiloIsla

/** ¿El sistema permite el desenfoque entre ventanas ahora? (se actualiza solo). */
@Composable
fun desenfoqueDisponible(): Boolean {
    val ctx = LocalContext.current
    val wm = remember { ctx.getSystemService(android.view.WindowManager::class.java) }
    var si by remember { mutableStateOf(wm.isCrossWindowBlurEnabled) }
    DisposableEffect(wm) {
        val oyente = java.util.function.Consumer<Boolean> { si = it }
        wm.addCrossWindowBlurEnabledListener(ctx.mainExecutor, oyente)
        onDispose { wm.removeCrossWindowBlurEnabledListener(oyente) }
    }
    return si
}

@Composable
fun PantallaEstilo(a: Ajustes, cambiar: Cambiar) {
    val res = androidx.compose.ui.platform.LocalResources.current
    val c = LocalColores.current
    val disponible = desenfoqueDisponible()
    Encabezado(res.getString(R.string.estilo_previa))
    PreviaVidrio(a, disponible)
    Encabezado(res.getString(R.string.estilo_titulo))
    Grupo {
        for (e in EstiloIsla.entries) {
            Fila(
                res.getString(e.nombre), res.getString(e.detalle),
                alPulsar = { cambiar { it.copy(estiloIsla = e) } },
                derecha = { RadioButton(selected = a.estiloIsla == e, onClick = { cambiar { it.copy(estiloIsla = e) } }) },
            )
        }
    }
    if (!disponible) {
        Text(
            res.getString(R.string.estilo_sin_desenfoque),
            color = c.aviso, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
        )
    }
    Encabezado(res.getString(R.string.estilo_vidrio))
    Grupo {
        Deslizador(res.getString(R.string.estilo_desenfoque), a.desenfoque.toFloat(), 0f..50f, 1f, { "${it.toInt()}" }) { v ->
            cambiar { it.copy(desenfoque = v.toInt()) }
        }
        Deslizador(res.getString(R.string.estilo_oscuridad), a.oscuridad.toFloat(), 0f..95f, 1f, { "${it.toInt()} %" }) { v ->
            cambiar { it.copy(oscuridad = v.toInt()) }
        }
        FilaInterruptor(
            res.getString(R.string.estilo_tenir),
            res.getString(if (a.tenirTema) R.string.estilo_tenir_det else R.string.estilo_tenir_no),
            a.tenirTema,
        ) { si -> cambiar { it.copy(tenirTema = si) } }
    }
}

/** Fondo de colores de la vista previa (lo que la isla difumina). */
@Composable
private fun FondoColores(modifier: Modifier) {
    Canvas(modifier) {
        drawRect(Brush.verticalGradient(listOf(Color(0xFF2A1F5C), Color(0xFF1B2A4A))))
        drawCircle(Color(0xFFFF8A65), size.width * 0.32f, Offset(size.width * 0.12f, size.height * 0.18f))
        drawCircle(Color(0xFF7E57C2), size.width * 0.28f, Offset(size.width * 0.86f, size.height * 0.32f))
        drawCircle(Color(0xFF26C6DA), size.width * 0.24f, Offset(size.width * 0.42f, size.height * 0.78f))
        drawCircle(Color(0xFFFBBC04), size.width * 0.09f, Offset(size.width * 0.66f, size.height * 0.14f))
        // Renglones blancos, como texto de una app: se ve cuánto difumina.
        for (i in 0 until 7) {
            val y = size.height * (0.30f + i * 0.085f)
            val largo = size.width * (0.45f + (i % 3) * 0.14f)
            drawRoundRect(Color.White.copy(alpha = 0.85f), Offset(size.width * 0.07f, y), Size(largo, 7.dp.toPx()), CornerRadius(4.dp.toPx()))
        }
    }
}

/**
 * Vista previa en vivo: una compacta y una expandida (música) sobre un fondo de colores, con el
 * mismo estilo, desenfoque, oscuridad y tinte que tendrá la isla. Sin desenfoque del sistema,
 * muestra el fondo de respaldo.
 */
@Composable
private fun PreviaVidrio(a: Ajustes, disponible: Boolean) {
    val tono = if (a.tenirTema) colorResource(android.R.color.system_accent1_900) else Color(0xFF101014)
    val capa = tono.copy(alpha = a.oscuridad / 100f)
    val respaldo = if (a.oscuridad > 60) Color.Black else tono.copy(alpha = 0.85f)
    BoxWithConstraints(Modifier.fillMaxWidth().height(250.dp).clip(RoundedCornerShape(28.dp))) {
        val ancho = maxWidth; val alto = maxHeight
        FondoColores(Modifier.fillMaxSize())
        val vidrioCompacta = a.estiloIsla == EstiloIsla.TODO
        val vidrioExpandida = a.estiloIsla != EstiloIsla.AMOLED
        // Compacta (arriba, centrada) y expandida debajo.
        IslaPrevia(
            (ancho - 120.dp) / 2, 12.dp, 120.dp, 34.dp, CircleShape, ancho, alto,
            if (vidrioCompacta) (if (disponible) a.desenfoque else 0) else -1, if (disponible) capa else respaldo, false, disponible,
        ) {}
        IslaPrevia(
            12.dp, 62.dp, ancho - 24.dp, 128.dp, RoundedCornerShape(40.dp), ancho, alto,
            if (vidrioExpandida) (if (disponible) a.desenfoque else 0) else -1, if (disponible) capa else respaldo,
            a.estiloIsla == EstiloIsla.DEGRADADO, disponible,
        ) { ContenidoMusica() }
    }
}

/**
 * Una isla de la vista previa en ([x], [y]) de [w]×[h]. [desenfoque] < 0 = negro AMOLED; si no,
 * difumina el fondo de colores con ese radio y pone la capa [capa] (o el degradado) encima.
 */
@Composable
private fun IslaPrevia(
    x: Dp, y: Dp, w: Dp, h: Dp, forma: Shape, anchoFondo: Dp, altoFondo: Dp,
    desenfoque: Int, capa: Color, degradado: Boolean, bordeBlanco: Boolean,
    contenido: @Composable () -> Unit,
) {
    val ochenta = with(androidx.compose.ui.platform.LocalDensity.current) { 80.dp.toPx() }
    Box(Modifier.offset(x, y).size(w, h).clip(forma)) {
        if (desenfoque < 0) {
            Box(Modifier.fillMaxSize().background(Color.Black))
        } else {
            // El mismo fondo, en su lugar, difuminado y recortado por la isla.
            FondoColores(
                Modifier.requiredSize(anchoFondo, altoFondo).offset((anchoFondo - w) / 2 - x, (altoFondo - h) / 2 - y)
                    .then(if (desenfoque > 0) Modifier.blur(desenfoque.dp) else Modifier),
            )
            val relleno = if (degradado) {
                Brush.verticalGradient(0f to Color.Black, (34f / 80f) to Color.Black, 1f to capa, startY = 0f, endY = ochenta)
            } else Brush.linearGradient(listOf(capa, capa))
            Box(Modifier.fillMaxSize().background(relleno))
        }
        contenido()
    }
}

@Composable
private fun ContenidoMusica() {
    val res = androidx.compose.ui.platform.LocalResources.current
    val lila = Color(0xFFA8C7FA)
    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(48.dp).clip(RoundedCornerShape(14.dp)).background(Color(0xFF3B5D45)))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(res.getString(R.string.estilo_previa_cancion), color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(res.getString(R.string.estilo_previa_artista), color = lila, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                BotonPrevia(R.drawable.tb_player_skip_back, Color.White.copy(alpha = 0.15f), Color.White)
                BotonPrevia(R.drawable.tb_player_pause, lila, Color(0xFF0B1D3A))
                BotonPrevia(R.drawable.tb_player_skip_forward, Color.White.copy(alpha = 0.15f), Color.White)
            }
        }
        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("1:12", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Box(Modifier.weight(1f).padding(horizontal = 10.dp).height(4.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.2f))) {
                Box(Modifier.fillMaxWidth(0.4f).height(4.dp).background(lila))
            }
            Text("3:23", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun BotonPrevia(icono: Int, fondo: Color, tinta: Color) {
    Box(Modifier.size(40.dp).clip(CircleShape).background(fondo), contentAlignment = Alignment.Center) {
        Icon(painterResource(icono), null, tint = tinta, modifier = Modifier.size(20.dp))
    }
}
