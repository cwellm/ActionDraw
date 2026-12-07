package de.creaflect.actiondraw.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer

/**
 * A cross-fade over [fadeMs] each time [swaps] counts on (F10.2): the frame drawn before stays as it
 * was last drawn and fades out over the frame drawn now. Two recorded layers take turns — the one
 * [swaps] points at records what is drawn now, the other still holds the frame before — so the
 * frame before needs no keeping of its own, and nothing about input changes: only what is drawn.
 */
@Composable
fun Modifier.crossfadeOnSwap(swaps: Int, fadeMs: Int): Modifier {
    val layers = listOf(rememberGraphicsLayer(), rememberGraphicsLayer())
    // A new swap starts its frame before fully there, and lets it go.
    val before = remember(swaps) { Animatable(1f) }
    LaunchedEffect(swaps) { before.animateTo(0f, tween(fadeMs)) }
    return drawWithContent {
        val now = layers[swaps % 2]
        val then = layers[(swaps + 1) % 2]
        now.record { this@drawWithContent.drawContent() }
        now.alpha = 1f
        drawLayer(now)
        val fading = before.value
        if (swaps > 0 && fading > 0f) {
            then.alpha = fading
            drawLayer(then)
        }
    }
}
