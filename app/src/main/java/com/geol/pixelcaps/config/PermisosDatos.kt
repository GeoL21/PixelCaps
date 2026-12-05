package com.geol.pixelcaps.config

import android.Manifest
import android.app.AppOpsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Process
import android.provider.Settings
import androidx.core.net.toUri
import com.geol.pixelcaps.estado.Dato

/**
 * Permisos que necesita cada dato del carrusel. Se piden solo cuando el usuario enciende ese dato
 * (nunca al abrir la app). Ninguno sale del teléfono: la app no tiene permiso de internet.
 */
object PermisosDatos {

    /** Permisos normales de Android (con diálogo). */
    fun de(d: Dato): Array<String> = when (d) {
        Dato.EVENTO -> arrayOf(Manifest.permission.READ_CALENDAR)
        Dato.PASOS -> arrayOf(Manifest.permission.ACTIVITY_RECOGNITION)
        Dato.RED -> UBICACION
        else -> emptyArray()
    }

    val UBICACION = arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)

    /** Datos móviles y tiempo de pantalla: "Acceso al uso" (se da en una pantalla de Ajustes). */
    fun usaAccesoUso(d: Dato) = d == Dato.DATOS_MOVILES || d == Dato.PANTALLA

    /** Red conectada funciona sin permiso (solo el tipo de red); la ubicación agrega el nombre del Wi‑Fi. */
    fun opcional(d: Dato) = d == Dato.RED

    fun concedidos(ctx: Context, permisos: Array<String>) =
        permisos.all { ctx.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }

    fun accesoUso(ctx: Context): Boolean {
        val ops = ctx.getSystemService(AppOpsManager::class.java) ?: return false
        return ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.packageName) == AppOpsManager.MODE_ALLOWED
    }

    /** Tiene lo que necesita para leerse (los opcionales siempre). */
    fun listo(ctx: Context, d: Dato): Boolean = when {
        opcional(d) -> true
        usaAccesoUso(d) -> accesoUso(ctx)
        else -> concedidos(ctx, de(d))
    }

    /** Hay que pedir algo al encenderlo (para los opcionales, solo si falta). */
    fun falta(ctx: Context, d: Dato): Boolean = when {
        usaAccesoUso(d) -> !accesoUso(ctx)
        else -> !concedidos(ctx, de(d))
    }

    /** La pantalla "Acceso al uso" de Ajustes, directo en PixelCaps si Android lo permite. */
    fun abrirAccesoUso(ctx: Context) {
        val directo = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, "package:${ctx.packageName}".toUri())
        val ok = runCatching { ctx.startActivity(directo) }.isSuccess
        if (!ok) runCatching { ctx.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }
    }
}
