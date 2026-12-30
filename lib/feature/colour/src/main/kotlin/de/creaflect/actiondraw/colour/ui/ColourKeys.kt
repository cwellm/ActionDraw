package de.creaflect.actiondraw.colour.ui

import androidx.compose.ui.input.key.Key
import de.creaflect.actiondraw.colour.ColourRoomState

/** The Colour room's hotkeys, as the hotkey sheet lists them. */
object ColourHotkeys {
    const val TITLE = "Colour"
    val ROWS: List<Pair<String, String>> = listOf(
        "click a swatch" to "copy its hex · right click: as CSS, or into the checker",
        "Space" to "a new palette of the chosen harmony (a custom one keeps its kept colours)",
        "drag a palette's bottom edge · the divider" to "taller swatches · a wider checker",
        "Ctrl+Z / Ctrl+Y (Ctrl+Shift+Z)" to "undo / redo",
        "Esc" to "back where you came from",
    )
}

/**
 * The Colour room's keys as a plain function of the key pressed, so they can be tested: Esc out,
 * Space a new palette — not while a field of the room is being typed in — and Ctrl+Z, Ctrl+Y or
 * Ctrl+Shift+Z undo and redo.
 */
fun handleColourKey(key: Key, state: ColourRoomState, ctrl: Boolean = false, shift: Boolean = false): Boolean = when {
    ctrl && key == Key.Z && !shift -> state.undo().let { true }
    ctrl && (key == Key.Y || (key == Key.Z && shift)) -> state.redo().let { true }
    ctrl -> false
    else -> when (key) {
        Key.Escape -> {
            state.leave()
            true
        }
        Key.Spacebar -> {
            if (!state.typing) state.generate()
            !state.typing
        }
        else -> false
    }
}
