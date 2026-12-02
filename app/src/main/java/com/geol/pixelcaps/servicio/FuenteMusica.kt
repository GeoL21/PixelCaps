package com.geol.pixelcaps.servicio

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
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

    private var arteClave: String? = null
    private var arte: Bitmap? = null
    private var colorArte = 0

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

    fun reevaluar() {
        val controladores = escuchados.values.map { it.first }
        // La que suena gana; si ninguna suena, se mantiene la última (en pausa).
        val elegido = controladores.firstOrNull { sonando(it) }
            ?: actual?.takeIf { a -> controladores.any { it.sessionToken == a.sessionToken } }
        actual = elegido
        // Como en iOS: si la app que reproduce está abierta al frente (YouTube, Facebook, la
        // propia app de música), ya la estás viendo; la isla aparece al salir de ella.
        val alFrente = elegido != null && elegido.packageName == Centro.paqueteFrente
        if (com.geol.pixelcaps.BuildConfig.DEBUG) Log.d("PixelCaps", "Música: suena=${elegido?.packageName} alFrente=${Centro.paqueteFrente} oculta=$alFrente")
        if (elegido == null || elegido.metadata == null || alFrente) {
            manejador.removeCallbacks(quitarPausada)
            arbitro.quitar(TipoEstado.MUSICA)
            return
        }
        val m = construir(elegido)
        manejador.removeCallbacks(quitarPausada)
        if (m.sonando) {
            arbitro.fijar(m)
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
        val clave = "${c.packageName}|$titulo|$artista"
        if (clave != arteClave) {
            arteClave = clave
            val b = md?.getBitmap(MediaMetadata.METADATA_KEY_ART)
                ?: md?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
                ?: md?.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
            // Copia pequeña una vez por canción: la isla nunca escala imágenes grandes al dibujar.
            val lado = (56 * ctx.resources.displayMetrics.density).toInt()
            arte = b?.let { if (it.width > lado * 2) Bitmap.createScaledBitmap(it, lado, lado * it.height / it.width, true) else it }
            colorArte = arte?.let { colorDominante(it) } ?: 0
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
        )
    }

    private companion object {
        /** Con la música en pausa, cuánto sigue visible antes de irse. */
        const val PAUSA_MS = 8000L
    }

    private data class MediaSession2Clave(val token: Int, val paquete: String)
}
