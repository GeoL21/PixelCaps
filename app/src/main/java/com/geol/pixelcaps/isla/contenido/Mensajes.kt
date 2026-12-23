package com.geol.pixelcaps.isla.contenido

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Outline
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.isVisible
import com.geol.pixelcaps.R
import com.geol.pixelcaps.config.AppIsla
import com.geol.pixelcaps.config.Recursos
import com.geol.pixelcaps.estado.Mensaje
import com.geol.pixelcaps.estado.Mensajes
import com.geol.pixelcaps.isla.BordesIsla
import com.geol.pixelcaps.isla.Disposicion
import com.geol.pixelcaps.isla.Forma
import com.geol.pixelcaps.isla.Geometria

/** Colores de los mensajes en la isla (los de la referencia). */
internal object ColMsj {
    const val LILA = 0xFFCFBEF7.toInt()
    const val TINTA = 0xFF21182F.toInt()
    const val GRIS = 0xFF28262C.toInt()
    const val TEXTO2 = 0xFFBDB8C6.toInt()
    const val HORA = 0xFF8E8A96.toInt()
    const val MAS = 0xFFA9A5B0.toInt()
    const val BORDE_CHIP = 0xFF3A3842.toInt()
    const val TEXTO_CHIP = 0xFFE8E6EC.toInt()
    const val VERDE = 0xFF1FAA59.toInt()
    const val ROJO = 0xFFE5484D.toInt()
    /** Cronómetro de la llamada en la compacta. */
    const val VERDE_TIEMPO = 0xFF3DDC84.toInt()
    const val BLANCO = 0xFFFFFFFF.toInt()
    const val NEGRO = 0xFF000000.toInt()
}

internal fun Context.px(v: Float) = v * resources.displayMetrics.density

/** Texto con el peso de la referencia (500 normal, 700 negrita). */
internal fun textoMsj(ctx: Context, sp: Float, color: Int, peso: Int, lineas: Int = 1) = TextView(ctx).apply {
    textSize = sp
    setTextColor(color)
    typeface = Typeface.create(Typeface.DEFAULT, peso, false)
    maxLines = lineas
    isSingleLine = lineas == 1
    ellipsize = TextUtils.TruncateAt.END
    includeFontPadding = false
}

/** Iniciales del contacto (hasta 2), como en la referencia. */
internal fun iniciales(nombre: String): String =
    nombre.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.take(2)
        .joinToString("") { it.substring(0, it.offsetByCodePoints(0, 1)) }.uppercase()

/** Círculo de color de la app con su ícono (contador, avatar). */
internal fun insignia(ctx: Context, lado: Int, anillo: Int = 0) = ImageView(ctx).apply {
    scaleType = ImageView.ScaleType.FIT_CENTER
    background = GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        if (anillo > 0) setStroke(anillo, ColMsj.NEGRO)
    }
    val p = anillo + (lado - 2 * anillo) / 5
    setPadding(p, p, p, p)
    tag = intArrayOf(p, anillo)
    imageTintList = ColorStateList.valueOf(ColMsj.BLANCO)
}

internal fun ImageView.app(a: AppIsla) {
    val (p, _) = (tag as? IntArray) ?: intArrayOf(paddingLeft, 0)
    setPadding(p, p, p, p)
    clipToOutline = false
    imageTintList = ColorStateList.valueOf(ColMsj.BLANCO)
    setImageResource(a.icono)
    (background as GradientDrawable).setColor(a.color)
}

/** Insignia de un mensaje: las apps agregadas muestran su ícono real, recortado en círculo. */
internal fun ImageView.app(m: Mensaje) {
    if (m.app != AppIsla.OTRA) { app(m.app); return }
    val icono = com.geol.pixelcaps.config.AppsExtra.icono(context, m.paquete)?.let { it.constantState?.newDrawable()?.mutate() ?: it }
    if (icono == null) { app(AppIsla.OTRA); return }
    val (_, anillo) = (tag as? IntArray) ?: intArrayOf(0, 0)
    setPadding(anillo, anillo, anillo, anillo)
    imageTintList = null
    setImageDrawable(icono)
    (background as GradientDrawable).setColor(ColMsj.NEGRO)
    clipToOutline = true
}

/** Color de la app del mensaje (el de la marca o, en las agregadas, el dominante de su ícono). */
internal fun colorDe(ctx: Context, m: Mensaje): Int =
    if (m.app == AppIsla.OTRA) com.geol.pixelcaps.config.AppsExtra.color(ctx, m.paquete) else m.app.color

/**
 * Avatar de 46 dp (foto del contacto o iniciales sobre lila) con el ícono de la app de 20 dp abajo
 * a la derecha, separado por un anillo negro de 3 dp.
 */
internal class Avatar(private val ctx: Context) {
    private val lado = ctx.dp(46f)
    private val foto = ImageView(ctx).apply {
        scaleType = ImageView.ScaleType.CENTER_CROP
        clipToOutline = true
        outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(v: View, o: Outline) = o.setOval(0, 0, v.width, v.height)
        }
    }
    private val letras = textoMsj(ctx, 17f, ColMsj.TINTA, 700).apply {
        gravity = Gravity.CENTER
        background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(ColMsj.LILA) }
    }
    private val anillo = ctx.dp(3f)
    private val chapa = insignia(ctx, ctx.dp(20f) + 2 * anillo, anillo)
    val vista: View = FrameLayout(ctx).apply {
        clipChildren = false
        addView(letras, FrameLayout.LayoutParams(lado, lado))
        addView(foto, FrameLayout.LayoutParams(lado, lado))
        val c = ctx.dp(20f) + 2 * anillo
        // La chapa sobresale 4 dp abajo y a la derecha (más el anillo).
        addView(chapa, FrameLayout.LayoutParams(c, c).apply {
            leftMargin = lado + ctx.dp(4f) - ctx.dp(20f) - anillo
            topMargin = lado + ctx.dp(4f) - ctx.dp(20f) - anillo
        })
    }
    /** Medida que ocupa (con la chapa). */
    val medida = lado + ctx.dp(4f) + anillo

    fun mostrar(m: Mensaje) { mostrar(m.quien, m.foto, m.app); chapa.app(m) }

    fun mostrar(quien: String, icono: android.graphics.drawable.Icon?, app: AppIsla) {
        letras.text = iniciales(quien)
        val d = runCatching { icono?.loadDrawable(ctx) }.getOrNull()
        foto.setImageDrawable(d)
        foto.visibility = if (d != null) View.VISIBLE else View.GONE
        chapa.app(app)
    }

    /** Sin persona: un ícono blanco sobre un círculo de [color] (aviso de notificación doble). */
    fun mostrarIcono(res: Int, color: Int) {
        letras.text = ""
        (letras.background as GradientDrawable).setColor(color)
        foto.setImageResource(res)
        foto.imageTintList = ColorStateList.valueOf(ColMsj.BLANCO)
        foto.scaleType = ImageView.ScaleType.CENTER_INSIDE
        val pd = ctx.dp(12f); foto.setPadding(pd, pd, pd, pd)
        foto.visibility = View.VISIBLE
        chapa.visibility = View.GONE
    }
}

/** Botón de la isla: [alto] dp, con su fondo concéntrico. */
internal fun boton(ctx: Context, texto: String, fondo: Int, color: Int) = textoMsj(ctx, 14f, color, 500).apply {
    this.text = texto
    gravity = Gravity.CENTER
    setPadding(ctx.dp(8f), 0, ctx.dp(8f), 0)
    background = GradientDrawable().apply { setColor(fondo) }
}

/** Dos botones de [altoDp] lado a lado: dos cápsulas redondas en ambos extremos, separadas. */
internal fun parDeBotones(ctx: Context, altoDp: Float, izq: View, der: View, colorIzq: Int, colorDer: Int): LinearLayout {
    val alto = ctx.px(altoDp)
    izq.background = BordesIsla.capsula(colorIzq, alto)
    der.background = BordesIsla.capsula(colorDer, alto)
    return fila(ctx).apply {
        addView(izq, LinearLayout.LayoutParams(0, alto.toInt(), 1f))
        addView(der, LinearLayout.LayoutParams(0, alto.toInt(), 1f).apply { leftMargin = ctx.dp(BordesIsla.SEPARACION_DP) })
    }
}

/**
 * Alto de la fila de arriba de las tarjetas: el avatar, o el título más 2 líneas de texto medidas
 * con su letra real (lo que sea mayor), para que la segunda línea nunca quede cortada.
 */
internal fun altoEncabezado(ctx: Context, avatar: Avatar, titulo: TextView, texto: TextView) =
    // ×1,25: se mide con la letra del sistema y la isla usa Google Sans Flex, que es más alta.
    maxOf(avatar.medida, ((titulo.lineHeight + texto.lineHeight * 2) * 1.25f).toInt() + ctx.dp(6f))

// ---------------- Compacta: ícono de la app y contador ----------------

/**
 * Isla compacta: el ícono de la app del último mensaje y el contador. Respeta el ancho y el grosor
 * elegidos en Posición (la misma forma alargada que las demás píldoras).
 */
class PildoraMensajes(private val ctx: Context, geo: Geometria, private val alTocar: () -> Unit) : Contenido() {
    private val disp = geo.larga(2.4f)
    override val forma = Forma(disp.ancho, disp.alto)
    override fun disposicion(g: Geometria): Disposicion = disp
    private val icono = insignia(ctx, ctx.dp(24f))
    private val contador = textoMsj(ctx, 13f, ColMsj.TINTA, 700).apply {
        gravity = Gravity.CENTER
        minWidth = ctx.dp(24f)
        setPadding(ctx.dp(7f), 0, ctx.dp(7f), 0)
        background = GradientDrawable().apply { setColor(ColMsj.LILA); cornerRadius = ctx.px(11f) }
    }
    override val vista: View = FrameLayout(ctx).apply {
        // Concéntrico: el margen a cada lado es el mismo que arriba y abajo.
        val m = ((geo.altoPildora - ctx.px(24f)) / 2f).toInt()
        addView(icono, FrameLayout.LayoutParams(ctx.dp(24f), ctx.dp(24f), Gravity.START or Gravity.CENTER_VERTICAL).apply { marginStart = m })
        addView(contador, FrameLayout.LayoutParams(-2, ctx.dp(22f), Gravity.END or Gravity.CENTER_VERTICAL).apply { marginEnd = m })
    }

    fun mostrar(m: Mensajes) {
        icono.app(m.ultimo)
        contador.text = if (m.lista.size > 99) "99+" else m.lista.size.toString()
        // "Al tocar": contador sobre blanco al 12 % con el número del color de la app.
        val alTocar = com.geol.pixelcaps.config.Config.actual.modoExpansion == com.geol.pixelcaps.config.ModoExpansion.AL_TOCAR
        (contador.background as GradientDrawable).setColor(if (alTocar) 0x1FFFFFFF else ColMsj.LILA)
        contador.setTextColor(if (alTocar) colorDe(ctx, m.ultimo) else ColMsj.TINTA)
    }

    override fun tocar(x: Float, y: Float) = alTocar()
}

// ---------------- Expandida: el mensaje, "Enviado" o "No se pudo enviar" ----------------

/** Resultado de responder, que la tarjeta muestra un momento. */
sealed interface Resultado {
    class Enviado(val nombre: String) : Resultado
    class Fallo(val mensaje: Mensaje) : Resultado
}

/**
 * Isla expandida (ancho elegido): avatar, nombre, "ahora", "+N más" y texto en 2 líneas. Con el
 * cierre manual, además la X a la derecha. Un toque en el resto abre el chat.
 */
class TarjetaMensaje(
    private val ctx: Context,
    geo: Geometria,
    private val alResponder: (Mensaje) -> Unit,
    private val alLeer: () -> Unit,
    private val alAbrirChat: (Mensaje) -> Unit,
    private val alCerrar: () -> Unit,
    /** La X: cierra solo la conversación que se ve. */
    private val alEquis: (Mensaje) -> Unit,
) : Contenido() {
    private val margen = ctx.dp(BordesIsla.MARGEN_INTERIOR_DP)
    private val avatar = Avatar(ctx)
    private val nombre = textoMsj(ctx, 16f, ColMsj.BLANCO, 700)
    private val mas = textoMsj(ctx, 13f, ColMsj.MAS, 500)
    private val texto = textoMsj(ctx, 14f, ColMsj.TEXTO2, 500, lineas = 2).apply {
        setLineSpacing(0f, 1.15f)
        maxLines = 2 // de verdad 2, con "…" (textoMsj lo pierde al fijar isSingleLine después)
    }
    private val altoArriba = altoEncabezado(ctx, avatar, nombre, texto)
    // Sin botones (2.3.0): un toque en cualquier parte abre el chat en la app.
    private val disp = geo.notificacion(geo.despejeMensaje + altoArriba + ctx.px(14f))
    override val forma = Forma(disp.ancho, disp.alto)
    override fun disposicion(g: Geometria): Disposicion = disp

    private val ahora = textoMsj(ctx, 13f, ColMsj.HORA, 500).apply { text = ctx.getString(R.string.msj_ahora) }
    /** Cierre manual: "· ahora" al lado del nombre (a la derecha va la X). */
    private val ahoraJunto = textoMsj(ctx, 13f, ColMsj.HORA, 500).apply { text = ctx.getString(R.string.msj_junto_ahora, ctx.getString(R.string.msj_ahora)) }
    /** Cierre manual: X redonda que cierra solo esta conversación. */
    private val equis = ImageView(ctx).apply {
        setImageResource(R.drawable.tb_x)
        imageTintList = ColorStateList.valueOf(ColMsj.BLANCO)
        background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(ColMsj.GRIS) }
        val p = ctx.dp(12f); setPadding(p, p, p, p)
        contentDescription = ctx.getString(R.string.msj_cerrar)
    }

    /** Nombre, "· ahora", "+N más" y el texto. */
    private val bloque = columna(ctx).apply {
        setPadding(ctx.dp(12f), 0, ctx.dp(8f), 0)
        // El nombre es el único con peso: si no cabe todo, solo él se acorta (con "…").
        addView(fila(ctx).apply {
            addView(nombre, LinearLayout.LayoutParams(-2, -2, 1f))
            addView(ahoraJunto, LinearLayout.LayoutParams(-2, -2).apply { marginStart = ctx.dp(5f) })
            addView(mas, LinearLayout.LayoutParams(-2, -2).apply { marginStart = ctx.dp(6f) })
        }, LinearLayout.LayoutParams(-2, -2))
        addView(texto, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ctx.dp(3f) })
    }

    /**
     * El bloque de texto manda: empieza arriba, justo debajo de la cámara, y el avatar y la X (que
     * van a los lados de la cámara) se centran con él, aunque para eso suban por encima.
     */
    private val mensaje = object : LinearLayout(ctx) {
        private val circuloAvatar = ctx.dp(46f)
        override fun onLayout(cambio: Boolean, l: Int, t: Int, r: Int, b: Int) {
            super.onLayout(cambio, l, t, r, b)
            val centro = bloque.top + bloque.height / 2
            avatar.vista.offsetTopAndBottom(centro - circuloAvatar / 2 - avatar.vista.top)
            if (equis.visibility != View.GONE) equis.offsetTopAndBottom(centro - equis.height / 2 - equis.top)
        }
    }.apply {
        gravity = Gravity.TOP
        clipChildren = false
        clipToPadding = false
        addView(avatar.vista, LinearLayout.LayoutParams(avatar.medida, avatar.medida))
        addView(bloque, pesoUno())
        addView(ahora)
        addView(equis, LinearLayout.LayoutParams(ctx.dp(44f), ctx.dp(44f)))
    }

    /** Ancho de la fila del nombre con la X a la derecha. */
    private val anchoFila = disp.ancho - 2 * margen - avatar.medida - ctx.dp(12f) - ctx.dp(8f) - ctx.dp(44f)

    // "Enviado a X" (círculo verde con check) o "No se pudo enviar" con "Abrir chat".
    private val circulo = ImageView(ctx).apply {
        setImageResource(R.drawable.tb_check)
        imageTintList = ColorStateList.valueOf(ColMsj.BLANCO)
        background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(ColMsj.VERDE) }
        val p = ctx.dp(6f); setPadding(p, p, p, p)
    }
    private val textoResultado = textoMsj(ctx, 17f, ColMsj.BLANCO, 500)
    private val abrirChat = boton(ctx, ctx.getString(R.string.msj_abrir_chat), ColMsj.LILA, ColMsj.TINTA).apply {
        setPadding(ctx.dp(20f), 0, ctx.dp(20f), 0)
        background = BordesIsla.capsula(ColMsj.LILA, ctx.px(36f))
    }
    private val resultado = columna(ctx).apply {
        gravity = Gravity.CENTER
        addView(fila(ctx).apply {
            gravity = Gravity.CENTER
            addView(circulo, LinearLayout.LayoutParams(ctx.dp(30f), ctx.dp(30f)))
            addView(textoResultado, LinearLayout.LayoutParams(-2, -2).apply { marginStart = ctx.dp(10f) })
        })
        addView(abrirChat, LinearLayout.LayoutParams(-2, ctx.dp(36f)).apply { topMargin = ctx.dp(12f) })
    }

    override val vista: View = FrameLayout(ctx).apply {
        setPadding(margen, geo.despejeMensaje.toInt(), margen, ctx.dp(14f))
        clipChildren = false
        clipToPadding = false
        addView(mensaje, FrameLayout.LayoutParams(-1, altoArriba))
        addView(resultado, FrameLayout.LayoutParams(-1, -1))
    }

    private var actual: Mensaje? = null
    private var fallo: Mensaje? = null

    fun mostrar(m: Mensajes) {
        val u = m.ultimo
        actual = u; fallo = null
        avatar.mostrar(u)
        nombre.text = u.quien
        mas.text = if (m.lista.size > 1) ctx.getString(R.string.msj_mas, m.lista.size - 1) else ""
        mas.visibility = if (m.lista.size > 1) View.VISIBLE else View.GONE
        texto.text = u.texto
        val manual = com.geol.pixelcaps.config.Config.actual.cierreMensajes == com.geol.pixelcaps.config.CierreMensajes.MANUAL
        equis.isVisible = manual; ahora.isVisible = !manual
        // Con letra muy grande o la tarjeta angosta, "· ahora" cede su lugar para que el nombre se lea.
        val restoFila = anchoFila - ahoraJunto.paint.measureText(ahoraJunto.text.toString()) - ctx.dp(5f) -
            (if (mas.isVisible) mas.paint.measureText(mas.text.toString()) + ctx.dp(6f) else 0f)
        ahoraJunto.isVisible = manual && restoFila >= minOf(nombre.paint.measureText(u.quien), ctx.px(60f))
        mensaje.visibility = View.VISIBLE; resultado.visibility = View.GONE
    }

    fun mostrar(r: Resultado) {
        mensaje.visibility = View.INVISIBLE; resultado.visibility = View.VISIBLE
        when (r) {
            is Resultado.Enviado -> {
                fallo = null
                circulo.setImageResource(R.drawable.tb_check)
                (circulo.background as GradientDrawable).setColor(ColMsj.VERDE)
                textoResultado.text = ctx.getString(R.string.msj_enviado_a, r.nombre)
                abrirChat.visibility = View.GONE
            }
            is Resultado.Fallo -> {
                fallo = r.mensaje
                circulo.setImageResource(R.drawable.tb_x)
                (circulo.background as GradientDrawable).setColor(ColMsj.ROJO)
                textoResultado.text = ctx.getString(R.string.msj_no_enviado)
                abrirChat.visibility = if (r.mensaje.abrir != null) View.VISIBLE else View.GONE
            }
        }
    }

    override fun aplicar(r: Recursos) {
        super.aplicar(r)
        nombre.typeface = Typeface.create(r.tipoPrincipal, 700, false)
        for (t in listOf(texto, mas, ahora, ahoraJunto, textoResultado, abrirChat)) t.typeface = Typeface.create(r.tipoPrincipal, 500, false)
    }

    override fun tocar(x: Float, y: Float) {
        val extra = ctx.dp(4f)
        val f = fallo
        when {
            f != null && abrirChat.isVisible && dentro(abrirChat, vista, x, y, extra) -> alAbrirChat(f)
            resultado.isVisible -> alCerrar()
            equis.isVisible && dentro(equis, vista, x, y, extra) -> actual?.let(alEquis)
            // Toque en cualquier lugar de la tarjeta: abre el chat en la app (como la notificación).
            else -> actual?.takeIf { it.abrir != null }?.let(alAbrirChat) ?: alCerrar()
        }
    }
}

// ---------------- Respuesta: sugerencias, campo y enviar ----------------

/**
 * Isla para responder (más alta): avatar, nombre y último mensaje en 1 línea, "X" para cancelar,
 * respuestas rápidas en píldoras y el campo con el botón de enviar (grupo unido). Esta vista sí
 * recibe toques y teclado directamente: la ventana de la isla se vuelve enfocable solo mientras se
 * responde. Lo escrito solo vive en el campo y se borra al terminar.
 */
class TarjetaRespuesta(
    private val ctx: Context,
    geo: Geometria,
    /** (texto, eligió una sugerencia). */
    private val alEnviar: (String, Boolean) -> Unit,
    private val alCancelar: () -> Unit,
) : Contenido() {
    private val margen = ctx.dp(BordesIsla.MARGEN_INTERIOR_DP)
    private val avatar = Avatar(ctx)
    private val disp = geo.notificacion(
        geo.despejeCamara + avatar.medida + ctx.px(10f + 32f + 10f + 44f + 14f),
    )
    override val forma = Forma(disp.ancho, disp.alto)
    override fun disposicion(g: Geometria): Disposicion = disp

    private val nombre = textoMsj(ctx, 16f, ColMsj.BLANCO, 700)
    private val texto = textoMsj(ctx, 14f, ColMsj.TEXTO2, 500)
    private val cerrar = ImageView(ctx).apply {
        setImageResource(R.drawable.tb_x)
        imageTintList = ColorStateList.valueOf(ColMsj.TEXTO2)
        background = GradientDrawable().apply { setColor(ColMsj.GRIS); cornerRadius = ctx.px(16f) }
        val p = ctx.dp(8f); setPadding(p, p, p, p)
        contentDescription = ctx.getString(R.string.msj_cancelar)
        setOnClickListener { alCancelar() }
    }
    private val chips = fila(ctx)
    private val desliza = HorizontalScrollView(ctx).apply {
        isHorizontalScrollBarEnabled = false
        overScrollMode = View.OVER_SCROLL_NEVER
        addView(chips, ViewGroup.LayoutParams(-2, ctx.dp(32f)))
    }
    private val altoCampo = ctx.px(44f)
    /** Dos píldoras separadas: el campo, redondo en ambos extremos, y el botón, un círculo. */
    private val fondoCampo = GradientDrawable().apply { setColor(ColMsj.GRIS); cornerRadius = altoCampo / 2f }
    private var nombreActual = ""
    val campo = EditText(ctx).apply {
        background = fondoCampo
        setTextColor(ColMsj.BLANCO)
        setHintTextColor(ColMsj.HORA)
        textSize = 16f
        isSingleLine = true
        imeOptions = EditorInfo.IME_ACTION_SEND or EditorInfo.IME_FLAG_NO_EXTRACT_UI
        inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or
            android.text.InputType.TYPE_TEXT_FLAG_AUTO_CORRECT
        setPadding(ctx.dp(16f), 0, ctx.dp(16f), 0)
        // No se guarda en el estado de la vista (ni en ningún otro lado).
        isSaveEnabled = false
        setOnEditorActionListener { _, accion, e ->
            val enter = e?.keyCode == android.view.KeyEvent.KEYCODE_ENTER && e.action == android.view.KeyEvent.ACTION_DOWN
            if (accion == EditorInfo.IME_ACTION_SEND || enter) { alEnviar(text.toString(), false); true } else false
        }
        setOnFocusChangeListener { _, _ -> borde() }
        addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: android.text.Editable?) {
                if (vacio) { vacio = false; hint = ctx.getString(R.string.msj_responder_a, nombreActual); borde() }
            }
        })
    }
    private var vacio = false
    private val enviar = ImageView(ctx).apply {
        setImageResource(R.drawable.tb_send)
        imageTintList = ColorStateList.valueOf(ColMsj.TINTA)
        background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(ColMsj.LILA) }
        val p = ctx.dp(12f); setPadding(p, p, p, p)
        contentDescription = ctx.getString(R.string.msj_enviar)
        setOnClickListener { alEnviar(campo.text.toString(), false) }
    }

    override val vista: View = columna(ctx).apply {
        setPadding(margen, geo.despejeCamara.toInt(), margen, ctx.dp(14f))
        // Los toques en la tarjeta (fuera de los botones) no cuentan como "fuera".
        isClickable = true
        addView(fila(ctx).apply {
            gravity = Gravity.TOP
            addView(avatar.vista, LinearLayout.LayoutParams(avatar.medida, avatar.medida))
            addView(columna(ctx).apply {
                setPadding(ctx.dp(12f), ctx.dp(1f), ctx.dp(8f), 0)
                addView(nombre)
                addView(texto, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ctx.dp(3f) })
            }, pesoUno())
            addView(cerrar, LinearLayout.LayoutParams(ctx.dp(32f), ctx.dp(32f)))
        })
        addView(desliza, LinearLayout.LayoutParams(-1, ctx.dp(32f)).apply { topMargin = ctx.dp(10f) })
        addView(fila(ctx).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(campo, LinearLayout.LayoutParams(0, altoCampo.toInt(), 1f))
            addView(enviar, LinearLayout.LayoutParams(altoCampo.toInt(), altoCampo.toInt()).apply { leftMargin = ctx.dp(8f) })
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ctx.dp(10f) })
    }

    private fun borde() {
        val c = when { vacio -> ColMsj.ROJO; campo.isFocused -> ColMsj.LILA; else -> 0 }
        fondoCampo.setStroke(if (c != 0) ctx.dp(2f) else 0, c)
    }

    fun preparar(m: Mensaje, porDefecto: List<String>) {
        avatar.mostrar(m)
        nombre.text = m.quien
        texto.text = m.texto
        nombreActual = m.quien
        vacio = false
        campo.setText("")
        campo.hint = ctx.getString(R.string.msj_responder_a, m.quien)
        borde()
        chips.removeAllViews()
        val lista = m.sugerencias.map { it.toString() }.filter { it.isNotBlank() }.ifEmpty { porDefecto }
        for ((i, s) in lista.withIndex()) {
            chips.addView(textoMsj(ctx, 14f, ColMsj.TEXTO_CHIP, 500).apply {
                text = s
                gravity = Gravity.CENTER
                setPadding(ctx.dp(14f), 0, ctx.dp(14f), 0)
                background = GradientDrawable().apply { cornerRadius = ctx.px(16f); setStroke(ctx.dp(1f), ColMsj.BORDE_CHIP) }
                setOnClickListener { alEnviar(s, true) }
            }, LinearLayout.LayoutParams(-2, ctx.dp(32f)).apply { if (i > 0) leftMargin = ctx.dp(6f) })
        }
        desliza.scrollTo(0, 0)
    }

    /** Campo vacío: borde rojo y "Escribe un mensaje primero" (se limpia al escribir). */
    fun avisarVacio() {
        vacio = true
        campo.hint = ctx.getString(R.string.msj_escribe_primero)
        borde()
        campo.requestFocus()
    }

    /** Enfoca el campo y muestra el teclado (con la ventana ya enfocable). */
    fun enfocar() {
        campo.requestFocus()
        val imm = ctx.getSystemService(InputMethodManager::class.java)
        campo.windowInsetsController?.show(android.view.WindowInsets.Type.ime())
        imm?.showSoftInput(campo, InputMethodManager.SHOW_IMPLICIT)
    }

    /** Oculta el teclado y borra lo escrito (no queda en ningún lado). */
    fun limpiar() {
        val imm = ctx.getSystemService(InputMethodManager::class.java)
        imm?.hideSoftInputFromWindow(campo.windowToken, 0)
        campo.clearFocus()
        campo.setText("")
        vacio = false
        borde()
    }

    override fun aplicar(r: Recursos) {
        super.aplicar(r)
        nombre.typeface = Typeface.create(r.tipoPrincipal, 700, false)
        texto.typeface = Typeface.create(r.tipoPrincipal, 500, false)
        campo.typeface = Typeface.create(r.tipoPrincipal, 400, false)
        fondoCampo.setColor(BordesIsla.inactivo(r, ColMsj.GRIS))
        (cerrar.background as? GradientDrawable)?.setColor(BordesIsla.inactivo(r, ColMsj.GRIS))
    }
}
