package com.geol.pixelcaps.isla

import android.content.Context
import android.graphics.RectF
import android.os.Build
import android.view.Choreographer
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import androidx.dynamicanimation.animation.DynamicAnimation
import androidx.dynamicanimation.animation.FloatPropertyCompat
import androidx.dynamicanimation.animation.SpringAnimation
import androidx.dynamicanimation.animation.SpringForce
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Motor de la isla, al estilo de la Isla Dinámica: UNA sola forma (pastilla y burbuja) que
 * cambia de bordes, alto y radio con un morph continuo de resortes.
 *
 * Formas: A reposo · B alargada · C dividida (pastilla + burbuja que brota) · D tarjeta.
 *
 * Reglas de fluidez (120 Hz):
 *  - Durante la animación NO hay requestLayout: la vista tiene tamaño fijo y la forma se dibuja
 *    en [FormaIsla] (un par de drawRoundRect/drawCircle/drawPath).
 *  - La forma va primero y el contenido después: al abrir, el contenido entra con fundido y
 *    escala cuando falta poco para llegar; al cerrar, el contenido se va antes de que la forma se mueva.
 *  - Los contenidos se colocan UNA vez en su lugar final ([registrar]) y solo cambian alfa y escala.
 *  - No se crean objetos por cuadro.
 */
class VistaIsla(ctx: Context, private val ventana: AnfitrionIsla) : FrameLayout(ctx) {

    private val geo get() = ventana.geo

    var izq = 0f; private set
    var der = 0f; private set
    var alto = 0f; private set
    /** 0 = sin burbuja · 1 = burbuja completa y separada (puede pasarse un poco por el rebote). */
    var burbuja = 0f; private set
    /** Borde superior de la forma (la isla expandida con accesos baja hasta debajo de la barra de estado). */
    var sup = 0f; private set

    /** Compatibilidad: ancho y centro de la pastilla principal. */
    val ancho get() = der - izq
    val centroX get() = (izq + der) / 2f

    var resortes = Resortes.NORMAL

    /** Los toques llegan desde [VentanaToque], ya en el hilo principal (x, y relativos a la forma). */
    var alTocar: ((Float, Float) -> Unit)? = null
    var alMantener: ((Float, Float) -> Unit)? = null
    /** Toque fuera de la isla. */
    var alFuera: (() -> Unit)? = null
    /**
     * Zona sobre la cámara que recibe toques aunque la isla esté oculta (para expandir los
     * accesos). null = con la isla oculta pasan todos los toques.
     */
    var zonaReposo: RectF? = null
    /** Deslizar hacia arriba sobre la isla (compactar). */
    var alDeslizarArriba: (() -> Unit)? = null
    /** Deslizar hacia abajo sobre la isla: la cortina de notificaciones. */
    var alDeslizarAbajo: (() -> Unit)? = null
    var alArrastrar: ((Float, Float, Boolean) -> Unit)? = null
    /** Deslizar de lado sobre la isla o la cámara (+1 siguiente, -1 anterior): el carrusel. */
    var alDeslizarLado: ((Int) -> Unit)? = null

    /** Avisa cuando un contenido empieza a verse (true) o deja de verse (false). */
    var alCambiarVisible: ((View, Boolean) -> Unit)? = null

    private val forma = FormaIsla()

    private var destino: Disposicion? = null
    private var actuales: List<View> = emptyList()
    private var siguientes: List<View> = emptyList()
    private var fundidoPendiente = false
    private var iniIzq = 0f; private var iniDer = 0f; private var iniAlto = 0f; private var iniBurbuja = 0f; private var iniSup = 0f
    /** Tope del radio: va de [iniTope] a [finTope] al mismo ritmo que el alto (sin saltos). */
    private var iniTope = -1f; private var finTope = -1f; private var finAlto = 0f; private var topeActual = -1f

    private val iniciarMorph = Runnable { fundiendo = false; morph() }
    private val finFundido = Runnable { fundiendo = false; correrPendiente() }
    private val coreografo = Choreographer.getInstance()
    private var calentando = false
    private var fundiendo = false
    private var cuadrosCalentar = 0
    private var ultimoCuadro = 0L

    /** Un cambio de alfa no activa el voto de 120 Hz: se invalida la isla en cada cuadro del fundido. */
    private val oyenteFundido = android.animation.ValueAnimator.AnimatorUpdateListener { invalidate() }
    private val oyenteCuadro = DynamicAnimation.OnAnimationUpdateListener { _, _, _ -> revisarFundido() }
    private val oyenteFin = DynamicAnimation.OnAnimationEndListener { _, cancelada, _, _ ->
        if (!cancelada && !moviendose()) alTerminar()
    }

    private val resorteIzq: SpringAnimation = crearResorte(IZQ)
    private val resorteDer: SpringAnimation = crearResorte(DER)
    private val resorteAlto: SpringAnimation = crearResorte(ALTO)
    private val resorteSup: SpringAnimation = crearResorte(SUP)
    private val resorteBurbuja: SpringAnimation = crearResorte(BURBUJA).apply {
        minimumVisibleChange = DynamicAnimation.MIN_VISIBLE_CHANGE_SCALE
    }

    init {
        background = forma
        clipChildren = false
        visibility = INVISIBLE
        if (Build.VERSION.SDK_INT >= 35) {
            // Vota por 120 Hz solo mientras se redibuja (en este Pixel la categoría "alta" es 90 Hz).
            setRequestedFrameRate(120f)
        }
    }

    private fun crearResorte(p: FloatPropertyCompat<VistaIsla>): SpringAnimation = SpringAnimation(this, p).apply {
        spring = SpringForce()
        minimumVisibleChange = DynamicAnimation.MIN_VISIBLE_CHANGE_PIXELS
        addUpdateListener(oyenteCuadro)
        addEndListener(oyenteFin)
    }

    // ---- Contenidos ----

    /** Coloca [contenido] en [r] (coordenadas de la ventana), transparente. Se mide una sola vez. */
    fun registrar(contenido: View, r: RectF) {
        contenido.alpha = 0f
        contenido.visibility = INVISIBLE
        if (Build.VERSION.SDK_INT >= 35) contenido.setRequestedFrameRate(120f)
        val lp = LayoutParams(r.width().toInt(), r.height().toInt(), Gravity.TOP or Gravity.LEFT)
        lp.leftMargin = r.left.toInt(); lp.topMargin = r.top.toInt()
        addView(contenido, lp)
    }

    /** Coloca [contenido] centrado sobre la cámara con el tamaño de [f]. */
    fun registrar(contenido: View, f: Forma) = registrar(contenido, geo.rect(geo.centrada(f)))

    // ---- Transiciones ----

    /** Lleva la isla a [d] mostrando [contenidos] (pastilla y, si hay, burbuja). */
    fun mostrar(d: Disposicion, contenidos: List<View>, lado: Int = 0) {
        destino = d
        siguientes = contenidos
        ladoPendiente = lado
        if (calentando) return
        if (visibility != VISIBLE) {
            ponerEnReposo()
            visibility = VISIBLE
        }
        if (animando()) arrancar() else calentar()
    }

    fun mostrar(d: Disposicion, contenido: View?, lado: Int = 0) = mostrar(d, listOfNotNull(contenido), lado)

    /** Compatibilidad: una forma centrada con un contenido (null = reposo). */
    fun mostrar(f: Forma, contenido: View?) = if (contenido == null) ocultar() else mostrar(geo.centrada(f), contenido)

    /**
     * Sin actividad la isla no se ve: se encoge hasta la cámara y desaparece (la cámara queda
     * como siempre). Si ya está oculta, no hace nada.
     */
    fun ocultar() {
        if (visibility != VISIBLE && !calentando) return
        mostrar(geo.ocultaEnCamara, emptyList())
    }

    /** Rebote de "recibir" (por ejemplo, cuando una app con actividad pasa a segundo plano). */
    fun rebote() {
        if (actuales.isEmpty() || animando()) return
        val d = destino ?: return
        val extra = d.ancho * 0.05f
        val vuelta = d
        mostrar(Disposicion(d.izq - extra, d.der + extra, d.alto * 1.06f, d.burbuja, elastico = true, radioMax = d.radioMax), actuales)
        postDelayed({ if (destino !== vuelta) mostrar(vuelta, actuales) }, 120)
    }

    /** Coloca la forma en la cámara sin animar (al aparecer o reconstruir). */
    fun ponerEnReposo() {
        val r = geo.enCamara
        izq = r.izq; der = r.der; alto = r.alto; burbuja = 0f; sup = geo.arriba
        actualizarForma()
    }

    /** Compatibilidad con el nombre anterior. */
    fun reiniciarEnCamara() = ponerEnReposo()

    private fun moviendose() = resorteIzq.isRunning || resorteDer.isRunning || resorteAlto.isRunning ||
        resorteBurbuja.isRunning || resorteSup.isRunning
    private fun animando() = fundiendo || moviendose()

    /** La pantalla LTPO tarda ~2 cuadros en subir a 120 Hz: se espera antes de mover nada. */
    private fun calentar() {
        calentando = true
        cuadrosCalentar = 0
        invalidate()
        coreografo.postFrameCallback(esperarFrecuencia)
    }

    private val esperarFrecuencia = object : Choreographer.FrameCallback {
        override fun doFrame(t: Long) {
            val dt = t - ultimoCuadro
            ultimoCuadro = t
            if ((cuadrosCalentar > 0 && dt < INTERVALO_120) || cuadrosCalentar >= MAX_CUADROS_CALENTAR) {
                calentando = false
                arrancar()
            } else {
                cuadrosCalentar++
                invalidate()
                coreografo.postFrameCallback(this)
            }
        }
    }

    private fun arrancar() {
        for (v in siguientes) { v.animate().cancel(); if (saliendo.remove(v)) limpiar(v) }
        val salen = actuales.filter { it.alpha > 0.01f && it !in siguientes }
        ladoActual = ladoPendiente
        ladoPendiente = 0
        if (ladoActual != 0 && salen.isNotEmpty()) {
            // Carrusel: lo que se va sale de lado, desenfocándose, mientras la forma ya cambia de ancho.
            for (v in salen) {
                alCambiarVisible?.invoke(v, false)
                saliendo.add(v)
                v.setRenderEffect(desenfoque)
                v.animate().alpha(0f).translationX(-ladoActual * desplazamiento).scaleX(1f).scaleY(1f)
                    .setDuration(DURACION_SALIDA_LADO).setInterpolator(null).setUpdateListener(oyenteFundido)
                    .withEndAction { saliendo.remove(v); v.visibility = INVISIBLE; limpiar(v) }
                    .start()
            }
            morph()
            return
        }
        if (salen.isNotEmpty()) {
            // Primero se va el contenido, luego se mueve la forma.
            fundiendo = true
            for ((i, v) in salen.withIndex()) {
                alCambiarVisible?.invoke(v, false)
                val anim = v.animate().alpha(0f).scaleX(0.94f).scaleY(0.94f).setDuration(DURACION_SALIDA).withLayer().setInterpolator(null)
                    .setUpdateListener(oyenteFundido)
                if (i == salen.lastIndex) anim.withEndAction(iniciarMorph)
                anim.start()
            }
        } else {
            morph()
        }
    }

    private fun morph() {
        val d = destino ?: return
        visibility = VISIBLE
        ventana.crecer()

        for (v in actuales) if (v !in siguientes && v !in saliendo) {
            v.animate().cancel(); v.alpha = 0f; v.visibility = INVISIBLE
            alCambiarVisible?.invoke(v, false)
        }
        val nuevos = siguientes.filter { it !in actuales || it.alpha < 0.99f }
        for (v in nuevos) {
            v.alpha = 0f; v.visibility = VISIBLE
            if (ladoActual != 0) {
                // Entra por el otro lado, desenfocada, y se aclara al llegar.
                v.scaleX = 1f; v.scaleY = 1f
                v.translationX = ladoActual * desplazamiento
                v.setRenderEffect(desenfoque)
            } else { limpiar(v); v.scaleX = 0.92f; v.scaleY = 0.92f }
        }
        actuales = siguientes

        iniIzq = izq; iniDer = der; iniAlto = alto; iniBurbuja = burbuja; iniSup = sup
        iniTope = if (topeActual < 0f) geo.radioTarjeta else topeActual
        finTope = d.radioMax ?: geo.radioTarjeta
        finAlto = d.alto
        fundidoPendiente = nuevos.isNotEmpty()
        pendientesDeEntrar = nuevos
        val elastico = d.elastico
        for (r in listOf(resorteIzq, resorteDer, resorteAlto, resorteSup)) aplicarResorte(r.spring, elastico, d.sinRebote)
        // La burbuja brota con un rebote más elástico que el resto (al ocultarse, sin rebote).
        aplicarResorte(resorteBurbuja.spring, true, d.sinRebote)
        resorteIzq.animateToFinalPosition(d.izq)
        resorteDer.animateToFinalPosition(d.der)
        resorteAlto.animateToFinalPosition(d.alto)
        resorteSup.animateToFinalPosition(d.arriba ?: geo.arriba)
        resorteBurbuja.animateToFinalPosition(if (d.burbuja) 100f else 0f)
    }

    private var pendientesDeEntrar: List<View> = emptyList()

    // ---- Carrusel: el contenido sale y entra de lado con un leve desenfoque ----

    /** Lado de la próxima transición (+1 el nuevo entra por la derecha, -1 por la izquierda, 0 fundido normal). */
    private var ladoPendiente = 0
    /** Lado de la transición en curso (para la entrada). */
    private var ladoActual = 0
    /** Contenidos que se están yendo de lado (siguen visibles mientras la forma ya cambia). */
    private val saliendo = ArrayList<View>()
    private val desplazamiento = 22f * resources.displayMetrics.density
    /** Un solo efecto, creado una vez (no se crean objetos por cuadro). */
    private val desenfoque = android.graphics.RenderEffect.createBlurEffect(
        3.5f * resources.displayMetrics.density, 0f, android.graphics.Shader.TileMode.DECAL,
    )

    private fun limpiar(v: View) {
        v.translationX = 0f
        v.setRenderEffect(null)
    }

    private fun aplicarResorte(f: SpringForce, elastico: Boolean, sinRebote: Boolean = false) {
        resortes.aplicar(f)
        if (elastico) f.dampingRatio = min(f.dampingRatio, 0.52f)
        // Al ocultarse: misma rigidez (mismo ritmo), pero sin pasarse del tamaño final.
        if (sinRebote) f.dampingRatio = SpringForce.DAMPING_RATIO_NO_BOUNCY
    }

    private fun revisarFundido() {
        if (!fundidoPendiente) return
        val d = destino ?: return
        val faltaBurbuja = falta(burbuja, iniBurbuja, if (d.burbuja) 1f else 0f)
        if (falta(izq, iniIzq, d.izq) < UMBRAL_FUNDIDO && falta(der, iniDer, d.der) < UMBRAL_FUNDIDO &&
            falta(alto, iniAlto, d.alto) < UMBRAL_FUNDIDO && faltaBurbuja < UMBRAL_FUNDIDO &&
            falta(sup, iniSup, d.arriba ?: geo.arriba) < UMBRAL_FUNDIDO
        ) fundirEntrada()
    }

    private fun fundirEntrada() {
        fundidoPendiente = false
        val nuevos = pendientesDeEntrar
        if (nuevos.isEmpty()) return
        fundiendo = true
        val deLado = ladoActual != 0
        for ((i, v) in nuevos.withIndex()) {
            alCambiarVisible?.invoke(v, true)
            val anim = if (deLado) {
                v.animate().alpha(1f).translationX(0f).scaleX(1f).scaleY(1f).setDuration(DURACION_ENTRADA_LADO)
                    .setInterpolator(android.view.animation.DecelerateInterpolator(1.6f))
            } else {
                v.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(DURACION_ENTRADA).withLayer().setInterpolator(null)
            }
            anim.setUpdateListener(oyenteFundido)
            if (i == nuevos.lastIndex) {
                anim.withEndAction(if (deLado) Runnable { for (n in nuevos) n.setRenderEffect(null); finFundido.run() } else finFundido)
            }
            anim.start()
        }
    }

    private fun alTerminar() {
        if (fundidoPendiente) fundirEntrada()
        if (actuales.isEmpty()) {
            // Llegó a la cámara sin contenido: desaparece (y solo la cámara recibe toques, si hay accesos).
            visibility = INVISIBLE
            colocarZonaReposo()
            correrPendiente()
            return
        }
        ventana.ajustar(zonaVentanaToque())
        if (!fundidoPendiente) correrPendiente()
    }

    /** Isla oculta y quieta: la zona de la cámara recibe toques solo si hay accesos. */
    fun colocarZonaReposo() {
        val z = zonaReposo
        if (z != null) ventana.ajustar(z, reposo = true) else ventana.reposo()
    }

    /**
     * Corrimiento entre la ventana de toque y la forma: los toques llegan relativos a la ventana
     * y los contenidos los esperan relativos a la forma (x forma = x ventana + toqueDx).
     */
    var toqueDx = 0f; private set
    var toqueDy = 0f; private set

    /**
     * Zona de la ventana de toque al terminar una transición. Con la isla compacta incluye además
     * la zona amplia de la cámara (desde el borde superior): así deslizar de lado se toma a la
     * primera aunque el dedo empiece un poco más arriba o al costado de la píldora.
     */
    private fun zonaVentanaToque(): RectF {
        val z = zonaDeToque()
        val camara = zonaReposo
        if (camara != null && alto <= geo.altoPildora * 1.3f) z.union(camara)
        toqueDx = z.left - forma.rect.left
        toqueDy = z.top - forma.rect.top
        return z
    }

    /** Rectángulo que recibe toques: la pastilla y, si hay, la burbuja. */
    fun zonaDeToque(): RectF {
        val r = RectF(forma.rect)
        if (forma.burbujaR > 0.5f) r.right = max(r.right, forma.burbujaX + forma.burbujaR)
        return r
    }

    /** ¿El toque (relativo a la zona de toque) cayó en la burbuja? */
    fun enBurbuja(x: Float): Boolean = forma.burbujaR > 0.5f && x + zonaDeToque().left > forma.rect.right + geo.separacionBurbuja / 2f

    // ---- Ajustes y suspensión ----

    fun colores(c: com.geol.pixelcaps.config.Colores) {
        forma.colores(c.fondo, c.borde, c.grosorBorde)
        colorPuntos = c.texto
    }

    /** Quita todos los contenidos (antes de reconstruirlos con otra geometría). */
    fun quitarContenidos() {
        ocultarYa()
        removeAllViews()
    }

    private var pendiente: Runnable? = null

    /** Ejecuta [r] con la isla quieta: un cambio de ajustes nunca cae en medio de una animación. */
    fun cuandoQuieta(r: Runnable) {
        if (!calentando && !animando()) { pendiente = null; r.run() } else pendiente = r
    }

    private fun correrPendiente() {
        val p = pendiente ?: return
        if (calentando || animando()) return
        pendiente = null
        p.run()
    }

    /** Oculta al instante, sin animación (pantalla apagada, juego, pantalla completa…). */
    fun ocultarYa() {
        coreografo.removeFrameCallback(esperarFrecuencia)
        calentando = false
        resorteIzq.cancel(); resorteDer.cancel(); resorteAlto.cancel(); resorteBurbuja.cancel(); resorteSup.cancel()
        for (v in actuales + saliendo) {
            v.animate().cancel(); v.alpha = 0f; v.visibility = INVISIBLE; limpiar(v)
            alCambiarVisible?.invoke(v, false)
        }
        saliendo.clear(); ladoPendiente = 0; ladoActual = 0
        esconderPuntos(inmediato = true)
        actuales = emptyList(); siguientes = emptyList(); destino = null
        fundiendo = false; fundidoPendiente = false
        visibility = INVISIBLE
        ponerEnReposo()
        ventana.reposo()
    }

    // ---- Puntitos de posición del carrusel (debajo de la isla, 1,5 s tras cada cambio) ----

    private var nPuntos = 0
    private var iPunto = 0
    private var alfaPuntos = 0f
    private val pinturaPunto = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
    private val pinturaFondoPuntos = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
    private val rectPuntos = RectF()
    private val animPuntos = android.animation.ValueAnimator().apply {
        addUpdateListener { alfaPuntos = it.animatedValue as Float; invalidate() }
    }
    private val apagarPuntos = Runnable { esconderPuntos(inmediato = false) }

    /** Muestra [n] puntitos con el [i] resaltado y los esconde a los [ms]. */
    fun puntos(n: Int, i: Int, ms: Long) {
        nPuntos = n; iPunto = i
        removeCallbacks(apagarPuntos)
        animPuntos.cancel()
        animPuntos.setFloatValues(alfaPuntos, 1f); animPuntos.duration = 140; animPuntos.start()
        postDelayed(apagarPuntos, ms)
    }

    private fun esconderPuntos(inmediato: Boolean) {
        removeCallbacks(apagarPuntos)
        animPuntos.cancel()
        if (inmediato || alfaPuntos <= 0f) { alfaPuntos = 0f; invalidate(); return }
        animPuntos.setFloatValues(alfaPuntos, 0f); animPuntos.duration = 220; animPuntos.start()
    }

    override fun dispatchDraw(c: android.graphics.Canvas) {
        super.dispatchDraw(c)
        if (alfaPuntos <= 0.01f || nPuntos < 2) return
        val d = resources.displayMetrics.density
        val radio = 2.6f * d
        val paso = 9f * d
        val ancho = paso * (nPuntos - 1) + radio * 2 + 12f * d
        val cy = sup + alto + 9f * d
        val cx = (izq + der) / 2f
        // Cápsula del color de la isla: los puntitos se leen sobre cualquier fondo.
        rectPuntos.set(cx - ancho / 2f, cy - radio - 4f * d, cx + ancho / 2f, cy + radio + 4f * d)
        pinturaFondoPuntos.color = forma.colorFondo
        pinturaFondoPuntos.alpha = (255 * alfaPuntos).toInt()
        c.drawRoundRect(rectPuntos, rectPuntos.height() / 2f, rectPuntos.height() / 2f, pinturaFondoPuntos)
        var x = cx - paso * (nPuntos - 1) / 2f
        for (k in 0 until nPuntos) {
            pinturaPunto.color = colorPuntos
            pinturaPunto.alpha = ((if (k == iPunto) 255 else 90) * alfaPuntos).toInt()
            c.drawCircle(x, cy, radio, pinturaPunto)
            x += paso
        }
    }

    private var colorPuntos = 0xFFFFFFFF.toInt()

    private fun actualizarForma() {
        val t = if (kotlin.math.abs(finAlto - iniAlto) < 0.5f) 1f else ((alto - iniAlto) / (finAlto - iniAlto)).coerceIn(0f, 1f)
        val tope = if (finTope < 0f) geo.radioTarjeta else iniTope + (finTope - iniTope) * t
        topeActual = tope
        val r = min(alto * 0.5f, tope)
        val b = burbuja.coerceAtLeast(0f)
        val radioB = geo.diametroBurbuja / 2f * b
        // La burbuja nace en el borde derecho de la pastilla y se separa mientras crece.
        val bx = der + (geo.separacionBurbuja + geo.diametroBurbuja / 2f) * b
        val by = geo.arriba + geo.altoPildora / 2f
        val union = (1f - b * 1.4f).coerceIn(0f, 1f)
        forma.fijar(izq, sup, der, alto, r, bx, by, radioB, union)
    }

    private companion object {
        const val DURACION_SALIDA = 100L
        const val DURACION_ENTRADA = 180L
        const val DURACION_SALIDA_LADO = 130L
        const val DURACION_ENTRADA_LADO = 220L
        /** El contenido empieza a aparecer cuando falta menos del 20 % del recorrido. */
        const val UMBRAL_FUNDIDO = 0.2f
        const val INTERVALO_120 = 9_000_000L
        const val MAX_CUADROS_CALENTAR = 4

        fun falta(v: Float, inicio: Float, fin: Float): Float {
            val total = abs(fin - inicio)
            return if (total < 1f && abs(fin - inicio) < 0.01f) 0f else if (total < 1e-3f) 0f else abs(v - fin) / total
        }

        val IZQ = object : FloatPropertyCompat<VistaIsla>("izq") {
            override fun getValue(v: VistaIsla) = v.izq
            override fun setValue(v: VistaIsla, valor: Float) { v.izq = valor; v.actualizarForma() }
        }
        val DER = object : FloatPropertyCompat<VistaIsla>("der") {
            override fun getValue(v: VistaIsla) = v.der
            override fun setValue(v: VistaIsla, valor: Float) { v.der = valor; v.actualizarForma() }
        }
        val ALTO = object : FloatPropertyCompat<VistaIsla>("alto") {
            override fun getValue(v: VistaIsla) = v.alto
            override fun setValue(v: VistaIsla, valor: Float) { v.alto = valor; v.actualizarForma() }
        }
        val SUP = object : FloatPropertyCompat<VistaIsla>("sup") {
            override fun getValue(v: VistaIsla) = v.sup
            override fun setValue(v: VistaIsla, valor: Float) { v.sup = valor; v.actualizarForma() }
        }
        val BURBUJA = object : FloatPropertyCompat<VistaIsla>("burbuja") {
            override fun getValue(v: VistaIsla) = v.burbuja * 100f
            override fun setValue(v: VistaIsla, valor: Float) { v.burbuja = valor / 100f; v.actualizarForma() }
        }
    }
}
