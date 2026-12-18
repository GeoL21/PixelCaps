package com.geol.pixelcaps.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext

/** ¿El sistema permite el desenfoque entre ventanas ahora? (se actualiza solo). */
@Composable
fun desenfoqueDisponible(): Boolean {
    val ctx = LocalContext.current
    val wm = remember { ctx.getSystemService(android.view.WindowManager::class.java) }
    var si by remember { mutableStateOf(wm.isCrossWindowBlurEnabled) }
    DisposableEffect(wm) {
        val oyente = java.util.function.Consumer<Boolean> { si = it }
        wm.addCrossWindowBlurEnabledListener(ctx.mainExecutor, oyente)
        onDispose { wm.removeCrossWindowBlurEnabledListener(oyente) }
    }
    return si
}
