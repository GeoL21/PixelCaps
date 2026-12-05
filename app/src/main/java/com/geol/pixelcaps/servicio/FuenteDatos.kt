package com.geol.pixelcaps.servicio

import android.Manifest
import android.app.AlarmManager
import android.app.usage.NetworkStatsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.ContentUris
import android.content.Intent
import android.provider.CalendarContract
import com.geol.pixelcaps.config.PermisosDatos
import java.text.NumberFormat
import java.util.TimeZone
import android.app.usage.StorageStatsManager
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.os.BatteryManager
import android.os.storage.StorageManager
import android.telephony.TelephonyCallback
import android.telephony.TelephonyDisplayInfo
import android.telephony.TelephonyManager
import android.text.format.DateFormat
import android.text.format.Formatter
import com.geol.pixelcaps.R
import com.geol.pixelcaps.estado.Avisos
import com.geol.pixelcaps.estado.Dato
import com.geol.pixelcaps.estado.LineaDato
import com.geol.pixelcaps.estado.ValorDato
import java.util.Calendar
import java.util.Date
import kotlin.math.abs

/**
 * Lee los datos del carrusel. Nada corre en segundo plano: cada dato se consulta en el momento
 * en que se va a mostrar (un par de llamadas al sistema, sin esperas). Lo único asíncrono es la
 * generación de la red móvil (4G/5G), que Android entrega por un aviso que se pide al abrir el
 * carrusel y se suelta en cuanto llega.
 */
class FuenteDatos(private val ctx: Context, private val alCambiar: () -> Unit) {

    /** "5G", "4G"…: la misma que muestra la barra de estado. null = aún no se sabe. */
    private var generacion: String? = null
    private var escuchandoRed: TelephonyCallback? = null

    /** Total y libre del almacenamiento (se leen fuera del hilo principal al abrir el carrusel). */
    @Volatile private var almac: Pair<Long, Long>? = null
    private val trabajo = java.util.concurrent.Executors.newSingleThreadExecutor()

    // Los que piden permiso: se leen fuera del hilo principal al abrir el carrusel (null = aún no).
    @Volatile private var evento: ValorDato? = null
    @Volatile private var movilHoy: Long? = null
    @Volatile private var pantallaHoy: Pair<Long, Pair<String, Long>?>? = null
    @Volatile private var pasos: Pasos.Lectura? = null

    /**
     * El carrusel se abre: se pide la generación de la red móvil (una sola vez, sin quedarse
     * escuchando) y se leen en segundo plano el almacenamiento y los datos encendidos que lo
     * necesitan (calendario, uso de datos, tiempo de pantalla). Los pasos: una lectura del sensor.
     */
    fun preparar(datos: Collection<Dato> = Dato.entries) {
        if (Dato.EVENTO in datos && PermisosDatos.listo(ctx, Dato.EVENTO)) trabajo.execute {
            val v = runCatching { leerEvento() }.getOrNull() ?: return@execute
            ctx.mainExecutor.execute { evento = v; alCambiar() }
        }
        if (Dato.DATOS_MOVILES in datos && PermisosDatos.accesoUso(ctx)) trabajo.execute {
            val v = runCatching { leerMovilHoy() }.getOrNull() ?: return@execute
            ctx.mainExecutor.execute { if (v != movilHoy) { movilHoy = v; alCambiar() } }
        }
        if (Dato.PANTALLA in datos && PermisosDatos.accesoUso(ctx)) trabajo.execute {
            val v = runCatching { leerPantallaHoy() }.getOrNull() ?: return@execute
            ctx.mainExecutor.execute { if (v != pantallaHoy) { pantallaHoy = v; alCambiar() } }
        }
        if (Dato.PASOS in datos && Pasos.permitido(ctx)) Pasos.leerSensor(ctx) { v ->
            if (v != null) { pasos = Pasos.registrar(ctx, v); alCambiar() }
        }
        trabajo.execute {
            val ssm = ctx.getSystemService(StorageStatsManager::class.java)
            val r = runCatching { ssm.getTotalBytes(StorageManager.UUID_DEFAULT) to ssm.getFreeBytes(StorageManager.UUID_DEFAULT) }.getOrNull()
                ?: return@execute
            ctx.mainExecutor.execute { if (r != almac) { almac = r; alCambiar() } }
        }
        if (escuchandoRed != null) return
        val tm = ctx.getSystemService(TelephonyManager::class.java) ?: return
        val cb = object : TelephonyCallback(), TelephonyCallback.DisplayInfoListener {
            override fun onDisplayInfoChanged(info: TelephonyDisplayInfo) {
                val nueva = generacionDe(info)
                soltarRed()
                if (nueva != generacion) { generacion = nueva; alCambiar() }
            }
        }
        escuchandoRed = cb
        val ok = runCatching { tm.registerTelephonyCallback(ctx.mainExecutor, cb) }.isSuccess
        if (!ok) escuchandoRed = null
    }

    fun soltarRed() {
        val cb = escuchandoRed ?: return
        escuchandoRed = null
        runCatching { ctx.getSystemService(TelephonyManager::class.java)?.unregisterTelephonyCallback(cb) }
    }

    fun leer(d: Dato): ValorDato = runCatching {
        when (d) {
            Dato.ALARMA -> alarma()
            Dato.BATERIA -> bateria()
            Dato.BLUETOOTH -> bluetooth()
            Dato.RED -> red()
            Dato.ALMACENAMIENTO -> almacenamiento()
            Dato.EVENTO -> evento ?: cargando(d)
            Dato.PASOS -> pasosHoy()
            Dato.DATOS_MOVILES -> movil()
            Dato.PANTALLA -> pantalla()
        }
    }.getOrElse { ValorDato(d, d.icono, Avisos.BLANCO, "—", ctx.getString(d.nombre)) }

    private fun cargando(d: Dato) = ValorDato(d, d.icono, 0, "…", ctx.getString(d.nombre))

    // ---- Próximo evento (calendario) ----

    /** El siguiente evento con hora (o, si no hay, el de todo el día) de los próximos 7 días. */
    private fun leerEvento(): ValorDato {
        val ahora = System.currentTimeMillis()
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon().also {
            ContentUris.appendId(it, ahora - DIA_MS)
            ContentUris.appendId(it, ahora + 7 * DIA_MS)
        }.build()
        val proy = arrayOf(
            CalendarContract.Instances.TITLE, CalendarContract.Instances.BEGIN,
            CalendarContract.Instances.END, CalendarContract.Instances.ALL_DAY,
        )
        var todoElDia: ValorDato? = null
        var diaTodo = Long.MAX_VALUE
        ctx.contentResolver.query(
            uri, proy, "${CalendarContract.Instances.VISIBLE} = 1", null, "${CalendarContract.Instances.BEGIN} ASC",
        )?.use { c ->
            while (c.moveToNext()) {
                val titulo = c.getString(0)?.takeIf { it.isNotBlank() } ?: ctx.getString(R.string.evento_sin_titulo)
                val ini = c.getLong(1); val fin = c.getLong(2)
                if (c.getInt(3) == 1) {
                    // Todo el día: Android lo guarda en UTC; se pasa al mismo día en la hora local.
                    val iniLocal = local(ini); val finLocal = local(fin)
                    if (finLocal > ahora && todoElDia == null) {
                        diaTodo = maxOf(iniLocal, Pasos.inicioHoy())
                        todoElDia = ValorDato(
                            Dato.EVENTO, R.drawable.tb_calendar_event, 0, recortar(titulo), titulo,
                            ctx.getString(R.string.evento_todo_el_dia, dia(maxOf(iniLocal, ahora))),
                        )
                    }
                    continue
                }
                if (fin <= ahora) continue
                // Un evento de todo el día de un día anterior va primero.
                if (todoElDia != null && diaTodo < inicioDe(ini)) return todoElDia
                val corto: String; val detalle: String
                if (ini <= ahora) {
                    corto = ctx.getString(R.string.evento_ahora)
                    detalle = ctx.getString(R.string.evento_ahora_hasta, hora(fin))
                } else {
                    corto = if (dia(ini) == ctx.getString(R.string.hoy)) hora(ini) else dia(ini)
                    detalle = ctx.getString(R.string.evento_cuando, dia(ini), hora(ini), hora(fin))
                }
                return ValorDato(Dato.EVENTO, R.drawable.tb_calendar_event, 0, corto, titulo, detalle)
            }
        }
        todoElDia?.let { return it }
        val t = ctx.getString(R.string.evento_ninguno)
        return ValorDato(Dato.EVENTO, R.drawable.tb_calendar_event, 0, t, t, ctx.getString(R.string.evento_7_dias))
    }

    private fun inicioDe(ms: Long) = Calendar.getInstance().apply {
        timeInMillis = ms; set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    /** Medianoche UTC de un evento de todo el día → medianoche local del mismo día. */
    private fun local(utc: Long): Long {
        val u = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = utc }
        return Calendar.getInstance().apply {
            clear(); set(u.get(Calendar.YEAR), u.get(Calendar.MONTH), u.get(Calendar.DAY_OF_MONTH))
        }.timeInMillis
    }

    // ---- Pasos del día ----

    private fun pasosHoy(): ValorDato {
        val l = pasos ?: return cargando(Dato.PASOS)
        val n = NumberFormat.getIntegerInstance().format(l.pasos)
        val detalle = if (l.desde <= Pasos.inicioHoy()) ctx.getString(R.string.pasos_desde_medianoche)
        else ctx.getString(R.string.pasos_desde, hora(l.desde))
        val titulo = ctx.resources.getQuantityString(R.plurals.pasos_n, l.pasos.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(), n)
        return ValorDato(Dato.PASOS, R.drawable.tb_walk, COLOR_PASOS, n, titulo, detalle)
    }

    // ---- Datos móviles usados hoy (acceso al uso) ----

    @Suppress("DEPRECATION") // TYPE_MOBILE sigue siendo el tipo que pide NetworkStatsManager
    private fun leerMovilHoy(): Long {
        val nsm = ctx.getSystemService(NetworkStatsManager::class.java)
        val b = nsm.querySummaryForDevice(ConnectivityManager.TYPE_MOBILE, null, Pasos.inicioHoy(), System.currentTimeMillis())
        return b.rxBytes + b.txBytes
    }

    private fun movil(): ValorDato {
        val v = movilHoy ?: return cargando(Dato.DATOS_MOVILES)
        val t = Formatter.formatShortFileSize(ctx, v)
        return ValorDato(Dato.DATOS_MOVILES, R.drawable.tb_arrows_down_up, 0, t, t, ctx.getString(R.string.dato_datos_moviles_det))
    }

    // ---- Tiempo de pantalla de hoy (acceso al uso) ----

    /** Suma el tiempo de las apps al frente desde la medianoche (sin contar la pantalla de inicio). */
    private fun leerPantallaHoy(): Pair<Long, Pair<String, Long>?> {
        val usm = ctx.getSystemService(UsageStatsManager::class.java)
        val ahora = System.currentTimeMillis()
        val inicio = Pasos.inicioHoy()
        val inicioApp = ctx.packageManager.resolveActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0)
            ?.activityInfo?.packageName
        val fuera = setOfNotNull(inicioApp, "com.android.systemui")
        val abiertas = HashMap<String, Long>()
        val porApp = HashMap<String, Long>()
        fun cerrar(p: String, t: Long) { abiertas.remove(p)?.let { porApp[p] = (porApp[p] ?: 0L) + (t - it).coerceAtLeast(0L) } }
        val ev = usm.queryEvents(inicio, ahora)
        val e = UsageEvents.Event()
        while (ev.hasNextEvent()) {
            ev.getNextEvent(e)
            val p = e.packageName ?: continue
            when (e.eventType) {
                UsageEvents.Event.ACTIVITY_RESUMED -> if (p !in fuera && p !in abiertas) abiertas[p] = e.timeStamp
                UsageEvents.Event.ACTIVITY_PAUSED, UsageEvents.Event.ACTIVITY_STOPPED -> cerrar(p, e.timeStamp)
                UsageEvents.Event.SCREEN_NON_INTERACTIVE -> abiertas.keys.toList().forEach { cerrar(it, e.timeStamp) }
            }
        }
        abiertas.keys.toList().forEach { cerrar(it, ahora) }
        val total = porApp.values.sum()
        val mas = porApp.maxByOrNull { it.value }?.let { (p, ms) ->
            val nombre = runCatching {
                ctx.packageManager.getApplicationLabel(ctx.packageManager.getApplicationInfo(p, 0)).toString()
            }.getOrNull()
            nombre?.let { it to ms }
        }
        return total to mas
    }

    private fun pantalla(): ValorDato {
        val (total, mas) = pantallaHoy ?: return cargando(Dato.PANTALLA)
        val t = duracion(total)
        val detalle = mas?.let { ctx.getString(R.string.pantalla_mas_usada, it.first, duracion(it.second)) }
            ?: ctx.getString(R.string.dato_pantalla_det)
        return ValorDato(Dato.PANTALLA, R.drawable.tb_device_mobile, 0, t, t, detalle)
    }

    private fun duracion(ms: Long): String {
        val min = ms / 60_000L
        return if (min >= 60) ctx.getString(R.string.duracion_h_min, min / 60, min % 60) else ctx.getString(R.string.duracion_min, min)
    }

    // ---- Próxima alarma ----

    private fun alarma(): ValorDato {
        val am = ctx.getSystemService(AlarmManager::class.java)
        val prox = am?.nextAlarmClock?.triggerTime
            ?: return ValorDato(Dato.ALARMA, R.drawable.tb_alarm_off, 0, ctx.getString(R.string.sin_alarma), ctx.getString(R.string.sin_alarma))
        val hora = DateFormat.getTimeFormat(ctx).format(Date(prox))
        val falta = ((prox - System.currentTimeMillis()) / 60_000L).coerceAtLeast(0L)
        val faltan = when {
            falta >= 24 * 60 -> ctx.getString(R.string.faltan_d_h, falta / (24 * 60), falta % (24 * 60) / 60)
            falta >= 60 -> ctx.getString(R.string.faltan_h_min, falta / 60, falta % 60)
            else -> ctx.getString(R.string.faltan_min, falta)
        }
        return ValorDato(Dato.ALARMA, R.drawable.tb_alarm, 0, hora, hora, "${dia(prox)} · $faltan")
    }

    /** "Hoy", "Mañana" o el día de la semana. */
    private fun dia(ms: Long): String {
        val hoy = Calendar.getInstance()
        val c = Calendar.getInstance().apply { timeInMillis = ms }
        val dias = ((inicioDelDia(c) - inicioDelDia(hoy)) / 86_400_000L).toInt()
        return when (dias) {
            0 -> ctx.getString(R.string.hoy)
            1 -> ctx.getString(R.string.manana)
            else -> DateFormat.format("EEEE", c).toString().replaceFirstChar { it.titlecase() }
        }
    }

    private fun inicioDelDia(c: Calendar): Long = (c.clone() as Calendar).apply {
        set(Calendar.HOUR_OF_DAY, 12); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    // ---- Batería del teléfono ----

    private fun bateria(): ValorDato {
        val bm = ctx.getSystemService(BatteryManager::class.java)
        val pct = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY).coerceIn(0, 100)
        val cargando = bm.isCharging
        val icono = when {
            cargando -> R.drawable.tb_battery_charging
            pct > 80 -> R.drawable.tb_battery_4
            pct > 55 -> R.drawable.tb_battery_3
            pct > 25 -> R.drawable.tb_battery_2
            else -> R.drawable.tb_battery_1
        }
        val color = if (pct <= 15 && !cargando) Avisos.ROJO else Avisos.VERDE
        val detalle = if (cargando) {
            val ms = bm.computeChargeTimeRemaining()
            when {
                pct >= 100 -> ctx.getString(R.string.bateria_cargada)
                ms > 0 -> ctx.getString(R.string.bateria_llena_a_las, hora(System.currentTimeMillis() + ms))
                else -> ctx.getString(R.string.bateria_cargando)
            }
        } else {
            // Android no comparte su estimación: se calcula con el consumo de este momento (aproximado).
            val carga = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER).toLong() // µAh
            val corriente = abs(bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW).toLong()) // µA
            val horas = if (carga > 0 && corriente > 1000) carga.toDouble() / corriente else -1.0
            when {
                horas in 0.25..20.0 -> ctx.getString(R.string.bateria_dura_hasta, hora(System.currentTimeMillis() + (horas * 3_600_000).toLong()))
                horas > 20.0 && horas < 96.0 -> ctx.getString(R.string.bateria_dura_horas, horas.toInt())
                else -> null
            }
        }
        val texto = "$pct %"
        return ValorDato(Dato.BATERIA, icono, color, texto, texto, detalle, progreso = pct / 100f, nivel = pct)
    }

    private fun hora(ms: Long) = DateFormat.getTimeFormat(ctx).format(Date(ms))

    // ---- Bluetooth conectado ----

    private fun bluetooth(): ValorDato {
        val nombre = ctx.getString(R.string.dato_bluetooth)
        if (ctx.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
            return ValorDato(Dato.BLUETOOTH, R.drawable.tb_bluetooth, Avisos.BLANCO, "—", nombre, ctx.getString(R.string.bt_sin_permiso))
        }
        val ad = ctx.getSystemService(BluetoothManager::class.java)?.adapter
        if (ad == null || !ad.isEnabled) {
            return ValorDato(Dato.BLUETOOTH, R.drawable.tb_bluetooth_off, Avisos.BLANCO, ctx.getString(R.string.apagado), ctx.getString(R.string.bt_apagado))
        }
        val conectados = ad.bondedDevices.orEmpty().filter { conectado(it) }
        if (conectados.isEmpty()) {
            return ValorDato(Dato.BLUETOOTH, R.drawable.tb_bluetooth, COLOR_BT, ctx.getString(R.string.ninguno), nombre, ctx.getString(R.string.bt_nada))
        }
        val lineas = conectados.take(3).map { d ->
            val nivel = bateriaDe(d)
            LineaDato(iconoDe(d), nombreDe(d), if (nivel in 0..100) "$nivel %" else "")
        }
        // En la isla compacta el nombre va recortado (si no cabe, la isla escondería el texto).
        val corto = if (conectados.size == 1) recortar(lineas[0].nombre) else ctx.resources.getQuantityString(R.plurals.bt_conectados, conectados.size, conectados.size)
        return ValorDato(Dato.BLUETOOTH, R.drawable.tb_bluetooth_connected, COLOR_BT, corto, nombre, lineas = lineas)
    }

    private fun recortar(t: String) = if (t.length <= 12) t else t.take(11).trimEnd() + "…"

    /**
     * Mantener Bluetooth en los accesos: los conectados con su batería y, debajo, los emparejados
     * sin conectar ("sin conectar").
     */
    fun listaBluetooth(): ValorDato = runCatching {
        val base = bluetooth()
        val ad = ctx.getSystemService(BluetoothManager::class.java)?.adapter
        if (ad == null || !ad.isEnabled || ctx.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
            return@runCatching base
        }
        val emparejados = ad.bondedDevices.orEmpty()
        val (con, sin) = emparejados.partition { conectado(it) }
        val lineas = con.map { d -> bateriaDe(d).let { n -> LineaDato(iconoDe(d), nombreDe(d), if (n in 0..100) "$n %" else "") } } +
            sin.map { d -> LineaDato(iconoDe(d), nombreDe(d), ctx.getString(R.string.sin_conectar), apagada = true) }
        val titulo = if (con.isEmpty()) ctx.getString(R.string.bt_nada) else ctx.resources.getQuantityString(R.plurals.bt_conectados, con.size, con.size)
        ValorDato(Dato.BLUETOOTH, if (con.isEmpty()) R.drawable.tb_bluetooth else R.drawable.tb_bluetooth_connected, COLOR_BT,
            titulo, titulo, lineas = lineas.take(3))
    }.getOrElse { bluetooth() }

    @android.annotation.SuppressLint("MissingPermission")
    private fun nombreDe(d: BluetoothDevice): String = d.alias ?: d.name ?: d.address

    /** Mismo método que usa Android (oculto): funciona en el Pixel; si falla, se toma como no conectado. */
    private fun conectado(d: BluetoothDevice): Boolean =
        runCatching { BluetoothDevice::class.java.getMethod("isConnected").invoke(d) as Boolean }.getOrDefault(false)

    private fun bateriaDe(d: BluetoothDevice): Int =
        runCatching { BluetoothDevice::class.java.getMethod("getBatteryLevel").invoke(d) as Int }.getOrDefault(-1)

    @android.annotation.SuppressLint("MissingPermission")
    private fun iconoDe(d: BluetoothDevice): Int {
        val c = runCatching { d.bluetoothClass }.getOrNull() ?: return R.drawable.tb_bluetooth
        return when (c.majorDeviceClass) {
            BluetoothClass.Device.Major.AUDIO_VIDEO -> when (c.deviceClass) {
                BluetoothClass.Device.AUDIO_VIDEO_LOUDSPEAKER, BluetoothClass.Device.AUDIO_VIDEO_HIFI_AUDIO,
                BluetoothClass.Device.AUDIO_VIDEO_PORTABLE_AUDIO -> R.drawable.tb_device_speaker
                else -> R.drawable.tb_headphones
            }
            BluetoothClass.Device.Major.WEARABLE -> R.drawable.tb_device_watch
            BluetoothClass.Device.Major.COMPUTER -> R.drawable.tb_device_desktop
            BluetoothClass.Device.Major.PHONE -> R.drawable.tb_device_mobile
            else -> R.drawable.tb_bluetooth
        }
    }

    // ---- Red conectada ----

    private fun red(): ValorDato {
        val cm = ctx.getSystemService(ConnectivityManager::class.java)
        val caps = cm.getNetworkCapabilities(cm.activeNetwork)
        val nombre = ctx.getString(R.string.dato_red)
        return when {
            caps == null -> {
                val t = ctx.getString(R.string.red_sin)
                ValorDato(Dato.RED, R.drawable.tb_world_off, Avisos.BLANCO, t, t)
            }
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> {
                val wifi = ctx.getString(R.string.red_wifi)
                val senal = caps.signalStrength.takeIf { it != NetworkCapabilities.SIGNAL_STRENGTH_UNSPECIFIED }?.let { rssi ->
                    val wm = ctx.getSystemService(WifiManager::class.java)
                    val nivel = wm.calculateSignalLevel(rssi)
                    val max = wm.maxSignalLevel.coerceAtLeast(1)
                    ctx.getString(
                        when {
                            nivel >= max -> R.string.senal_excelente
                            nivel * 3 >= max * 2 -> R.string.senal_buena
                            nivel * 3 >= max -> R.string.senal_media
                            else -> R.string.senal_debil
                        },
                    )
                }
                // Con permiso de ubicación (opcional), Android deja ver el nombre de la red.
                val ssid = nombreWifi()
                if (ssid != null) ValorDato(Dato.RED, R.drawable.tb_wifi, Avisos.BLANCO, recortar(ssid), ssid, senal?.let { "$wifi · $it" } ?: wifi)
                else ValorDato(Dato.RED, R.drawable.tb_wifi, Avisos.BLANCO, wifi, wifi, senal ?: nombre)
            }
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> {
                val g = generacion
                val datos = ctx.getString(R.string.red_datos)
                ValorDato(Dato.RED, R.drawable.tb_antenna_bars_5, Avisos.BLANCO, g ?: datos, if (g != null) "$datos · $g" else datos)
            }
            else -> {
                val t = ctx.getString(R.string.red_otra)
                ValorDato(Dato.RED, R.drawable.tb_world_off, Avisos.BLANCO, t, t)
            }
        }
    }

    @Suppress("DEPRECATION") // connectionInfo: la forma sin escucha de pedir el nombre (con permiso de ubicación)
    private fun nombreWifi(): String? {
        if (!PermisosDatos.concedidos(ctx, PermisosDatos.UBICACION)) return null
        val ssid = runCatching { ctx.getSystemService(WifiManager::class.java).connectionInfo?.ssid }.getOrNull() ?: return null
        return ssid.removeSurrounding("\"").takeIf { it.isNotBlank() && it != "<unknown ssid>" }
    }

    private fun generacionDe(i: TelephonyDisplayInfo): String? = when (i.overrideNetworkType) {
        TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_NR_NSA, TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_NR_ADVANCED -> "5G"
        TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_LTE_CA, TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_LTE_ADVANCED_PRO -> "4G+"
        else -> when (i.networkType) {
            TelephonyManager.NETWORK_TYPE_NR -> "5G"
            TelephonyManager.NETWORK_TYPE_LTE, TelephonyManager.NETWORK_TYPE_IWLAN -> "4G"
            TelephonyManager.NETWORK_TYPE_HSPAP, TelephonyManager.NETWORK_TYPE_HSPA, TelephonyManager.NETWORK_TYPE_HSDPA,
            TelephonyManager.NETWORK_TYPE_HSUPA, TelephonyManager.NETWORK_TYPE_UMTS -> "3G"
            TelephonyManager.NETWORK_TYPE_EDGE, TelephonyManager.NETWORK_TYPE_GPRS, TelephonyManager.NETWORK_TYPE_GSM -> "2G"
            else -> null
        }
    }

    // ---- Almacenamiento ----

    private fun almacenamiento(): ValorDato {
        val (total, libre) = almac ?: return ValorDato(Dato.ALMACENAMIENTO, R.drawable.tb_database, COLOR_ALMAC, "…", ctx.getString(R.string.dato_almacenamiento))
        val texto = ctx.getString(R.string.almac_libres, Formatter.formatShortFileSize(ctx, libre))
        val usado = if (total > 0) 1f - libre.toFloat() / total else -1f
        return ValorDato(
            Dato.ALMACENAMIENTO, R.drawable.tb_database, COLOR_ALMAC, texto, texto,
            ctx.getString(R.string.almac_de, Formatter.formatShortFileSize(ctx, total)), progreso = usado,
        )
    }

    private companion object {
        const val COLOR_BT = 0xFF9EC5FF.toInt()
        const val COLOR_ALMAC = 0xFFFFB35C.toInt()
        const val COLOR_PASOS = 0xFF8EE6A0.toInt()
        const val DIA_MS = 86_400_000L
    }
}
