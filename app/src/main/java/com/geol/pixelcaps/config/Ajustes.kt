package com.geol.pixelcaps.config

import com.geol.pixelcaps.estado.Dato
import com.geol.pixelcaps.estado.TipoEstado
import org.json.JSONArray
import org.json.JSONObject

/** Fuentes: Google Sans Flex incluida (licencia OFL), la del sistema y una importada. */
enum class Fuente(val archivo: String?) {
    GOOGLE_SANS_FLEX("fuentes/GoogleSansFlex.ttf"),
    SISTEMA(null),
    PROPIA(null),
}

/** Colores del ícono de un estado. Con [marca], se usa el color de la app (Telegram, WhatsApp…). */
data class ColoresIcono(val fondo: Int, val icono: Int, val marca: Boolean = false)

/** Los colores que se guardan en una paleta con nombre. */
data class Colores(
    val fondo: Int = 0xFF000000.toInt(),
    val borde: Int = 0xFF1F1F1F.toInt(),
    /** Grosor del borde en píxeles (0 = sin borde). */
    val grosorBorde: Float = 1f,
    val texto: Int = 0xFFFFFFFF.toInt(),
    val texto2: Int = 0xFFB3B3B3.toInt(),
    val acento: Int = 0xFFE8A0B4.toInt(),
    val pista: Int = 0x52E8A0B4,
    val iconos: Map<TipoEstado, ColoresIcono> = ICONOS_POR_DEFECTO,
) {
    fun icono(t: TipoEstado) = iconos[t] ?: ICONOS_POR_DEFECTO.getValue(t)

    companion object {
        const val VINO = 0xFF3A1622.toInt()
        const val ROSA = 0xFFE8A0B4.toInt()
        val ICONOS_POR_DEFECTO: Map<TipoEstado, ColoresIcono> = TipoEstado.entries.associateWith {
            when (it) {
                else -> ColoresIcono(VINO, ROSA)
            }
        }
    }
}

data class PaletaGuardada(val nombre: String, val colores: Colores)

/** Apariencia de la app de configuración (la isla siempre es negra AMOLED). */
enum class ModoApp(@androidx.annotation.StringRes val nombre: Int) {
    CLARO(com.geol.pixelcaps.R.string.modo_claro),
    OSCURO(com.geol.pixelcaps.R.string.modo_oscuro),
    SISTEMA(com.geol.pixelcaps.R.string.modo_sistema_largo),
}

/** De dónde sale la paleta: del fondo de pantalla (Material You) o de un color favorito. */
enum class OrigenColor { FONDO, FAVORITO }

/** Claves de los colores que el usuario fijó a mano (el resto sigue a la paleta). */
object Clave {
    const val TEXTO = "texto"
    const val TEXTO2 = "texto2"
    const val ACENTO = "acento"
    const val PISTA = "pista"
    fun iconoFondo(t: TipoEstado) = "icono.${t.name}.fondo"
    fun iconoColor(t: TipoEstado) = "icono.${t.name}.icono"
    /** Todas las que sigue la paleta (fondo y borde de la isla son siempre fijos). */
    val TODAS: Set<String> = setOf(TEXTO, TEXTO2, ACENTO, PISTA) +
        TipoEstado.entries.flatMap { listOf(iconoFondo(it), iconoColor(it)) }
}

/**
 * Toda la configuración. Inmutable: cada cambio crea una copia nueva que se guarda completa
 * (un solo JSON en DataStore, el mismo formato del respaldo).
 */
data class Ajustes(
    /** Interruptor "Usar PixelCaps": apagado, la isla no aparece (el servicio sigue conectado). */
    val activa: Boolean = true,
    val habilitados: Set<TipoEstado> = TipoEstado.entries.toSet(),
    val orden: List<TipoEstado> = TipoEstado.ORDEN_POR_DEFECTO,
    val colores: Colores = Colores(),
    /** Colores fijados a mano (claves de [Clave]); los demás siguen a la paleta. */
    val personalizados: Set<String> = emptySet(),
    val origenColor: OrigenColor = OrigenColor.FONDO,
    val colorFavorito: Int = 0xFF6750A4.toInt(),
    val modoApp: ModoApp = ModoApp.CLARO,
    // Onda de las barras
    val ondaAltura: Float = 3f,
    val ondaLargo: Float = 34f,
    val ondaVelocidad: Float = 28f,
    val ondaAnimada: Boolean = true,
    // Fuente: siempre Google Sans Flex (estos campos se conservan solo para leer respaldos viejos).
    val fuente: Fuente = Fuente.GOOGLE_SANS_FLEX,
    val fuentePropia: String? = null,
    val grosorPrincipal: Int = 700,
    val tamPrincipal: Float = 16f,
    val grosorSecundario: Int = 500,
    val tamSecundario: Float = 14f,
    // Tiempos (ms)
    val cargaMs: Long = 2000,
    /** Avisos breves del sistema (sonido, No molestar, auriculares, Quick Share). */
    val avisosMs: Long = 2000,
    val musicaTarjetaMs: Long = 5000,
    // Posición (dp) y tamaño de la isla: ancho (0,4–1) y grosor (0,7–1) respecto al tamaño normal
    val desplazX: Float = 0f,
    val desplazY: Float = 0f,
    /** Por defecto angosta: el ícono a un lado de la cámara y el indicador al otro (el texto se adapta). */
    val anchoReposo: Float = 0.6f,
    val grosorReposo: Float = 1f,
    /** Mensajes y llamadas: como siempre (Stock) o en la isla. */
    val modoNotificaciones: ModoNotificaciones = ModoNotificaciones.STOCK,
    /** Apps que salen en la isla en el modo "Todo en la isla" (todas marcadas por defecto). */
    val appsIsla: Set<AppIsla> = AppIsla.FIJAS.toSet(),
    /** Otras apps agregadas por el usuario (paquetes): sus notificaciones salen como mensajes. */
    val appsExtra: Set<String> = emptySet(),
    /** Al llegar un mensaje: la isla avisa en compacto (al tocar) o se despliega sola. */
    val modoExpansion: ModoExpansion = ModoExpansion.AL_TOCAR,
    /** Cómo se cierra el mensaje abierto. */
    val cierreMensajes: CierreMensajes = CierreMensajes.MANUAL,
    /** Animación de aviso en la compacta (modo "Al tocar"). */
    val animacionAviso: Boolean = true,
    val estiloAviso: EstiloAviso = EstiloAviso.PISTA,
    /** 1 (muy lenta) – 5 (muy rápida); 3 = media. */
    val velocidadAviso: Int = 3,
    // Estilo de la isla: negro AMOLED o vidrio esmerilado
    val estiloIsla: EstiloIsla = EstiloIsla.AMOLED,
    /** Desenfoque del vidrio (0–50 dp). */
    val desenfoque: Int = 26,
    /** Capa oscura encima del desenfoque (0–95 %). */
    val oscuridad: Int = 55,
    /** La capa oscura toma el tono oscuro del tema (system_accent1_900); si no, gris neutro. */
    val tenirTema: Boolean = true,
    /** Solo en la APK de prueba (por adb): pinta la zona de toque en rojo. */
    val mostrarAreaToque: Boolean = false,
    // Accesos de la isla expandida
    /** Interruptor principal: apagado, tocar la cámara no abre nada (los elegidos se conservan). */
    val usarAccesos: Boolean = true,
    val accesosActivos: Set<Acceso> = (Acceso.BARRAS + Acceso.BOTONES_POR_DEFECTO).toSet(),
    /** Todos los botones: los activos se ven en la isla en este orden (máximo [Acceso.MAX_BOTONES]). */
    val ordenBotones: List<Acceso> = Acceso.BOTONES,
    val vibracionAccesos: VibracionAccesos = VibracionAccesos.SUAVE,
    val tamPorcentaje: Float = 8f,
    val tamEtiqueta: Float = 9f,
    /** Ancho de la isla expandida (dp). */
    val anchoAccesos: Float = 372f,
    /** Ancho de la notificación desplegada y de la tarjeta de música (dp; se limita a pantalla − 8 dp). */
    val anchoNotificacion: Float = 372f,
    val anchoMusica: Float = 372f,
    // Carrusel de la isla (deslizar ← → sobre la cámara)
    /** Interruptor principal: apagado, deslizar de lado no hace nada (los elegidos se conservan). */
    val usarCarrusel: Boolean = true,
    val ordenDatos: List<Dato> = Dato.entries,
    val datosActivos: Set<Dato> = Dato.POR_DEFECTO,
    val paletas: List<PaletaGuardada> = emptyList(),
) {
    fun duracion(t: TipoEstado): Long = when (t) {
        TipoEstado.CARGA -> cargaMs
        // La batería de los auriculares necesita un momento para leerse: nunca menos de 4 s.
        TipoEstado.AURICULARES -> maxOf(avisosMs, 4000L)
        in TipoEstado.AVISOS -> avisosMs
        else -> 4000
    }

    /** ¿Cambia algo que obliga a reconstruir la isla (posición o tamaño)? */
    fun cambiaGeometria(otro: Ajustes) =
        desplazX != otro.desplazX || desplazY != otro.desplazY || anchoReposo != otro.anchoReposo ||
            grosorReposo != otro.grosorReposo || accesosActivos != otro.accesosActivos || ordenBotones != otro.ordenBotones ||
            tamPorcentaje != otro.tamPorcentaje || tamEtiqueta != otro.tamEtiqueta || anchoAccesos != otro.anchoAccesos ||
            anchoNotificacion != otro.anchoNotificacion || anchoMusica != otro.anchoMusica ||
            mostrarAreaToque != otro.mostrarAreaToque

    /** ¿Sale [app] en la isla? Solo en el modo "Todo en la isla" y si está marcada. */
    // Llamadas (solo la píldora de la llamada en curso desde 2.3.0) ya no se elige aquí: se apaga en Estados.
    fun enIsla(app: AppIsla) = modoNotificaciones == ModoNotificaciones.ISLA &&
        (app in appsIsla || app == AppIsla.OTRA || app == AppIsla.LLAMADAS)

    /** Accesos visibles en la isla: barras (brillo, volumen) y botones en el orden elegido. */
    val barrasActivas get() = Acceso.BARRAS.filter { it in accesosActivos }
    val botonesActivos get() = ordenBotones.filter { it in accesosActivos }.take(Acceso.MAX_BOTONES)
    /** Datos del carrusel que se ven, en el orden elegido (solo los que esta versión sabe leer). */
    val datosCarrusel get() = ordenDatos.filter { it in datosActivos && it in Dato.DISPONIBLES }

    // ---- JSON ----

    fun aJson(): JSONObject = JSONObject().apply {
        put("version", VERSION)
        put("activa", activa)
        put("habilitados", JSONArray(habilitados.map { it.name }))
        put("orden", JSONArray(orden.map { it.name }))
        put("colores", colores.aJson())
        put("personalizados", JSONArray(personalizados.toList()))
        put("origenColor", origenColor.name); put("colorFavorito", colorAHex(colorFavorito)); put("modoApp", modoApp.name)
        put("ondaAltura", ondaAltura.toDouble()); put("ondaLargo", ondaLargo.toDouble())
        put("ondaVelocidad", ondaVelocidad.toDouble()); put("ondaAnimada", ondaAnimada)
        put("fuente", fuente.name); put("fuentePropia", fuentePropia ?: JSONObject.NULL)
        put("grosorPrincipal", grosorPrincipal); put("tamPrincipal", tamPrincipal.toDouble())
        put("grosorSecundario", grosorSecundario); put("tamSecundario", tamSecundario.toDouble())
        put("cargaMs", cargaMs); put("avisosMs", avisosMs)
        // Estados que existían al guardar: los que se agreguen después entran encendidos.
        put("conocidos", JSONArray(TipoEstado.entries.map { it.name })); put("musicaTarjetaMs", musicaTarjetaMs)
        put("desplazX", desplazX.toDouble()); put("desplazY", desplazY.toDouble())
        put("anchoReposo", anchoReposo.toDouble()); put("grosorReposo", grosorReposo.toDouble())
        put("mostrarAreaToque", mostrarAreaToque)
        put("estiloIsla", estiloIsla.name); put("desenfoque", desenfoque); put("oscuridad", oscuridad); put("tenirTema", tenirTema)
        put("modoNotificaciones", modoNotificaciones.name); put("appsIsla", JSONArray(appsIsla.map { it.name }))
        put("appsExtra", JSONArray(appsExtra.toList()))
        put("cierreMensajes", cierreMensajes.name); put("usarAccesos", usarAccesos); put("usarCarrusel", usarCarrusel)
        put("modoExpansion", modoExpansion.name); put("animacionAviso", animacionAviso); put("estiloAviso", estiloAviso.name); put("velocidadAviso", velocidadAviso)
        put("accesosActivos", JSONArray(accesosActivos.map { it.name })); put("ordenBotones", JSONArray(ordenBotones.map { it.name }))
        put("vibracionAccesos", vibracionAccesos.name)
        put("tamPorcentaje", tamPorcentaje.toDouble()); put("tamEtiqueta", tamEtiqueta.toDouble()); put("anchoAccesos", anchoAccesos.toDouble())
        put("anchoNotificacion", anchoNotificacion.toDouble()); put("anchoMusica", anchoMusica.toDouble())
        put("ordenDatos", JSONArray(ordenDatos.map { it.name })); put("datosActivos", JSONArray(datosActivos.map { it.name }))
        put("paletas", JSONArray(paletas.map { JSONObject().put("nombre", it.nombre).put("colores", it.colores.aJson()) }))
    }

    companion object {
        const val VERSION = 1
        val POR_DEFECTO = Ajustes()

        /** Lee un JSON. Lo que falte o esté mal queda con su valor por defecto. */
        fun deJson(j: JSONObject): Ajustes {
            val d = POR_DEFECTO
            return Ajustes(
                activa = j.optBoolean("activa", true),
                habilitados = j.optJSONArray("habilitados")?.let { a -> tipos(a).toSet() + nuevos(j) } ?: d.habilitados,
                orden = j.optJSONArray("orden")?.let { a -> completarOrden(tipos(a)) } ?: d.orden,
                colores = j.optJSONObject("colores")?.let { Colores.deJson(it) } ?: d.colores,
                personalizados = leerPersonalizados(j),
                origenColor = enumDe(j.optString("origenColor"), d.origenColor),
                colorFavorito = hexAColor(j.optString("colorFavorito"), d.colorFavorito),
                modoApp = enumDe(j.optString("modoApp"), d.modoApp),
                ondaAltura = j.optDouble("ondaAltura", d.ondaAltura.toDouble()).toFloat().coerceIn(0f, 8f),
                ondaLargo = j.optDouble("ondaLargo", d.ondaLargo.toDouble()).toFloat().coerceIn(8f, 80f),
                ondaVelocidad = j.optDouble("ondaVelocidad", d.ondaVelocidad.toDouble()).toFloat().coerceIn(0f, 80f),
                ondaAnimada = j.optBoolean("ondaAnimada", d.ondaAnimada),
                fuente = enumDe(j.optString("fuente"), d.fuente),
                // Solo se acepta una ruta dentro de la carpeta privada de fuentes (ver Recursos).
                fuentePropia = j.optString("fuentePropia").takeIf { it.isNotBlank() && it != "null" && it.contains("/files/fuentes/") && !it.contains("..") },
                grosorPrincipal = j.optInt("grosorPrincipal", d.grosorPrincipal).coerceIn(100, 900),
                tamPrincipal = j.optDouble("tamPrincipal", d.tamPrincipal.toDouble()).toFloat().coerceIn(10f, 24f),
                grosorSecundario = j.optInt("grosorSecundario", d.grosorSecundario).coerceIn(100, 900),
                tamSecundario = j.optDouble("tamSecundario", d.tamSecundario.toDouble()).toFloat().coerceIn(10f, 22f),
                cargaMs = j.optLong("cargaMs", d.cargaMs).coerceIn(1000, 10000),
                avisosMs = j.optLong("avisosMs", d.avisosMs).coerceIn(1000, 10000),
                musicaTarjetaMs = j.optLong("musicaTarjetaMs", d.musicaTarjetaMs).coerceIn(1000, 10000),
                desplazX = j.optDouble("desplazX", 0.0).toFloat().coerceIn(-6f, 6f),
                desplazY = j.optDouble("desplazY", 0.0).toFloat().coerceIn(-6f, 6f),
                anchoReposo = j.optDouble("anchoReposo", 0.6).toFloat().coerceIn(0.4f, 1f),
                grosorReposo = j.optDouble("grosorReposo", 1.0).toFloat().coerceIn(0.7f, 1f),
                mostrarAreaToque = j.optBoolean("mostrarAreaToque", false),
                // 2.3.0: solo negro AMOLED (se quitaron los estilos de vidrio).
                estiloIsla = EstiloIsla.AMOLED,
                desenfoque = j.optInt("desenfoque", d.desenfoque).coerceIn(0, 50),
                oscuridad = j.optInt("oscuridad", d.oscuridad).coerceIn(0, 95),
                tenirTema = j.optBoolean("tenirTema", d.tenirTema),
                modoNotificaciones = enumDe(j.optString("modoNotificaciones"), d.modoNotificaciones),
                appsExtra = j.optJSONArray("appsExtra")?.let { a -> (0 until a.length()).map { a.optString(it) }.filter { it.isNotEmpty() }.toSet() } ?: d.appsExtra,
                modoExpansion = enumDe(j.optString("modoExpansion"), d.modoExpansion),
                cierreMensajes = enumDe(j.optString("cierreMensajes"), d.cierreMensajes),
                usarAccesos = j.optBoolean("usarAccesos", d.usarAccesos),
                usarCarrusel = j.optBoolean("usarCarrusel", d.usarCarrusel),
                animacionAviso = j.optBoolean("animacionAviso", d.animacionAviso),
                estiloAviso = enumDe(j.optString("estiloAviso"), d.estiloAviso),
                velocidadAviso = j.optInt("velocidadAviso", d.velocidadAviso).coerceIn(1, 5),
                appsIsla = j.optJSONArray("appsIsla")?.let { a ->
                    (0 until a.length()).mapNotNull { i -> AppIsla.entries.firstOrNull { it.name == a.optString(i) } }.toSet()
                } ?: d.appsIsla,
                accesosActivos = j.optJSONArray("accesosActivos")?.let { a ->
                    (0 until a.length()).mapNotNull { i -> Acceso.entries.firstOrNull { it.name == a.optString(i) } }.toSet()
                } ?: d.accesosActivos,
                // Se conserva el orden guardado; los botones nuevos de esta versión van al final.
                // (Los activos guardados no los incluyen, así que entran apagados.)
                ordenBotones = j.optJSONArray("ordenBotones")?.let { a ->
                    val l = (0 until a.length()).mapNotNull { i -> Acceso.entries.firstOrNull { it.name == a.optString(i) && !it.barra } }.distinct()
                    l + Acceso.BOTONES.filter { it !in l }
                } ?: d.ordenBotones,
                vibracionAccesos = enumDe(j.optString("vibracionAccesos"), d.vibracionAccesos),
                tamPorcentaje = j.optDouble("tamPorcentaje", 8.0).toFloat().coerceIn(6f, 14f),
                tamEtiqueta = j.optDouble("tamEtiqueta", 9.0).toFloat().coerceIn(7f, 14f),
                anchoAccesos = j.optDouble("anchoAccesos", 372.0).toFloat().coerceIn(240f, 600f),
                anchoNotificacion = j.optDouble("anchoNotificacion", 372.0).toFloat().coerceIn(240f, 600f),
                anchoMusica = j.optDouble("anchoMusica", 372.0).toFloat().coerceIn(240f, 600f),
                ordenDatos = j.optJSONArray("ordenDatos")?.let { a ->
                    val l = (0 until a.length()).mapNotNull { i -> Dato.entries.firstOrNull { it.name == a.optString(i) } }.distinct()
                    l + Dato.entries.filter { it !in l }
                } ?: d.ordenDatos,
                datosActivos = j.optJSONArray("datosActivos")?.let { a ->
                    (0 until a.length()).mapNotNull { i -> Dato.entries.firstOrNull { it.name == a.optString(i) } }.toSet()
                }?.takeIf { it.isNotEmpty() } ?: d.datosActivos,
                paletas = j.optJSONArray("paletas")?.let { a ->
                    (0 until minOf(a.length(), 50)).mapNotNull { i ->
                        val p = a.optJSONObject(i) ?: return@mapNotNull null
                        PaletaGuardada(p.optString("nombre", "Paleta").take(40), Colores.deJson(p.optJSONObject("colores") ?: JSONObject()))
                    }
                } ?: d.paletas,
            )
        }

        /** Versión 1.0 no tenía "personalizados": las letras con "Mi color" pasan a ser fijas. */
        private fun leerPersonalizados(j: JSONObject): Set<String> {
            j.optJSONArray("personalizados")?.let { a ->
                return (0 until minOf(a.length(), 64)).map { a.optString(it) }.filter { it in Clave.TODAS }.toSet()
            }
            val r = HashSet<String>()
            if (!j.optBoolean("textoDelFondo", true)) r += Clave.TEXTO
            if (!j.optBoolean("texto2DelFondo", true)) r += Clave.TEXTO2
            return r
        }

        /** Estados que no existían cuando se guardó el JSON: entran encendidos. */
        private val ANTIGUOS = listOf("LLAMADA", "TEMPORIZADOR", "MUSICA", "TELEGRAM", "WHATSAPP", "OTRAS", "CARGA")
        private fun nuevos(j: JSONObject): Set<TipoEstado> {
            val conocidos = j.optJSONArray("conocidos")?.let { a -> (0 until a.length()).map { a.optString(it) } } ?: ANTIGUOS
            return TipoEstado.entries.filter { it.name !in conocidos }.toSet()
        }

        private fun tipos(a: JSONArray) = (0 until a.length()).mapNotNull { i ->
            TipoEstado.entries.firstOrNull { it.name == a.optString(i) }
        }

        /** Si se agregan estados en una versión nueva, entran al orden en su lugar por defecto. */
        private fun completarOrden(lista: List<TipoEstado>): List<TipoEstado> {
            val r = lista.distinct().toMutableList()
            for (t in TipoEstado.ORDEN_POR_DEFECTO) if (t !in r) r.add(TipoEstado.ORDEN_POR_DEFECTO.indexOf(t).coerceAtMost(r.size), t)
            return r
        }

        internal inline fun <reified E : Enum<E>> enumDe(s: String?, d: E): E =
            enumValues<E>().firstOrNull { it.name == s } ?: d
    }
}

fun colorAHex(c: Int) = "#%08X".format(c)
fun hexAColor(s: String?, d: Int): Int = try {
    if (s == null) d else {
        val h = s.removePrefix("#")
        when (h.length) {
            6 -> (0xFF000000 or h.toLong(16)).toInt()
            8 -> h.toLong(16).toInt()
            else -> d
        }
    }
} catch (e: NumberFormatException) { d }

fun Colores.aJson(): JSONObject = JSONObject().apply {
    put("fondo", colorAHex(fondo)); put("borde", colorAHex(borde)); put("grosorBorde", grosorBorde.toDouble())
    put("texto", colorAHex(texto)); put("texto2", colorAHex(texto2))
    put("acento", colorAHex(acento)); put("pista", colorAHex(pista))
    put("iconos", JSONObject().apply {
        for ((t, c) in iconos) put(t.name, JSONObject().put("fondo", colorAHex(c.fondo)).put("icono", colorAHex(c.icono)).put("marca", c.marca))
    })
}

fun Colores.Companion.deJson(j: JSONObject): Colores {
    val d = Colores()
    val iconos = HashMap(Colores.ICONOS_POR_DEFECTO)
    j.optJSONObject("iconos")?.let { o ->
        for (t in TipoEstado.entries) {
            val c = o.optJSONObject(t.name) ?: continue
            val pd = Colores.ICONOS_POR_DEFECTO.getValue(t)
            iconos[t] = ColoresIcono(hexAColor(c.optString("fondo"), pd.fondo), hexAColor(c.optString("icono"), pd.icono), c.optBoolean("marca", pd.marca))
        }
    }
    return Colores(
        fondo = hexAColor(j.optString("fondo"), d.fondo),
        borde = hexAColor(j.optString("borde"), d.borde),
        grosorBorde = j.optDouble("grosorBorde", d.grosorBorde.toDouble()).toFloat().coerceIn(0f, 3f),
        texto = hexAColor(j.optString("texto"), d.texto),
        texto2 = hexAColor(j.optString("texto2"), d.texto2),
        acento = hexAColor(j.optString("acento"), d.acento),
        pista = hexAColor(j.optString("pista"), d.pista),
        iconos = iconos,
    )
}
