package com.geol.pixelcaps.config

import android.content.Context
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import org.json.JSONObject

private val Context.almacen: DataStore<Preferences> by preferencesDataStore(name = "ajustes")
private val CLAVE = stringPreferencesKey("ajustes_json")

/** Guarda y lee [Ajustes]. Un solo JSON: cada cambio se escribe completo y de una vez. */
object Almacen {

    fun flujo(ctx: Context): Flow<Ajustes> = ctx.applicationContext.almacen.data
        .map { p -> leer(p[CLAVE]) }
        .distinctUntilChanged()

    suspend fun cambiar(ctx: Context, cambio: (Ajustes) -> Ajustes) {
        ctx.applicationContext.almacen.edit { p ->
            p[CLAVE] = cambio(leer(p[CLAVE])).aJson().toString()
        }
    }

    suspend fun reemplazar(ctx: Context, a: Ajustes) = cambiar(ctx) { a }

    private fun leer(json: String?): Ajustes = if (json == null) Ajustes.POR_DEFECTO else try {
        Ajustes.deJson(JSONObject(json))
    } catch (e: Exception) {
        Log.w("PixelCaps", "Ajustes dañados: se usan los de por defecto", e)
        Ajustes.POR_DEFECTO
    }
}

/**
 * Copia vigente de los ajustes para lecturas por evento (duración de un mensaje, apps elegidas,
 * tiempo de la tarjeta). La actualiza el servicio al llegar cada cambio del Flow.
 */
object Config {
    @Volatile var actual: Ajustes = Ajustes.POR_DEFECTO
}
