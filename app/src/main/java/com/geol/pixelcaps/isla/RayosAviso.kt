package com.geol.pixelcaps.isla

import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

/**
 * Relámpagos de nube a nube: [RAYOS] rayos cruzan la isla de pared a pared, cada uno en sentido
 * contrario al anterior (parece que rebota). Cada rayo crece de un lado al otro con sus ramas,
 * parpadea como una descarga real e ilumina unas "nubes" del color de la app; fuera del destello
 * la isla queda negra. Un toque suave al empezar cada destello.
 *
 * Los puntos de cada rayo se generan una vez, al empezar ese rayo, en arreglos reservados de antemano;
 * en cada cuadro solo se recorren (sin crear objetos). El parpadeo se mide en tiempo, no en
 * cuadros, así que se ve igual a 60 o a 120 Hz.
 */
internal class RayosAviso(private val d: Float, private val vibra: VibraAviso) {
    // ---- Puntos de todos los trazos del rayo actual (principal y ramas) ----
    private val px = FloatArray(MAX_PUNTOS)
    private val py = FloatArray(MAX_PUNTOS)
    private var nPuntos = 0
    /** Cada trazo: primer punto, cantidad, grosor (dp) y en qué parte del crecimiento nace (0..1). */
    private val inicioTrazo = IntArray(MAX_TRAZOS)
    private val largoTrazo = IntArray(MAX_TRAZOS)
    private val grosor = FloatArray(MAX_TRAZOS)
    private val nace = FloatArray(MAX_TRAZOS)
    private var nTrazos = 0

    // ---- Horario: cuándo empieza cada rayo (s) ----
    private val empieza = FloatArray(RAYOS)
    private var rayoHecho = -1
    private var direccion = 1
    private var k = 1f

    private val camino = Path()
    private val halo = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
    }
    private val nucleo = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
    }
    private val nube = Paint(Paint.ANTI_ALIAS_FLAG)
    private val velo = Paint()
    private var gradNube: RadialGradient? = null
    private val matriz = Matrix()
    private val nubeX = FloatArray(NUBES)
    private val nubeY = FloatArray(NUBES)
    private val nubeR = FloatArray(NUBES)
    private val rectNubes = RectF()

    private var color = 0
    private var colorNucleo = 0

    /** Fin del destello del último rayo: ahí empieza a encenderse el borde. */
    val finRayos get() = empieza[RAYOS - 1] + CRECE * k + PARPADEO.size * CUADRO

    fun reiniciar(color: Int, k: Float) {
        this.k = k
        if (this.color != color || gradNube == null) {
            this.color = color
            // Núcleo: el color de la app mezclado al 70 % hacia el blanco.
            val r = color shr 16 and 255; val g = color shr 8 and 255; val b = color and 255
            colorNucleo = (0xFF shl 24) or ((r + (255 - r) * 0.7f).toInt() shl 16) or
                ((g + (255 - g) * 0.7f).toInt() shl 8) or (b + (255 - b) * 0.7f).toInt()
            gradNube = RadialGradient(0f, 0f, 1f, color or (0xFF shl 24), color and 0xFFFFFF, Shader.TileMode.CLAMP)
            nube.shader = gradNube
        }
        // Primer rayo casi al momento; luego crecer + destello + pausa de 350 a 550 ms.
        var t = PRIMERO * k
        for (i in 0 until RAYOS) {
            empieza[i] = t
            t += CRECE * k + PARPADEO.size * CUADRO + (PAUSA_MIN + Random.nextFloat() * (PAUSA_MAX - PAUSA_MIN)) * k
        }
        rayoHecho = -1
        direccion = if (Random.nextBoolean()) 1 else -1
        rectNubes.setEmpty()
        nTrazos = 0
    }

    fun dibujar(c: Canvas, t: Float, rect: RectF) {
        if (rect != rectNubes) {
            // Nubes fijas repartidas por la isla (se mueven solo si cambia su tamaño).
            rectNubes.set(rect)
            val esc = rect.height() / 56f
            for (i in 0 until NUBES) {
                nubeX[i] = rect.left + Random.nextFloat() * rect.width()
                nubeY[i] = rect.top + Random.nextFloat() * rect.height()
                nubeR[i] = (18f + Random.nextFloat() * 26f) * esc * 1.6f
            }
        }
        // ¿Qué rayo toca? Al empezar uno nuevo se generan sus puntos.
        var i = RAYOS - 1
        while (i >= 0 && t < empieza[i]) i--
        if (i < 0) return
        if (i != rayoHecho) { rayoHecho = i; generar(rect); direccion = -direccion }
        val tt = t - empieza[i]
        val crece = CRECE * k
        val intensidad: Float
        val avance: Float
        if (tt < crece) {
            avance = tt / crece; intensidad = 0.8f
        } else {
            val cuadro = ((tt - crece) / CUADRO).toInt()
            if (cuadro >= PARPADEO.size) return // apagado, en la pausa
            if (cuadro == 0 && !vibrado) { vibrado = true; vibra.toque() }
            avance = 1f; intensidad = PARPADEO[cuadro]
            // Nubes iluminadas y un velo general, solo durante el destello.
            for (n in 0 until NUBES) {
                matriz.setScale(nubeR[n], nubeR[n]); matriz.postTranslate(nubeX[n], nubeY[n])
                gradNube?.setLocalMatrix(matriz)
                nube.alpha = (255 * intensidad * 0.35f).toInt()
                c.drawCircle(nubeX[n], nubeY[n], nubeR[n], nube)
            }
            velo.color = color; velo.alpha = (255 * intensidad * 0.12f).toInt()
            c.drawRect(rect, velo)
        }
        for (s in 0 until nTrazos) {
            val local = (avance - nace[s]) / (1f - nace[s] + 0.001f)
            if (local <= 0f) continue
            val n = (largoTrazo[s] * (local * 1.4f).coerceAtMost(1f)).toInt().coerceAtLeast(2).coerceAtMost(largoTrazo[s])
            trazo(c, inicioTrazo[s], n, grosor[s] * d, intensidad)
        }
    }

    private var vibrado = false

    /** Halo 4× el grosor al 30 % de la intensidad y, encima, el núcleo casi blanco. */
    private fun trazo(c: Canvas, desde: Int, n: Int, w: Float, a: Float) {
        camino.rewind()
        camino.moveTo(px[desde], py[desde])
        for (j in 1 until n) camino.lineTo(px[desde + j], py[desde + j])
        halo.color = color; halo.alpha = (255 * a * 0.3f).toInt(); halo.strokeWidth = w * 4f
        c.drawPath(camino, halo)
        nucleo.color = colorNucleo; nucleo.alpha = (255 * a).toInt(); nucleo.strokeWidth = w
        c.drawPath(camino, nucleo)
    }

    // ---------------- Generación (una vez por rayo) ----------------

    private var anchoPx = 1f
    private var minY = 0f
    private var maxY = 0f

    private fun generar(rect: RectF) {
        vibrado = false
        nPuntos = 0; nTrazos = 0
        val margen = BORDE * d
        val alto = rect.height()
        minY = rect.top + 4f * d; maxY = rect.bottom - 4f * d
        val y0 = rect.top + alto * 0.22f + Random.nextFloat() * alto * 0.56f
        val y1 = rect.top + alto * 0.22f + Random.nextFloat() * alto * 0.56f
        val xa = if (direccion > 0) rect.left + margen else rect.right - margen
        val xb = if (direccion > 0) rect.right - margen else rect.left + margen
        // Trazo principal.
        val ini = nPuntos
        agregar(xa, y0)
        dividir(xa, y0, xb, y1, alto * 0.54f)
        cerrarTrazo(ini, PRINCIPAL, 0f)
        val principal = nTrazos - 1
        // Ramas hacia adelante (±50° de la dirección), con sub-ramas.
        // La guía mide una isla de 300 de ancho: las ramas se escalan al ancho real (en dp).
        val escala = rect.width() / (300f * d)
        anchoPx = rect.width()
        val base = if (direccion > 0) 0f else Math.PI.toFloat()
        repeat(RAMAS) {
            val largo = largoTrazo[principal]
            if (largo < 8) return@repeat
            val j = 3 + Random.nextInt(largo - 6)
            val ang = base + (Random.nextFloat() - 0.5f) * 1.8f
            rama(inicioTrazo[principal] + j, ang, (22f + Random.nextFloat() * 40f) * escala, 1, j.toFloat() / largo, escala)
        }
    }

    private fun rama(origen: Int, ang: Float, largo: Float, nivel: Int, nace0: Float, escala: Float) {
        if (nTrazos >= MAX_TRAZOS || nPuntos >= MAX_PUNTOS - 64) return
        val ox = px[origen]; val oy = py[origen]
        val ex = ox + cos(ang) * largo * d
        val ey = (oy + sin(ang) * largo * d).coerceIn(minY, maxY)
        val ini = nPuntos
        agregar(ox, oy)
        dividir(ox, oy, ex, ey, largo * d * 0.35f)
        cerrarTrazo(ini, RAMA / nivel, nace0)
        val yo = nTrazos - 1
        if (nivel >= NIVELES) return
        repeat(2) {
            if (Random.nextFloat() >= PROB_SUBRAMA) return@repeat
            val n = largoTrazo[yo]
            if (n < 3) return@repeat
            val j = 1 + Random.nextInt(n - 2)
            val sub = (nace0 + j.toFloat() / n * (largo * d / anchoPx)).coerceAtMost(0.95f)
            rama(inicioTrazo[yo] + j, ang + (Random.nextFloat() - 0.5f) * 1.6f, largo * (0.35f + Random.nextFloat() * 0.3f), nivel + 1, sub, escala)
        }
    }

    /** Desplazamiento de punto medio: más quebrado en vertical que en horizontal. */
    private fun dividir(ax: Float, ay: Float, bx: Float, by: Float, desvio: Float) {
        if (hypot(bx - ax, by - ay) < 3f * d || nPuntos >= MAX_PUNTOS - 1) { agregar(bx, by); return }
        val mx = (ax + bx) / 2f + (Random.nextFloat() - 0.5f) * desvio * 0.4f
        val my = ((ay + by) / 2f + (Random.nextFloat() - 0.5f) * desvio).coerceIn(minY, maxY)
        dividir(ax, ay, mx, my, desvio / 1.9f)
        dividir(mx, my, bx, by, desvio / 1.9f)
    }

    private fun agregar(x: Float, y: Float) {
        if (nPuntos >= MAX_PUNTOS) return
        px[nPuntos] = x; py[nPuntos] = y; nPuntos++
    }

    private fun cerrarTrazo(ini: Int, g: Float, n0: Float) {
        if (nTrazos >= MAX_TRAZOS) return
        inicioTrazo[nTrazos] = ini; largoTrazo[nTrazos] = nPuntos - ini; grosor[nTrazos] = g; nace[nTrazos] = n0
        nTrazos++
    }

    private companion object {
        const val RAYOS = 3
        const val NUBES = 7
        const val RAMAS = 5
        const val NIVELES = 3
        const val PROB_SUBRAMA = 0.6f
        /** Grosor (dp) del trazo principal y de las ramas (÷ nivel). */
        const val PRINCIPAL = 1.6f
        const val RAMA = 0.75f
        /** Distancia (dp) del borde donde nace y termina cada rayo. */
        const val BORDE = 14f
        /** Tiempos (s): primer rayo, crecimiento y pausa entre rayos (× k según la velocidad). */
        const val PRIMERO = 0.1f
        const val CRECE = 0.15f
        const val PAUSA_MIN = 0.35f
        const val PAUSA_MAX = 0.55f
        /** Un "cuadro" de la secuencia de parpadeo (pensada a 60 fps). */
        const val CUADRO = 1f / 60f
        val PARPADEO = floatArrayOf(1f, .25f, 1f, .15f, .85f, .6f, .3f, .7f, .35f, .2f, .12f, .06f)
        const val MAX_PUNTOS = 4096
        const val MAX_TRAZOS = 64
    }
}
