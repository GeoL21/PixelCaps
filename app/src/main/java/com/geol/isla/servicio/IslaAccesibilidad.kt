package com.geol.isla.servicio

import android.accessibilityservice.AccessibilityService
import android.util.Log
import android.view.accessibility.AccessibilityEvent

/**
 * Servicio de accesibilidad que aloja la ventana de la isla (TYPE_ACCESSIBILITY_OVERLAY).
 * Etapa 1: solo confirma que el sistema lo conecta.
 */
class IslaAccesibilidad : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        Log.i(TAG, "Servicio de accesibilidad conectado")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit

    private companion object {
        const val TAG = "Isla"
    }
}
