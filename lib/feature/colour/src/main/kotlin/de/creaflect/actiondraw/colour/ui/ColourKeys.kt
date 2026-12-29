package de.creaflect.actiondraw.colour.ui

import androidx.compose.ui.input.key.Key
import de.creaflect.actiondraw.colour.ColourRoomState

/** The Colour room's hotkeys, as the hotkey sheet lists them. */
object ColourHotkeys {
    const val TITLE = "Colour"
    val ROWS: List<Pair<String, String>> = listOf(
        "click a swatch" to "copy its hex · right click: as CSS, or into the checker",
        "Esc" to "back where you came from",
    )
}

/** The Colour room's keys as a plain function of the key pressed, so they can be tested. */
fun handleColourKey(key: Key, state: ColourRoomState): Boolean = when (key) {
    Key.Escape -> {
        state.leave()
        true
    }
    else -> false
}
