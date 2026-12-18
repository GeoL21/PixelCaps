package com.geol.pixelcaps.isla.contenido

import com.geol.pixelcaps.isla.rect
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import com.geol.pixelcaps.R
import com.geol.pixelcaps.config.Recursos
import com.geol.pixelcaps.estado.Avisos
import com.geol.pixelcaps.estado.Grabacion
import com.geol.pixelcaps.estado.Llamada
import com.geol.pixelcaps.estado.Musica
import com.geol.pixelcaps.estado.Navegacion
import com.geol.pixelcaps.estado.Tiempo
import com.geol.pixelcaps.isla.Disposicion
import com.geol.pixelcaps.isla.Forma
import com.geol.pixelcaps.isla.Geometria
import kotlin.math.abs
import kotlin.math.sin

/**
 * Barras "vivas" decorativas: ecualizador de la música y ondas de audio de llamadas y micrófono.
 * No siguen el audio real (eso pediría el permiso de micrófono): se mueven solo mientras suena
 * y la isla se ve, a ~30 cuadros por segundo para gastar poca batería.
 */
class BarrasVivas(ctx: Context, private val n: Int, private val simetricas: Boolean) : View(ctx) {
    private val pintura = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Avisos.VERDE }
    private val r = RectF()
    private val inicio = SystemClock.uptimeMillis()

    /** Suena (las barras se mueven) o no (quedan bajas y quietas). */
    var activo = false
        set(v) { field = v; seguir() }
    var enPantalla = false
        set(v) { field = v; seguir() }
    var color: Int
        get() = pintura.color
        set(v) { pintura.color = v; invalidate() }

    private val cuadro = Runnable { invalidate(); seguir() }

    init {
        // Solo pide 30 Hz: estas barras son lo único que se redibuja mientras la isla está quieta.
        if (Build.VERSION.SDK_INT >= 35) setRequestedFrameRate(30f)
    }

    private fun seguir() {
        removeCallbacks(cuadro)
        if (activo && enPantalla) postDelayed(cuadro, 33)
        else invalidate()
    }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        if (w <= 0f) return
        val ancho = w / (n * 2f - 1f)
        val t = (SystemClock.uptimeMillis() - inicio) / 1000f
        for (i in 0 until n) {
            val nivel = if (!activo) 0.22f else {
                // Suma de dos senos con frecuencias distintas por barra: parece audio, sin azar.
                val a = abs(sin(t * (5.1f + i * 1.7f) + i * 1.3f))
                val b = abs(sin(t * (2.3f + i * 0.9f) + i * 2.1f))
                val base = if (simetricas) 1f - abs(i - (n - 1) / 2f) / n else 1f
                (0.25f + 0.75f * (0.6f * a + 0.4f * b) * base).coerceIn(0.18f, 1f)
            }
            val alto = h * nivel
            val x = i * ancho * 2f
            val top = if (simetricas) (h - alto) / 2f else h - alto
            r.set(x, top, x + ancho, top + alto)
            c.drawRoundRect(r, ancho / 2f, ancho / 2f, pintura)
        }
    }

    override fun onDetachedFromWindow() { removeCallbacks(cuadro); super.onDetachedFromWindow() }
}

/**
 * Base de las actividades en forma B (alargada): una zona a la izquierda de la cámara y otra a
 * la derecha, centradas en el alto de la pastilla.
 */
abstract class PildoraB(protected val ctx: Context, protected val geo: Geometria, factor: Float) : Contenido() {
    protected val izquierda = fila(ctx)
    protected val derecha = fila(ctx).apply { gravity = Gravity.CENTER_VERTICAL or Gravity.END }
    protected val borde = (geo.altoPildora * 0.3f).toInt()
    /** Crece lo justo para que el texto se lea entero (sin pasar del 100 %). */
    private val elastica = AnchoElastico(geo, factor, false, izquierda, derecha, borde)
    override val forma = Forma(elastica.maximo, elastica.alto)
    override fun disposicion(g: Geometria): Disposicion = elastica.actual
    override fun registro(g: Geometria) = g.rect(g.centrada(forma))

    /** Los íconos escalan con el grosor de la isla, con un mínimo de 12 dp. */
    protected val lado = maxOf(geo.altoPildora * 0.56f, ctx.dp(12f).toFloat()).toInt()
    override val vista: View = FrameLayout(ctx).apply {
        addView(izquierda, elastica.parametros(izq = true))
        addView(derecha, elastica.parametros(izq = false))
    }

    protected fun icono(res: Int, color: Int) = ImageView(ctx).apply {
        setImageResource(res)
        imageTintList = ColorStateList.valueOf(color)
        layoutParams = LinearLayout.LayoutParams(lado, lado)
    }

    protected fun reloj(color: Int) = TextoTiempo(ctx, 15f, color, alFinal = true)

    /** Ancho justo para el contenido y, si no cabe ni al 100 %, achica u oculta el texto. Tras mostrar o cambiar ajustes. */
    protected fun encajar() {
        elastica.ajustar((recursos?.ajustes?.tamPrincipal ?: 16f) - 1f)
    }
}

// ---------------- Música ----------------

/** Música compacta: carátula a la izquierda y ecualizador con el color de la carátula a la derecha. */
class PildoraMusica(ctx: Context, geo: Geometria, private val acc: Acciones) : PildoraB(ctx, geo, 2.4f) {
    private val arte = imagenRedondeada(ctx, lado, ctx.dp(7f).toFloat())
    private val eq = BarrasVivas(ctx, 4, simetricas = false)
    private var musica: Musica? = null
    private val cambioArte = CambioCaratula(
        arte,
        ponerNota = {
            arte.setImageResource(R.drawable.tb_music)
            val p = ctx.dp(5f); arte.setPadding(p, p, p, p)
            arte.imageTintList = ColorStateList.valueOf(recursos?.sobreTonal ?: Avisos.BLANCO)
        },
        ponerImagen = { b -> arte.setImageBitmap(b); arte.imageTintList = null; arte.setPadding(0, 0, 0, 0) },
    )

    init {
        izquierda.addView(arte)
        derecha.addView(eq, LinearLayout.LayoutParams((lado * 0.95f).toInt(), (lado * 0.72f).toInt()))
    }

    fun mostrar(m: Musica) {
        val antes = musica
        // Carátula nueva (o llegó más tarde): sin parpadeo, solo se desvanece la imagen.
        if (antes?.clave != m.clave || antes.arteVersion != m.arteVersion) cambioArte.cambiar(m.arte, inicial = antes == null)
        musica = m
        eq.color = if (m.colorArte != 0) m.colorArte else (recursos?.colores?.acento ?: Avisos.VERDE)
        eq.activo = m.sonando
        // En pausa la carátula pierde opacidad (catálogo [02:54]).
        arte.animate().alpha(if (m.sonando) 1f else 0.45f).setDuration(com.geol.pixelcaps.movimiento.Movimiento.FUNDIDO_MS).setInterpolator(com.geol.pixelcaps.movimiento.Movimiento.easeOut).start()
    }

    override fun visible(si: Boolean) { eq.enPantalla = si }

    /** Toque o mantener pulsado: tarjeta grande con controles (en la tarjeta, la carátula abre la app). */
    override fun tocar(x: Float, y: Float) { acc.vibrar(false); acc.expandirMusica() }
    override fun mantener() { acc.vibrar(true); acc.expandirMusica() }
}

// ---------------- Llamadas ----------------

/**
 * Llamada compacta.
 *  - Entrante: foto (o teléfono) a la izquierda; botones rojo (colgar) y verde (contestar) a la derecha.
 *  - En curso: teléfono y cronómetro verdes a la izquierda; ondas verdes a la derecha.
 */
class PildoraLlamada(ctx: Context, geo: Geometria, private val acc: Acciones, private val entrante: Boolean) :
    PildoraB(ctx, geo, if (entrante && geo.horizontal) 4.2f else if (entrante) 2.6f else 2.4f) {

    private val foto = imagenRedondeada(ctx, lado, lado / 2f)
    private val telefono = icono(R.drawable.tb_phone, Avisos.VERDE)
    private val tiempo = reloj(Avisos.VERDE)
    private val ondas = BarrasVivas(ctx, 5, simetricas = true)
    private val botonLado = (geo.altoPildora * 0.74f).toInt()
    private val colgar = iconoCirculo(ctx, R.drawable.tb_phone_off, botonLado, Avisos.ROJO, Avisos.BLANCO, 0.24f)
    private val contestar = iconoCirculo(ctx, R.drawable.tb_phone, botonLado, Avisos.VERDE, Avisos.BLANCO, 0.24f)
    private var llamada: Llamada? = null
    /** En horizontal no hay cámara en medio: cabe el nombre al lado de la foto. */
    private val nombre = texto(ctx, 15f, Avisos.BLANCO, grueso = true)

    init {
        if (entrante) {
            izquierda.addView(foto)
            if (geo.horizontal) izquierda.addView(nombre, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = ctx.dp(10f) })
            derecha.addView(colgar)
            derecha.addView(contestar, LinearLayout.LayoutParams(botonLado, botonLado).apply { marginStart = ctx.dp(8f) })
        } else {
            izquierda.addView(telefono)
            izquierda.addView(tiempo, LinearLayout.LayoutParams(-2, -2).apply { marginStart = ctx.dp(6f) })
            derecha.addView(ondas, LinearLayout.LayoutParams((lado * 1.3f).toInt(), (lado * 0.8f).toInt()))
        }
    }

    fun mostrar(l: Llamada) {
        llamada = l
        if (entrante) {
            nombre.text = l.nombre
            val d = l.foto?.let { runCatching { it.loadDrawable(ctx) }.getOrNull() }
            if (d != null) { foto.setImageDrawable(d); foto.imageTintList = null; foto.setPadding(0, 0, 0, 0) }
            else {
                foto.setImageResource(R.drawable.tb_phone)
                foto.imageTintList = ColorStateList.valueOf(Avisos.VERDE)
                val p = ctx.dp(6f); foto.setPadding(p, p, p, p)
            }
            colgar.visibility = if (l.colgar != null) View.VISIBLE else View.GONE
            contestar.visibility = if (l.aceptar != null) View.VISIBLE else View.GONE
        } else {
            if (l.inicio > 0L) tiempo.cronometro(l.inicio, regresiva = false) else tiempo.fijo("…")
            ondas.activo = l.inicio > 0L
        }
        encajar()
    }

    override fun aplicar(r: Recursos) {
        super.aplicar(r)
        tiempo.estilo(r.tipoPrincipal, r.ajustes.tamPrincipal - 1f, Avisos.VERDE)
        nombre.typeface = r.tipoPrincipal
        encajar()
        (foto.background as? GradientDrawable)?.setColor(r.tonal)
    }

    override fun tocar(x: Float, y: Float) {
        val l = llamada ?: return
        acc.vibrar(false)
        when {
            entrante && l.colgar != null && dentro(colgar, vista, x, y, ctx.dp(6f)) -> acc.enviar(l.colgar)
            entrante && l.aceptar != null && dentro(contestar, vista, x, y, ctx.dp(6f)) -> acc.enviar(l.aceptar)
            entrante -> acc.enviar(l.abrir)
            else -> acc.expandir(com.geol.pixelcaps.estado.TipoEstado.LLAMADA) // en curso: tarjeta con controles
        }
    }

    override fun mantener() {
        if (!entrante) { acc.vibrar(true); acc.expandir(com.geol.pixelcaps.estado.TipoEstado.LLAMADA) }
    }

    override fun visible(si: Boolean) { tiempo.activo = si; ondas.enPantalla = si }
}

/**
 * Tarjeta genérica (forma D) para una actividad en curso: ícono, título, cronómetro y un botón
 * redondo grande (colgar, detener). Tocar fuera del botón abre la app; deslizar hacia arriba la compacta.
 */
class TarjetaControl(
    private val ctx: Context,
    geo: Geometria,
    private val acc: Acciones,
    iconoRes: Int,
    private val color: Int,
    botonRes: Int,
    /** Después de pulsar el botón (por ejemplo, olvidar la grabación detenida). */
    private val despues: (() -> Unit)? = null,
) : Contenido() {
    private val disp = geo.tarjetaDe(geo.despejeCamara + ctx.dp(84f))
    override val forma = Forma(disp.ancho, disp.alto)
    override fun disposicion(g: Geometria): Disposicion = disp

    private val icono = iconoCirculo(ctx, iconoRes, ctx.dp(44f), 0x33FFFFFF, color, 0.24f)
    private val titulo = texto(ctx, 17f, Avisos.BLANCO, grueso = true)
    private val tiempo = TextoTiempo(ctx, 15f, color, alFinal = false)
    private val boton = iconoCirculo(ctx, botonRes, ctx.dp(54f), Avisos.ROJO, Avisos.BLANCO, 0.26f)
    private var accion: android.app.PendingIntent? = null
    private var abrir: android.app.PendingIntent? = null

    override val vista: View = fila(ctx).apply {
        setPadding(ctx.dp(20f), geo.despejeCamara.toInt(), ctx.dp(20f), ctx.dp(14f))
        addView(icono)
        addView(columna(ctx).apply {
            setPadding(ctx.dp(14f), 0, ctx.dp(8f), 0)
            addView(titulo)
            addView(tiempo, LinearLayout.LayoutParams(-2, -2).apply { topMargin = ctx.dp(4f) })
        }, pesoUno())
        addView(boton)
    }

    fun mostrar(texto: String, inicio: Long, accion: android.app.PendingIntent?, abrir: android.app.PendingIntent?) {
        titulo.text = texto
        if (inicio > 0L) tiempo.cronometro(inicio, regresiva = false) else tiempo.fijo("…")
        this.accion = accion; this.abrir = abrir
        boton.visibility = if (accion != null) View.VISIBLE else View.INVISIBLE
    }

    override fun aplicar(r: Recursos) {
        super.aplicar(r)
        titulo.typeface = r.tipoPrincipal
        tiempo.estilo(r.tipoSecundario, r.ajustes.tamSecundario, color)
    }

    override fun tocar(x: Float, y: Float) {
        acc.vibrar(false)
        if (com.geol.pixelcaps.BuildConfig.DEBUG) android.util.Log.d(
            "PixelCaps", "Tarjeta: toque ($x, $y) botón=${boton.left},${boton.top} ${boton.width}x${boton.height} en=${dentro(boton, vista, x, y, ctx.dp(8f))} acción=${accion != null}",
        )
        val a = accion
        if (a != null && dentro(boton, vista, x, y, ctx.dp(8f))) { if (acc.enviar(a)) despues?.invoke() } else acc.enviar(abrir)
    }

    override fun visible(si: Boolean) { tiempo.activo = si }
}

// ---------------- Temporizador, navegación, grabación, micrófono y cámara ----------------

/** Temporizador o cronómetro: reloj de arena y tiempo en naranja. */
class PildoraTiempo(ctx: Context, geo: Geometria, private val acc: Acciones) : PildoraB(ctx, geo, 2.4f) {
    private val reloj = reloj(Avisos.NARANJA)
    private var tiempo: Tiempo? = null

    init {
        izquierda.addView(icono(R.drawable.tb_hourglass, Avisos.NARANJA))
        derecha.addView(reloj, LinearLayout.LayoutParams(-2, -2))
    }

    fun mostrar(t: Tiempo) {
        tiempo = t
        if (t.corriendo) reloj.cronometro(t.base, t.regresiva) else reloj.fijo(t.textoFijo)
        encajar()
    }

    override fun aplicar(r: Recursos) { super.aplicar(r); reloj.estilo(r.tipoPrincipal, r.ajustes.tamPrincipal - 1f, Avisos.NARANJA); encajar() }
    override fun tocar(x: Float, y: Float) { tiempo?.let { acc.vibrar(false); acc.enviar(it.abrir) } }
    override fun mantener() { acc.vibrar(true); acc.abrirApp("com.google.android.deskclock") }
    override fun visible(si: Boolean) { reloj.activo = si }
}

/** Navegación: flecha del próximo giro a la izquierda y distancia a la derecha. */
class PildoraNavegacion(ctx: Context, geo: Geometria, private val acc: Acciones) : PildoraB(ctx, geo, 2.4f) {
    private val flecha = icono(R.drawable.tb_navigation, Avisos.AZUL)
    private val distancia = texto(ctx, 14f, Avisos.BLANCO, grueso = true).apply { gravity = Gravity.END }
    private var nav: Navegacion? = null

    init {
        izquierda.addView(flecha)
        derecha.addView(distancia, LinearLayout.LayoutParams(-2, -2))
    }

    fun mostrar(n: Navegacion) {
        nav = n
        val d = n.flecha?.let { runCatching { it.loadDrawable(ctx) }.getOrNull() }
        if (d != null) { flecha.setImageDrawable(d); flecha.imageTintList = ColorStateList.valueOf(Avisos.BLANCO) }
        else { flecha.setImageResource(R.drawable.tb_navigation); flecha.imageTintList = ColorStateList.valueOf(Avisos.AZUL) }
        distancia.text = n.distancia
        encajar()
    }

    override fun aplicar(r: Recursos) { super.aplicar(r); distancia.typeface = r.tipoPrincipal; distancia.textSize = r.ajustes.tamPrincipal - 1f; encajar() }
    override fun tocar(x: Float, y: Float) { nav?.let { acc.vibrar(false); acc.enviar(it.abrir) } }
}

/** Punto redondo de color (grabación, cámara). */
private fun punto(ctx: Context, lado: Int, color: Int) = View(ctx).apply {
    background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(color) }
    layoutParams = LinearLayout.LayoutParams(lado, lado)
}

/** Grabación de pantalla: punto rojo y tiempo. Tocar: tarjeta con el botón para detener. */
class PildoraGrabacion(ctx: Context, geo: Geometria, private val acc: Acciones) : PildoraB(ctx, geo, 2.4f) {
    private val tiempo = reloj(Avisos.ROJO)
    private val pulso = punto(ctx, (lado * 0.5f).toInt(), Avisos.ROJO)

    init {
        izquierda.addView(pulso)
        derecha.addView(tiempo, LinearLayout.LayoutParams(-2, -2))
    }

    fun mostrar(g: Grabacion) { tiempo.cronometro(g.inicio, regresiva = false); encajar() }

    override fun aplicar(r: Recursos) { super.aplicar(r); tiempo.estilo(r.tipoPrincipal, r.ajustes.tamPrincipal - 1f, Avisos.ROJO); encajar() }
    override fun tocar(x: Float, y: Float) { acc.vibrar(false); acc.expandir(com.geol.pixelcaps.estado.TipoEstado.GRABACION) }
    override fun mantener() = tocar(0f, 0f)

    override fun visible(si: Boolean) {
        tiempo.activo = si
        // El punto late despacio mientras graba.
        pulso.animate().cancel()
        if (si) latir() else pulso.alpha = 1f
    }

    private fun latir() {
        pulso.animate().alpha(if (pulso.alpha > 0.6f) 0.35f else 1f).setDuration(com.geol.pixelcaps.movimiento.Movimiento.LATIDO_MS).withEndAction {
            if (pulso.isShown) latir()
        }.start()
    }
}

/** Micrófono en uso: micrófono rojo y ondas rojas. */
class PildoraMicrofono(ctx: Context, geo: Geometria, private val acc: Acciones) : PildoraB(ctx, geo, 2.4f) {
    private val ondas = BarrasVivas(ctx, 5, simetricas = true).apply { color = Avisos.ROJO }

    init {
        izquierda.addView(icono(R.drawable.tb_microphone, Avisos.ROJO))
        derecha.addView(ondas, LinearLayout.LayoutParams((lado * 1.3f).toInt(), (lado * 0.8f).toInt()))
        ondas.activo = true
    }

    override fun visible(si: Boolean) { ondas.enPantalla = si }
}

/** Cámara en uso: la isla pequeña con el punto verde de privacidad. */
class PildoraCamara(ctx: Context, geo: Geometria) : Contenido() {
    private val disp = geo.reposo
    override val forma = Forma(disp.ancho, disp.alto)
    override fun disposicion(g: Geometria): Disposicion = disp

    override val vista: View = FrameLayout(ctx).apply {
        val l = (geo.altoPildora * 0.26f).toInt()
        addView(punto(ctx, l, Avisos.VERDE), FrameLayout.LayoutParams(l, l, Gravity.END or Gravity.CENTER_VERTICAL).apply {
            marginEnd = (geo.altoPildora * 0.36f).toInt()
        })
    }
}
