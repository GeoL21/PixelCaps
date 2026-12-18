package com.geol.pixelcaps.isla.contenido

import com.geol.pixelcaps.movimiento.Movimiento
import android.animation.ArgbEvaluator
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.SystemClock
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.graphics.ColorUtils
import com.geol.pixelcaps.R
import com.geol.pixelcaps.config.Acceso
import com.geol.pixelcaps.config.Ajustes
import com.geol.pixelcaps.config.Recursos
import com.geol.pixelcaps.isla.Disposicion
import com.geol.pixelcaps.isla.Forma
import com.geol.pixelcaps.isla.Geometria
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

/** Estado del sistema que muestran los accesos (se lee al expandir la isla). */
data class EstadoAccesos(
    val brilloAuto: Boolean = true,
    /** 0..100, en la misma escala que la barra de brillo de Android. */
    val brillo: Float = 50f,
    val volumen: Float = 50f,
    val silencio: Boolean = false,
    val linterna: Boolean = false,
    val linternaPct: Float = 100f,
    /** La linterna acepta intensidad (más de un nivel). */
    val linternaGradual: Boolean = false,
    val wifi: Boolean = false,
    val datos: Boolean = false,
    val nfc: Boolean = false,
    val bluetooth: Boolean = false,
    val ubicacion: Boolean = false,
    val avion: Boolean = false,
    /** Teléfono bloqueado: Wallet (NFC, pagos) no se puede usar hasta desbloquear. */
    val bloqueado: Boolean = false,
)

/** Vibraciones de la isla expandida (la intensidad la elige el usuario). */
/** DESLIZAR: cada cambio del carrusel (un toque algo más marcado que TOQUE, para notarlo con el dedo en movimiento). */
enum class Vibra { TOQUE, MANTENER, PASO, DESLIZAR }

/** Lo que los accesos piden al sistema. Lo implementa el servicio (en la vista previa no hace nada). */
interface AccionesAccesos {
    fun leer(): EstadoAccesos
    fun brilloAutomatico(si: Boolean)
    fun brillo(pct: Float)
    fun silenciar(si: Boolean)
    fun volumen(pct: Float)
    fun linterna(si: Boolean, pct: Float)
    fun intensidadLinterna(pct: Float)
    /** Wi‑Fi, datos, NFC, Bluetooth, ubicación y modo avión: desde los ajustes rápidos o un panel de Android. */
    fun alternar(a: Acceso)
    fun abrirWallet()
    fun vibrar(v: Vibra)
    /** Escuchar los cambios del sistema (solo con la isla expandida abierta). */
    fun escuchar(si: Boolean) {}
}

/**
 * Barra de los accesos (brillo, volumen, linterna), igual a la referencia:
 * fondo redondeado, parte llena con una línea ondulada y un indicador vertical al final,
 * pista recta hasta el porcentaje. La onda se mueve al abrir (~1,4 s) y mientras se desliza.
 */
class BarraAcceso(ctx: Context) : View(ctx) {
    private val d = ctx.resources.displayMetrics.density
    private fun dp(v: Float) = v * d

    var valor = 50f
        set(v) { val n = v.coerceIn(1f, 100f); if (n != field) { field = n; etiqueta = null; invalidate() } }
    /** Nombre antes del porcentaje (por ejemplo, "Linterna"); null = solo el porcentaje. */
    var nombre: String? = null
        set(v) { if (v != field) { field = v; etiqueta = null; invalidate() } }
    var atenuada = false
        set(v) { if (v != field) { field = v; invalidate() } }
    /** "Linterna · 40 %" ya armado (se rehace solo cuando cambia el valor o el nombre). */
    private var etiqueta: String? = null
    private var anchoEtiqueta = 0f
    var arrastrando = false
        set(v) { field = v; if (v) animar() }

    private val fondo = Paint(Paint.ANTI_ALIAS_FLAG)
    private val relleno = Paint(Paint.ANTI_ALIAS_FLAG)
    private val onda = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeWidth = dp(4f) }
    private val indicador = Paint(Paint.ANTI_ALIAS_FLAG)
    private val pista = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeWidth = dp(4f) }
    private val texto = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.RIGHT; fontFeatureSettings = "tnum" }
    private val r = RectF()
    private val camino = Path()

    private var fase = 0f
    private var amplitud = 0f
    private var despiertaHasta = 0L
    private var ultimoCuadro = 0L

    init {
        if (Build.VERSION.SDK_INT >= 35) setRequestedFrameRate(120f)
    }

    fun colores(fondo: Int, relleno: Int, acento: Int, pista: Int, texto: Int) {
        this.fondo.color = fondo; this.relleno.color = relleno
        onda.color = acento; indicador.color = acento
        this.pista.color = pista; this.texto.color = texto
        invalidate()
    }

    fun estiloTexto(tf: Typeface, sp: Float) {
        texto.typeface = Typeface.create(tf, 700, false)
        texto.textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sp, resources.displayMetrics)
        etiqueta = null
        invalidate()
    }

    /** La onda se mueve ~1,4 s y luego se aplana (al abrir la isla o al pasar a la linterna). */
    fun despertar() {
        despiertaHasta = SystemClock.uptimeMillis() + 1400
        animar()
    }

    private fun animar() { ultimoCuadro = 0L; postInvalidateOnAnimation() }

    /** Valor (1..100) para un toque en x (relativo a la barra). */
    fun valorEn(x: Float) = (x / width.coerceAtLeast(1) * 100f).coerceIn(1f, 100f)

    override fun onDraw(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        if (w <= 0f) return
        // Avance de la onda y de su amplitud, por tiempo (igual a 60 cuadros por segundo de la referencia).
        val ahora = SystemClock.uptimeMillis()
        val dt = if (ultimoCuadro == 0L) 16f else (ahora - ultimoCuadro).coerceIn(0, 50).toFloat()
        ultimoCuadro = ahora
        val objetivo = if (arrastrando || ahora < despiertaHasta) dp(if (h < dp(36f)) 2.5f else 3f) else 0f
        amplitud += (objetivo - amplitud) * (1f - Math.pow(0.88, dt / 16.6).toFloat())
        if (amplitud > dp(0.05f) || arrastrando) fase += dp(1.4f) * dt / 16.6f

        val radio = h / 2f
        val x = max(h * 0.7f, w * valor / 100f)
        val y = h / 2f
        r.set(0f, 0f, w, h); c.drawRoundRect(r, radio, radio, fondo)
        relleno.alpha = if (atenuada) 128 else 255
        r.set(0f, 0f, x, h); c.drawRoundRect(r, radio, radio, relleno)
        // Línea ondulada (periodo ~28 dp) desde 12 dp hasta 10 dp antes del indicador.
        camino.rewind()
        val k = dp(4.5f)
        var i = dp(12f)
        camino.moveTo(i, y + sin((i + fase) / k) * amplitud)
        while (i <= x - dp(10f)) {
            camino.lineTo(i, y + sin((i + fase) / k) * amplitud)
            i += dp(2f)
        }
        onda.alpha = if (atenuada) 115 else 255
        c.drawPath(camino, onda)
        r.set(x - dp(3f), h * 0.2f, x + dp(1f), h * 0.8f); c.drawRoundRect(r, dp(2f), dp(2f), indicador)
        // Porcentaje a la derecha; la pista recta llega hasta 8 dp antes del texto.
        val etiqueta = etiqueta ?: ((nombre?.let { "$it · " } ?: "") + valor.roundToInt() + " %").also {
            etiqueta = it; anchoEtiqueta = texto.measureText(it)
        }
        val fin = w - dp(12f) - anchoEtiqueta - dp(8f)
        if (x + dp(8f) < fin) c.drawLine(x + dp(8f), y, fin, y, pista)
        val fm = texto.fontMetrics
        c.drawText(etiqueta, w - dp(12f), y - (fm.ascent + fm.descent) / 2f, texto)
        if (amplitud > dp(0.05f) || arrastrando || ahora < despiertaHasta) postInvalidateOnAnimation()
    }
}

/**
 * Isla expandida con accesos directos (toque en la isla en reposo, sin multimedia ni actividad):
 *  - Fila de brillo (botón automático/manual + barra) y fila de volumen (silenciar + barra).
 *  - Grupo de botones conectados: hasta 4, elegidos y ordenados por el usuario.
 * Mantener la linterna convierte la fila de brillo en la de intensidad de la linterna (3 s).
 */
class ContenidoAccesos(
    private val ctx: Context,
    private val geo: Geometria,
    private val acc: Acciones,
    private val a: Ajustes,
    /** Cualquier toque o arrastre: reinicia el tiempo para contraerse. */
    private val alInteractuar: () -> Unit,
    /** Pide cerrar la isla (antes de abrir los ajustes rápidos o una app). */
    private val alCerrar: () -> Unit,
    /** Mantener Bluetooth: la isla muestra los dispositivos y su batería. */
    private val alVerBluetooth: () -> Unit = {},
) : Contenido() {
    private fun dp(v: Float) = v * ctx.resources.displayMetrics.density
    private val sist: AccionesAccesos? get() = acc.accesos

    private val barras = a.barrasActivas
    private val botones = a.botonesActivos
    private val ancho = geo.anchoAccesos(a.anchoAccesos)
    /** Debajo de la barra de estado ya no hay cámara encima: margen normal de 10 dp. */
    private val arriba = dp(10f)
    /** Con Bluetooth entre los botones, una línea pequeña recuerda que mantenerlo muestra lo conectado. */
    private val conPista = Acceso.BLUETOOTH in botones
    private val alto = arriba + barras.size * dp(38f) + max(0, barras.size - 1) * dp(6f) +
        (if (botones.isNotEmpty()) (if (barras.isNotEmpty()) dp(6f) else 0f) + dp(44f) else 0f) +
        (if (conPista) dp(6f + ALTO_PISTA_DP) else 0f) + dp(10f)
    /** Empieza debajo de la barra de estado (no tapa la hora ni los íconos); nace de la cámara. */
    // Borde concéntrico: margen interior (10 dp) + radio de los botones de la orilla (cápsulas de 44 dp),
    // para que la separación entre lo de adentro y el borde de la isla sea pareja también en las esquinas.
    private val disp = Disposicion(
        geo.centroX - ancho / 2f, geo.centroX + ancho / 2f, alto, arriba = geo.arribaAccesos,
        radioMax = dp(10f) + dp(if (botones.isNotEmpty()) 22f else 19f),
    )
    override val forma = Forma(ancho, alto)
    override fun disposicion(g: Geometria): Disposicion = disp

    /** Hay algo que mostrar. */
    val vacio get() = barras.isEmpty() && botones.isEmpty()
    /** El único acceso activo (si hay solo uno): el toque lo ejecuta sin expandir. */
    val unico get() = (barras + botones).singleOrNull()

    private var estado = EstadoAccesos()
    private var colAcento = 0xFF9EE8EA.toInt()
    private var colSobre = 0xFF003739.toInt()
    private var colApagado = 0xFF1C2626.toInt()
    private var colTexto = 0xFFCCEEEE.toInt()

    // ---- Filas de barras ----
    private inner class Fila(val tipo: Acceso) {
        val boton = FrameLayout(ctx).apply { background = GradientDrawable().apply { shape = GradientDrawable.OVAL } }
        val icono = ImageView(ctx)
        val barra = BarraAcceso(ctx)
        val vista = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            boton.addView(icono, FrameLayout.LayoutParams(dp(20f).toInt(), dp(20f).toInt(), Gravity.CENTER))
            addView(boton, LinearLayout.LayoutParams(dp(38f).toInt(), dp(38f).toInt()))
            addView(barra, LinearLayout.LayoutParams(0, dp(38f).toInt(), 1f).apply { marginStart = dp(6f).toInt() })
        }
        private var ultimo: Triple<Boolean, Int, Int>? = null
        fun pintarBoton(activo: Boolean, res: Int, ladoDp: Float) {
            val lado = dp(ladoDp).toInt()
            val clave = Triple(activo, res, lado)
            if (clave == ultimo) return // igual que antes: nada que hacer (pasa en cada movimiento del dedo)
            ultimo = clave
            (boton.background as GradientDrawable).setColor(if (activo) colAcento else colApagado)
            icono.setImageResource(res)
            icono.imageTintList = ColorStateList.valueOf(if (activo) colSobre else colTexto)
            val lp = icono.layoutParams as FrameLayout.LayoutParams
            if (lp.width != lado) { lp.width = lado; lp.height = lado; icono.requestLayout() }
        }
        /** Colores nuevos (ajustes): se vuelve a pintar el botón aunque el estado sea el mismo. */
        fun olvidar() { ultimo = null }
    }
    private val filas = barras.map { Fila(it) }

    // ---- Grupo de botones conectados ----
    private inner class Seg(val tipo: Acceso, val pos: Int, val total: Int) {
        val icono = ImageView(ctx)
        val etiqueta = TextView(ctx).apply { gravity = Gravity.CENTER; isSingleLine = true; includeFontPadding = false }
        val fondo = GradientDrawable()
        var activo = false
        private val radios = FloatArray(8)
        val vista = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = fondo
            val lado = dp(if (tipo == Acceso.LINTERNA) 15f else 18f).toInt()
            addView(icono, LinearLayout.LayoutParams(lado, lado))
            addView(etiqueta, LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(2f).toInt() })
        }
        /**
         * Grupo conectado (M3 Expressive): las esquinas de afuera siguen la curva de la isla
         * (concéntricas: radio de la isla − margen = mitad del alto) y las uniones internas son de
         * [UNION_DP]. El activo se separa como píldora completa.
         */
        private fun radiosDe(on: Boolean): FloatArray {
            val r = dp(44f) / 2f
            val u = dp(UNION_DP)
            val izq = if (on || pos == 0) r else u
            val der = if (on || pos == total - 1) r else u
            return floatArrayOf(izq, izq, der, der, der, der, izq, izq)
        }
        private val desdeR = FloatArray(8)
        private val hastaR = FloatArray(8)
        private var desdeC = 0
        private var hastaC = 0
        private val ev = ArgbEvaluator()
        /** Progreso del cambio (0 → 1) con resorte: las esquinas rebotan un poco, el color no. */
        private val progreso = androidx.dynamicanimation.animation.FloatValueHolder(1f)
        private val resorte = androidx.dynamicanimation.animation.SpringAnimation(progreso).apply {
            spring = androidx.dynamicanimation.animation.SpringForce(1f).also {
                Movimiento.aplicar(it, Movimiento.MICRO_K, Movimiento.MICRO_Z)
            }
            setMinimumVisibleChange(Movimiento.UMBRAL_ESCALA)
            addUpdateListener { _, f, _ -> dibujarCambio(f) }
        }
        private fun dibujarCambio(f: Float) {
            val max = dp(44f) / 2f
            for (k in 0 until 8) radios[k] = (desdeR[k] + (hastaR[k] - desdeR[k]) * f).coerceIn(0f, max)
            fondo.cornerRadii = radios
            fondo.setColor(ev.evaluate(f.coerceIn(0f, 1f), desdeC, hastaC) as Int)
        }
        fun pintar(on: Boolean, animado: Boolean) {
            val cambia = on != activo
            activo = on
            // Apagado se reconoce sin depender solo del color: ícono tachado y texto atenuado.
            // Encendido: píldora del color de acento con ícono y texto oscuros.
            icono.setImageResource(if (on) tipo.icono else iconoApagado(tipo))
            val tinta = if (on) colSobre else ColorUtils.setAlphaComponent(colTexto, ALFA_APAGADO)
            icono.imageTintList = ColorStateList.valueOf(tinta)
            etiqueta.setTextColor(tinta)
            if (animado && !cambia && resorte.isRunning) return // ya va hacia ese estado
            if (!animado || !cambia) {
                // Sin animar (al abrir o con colores nuevos): directo al estado final.
                resorte.cancel()
                radiosDe(on).copyInto(hastaR); hastaR.copyInto(desdeR)
                desdeC = if (on) colAcento else colApagado; hastaC = desdeC
                progreso.value = 1f; dibujarCambio(1f)
                return
            }
            // Desde donde esté ahora (aunque vaya a medio camino).
            radios.copyInto(desdeR)
            radiosDe(on).copyInto(hastaR)
            desdeC = fondo.color?.defaultColor ?: if (on) colApagado else colAcento
            hastaC = if (on) colAcento else colApagado
            resorte.cancel()
            progreso.value = 0f
            resorte.setStartValue(0f)
            resorte.animateToFinalPosition(1f)
        }
        /** Escala del toque: un solo resorte por eje, creado una vez (interrumpible). */
        private val escalas = listOf(
            androidx.dynamicanimation.animation.DynamicAnimation.SCALE_X,
            androidx.dynamicanimation.animation.DynamicAnimation.SCALE_Y,
        ).map { p ->
            androidx.dynamicanimation.animation.SpringAnimation(vista, p, 1f).apply {
                Movimiento.aplicar(spring, Movimiento.BOTON_K, Movimiento.BOTON_Z)
                setMinimumVisibleChange(Movimiento.UMBRAL_ESCALA)
            }
        }
        /**
         * Al pulsar: 1 → 0,92 → 1 con el resorte de botón de iOS (sin rebote de más). Es un solo
         * resorte hacia 1 con un impulso hacia adentro: si se toca otra vez a medio camino, sigue
         * desde donde está, sin saltos.
         */
        fun apretar() {
            vista.animate().cancel()
            for (s in escalas) { s.cancel(); s.setStartVelocity(-Movimiento.IMPULSO_BOTON); s.animateToFinalPosition(1f) }
        }
    }
    private val segs = botones.mapIndexed { i, t -> Seg(t, i, botones.size) }
    private val grupo = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
    /** Siempre visible, dentro de una cápsula tonal (blanco al 8 %, radio 14 dp). */
    private val pista = TextView(ctx).apply {
        gravity = Gravity.CENTER; isSingleLine = true; includeFontPadding = false
        text = ctx.getString(R.string.accesos_pista_bluetooth)
        background = GradientDrawable().apply { setColor(0x14FFFFFF); cornerRadius = dp(14f) }
        setPadding(dp(12f).toInt(), 0, dp(12f).toInt(), 0)
    }

    override val vista: View = LinearLayout(ctx).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(10f).toInt(), arriba.toInt(), dp(10f).toInt(), dp(10f).toInt())
        filas.forEachIndexed { i, f ->
            addView(f.vista, LinearLayout.LayoutParams(-1, dp(38f).toInt()).apply { if (i > 0) topMargin = dp(6f).toInt() })
        }
        segs.forEachIndexed { i, s ->
            grupo.addView(s.vista, LinearLayout.LayoutParams(0, dp(44f).toInt(), 1f).apply { if (i > 0) marginStart = dp(SEPARACION_GRUPO_DP).toInt() })
        }
        if (segs.isNotEmpty()) {
            addView(grupo, LinearLayout.LayoutParams(-1, dp(44f).toInt()).apply { if (filas.isNotEmpty()) topMargin = dp(6f).toInt() })
        }
        if (conPista) addView(pista, LinearLayout.LayoutParams(-2, dp(ALTO_PISTA_DP).toInt()).apply {
            topMargin = dp(6f).toInt(); gravity = Gravity.CENTER_HORIZONTAL
        })
    }

    // ---- Linterna en la primera fila ----
    private var modoLinterna = false
    private val volverABrillo = Runnable { if (modoLinterna) { modoLinterna = false; fundir(); pintar(false) } }

    private fun fundir() {
        val f = filas.firstOrNull()?.vista ?: return
        f.alpha = 0.2f
        f.animate().alpha(1f).setDuration(Movimiento.FUNDIDO_MS).setInterpolator(Movimiento.easeOut).start()
    }

    // ---- Datos y dibujo ----

    /** Lee el estado del sistema (al expandir la isla) y lo pinta sin animar. */
    fun refrescar() {
        estado = sist?.leer() ?: estado
        modoLinterna = false
        vista.removeCallbacks(volverABrillo)
        pintar(false)
    }

    /** Estado nuevo que llega del sistema mientras la isla está abierta (por ejemplo, la linterna). */
    fun actualizar(e: EstadoAccesos) {
        if (filaArrastre >= 0) return
        // En modo linterna se conserva su intensidad elegida; lo demás llega tal cual del sistema.
        estado = e
        pintar(true)
    }

    private fun pintar(animado: Boolean) {
        pintarFilas()
        for (s in segs) {
            s.pintar(activoDe(s.tipo), animado)
            s.vista.alpha = if (s.tipo == Acceso.WALLET && estado.bloqueado) 0.4f else 1f
        }
    }

    /** Las filas de barras (brillo/linterna y volumen). Barato: solo cambia lo que cambió. */
    private fun pintarFilas() {
        for ((i, f) in filas.withIndex()) {
            val linterna = i == 0 && modoLinterna
            when {
                linterna -> {
                    f.pintarBoton(estado.linterna, if (estado.linterna) R.drawable.tb_linterna else R.drawable.tb_linterna_off, 16f)
                    f.barra.nombre = ctx.getString(R.string.etiqueta_linterna)
                    f.barra.valor = estado.linternaPct
                    f.barra.atenuada = !estado.linterna
                }
                f.tipo == Acceso.BRILLO -> {
                    f.pintarBoton(estado.brilloAuto, if (estado.brilloAuto) R.drawable.tb_brightness_auto else R.drawable.tb_sun, 20f)
                    f.barra.nombre = null; f.barra.valor = estado.brillo; f.barra.atenuada = false
                }
                else -> {
                    f.pintarBoton(!estado.silencio, if (estado.silencio) R.drawable.tb_volume_off else R.drawable.tb_volume, 20f)
                    f.barra.nombre = null; f.barra.valor = estado.volumen; f.barra.atenuada = estado.silencio
                }
            }
        }
    }

    /** Se pregunta al sistema en el momento del toque (puede haberse bloqueado con la isla abierta). */
    private fun bloqueadoAhora(s: AccionesAccesos): Boolean {
        val b = s.leer().bloqueado
        if (b != estado.bloqueado) { estado = estado.copy(bloqueado = b); pintar(true) }
        return b
    }

    private fun activoDe(t: Acceso) = when (t) {
        Acceso.WIFI -> estado.wifi
        Acceso.DATOS -> estado.datos
        Acceso.WALLET -> estado.nfc
        Acceso.LINTERNA -> estado.linterna
        Acceso.BLUETOOTH -> estado.bluetooth
        Acceso.UBICACION -> estado.ubicacion
        Acceso.AVION -> estado.avion
        else -> false
    }

    override fun aplicar(r: Recursos) {
        super.aplicar(r)
        colAcento = r.colores.acento
        colSobre = r.sobreAcento
        colApagado = com.geol.pixelcaps.isla.BordesIsla.inactivo(r, ColorUtils.blendARGB(0xFF161616.toInt(), colAcento, 0.10f))
        colTexto = r.colores.texto
        val rellenoBarra = ColorUtils.blendARGB(0xFF000000.toInt(), colAcento, 0.30f)
        val pistaBarra = ColorUtils.blendARGB(0xFF333333.toInt(), colAcento, 0.12f)
        for (f in filas) {
            f.olvidar()
            f.barra.colores(colApagado, rellenoBarra, colAcento, pistaBarra, colTexto)
            f.barra.estiloTexto(r.tipoPrincipal, a.tamPorcentaje)
        }
        pista.typeface = r.tipoPrincipal
        pista.textSize = a.tamEtiqueta
        pista.setTextColor(ColorUtils.setAlphaComponent(colTexto, 0x99))
        for (s in segs) {
            s.etiqueta.typeface = Typeface.create(r.tipoPrincipal, 700, false)
            s.etiqueta.textSize = a.tamEtiqueta
            s.etiqueta.text = ctx.getString(
                when (s.tipo) {
                    Acceso.WIFI -> R.string.etiqueta_wifi
                    Acceso.DATOS -> R.string.etiqueta_datos
                    Acceso.WALLET -> R.string.etiqueta_wallet
                    Acceso.BLUETOOTH -> R.string.etiqueta_bluetooth
                    Acceso.UBICACION -> R.string.etiqueta_ubicacion
                    Acceso.AVION -> R.string.etiqueta_avion
                    else -> R.string.etiqueta_linterna
                },
            )
        }
        pintar(false)
    }

    override fun visible(si: Boolean) {
        if (si) for (f in filas) f.barra.despertar()
        else { vista.removeCallbacks(volverABrillo); modoLinterna = false }
    }

    // ---- Toques ----

    /** Toque simple: botones cuadrados, botones del grupo o un punto de la barra. */
    override fun tocar(x: Float, y: Float) {
        alInteractuar()
        val s = sist ?: return
        for ((i, f) in filas.withIndex()) {
            if (dentro(f.boton, vista, x, y, dp(3f).toInt())) {
                s.vibrar(Vibra.TOQUE)
                when {
                    i == 0 && modoLinterna -> {
                        s.linterna(!estado.linterna, estado.linternaPct)
                        estado = estado.copy(linterna = !estado.linterna)
                        rearmarLinterna()
                    }
                    f.tipo == Acceso.BRILLO -> { s.brilloAutomatico(!estado.brilloAuto); estado = estado.copy(brilloAuto = !estado.brilloAuto) }
                    else -> { s.silenciar(!estado.silencio); estado = estado.copy(silencio = !estado.silencio) }
                }
                pintar(true); return
            }
            if (dentro(f.barra, vista, x, y, dp(3f).toInt())) { arrastrar(x, y, true); return }
        }
        for (g in segs) if (dentro(g.vista, vista, x, y, dp(2f).toInt())) {
            // Bloqueado: Wallet no hace nada (el NFC sirve para pagar). Una vibración avisa.
            if (g.tipo == Acceso.WALLET && bloqueadoAhora(s)) { s.vibrar(Vibra.MANTENER); return }
            s.vibrar(Vibra.TOQUE)
            g.apretar()
            when (g.tipo) {
                Acceso.LINTERNA -> {
                    s.linterna(!estado.linterna, estado.linternaPct)
                    estado = estado.copy(linterna = !estado.linterna)
                    pintar(true)
                }
                else -> {
                    // La isla queda abierta: el botón cambia ya y se confirma cuando Android lo aplica.
                    estado = when (g.tipo) {
                        Acceso.WIFI -> estado.copy(wifi = !estado.wifi)
                        Acceso.DATOS -> estado.copy(datos = !estado.datos)
                        Acceso.BLUETOOTH -> estado.copy(bluetooth = !estado.bluetooth)
                        Acceso.UBICACION -> estado.copy(ubicacion = !estado.ubicacion)
                        Acceso.AVION -> estado.copy(avion = !estado.avion)
                        else -> estado.copy(nfc = !estado.nfc)
                    }
                    pintar(true)
                    s.alternar(g.tipo)
                }
            }
            return
        }
    }

    /** Mantener presionado: la linterna pasa a la primera barra; Wallet abre la app. */
    override fun mantenerEn(x: Float, y: Float) {
        alInteractuar()
        val s = sist ?: return
        val g = segs.firstOrNull { dentro(it.vista, vista, x, y, dp(2f).toInt()) } ?: return
        when (g.tipo) {
            Acceso.WALLET -> {
                s.vibrar(Vibra.MANTENER)
                if (bloqueadoAhora(s)) return // abrir Wallet también espera al desbloqueo
                alCerrar(); s.abrirWallet()
            }
            Acceso.LINTERNA -> {
                s.vibrar(Vibra.MANTENER)
                if (!estado.linterna) { s.linterna(true, estado.linternaPct); estado = estado.copy(linterna = true) }
                if (filas.isNotEmpty() && estado.linternaGradual) {
                    modoLinterna = true
                    fundir()
                    filas[0].barra.despertar()
                    rearmarLinterna()
                }
                pintar(true)
            }
            Acceso.BLUETOOTH -> { s.vibrar(Vibra.MANTENER); alVerBluetooth() }
            else -> Unit
        }
    }

    private fun rearmarLinterna() {
        vista.removeCallbacks(volverABrillo)
        vista.postDelayed(volverABrillo, 3000)
    }

    /**
     * La barra más cercana al dedo en vertical (con margen): el dedo puede haberse movido un poco
     * fuera de la barra antes de que empiece el arrastre. Fuera de la zona de barras, ninguna.
     */
    private fun filaCercana(y: Float): Int {
        var mejor = -1; var dist = dp(18f)
        for ((i, f) in filas.withIndex()) {
            val arriba = f.vista.top.toFloat(); val abajo = f.vista.bottom.toFloat()
            val d = if (y < arriba) arriba - y else if (y > abajo) y - abajo else 0f
            if (d <= dist) { dist = d; mejor = i }
        }
        return mejor
    }

    /** Fila que se está arrastrando (se fija al empezar). */
    private var filaArrastre = -1
    private var ultimoPaso = -1

    override fun arrastrar(x: Float, y: Float, fin: Boolean): Boolean {
        alInteractuar()
        val s = sist
        if (filaArrastre < 0) {
            filaArrastre = filaCercana(y)
            if (filaArrastre < 0) return false
            ultimoPaso = -1
        }
        val f = filas[filaArrastre]
        var l = 0f; var v: View = f.barra
        while (v !== vista) { l += v.left; v = v.parent as? View ?: break }
        val valor = f.barra.valorEn(x - l)
        f.barra.valor = valor
        f.barra.arrastrando = !fin
        // Un tic leve cada 5 %.
        val paso = (valor / 5f).roundToInt()
        if (paso != ultimoPaso) { if (ultimoPaso >= 0) s?.vibrar(Vibra.PASO); ultimoPaso = paso }
        if (s != null) when {
            filaArrastre == 0 && modoLinterna -> {
                if (!estado.linterna) estado = estado.copy(linterna = true)
                estado = estado.copy(linternaPct = valor)
                s.intensidadLinterna(valor)
                rearmarLinterna()
            }
            f.tipo == Acceso.BRILLO -> {
                s.brillo(valor)
                if (estado.brilloAuto) { estado = estado.copy(brilloAuto = false) }
                estado = estado.copy(brillo = valor)
            }
            else -> {
                s.volumen(valor)
                if (estado.silencio) estado = estado.copy(silencio = false)
                estado = estado.copy(volumen = valor)
            }
        }
        pintarFilas()
        if (fin) { filaArrastre = -1; f.barra.arrastrando = false }
        return true
    }
}

/** Unión interna del grupo de botones conectados de la isla (dp). */
private const val UNION_DP = 12f
/** Separación entre botones conectados (dp). */
private const val SEPARACION_GRUPO_DP = 3f
/** Alto de la cápsula de la pista de Bluetooth (dp). */
private const val ALTO_PISTA_DP = 22f

/** Ícono tachado de cada acceso cuando está apagado (Tabler "-off"). */
private fun iconoApagado(t: Acceso): Int = when (t) {
    Acceso.WIFI -> R.drawable.tb_wifi_off
    Acceso.DATOS -> R.drawable.tb_antenna_bars_off
    Acceso.WALLET -> R.drawable.tb_wallet_off
    Acceso.LINTERNA -> R.drawable.tb_linterna_off
    Acceso.BLUETOOTH -> R.drawable.tb_bluetooth_off
    Acceso.UBICACION -> R.drawable.tb_map_pin_off
    Acceso.AVION -> R.drawable.tb_plane_off
    else -> t.icono
}

/** Opacidad del ícono y el texto de un acceso apagado (de 255). */
private const val ALFA_APAGADO = 150
