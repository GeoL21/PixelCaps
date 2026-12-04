package com.geol.pixelcaps.servicio

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import androidx.core.graphics.createBitmap
import androidx.core.graphics.scale
import androidx.core.net.toUri
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.SystemClock
import android.util.Log
import com.geol.pixelcaps.estado.Arbitro
import com.geol.pixelcaps.estado.Musica
import com.geol.pixelcaps.estado.TipoEstado

/**
 * Música de cualquier app con MediaSession (Neutron, USB Audio Player PRO, etc.).
 * Solo eventos: cambios de sesiones, de estado y de metadatos. Nunca pregunta la posición;
 * la barra la extrapola con PlaybackState (posición + tiempo transcurrido × velocidad).
 */
class FuenteMusica(contexto: Context, private val arbitro: Arbitro, private val manejador: Handler) {

    /** Contexto de la aplicación: Centro (un objeto estático) guarda esta fuente y no debe retener el servicio. */
    private val ctx: Context = contexto.applicationContext

    private val msm = ctx.getSystemService(MediaSessionManager::class.java)
    private val componente = ComponentName(ctx, ServicioNotificaciones::class.java)
    private val escuchados = HashMap<MediaSession2Clave, Pair<MediaController, MediaController.Callback>>()
    private var actual: MediaController? = null
    private var iniciada = false

    /** Canción actual (mediaId, o título + artista + álbum): al cambiar se borra la carátula. */
    private var cancion: String? = null
    private var arte: Bitmap? = null
    private var colorArte = 0
    /** De dónde salió la carátula actual (el Bitmap, la URI o la notificación), para no repetir. */
    private var arteFuente: Any? = null
    /** Sube con cada carátula nueva: la isla la repinta aunque sea la misma canción. */
    private var arteVersion = 0
    /** Lee URIs e íconos de notificación fuera del hilo de la isla. */
    private val trabajo = java.util.concurrent.Executors.newSingleThreadExecutor()
    private val ladoArte get() = (56 * ctx.resources.displayMetrics.density).toInt()

    /** Copia pequeña: la isla nunca escala imágenes grandes al dibujar. */
    private fun achicar(b: Bitmap): Bitmap {
        val lado = ladoArte
        return if (b.width > lado * 2) b.scale(lado, (lado * b.height / b.width).coerceAtLeast(1)) else b
    }

    private fun ponerArte(b: Bitmap?, fuente: Any?) {
        arteFuente = fuente
        arte = b?.let { achicar(it) }
        colorArte = arte?.let { colorDominante(it) } ?: 0
        arteVersion++
    }

    /**
     * Carga en segundo plano (URI o ícono de la notificación). Si al terminar la canción ya es
     * otra, o ya llegó otra carátula, el resultado se descarta: nunca aparece la carátula vieja.
     */
    private fun cargarAparte(fuente: Any, cargar: () -> Bitmap?) {
        val paraCancion = cancion
        arteFuente = fuente
        trabajo.execute {
            val b = runCatching { cargar() }.getOrNull() ?: return@execute
            manejador.post {
                if (cancion != paraCancion || arteFuente != fuente) return@post
                ponerArte(b, fuente)
                reevaluar()
            }
        }
    }

    /** Color más vivo de la carátula (una vez por canción, sobre una copia de 12×12). */
    private fun colorDominante(b: Bitmap): Int {
        val m = runCatching { Bitmap.createScaledBitmap(b, 12, 12, true) }.getOrNull() ?: return 0
        val hsv = FloatArray(3)
        var mejor = 0; var puntos = 0f
        for (y in 0 until 12) for (x in 0 until 12) {
            val c = m.getPixel(x, y)
            android.graphics.Color.colorToHSV(c, hsv)
            if (hsv[2] < 0.35f) continue
            val p = hsv[1] * hsv[2]
            if (p > puntos) { puntos = p; mejor = c }
        }
        if (puntos < 0.12f) return 0 // carátula gris: se usa el acento
        android.graphics.Color.colorToHSV(mejor, hsv)
        hsv[2] = maxOf(hsv[2], 0.85f) // que se vea sobre el negro
        return android.graphics.Color.HSVToColor(hsv)
    }

    private val quitarPausada = Runnable { arbitro.quitar(TipoEstado.MUSICA) }

    private val alCambiarSesiones = MediaSessionManager.OnActiveSessionsChangedListener { lista ->
        escuchar(lista ?: emptyList())
    }

    /** Requiere el acceso a notificaciones. Se puede llamar varias veces. */
    fun iniciar() {
        if (iniciada) return
        try {
            msm.addOnActiveSessionsChangedListener(alCambiarSesiones, componente, manejador)
            iniciada = true
            escuchar(msm.getActiveSessions(componente))
        } catch (e: SecurityException) {
            Log.w("PixelCaps", "Sin acceso a notificaciones: no se puede leer la música")
        }
    }

    fun detener() {
        if (iniciada) runCatching { msm.removeOnActiveSessionsChangedListener(alCambiarSesiones) }
        for ((c, cb) in escuchados.values) c.unregisterCallback(cb)
        escuchados.clear()
        iniciada = false
        manejador.removeCallbacks(quitarPausada)
        manejador.removeCallbacks(reevaluarVideo)
    }

    private fun escuchar(lista: List<MediaController>) {
        val nuevas = lista.associateBy { MediaSession2Clave(it.sessionToken.hashCode(), it.packageName) }
        // Deja de escuchar las que ya no están
        val iter = escuchados.entries.iterator()
        while (iter.hasNext()) {
            val (k, par) = iter.next()
            if (k !in nuevas) { par.first.unregisterCallback(par.second); iter.remove() }
        }
        for ((k, c) in nuevas) {
            if (k in escuchados) continue
            val cb = object : MediaController.Callback() {
                override fun onPlaybackStateChanged(state: PlaybackState?) = reevaluar()
                override fun onMetadataChanged(metadata: MediaMetadata?) = reevaluar()
                override fun onSessionDestroyed() = reevaluar()
            }
            c.registerCallback(cb, manejador)
            escuchados[k] = c to cb
        }
        reevaluar()
    }

    private fun sonando(c: MediaController): Boolean {
        val s = c.playbackState?.state ?: return false
        // Los estados de transición (conectando, saltando de canción) cuentan como "sonando":
        // si no, al cambiar de canción la onda se aplana un instante o la isla queda en pausa.
        return s == PlaybackState.STATE_PLAYING || s == PlaybackState.STATE_BUFFERING ||
            s == PlaybackState.STATE_FAST_FORWARDING || s == PlaybackState.STATE_REWINDING ||
            s == PlaybackState.STATE_CONNECTING || s == PlaybackState.STATE_SKIPPING_TO_NEXT ||
            s == PlaybackState.STATE_SKIPPING_TO_PREVIOUS || s == PlaybackState.STATE_SKIPPING_TO_QUEUE_ITEM
    }

    /** Cambiaron las ventanas: si suena una app de video, se decide de nuevo (agrupado, sin saturar). */
    fun revisarVideo() {
        if (!AppsVideo.esVideo(actual?.packageName)) return
        manejador.removeCallbacks(reevaluarVideo)
        manejador.postDelayed(reevaluarVideo, 150)
    }
    private val reevaluarVideo = Runnable { reevaluar() }

    fun reevaluar() {
        val controladores = escuchados.values.map { it.first }
        // La que suena gana; si ninguna suena, se mantiene la última (en pausa).
        val elegido = controladores.firstOrNull { sonando(it) }
            ?: actual?.takeIf { a -> controladores.any { it.sessionToken == a.sessionToken } }
        actual = elegido
        // Como en iOS: si la app que reproduce está abierta al frente, ya la estás viendo y la isla
        // aparece al salir de ella. Las apps de video (YouTube) se deciden con las ventanas reales:
        // solo en ventana flotante o fuera de la pantalla (ver AppsVideo).
        val paquete = elegido?.packageName
        val alFrente = paquete != null &&
            if (AppsVideo.esVideo(paquete)) !AppsVideo.puedeMostrar(paquete) else paquete == Centro.paqueteFrente
        if (com.geol.pixelcaps.BuildConfig.DEBUG) Log.d("PixelCaps", "Música: suena=$paquete alFrente=${Centro.paqueteFrente} oculta=$alFrente")
        if (elegido == null || elegido.metadata == null || alFrente) {
            manejador.removeCallbacks(quitarPausada)
            arbitro.quitar(TipoEstado.MUSICA)
            return
        }
        val m = construir(elegido)
        manejador.removeCallbacks(quitarPausada)
        if (m.sonando) {
            arbitro.fijar(m)
        } else if (AppsVideo.esVideo(m.paquete)) {
            // Video detenido o en pausa (por ejemplo, al cerrar la ventana flotante): se va ya.
            arbitro.quitar(TipoEstado.MUSICA)
        } else {
            // En pausa: sigue visible un momento (para poder reanudar) y luego se va.
            val ya = arbitro.fijo(TipoEstado.MUSICA)
            if (ya != null) {
                arbitro.fijar(m)
                manejador.postDelayed(quitarPausada, PAUSA_MS)
            }
        }
    }

    private fun construir(c: MediaController): Musica {
        val md = c.metadata
        val ps = c.playbackState
        val titulo = md?.getString(MediaMetadata.METADATA_KEY_TITLE)
            ?: md?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE) ?: ""
        val artista = md?.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: md?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
            ?: md?.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE) ?: ""
        val album = md?.getString(MediaMetadata.METADATA_KEY_ALBUM) ?: ""
        val id = md?.getString(MediaMetadata.METADATA_KEY_MEDIA_ID)
        val clave = "${c.packageName}|" + (id?.takeIf { it.isNotBlank() } ?: "$titulo|$artista|$album")
        if (clave != cancion) {
            // Canción nueva: la carátula anterior se borra ya (sale la nota neutra hasta que llegue la nueva).
            cancion = clave
            ponerArte(null, null)
        }
        // La carátula puede llegar en un aviso posterior: se busca en cada cambio de datos.
        val b = md?.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: md?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: md?.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
        if (b != null) {
            if (b !== arteFuente) ponerArte(b, b)
        } else if (arte == null) {
            val uri = (md?.getString(MediaMetadata.METADATA_KEY_ART_URI)
                ?: md?.getString(MediaMetadata.METADATA_KEY_ALBUM_ART_URI)
                ?: md?.getString(MediaMetadata.METADATA_KEY_DISPLAY_ICON_URI))?.takeIf { it.isNotBlank() }
            val u = uri?.toUri()
            if (u != null && u.scheme in ESQUEMAS_LOCALES) {
                if (arteFuente != uri) cargarAparte(uri) {
                    val l = ladoArte * 2
                    ctx.contentResolver.loadThumbnail(u, android.util.Size(l, l), null)
                }
            } else {
                // Último recurso: la imagen grande de la notificación del reproductor (si es de esta canción).
                val icono = Centro.iconoDeMusica(c.packageName, titulo)
                val fuente = "noti|$clave"
                if (icono != null && arteFuente != fuente) cargarAparte(fuente) {
                    icono.loadDrawable(ctx)?.let { d ->
                        val l = ladoArte * 2
                        createBitmap(l, l).also { bm ->
                            val cv = android.graphics.Canvas(bm); d.setBounds(0, 0, l, l); d.draw(cv)
                        }
                    }
                }
            }
        }
        return Musica(
            paquete = c.packageName,
            titulo = titulo,
            artista = artista,
            arte = arte,
            sonando = sonando(c),
            posicionMs = ps?.position ?: 0L,
            duracionMs = md?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L,
            velocidad = ps?.playbackSpeed ?: 1f,
            actualizadoEn = ps?.lastPositionUpdateTime?.takeIf { it > 0 } ?: SystemClock.elapsedRealtime(),
            controlador = c,
            colorArte = colorArte,
            idCancion = clave,
            arteVersion = arteVersion,
        )
    }

    private companion object {
        /** Con la música en pausa, cuánto sigue visible antes de irse. */
        const val PAUSA_MS = 8000L
        /** Solo URIs del teléfono (la app no tiene internet). */
        val ESQUEMAS_LOCALES = setOf("content", "file", "android.resource")
    }

    private data class MediaSession2Clave(val token: Int, val paquete: String)
}
