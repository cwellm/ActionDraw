package de.creaflect.actiondraw

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.Button
import androidx.compose.material.Checkbox
import androidx.compose.material.MaterialTheme
import androidx.compose.material.OutlinedButton
import androidx.compose.material.Surface
import androidx.compose.material.Text
import androidx.compose.material.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import de.creaflect.actiondraw.board.BoardState
import de.creaflect.actiondraw.board.ui.BoardCanvasSetting
import de.creaflect.actiondraw.board.ui.BoardHotkeys
import de.creaflect.actiondraw.collage.ui.CollageHotkeys
import de.creaflect.actiondraw.colour.ui.ColourHotkeys
import de.creaflect.actiondraw.lens.ui.LensRoomHotkeys
import de.creaflect.actiondraw.sketch.SketchHotkeys
import de.creaflect.actiondraw.ui.CompareHotkeys
import de.creaflect.actiondraw.ui.Design
import de.creaflect.actiondraw.ui.HotkeysSheet
import de.creaflect.actiondraw.ui.Lift
import de.creaflect.actiondraw.ui.SessionHotkeys
import de.creaflect.actiondraw.ui.lampShadow

/**
 * Quiet links in the palette's top right corner: where the person's things are, the app's
 * settings, and every hotkey on one sheet. Each is a dialog over the palette, so the palette stays
 * the palette. This fills the screen (and draws nothing but the links) so a sheet's backdrop can
 * cover all of it.
 *
 * On the first start *Where your things are* opens by itself, asking once (F12.3); a place chosen
 * and not found is said under the links until it is found.
 */
@Composable
fun MenuExtras(app: AppState, boards: BoardState, library: LibraryState) {
    var settings by remember { mutableStateOf(false) }
    var hotkeys by remember { mutableStateOf(false) }
    var things by remember { mutableStateOf(library.asking) }
    val missing = remember(library.tick) { library.missing() }
    Box(Modifier.fillMaxSize()) {
        Column(
            horizontalAlignment = Alignment.End,
            modifier = Modifier.align(Alignment.TopEnd).padding(top = 10.dp, end = 24.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = { things = true }, modifier = Modifier.testTag("menu-library")) { Text("Your things", color = Design.colors.muted) }
                TextButton(onClick = { settings = true }, modifier = Modifier.testTag("menu-settings")) { Text("Settings", color = Design.colors.muted) }
                TextButton(onClick = { hotkeys = true }, modifier = Modifier.testTag("menu-hotkeys")) { Text("Hotkeys", color = Design.colors.muted) }
            }
            if (missing.isNotEmpty()) {
                TextButton(onClick = { things = true }, modifier = Modifier.testTag("library-missing")) {
                    Text(missingNote(missing), color = MaterialTheme.colors.error, style = MaterialTheme.typography.caption)
                }
            }
        }
        if (things) {
            val close = {
                library.closed()
                things = false
            }
            MenuScrim(onDismiss = close) { LibrarySheet(library, close) }
        }
        if (settings) {
            MenuScrim(onDismiss = { settings = false }) {
                SettingsSheet(app, boards, onLibrary = {
                    settings = false
                    things = true
                }) { settings = false }
            }
        }
        if (hotkeys) MenuScrim(onDismiss = { hotkeys = false }) { HotkeysSheet(Hotkeys.SECTIONS) { hotkeys = false } }
    }
}

/** What the palette says of the places not found: one by its name, more by their number. */
internal fun missingNote(missing: List<Place>): String =
    if (missing.size == 1) "${missing.single().name}: not found — look for it…" else "${missing.size} places not found — look for them…"

/**
 * *Where your things are* (F12.3): the homes and the drawing folder, each with where it is, opened
 * in the file manager, changed — or, not found, looked for. On the first start it asks for the
 * library, once; after that it offers to put everything in one folder.
 */
@Composable
internal fun ColumnScope.LibrarySheet(library: LibraryState, onClose: () -> Unit) {
    val places = remember(library.tick) { library.places() }
    Text("Where your things are", style = MaterialTheme.typography.h6)
    if (library.asking) {
        Text(
            "Your boards, concepts, sketches and collages can live together in one folder — your library — with a folder " +
                "for each inside it; folders already there are taken as they are. Or keep them where they are now.",
            style = MaterialTheme.typography.body2,
        )
    } else {
        Text(
            "Kept with the settings in ~/.actiondraw: moved, updated or reinstalled, the app still finds them.",
            style = MaterialTheme.typography.caption,
            color = MaterialTheme.colors.onSurface.copy(alpha = 0.6f),
        )
    }

    // The places scroll on a window too short for them all; the question and the buttons stay.
    Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        places.forEach { PlaceRow(library, it) }
    }

    Text(
        "Changing a home moves nothing: boards and concepts made so far stay listed where they are; sketches and " +
            "collages are opened from their old folder.",
        style = MaterialTheme.typography.caption,
        color = MaterialTheme.colors.onSurface.copy(alpha = 0.6f),
    )
    library.problem?.let { Text(it, style = MaterialTheme.typography.caption, color = MaterialTheme.colors.error) }

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End), modifier = Modifier.fillMaxWidth()) {
        if (library.asking) {
            TextButton(onClick = onClose, modifier = Modifier.testTag("library-keep")) { Text("Keep as it is") }
            Button(onClick = library::chooseLibrary, modifier = Modifier.testTag("library-choose")) { Text("Choose a library folder…") }
        } else {
            TextButton(onClick = library::chooseLibrary, modifier = Modifier.testTag("library-choose")) { Text("Put everything in one folder…") }
            OutlinedButton(onClick = onClose, modifier = Modifier.testTag("library-done")) { Text("Done") }
        }
    }
}

/** One place: its name, its folder, Open and Change… — Look for it… where it is not found. */
@Composable
private fun PlaceRow(library: LibraryState, place: Place) {
    val tag = place.tag
    Column(Modifier.fillMaxWidth().testTag("library-row-$tag")) {
        Text(place.name, style = MaterialTheme.typography.caption)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                place.dir?.path ?: "none chosen yet",
                style = MaterialTheme.typography.body2,
                color = MaterialTheme.colors.onSurface.copy(alpha = 0.8f),
                modifier = Modifier.weight(1f),
            )
            OutlinedButton(
                onClick = { library.open(place) },
                enabled = place.where == Whereabouts.FOUND,
                modifier = Modifier.testTag("library-open-$tag"),
            ) { Text("Open") }
            OutlinedButton(onClick = { library.change(place) }, modifier = Modifier.testTag("library-change-$tag")) {
                Text(if (place.where == Whereabouts.MISSING) "Look for it…" else "Change…")
            }
        }
        when (place.where) {
            Whereabouts.MISSING -> Text(
                "Not found — a drive not connected, or the folder moved? Nothing kept in it is forgotten.",
                style = MaterialTheme.typography.caption,
                color = MaterialTheme.colors.error,
                modifier = Modifier.testTag("library-missing-$tag"),
            )
            Whereabouts.NOT_YET -> Text(
                if (place.home == null) "Chosen in the Practice room, or here." else "Made when it is first used.",
                style = MaterialTheme.typography.caption,
                color = MaterialTheme.colors.onSurface.copy(alpha = 0.6f),
            )
            Whereabouts.FOUND -> Unit
        }
    }
}

/**
 * What the app remembers between runs, in one place: where the person's things are — a page of
 * its own — the board's settings as it offers them, and the app's own, the motion.
 */
@Composable
internal fun ColumnScope.SettingsSheet(app: AppState, boards: BoardState, onLibrary: () -> Unit, onClose: () -> Unit) {
    Text("Settings", style = MaterialTheme.typography.h6)

    Text("Where your things are", style = MaterialTheme.typography.caption)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            "The boards, concepts, sketches and collages, and the drawing folder",
            style = MaterialTheme.typography.body2,
            modifier = Modifier.weight(1f),
        )
        OutlinedButton(onClick = onLibrary, modifier = Modifier.testTag("settings-library")) { Text("Show…") }
    }

    BoardCanvasSetting(boards)

    Text("Motion", style = MaterialTheme.typography.caption)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Checkbox(
            checked = app.reducedMotion,
            onCheckedChange = { app.setReducedMotionPreference(it) },
            modifier = Modifier.testTag("settings-reduced-motion"),
        )
        Text("Reduce motion: rooms open with a short fade, nothing spreads, ripples or slides", style = MaterialTheme.typography.body2)
    }
    Text(
        "Until it is set here, it follows Windows' “Show animations”.",
        style = MaterialTheme.typography.caption,
        color = MaterialTheme.colors.onSurface.copy(alpha = 0.6f),
    )

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End), modifier = Modifier.fillMaxWidth()) {
        OutlinedButton(onClick = onClose) { Text("Done") }
    }
}

/** A dimmed backdrop with a card in the middle; a click outside closes it. */
@Composable
private fun MenuScrim(onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Box(
        Modifier.fillMaxSize().background(Color(0x99000000)).clickable(onClick = onDismiss),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            elevation = 0.dp,
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier.widthIn(max = 640.dp).padding(24.dp).lampShadow(Lift.HELD, RoundedCornerShape(8.dp)).clickable(enabled = false) {},
        ) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
        }
    }
}

/**
 * Every hotkey on one sheet: the palette's own, and each room's, which the room keeps beside the
 * keys it handles so that the two cannot drift apart.
 */
object Hotkeys {
    val PALETTE: List<Pair<String, String>> = listOf(
        "← → ↑ ↓ · Tab" to "turn the palette to the next room",
        "Enter · click the chosen well" to "open the room",
        "Q · click the pencil" to "the quick start: the pictures, the timing beside them, Start",
        "Esc (in any room)" to "back up, and from a room's top back to the palette",
    )
    const val PALETTE_TITLE = "The palette"
    val SECTIONS: List<Pair<String, List<Pair<String, String>>>> = listOf(
        PALETTE_TITLE to PALETTE,
        SessionHotkeys.TITLE to SessionHotkeys.ROWS,
        BoardHotkeys.TITLE to BoardHotkeys.ROWS,
        SketchHotkeys.TITLE to SketchHotkeys.ROWS,
        LensRoomHotkeys.TITLE to LensRoomHotkeys.ROWS,
        CollageHotkeys.TITLE to CollageHotkeys.ROWS,
        ColourHotkeys.TITLE to ColourHotkeys.ROWS,
        CompareHotkeys.TITLE to CompareHotkeys.ROWS,
    )
}
