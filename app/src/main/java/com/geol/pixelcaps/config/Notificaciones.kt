package com.geol.pixelcaps.config

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.geol.pixelcaps.R

/**
 * Modo de notificaciones. STOCK: como si no hubiera isla para mensajes y llamadas (cada app muestra
 * su notificación). ISLA: los mensajes y llamadas de las apps elegidas salen en la isla.
 */
enum class ModoNotificaciones { STOCK, ISLA }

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
    LLAMADAS(emptySet(), R.string.app_llamadas, R.drawable.tb_phone, 0xFF1FAA59.toInt());

    companion object {
        /** App de mensajes de [paquete] (null si no es una de las elegibles). */
        fun mensajesDe(paquete: String): AppIsla? = entries.firstOrNull { paquete in it.paquetes }
            // APK de prueba: sus mensajes simulados cuentan como WhatsApp.
            ?: if (com.geol.pixelcaps.BuildConfig.BUILD_TYPE == "prueba" && paquete == com.geol.pixelcaps.BuildConfig.APPLICATION_ID) WHATSAPP else null
    }
}
