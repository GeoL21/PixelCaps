package com.geol.pixelcaps.movimiento

import android.content.Context
import android.provider.Settings
import android.view.animation.Interpolator
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MotionScheme
import androidx.core.view.animation.PathInterpolatorCompat
import androidx.dynamicanimation.animation.SpringForce
import kotlin.math.ln
import kotlin.math.pow

/**
 * Único lugar con los valores de movimiento (iOS 27 convertido a Android, masa = 1).
 * rigidez = (2π / duración)², amortiguación = 1 − rebote. Fijos: no se cambian desde Ajustes.
 * Lo usan la isla (Views + SpringForce) y la app (Compose).
 */
object Movimiento {
    const val ISLA_K = 246.74f;  const val ISLA_Z = 0.800f   // isla dinámica: expandir (0,40 s, rebote 0,20)
    const val CERRAR_Z = 1.000f                               // isla: cerrar, misma rigidez y sin rebote
    const val BOUNCY_K = 157.91f; const val BOUNCY_Z = 0.700f // .bouncy (burbuja y modo "elástico")
    const val SNAPPY_K = 157.91f; const val SNAPPY_Z = 0.850f // .snappy
    const val SMOOTH_K = 157.91f; const val SMOOTH_Z = 1.000f // .smooth
    const val NORMAL_K = 438.65f; const val NORMAL_Z = 0.850f // soltar swipe / movimiento normal de la UI
    const val PANTALLA_Z = 1.000f                             // cambio de pantalla (438,65 sin rebote)
    const val INTER_K = 1754.60f; const val INTER_Z = 0.860f  // .interactiveSpring: soltar un arrastre
    const val SHEET_K = 180.00f;  const val SHEET_Z = 0.924f  // sheet de iOS medido
    const val ALERTA_K = 180.00f; const val ALERTA_Z = 0.656f // alerta de iOS medida
    const val MICRO_K = 631.65f;  const val MICRO_Z = 0.850f  // microinteracción, botón → píldora
    const val BOTON_K = 986.96f;  const val BOTON_Z = 0.900f  // toque de botón
    const val EXITO_K = 986.96f;  const val EXITO_Z = 0.800f  // check de éxito

    const val UMBRAL_ESCALA = 0.002f      // escala y alfa
    const val UMBRAL_PX = 1f              // posición y tamaño
    const val FUNDIDO_MS = 150L           // entrada de contenido, easeOut
    const val SALIDA_MS = 100L            // salida de contenido
    const val LATIDO_MS = 700L            // punto de grabación que late (como el punto "en vivo")
    const val TOUCH_SLOP_DP = 10f
    const val DECELERACION = 0.998f
    const val LIGA = 0.55f
    const val ESCALONADO_GRUPO_MS = 30L
    /** Tope de la velocidad (px/s) con la que vuelve el efecto liga tras un fling. */
    const val VEL_MAX_LIGA = 3000f
    const val ESCALA_BOTON = 0.92f        // toque de botón de la isla
    /** Impulso (escala/s) que, con el resorte BOTON, lleva la escala de 1 a ~0,92 y de vuelta a 1. */
    const val IMPULSO_BOTON = 6.4f
    const val ESCALA_TARJETA = 0.97f      // toque de tarjeta o fila en la app
    const val ESCALA_ALERTA = 0.8f        // diálogo que aparece
    const val ALERTA_FONDO_MS = 300       // oscurecido detrás del diálogo
    val EASE_OUT = floatArrayOf(0f, 0f, 0.58f, 1f)
    val EASE_IN_OUT = floatArrayOf(0.42f, 0f, 0.58f, 1f)

    /** "Quitar animaciones" del sistema: todo pasa a fundido de 150 ms. Se lee al iniciar el servicio y la actividad. */
    @Volatile var reducido = false

    fun leerReducido(ctx: Context) {
        reducido = Settings.Global.getFloat(ctx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }

    fun aplicar(f: SpringForce, k: Float, z: Float) { f.stiffness = k; f.dampingRatio = z }

    /** Curva easeOut para Views (un solo objeto). */
    val easeOut: Interpolator by lazy { PathInterpolatorCompat.create(EASE_OUT[0], EASE_OUT[1], EASE_OUT[2], EASE_OUT[3]) }

    // ---- Tacto ----

    /** Efecto liga: cuánto se ve desplazado al pasarse [x] en un contenedor de tamaño [d]. */
    fun liga(x: Float, d: Float): Float {
        if (d <= 0f) return 0f
        val s = if (x < 0f) -1f else 1f
        val a = kotlin.math.abs(x)
        return s * (1f - 1f / (a * LIGA / d + 1f)) * d
    }

    /** Al revés: cuánto se pasó el dedo para que se vea desplazado [b]. */
    fun ligaInversa(b: Float, d: Float): Float {
        if (d <= 0f || b == 0f) return 0f
        val s = if (b < 0f) -1f else 1f
        val a = kotlin.math.abs(b).coerceAtMost(d * 0.999f)
        return s * a * d / ((d - a) * LIGA)
    }

    /** Distancia que recorre la inercia con velocidad [v0] (px/s). */
    fun proyeccion(v0: Float, r: Float = DECELERACION): Float = (v0 / 1000f) * r / (1f - r)

    /** Posición de la inercia a los [t] ms. */
    fun inercia(v0: Float, t: Float, r: Float = DECELERACION): Float = v0 / 1000f * (r.pow(t) - 1f) / ln(r)

    // ---- Compose ----

    val easeOutC = CubicBezierEasing(EASE_OUT[0], EASE_OUT[1], EASE_OUT[2], EASE_OUT[3])
    val easeInOutC = CubicBezierEasing(EASE_IN_OUT[0], EASE_IN_OUT[1], EASE_IN_OUT[2], EASE_IN_OUT[3])

    fun <T> fundido(): FiniteAnimationSpec<T> = tween(FUNDIDO_MS.toInt(), easing = easeOutC)

    /** Resorte de Compose (o fundido de 150 ms si "Quitar animaciones"). */
    fun <T> resorte(k: Float, z: Float, umbral: T? = null): FiniteAnimationSpec<T> =
        if (reducido) fundido() else spring(dampingRatio = z, stiffness = k, visibilityThreshold = umbral)

    fun <T> boton(umbral: T? = null) = resorte(BOTON_K, BOTON_Z, umbral)
    fun <T> micro(umbral: T? = null) = resorte(MICRO_K, MICRO_Z, umbral)
    fun <T> snappy(umbral: T? = null) = resorte(SNAPPY_K, SNAPPY_Z, umbral)
    fun <T> inter(umbral: T? = null) = resorte(INTER_K, INTER_Z, umbral)
    fun <T> pantalla(umbral: T? = null) = resorte(NORMAL_K, PANTALLA_Z, umbral)
    fun <T> exito(umbral: T? = null) = resorte(EXITO_K, EXITO_Z, umbral)
    fun <T> alerta(umbral: T? = null) = resorte(ALERTA_K, ALERTA_Z, umbral)
    fun <T> sheet(umbral: T? = null) = resorte(SHEET_K, SHEET_Z, umbral)
    fun escala(): FiniteAnimationSpec<Float> = boton(UMBRAL_ESCALA)

    /** MotionScheme de Material 3 con los resortes de iOS: así todos los componentes los usan. */
    @OptIn(ExperimentalMaterial3ExpressiveApi::class)
    fun esquema(): MotionScheme = object : MotionScheme {
        override fun <T> defaultSpatialSpec(): FiniteAnimationSpec<T> = resorte(NORMAL_K, NORMAL_Z)
        override fun <T> fastSpatialSpec(): FiniteAnimationSpec<T> = resorte(BOTON_K, BOTON_Z)
        override fun <T> slowSpatialSpec(): FiniteAnimationSpec<T> = resorte(SNAPPY_K, SNAPPY_Z)
        override fun <T> defaultEffectsSpec(): FiniteAnimationSpec<T> = resorte(NORMAL_K, 1f)
        override fun <T> fastEffectsSpec(): FiniteAnimationSpec<T> = resorte(BOTON_K, 1f)
        override fun <T> slowEffectsSpec(): FiniteAnimationSpec<T> = resorte(SNAPPY_K, 1f)
    }

}
