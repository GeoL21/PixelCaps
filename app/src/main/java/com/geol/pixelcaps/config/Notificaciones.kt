package com.geol.pixelcaps.config

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.geol.pixelcaps.R

/**
 * Modo de notificaciones. STOCK: como si no hubiera isla para mensajes y llamadas (cada app muestra
 * su notificación). ISLA: los mensajes y llamadas de las apps elegidas salen en la isla.
 */
enum class ModoNotificaciones { STOCK, ISLA }

/** Al llegar un mensaje en "Todo en la isla": AL_TOCAR avisa en compacto; AUTOMATICA se despliega sola. */
enum class ModoExpansion { AL_TOCAR, AUTOMATICA }

/** El mensaje abierto: MANUAL se queda hasta que el usuario lo cierre (X o toque fuera); AUTOMATICO se cierra solo. */
enum class CierreMensajes { MANUAL, AUTOMATICO }

/** Animación de aviso de la compacta (se reproduce una vez y queda el borde encendido). */
enum class EstiloAviso(@StringRes val nombre: Int, @StringRes val detalle: Int) {
    PISTA(R.string.aviso_pista, R.string.aviso_pista_det),
    GOTA(R.string.aviso_gota, R.string.aviso_gota_det),
    RELAMPAGOS(R.string.aviso_relampagos, R.string.aviso_relampagos_det),
    BARRIDO(R.string.aviso_barrido, R.string.aviso_barrido_det),
    DESTELLO(R.string.aviso_destello, R.string.aviso_destello_det),
    ONDA(R.string.aviso_onda, R.string.aviso_onda_det);

    companion object {
        /** Segundos por vuelta de la Pista en cada velocidad (1 muy lenta … 5 muy rápida). */
        private val VUELTA = floatArrayOf(4.0f, 3.0f, 2.4f, 1.7f, 1.1f)
        fun segundosVuelta(v: Int) = VUELTA[(v - 1).coerceIn(0, 4)]
        /** Multiplicador de tiempos de los demás estilos (media = 1). */
        fun k(v: Int) = segundosVuelta(v) / 2.4f
    }
}

/** Apps que pueden salir en la isla en el modo "Todo en la isla". */
enum class AppIsla(
    val paquetes: Set<String>,
    @StringRes val nombre: Int,
    @DrawableRes val icono: Int,
    /** Color de la marca (círculo del ícono). */
    val color: Int,
) {
    WHATSAPP(setOf("com.whatsapp", "com.whatsapp.w4b"), R.string.app_whatsapp, R.drawable.tb_brand_whatsapp, 0xFF25D366.toInt()),
    TELEGRAM(setOf("org.telegram.messenger"), R.string.app_telegram, R.drawable.tb_brand_telegram, 0xFF2AABEE.toInt()),
    /** Teléfono (categoría CALL) y llamadas de voz de WhatsApp y Telegram. */
    LLAMADAS(emptySet(), R.string.app_llamadas, R.drawable.tb_phone, 0xFF1FAA59.toInt()),
    /** Cualquier otra app que el usuario agregó (Ajustes.appsExtra): su ícono y color son los reales. */
    OTRA(emptySet(), R.string.app_otra, R.drawable.tb_messages, 0xFF8E8A96.toInt());

    companion object {
        /** App de mensajes de [paquete] (null si no es una de las elegibles). */
        fun mensajesDe(paquete: String): AppIsla? = entries.firstOrNull { paquete in it.paquetes }
            // APK de prueba: sus mensajes simulados cuentan como WhatsApp.
            ?: if (com.geol.pixelcaps.BuildConfig.BUILD_TYPE == "prueba" && paquete == com.geol.pixelcaps.BuildConfig.APPLICATION_ID) WHATSAPP
            else if (paquete in Config.actual.appsExtra) OTRA else null

        /** Las apps fijas que se pueden marcar (sin "Otra"). */
        val FIJAS get() = entries.filter { it != OTRA }
    }
}
