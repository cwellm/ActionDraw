package de.creaflect.actiondraw.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.OutlinedButton
import androidx.compose.material.Surface
import androidx.compose.material.Text
import androidx.compose.material.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.creaflect.actiondraw.Room
import de.creaflect.actiondraw.image.Pictures
import de.creaflect.actiondraw.practice.PictureGroup
import de.creaflect.actiondraw.practice.PracticeState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Two presses on one picture within this long are a double-click: it is drawn at once. */
internal const val DOUBLE_CLICK_MS = 400L

/**
 * The quick start (F12.4): the pictures of every source that is on, flat, under each source's
 * name — a click for one, Ctrl+click for several, Shift+click for a run, a double-click to draw it
 * at once; all, none, or a source at a time — and beside them the timing and the lens as last set,
 * and Start. Reached in one step from the palette's pencil; [onHome] goes back there.
 */
@Composable
fun PickerScreen(state: PracticeState, thumbs: Pictures, onHome: (() -> Unit)? = null) {
    Column(Modifier.fillMaxSize().grain().padding(horizontal = 24.dp, vertical = 6.dp)) {
        if (onHome != null) RoomHeader(Room.PRACTICE, onHome, actions = { DrawingFrom(state, inPicker = true) })
        else DrawingFrom(state, inPicker = true)
        Row(
            horizontalArrangement = Arrangement.spacedBy(28.dp),
            modifier = Modifier.fillMaxSize().padding(top = 6.dp, bottom = 18.dp),
        ) {
            Column(Modifier.weight(1f).fillMaxHeight()) {
                ChoiceLine(state)
                Text(
                    "A click: that one alone · Ctrl+click adds or takes away · Shift+click a run · double-click draws it now · Esc to the exercises",
                    fontSize = 12.sp,
                    color = Design.colors.muted,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
                if (state.groups.isEmpty()) NothingYet(state) else PictureGrid(state, thumbs, Modifier.weight(1f))
            }
            TimingPanel(state, Modifier.width(360.dp).fillMaxHeight())
        }
    }
}

/** How many are chosen, and all or none of them at once; the way back to the exercises. */
@Composable
private fun ChoiceLine(state: PracticeState) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            if (state.selection == null) "All ${state.totalCount} pictures chosen" else "${state.selectedCount} of ${state.totalCount} chosen",
            fontSize = 17.sp,
            fontWeight = FontWeight.SemiBold,
            color = Design.colors.text,
            modifier = Modifier.weight(1f).testTag("picker-count"),
        )
        OutlinedButton(onClick = state::chooseAll, modifier = Modifier.testTag("picker-all")) { Text("All") }
        OutlinedButton(onClick = state::chooseNone, modifier = Modifier.testTag("picker-none")) { Text("None") }
        TextButton(onClick = state::closePicker, modifier = Modifier.testTag("picker-exercises")) { Text("Exercises…") }
    }
}

/** No source on yet: what to do about it. */
@Composable
private fun NothingYet(state: PracticeState) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 24.dp)) {
        Text(
            if (state.sources.isEmpty()) "Nothing to draw from yet." else "Every folder and board is switched off.",
            fontSize = 17.sp,
            color = Design.colors.text,
        )
        Text("Add a folder of pictures — or a board — and its pictures are here, each time as they are now.", fontSize = 13.sp, color = Design.colors.muted)
        OutlinedButton(onClick = { addFolder(state) }, modifier = Modifier.testTag("picker-add-folder")) { Text("Add a folder…") }
    }
}

/** Asks for a folder, starting beside the last one, and draws from it too. */
internal fun addFolder(state: PracticeState) {
    val start = state.sources.lastOrNull { !it.board }?.dir?.takeIf { it.isDirectory }
    state.dialogs.chooseFolder(start, "Add a folder of pictures")?.let { state.addFolder(it) }
}

/** The pictures, a source at a time under its name. */
@Composable
private fun PictureGrid(state: PracticeState, thumbs: Pictures, modifier: Modifier) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 120.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier.fillMaxWidth().testTag("picker-grid"),
    ) {
        state.groups.forEach { group ->
            item(key = "group:" + group.source.board + ":" + group.source.dir.absolutePath, span = { GridItemSpan(maxLineSpan) }) {
                GroupHeader(state, group)
            }
            items(group.pictures, key = { it.absolutePath }) { file -> PickerCell(state, file, thumbs) }
        }
    }
}

/** A source's name over its pictures, how many are chosen, and all or none of them. */
@Composable
private fun GroupHeader(state: PracticeState, group: PictureGroup) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxWidth().padding(top = 10.dp).testTag("group-" + group.name),
    ) {
        if (group.source.board) PigmentDab(Room.BOARDS.pigment, size = 10.dp, seed = Room.BOARDS.seed)
        Text(group.name, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Design.colors.text)
        if (!group.found) {
            Text("not found — a drive not connected, or moved?", fontSize = 12.sp, color = Design.colors.muted)
        } else {
            val chosen = state.chosenIn(group)
            Text(
                if (chosen == group.pictures.size) "all ${group.pictures.size}" else "$chosen of ${group.pictures.size}",
                fontSize = 12.sp,
                color = Design.colors.muted,
            )
            TextButton(onClick = { state.chooseGroup(group, true) }, modifier = Modifier.testTag("group-all-" + group.name)) { Text("all") }
            TextButton(onClick = { state.chooseGroup(group, false) }, modifier = Modifier.testTag("group-none-" + group.name)) { Text("none") }
        }
    }
}

/** One picture: a click chooses it alone, Ctrl+click adds or takes it away, Shift+click a run, two clicks draw it. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun PickerCell(state: PracticeState, file: File, thumbs: Pictures) {
    val thumb: ImageBitmap? by produceState<ImageBitmap?>(null, file) {
        value = withContext(Dispatchers.IO) { thumbs.thumbnail(file)?.toComposeImageBitmap() }
    }
    val chosen = state.isChosen(file)
    val lastPress = remember(file) { longArrayOf(Long.MIN_VALUE / 2) }
    val shape = RoundedCornerShape(6.dp)
    val border = if (chosen) Room.PRACTICE.pigment.glow else Color.Transparent
    Column {
        Box(
            Modifier
                .aspectRatio(1f)
                .clip(shape)
                .border(2.dp, border, shape)
                .background(Color(0xFF0D0D0D))
                .onPointerEvent(PointerEventType.Press) { event ->
                    if (event.buttons.isSecondaryPressed) return@onPointerEvent
                    val modifiers = event.keyboardModifiers
                    val plain = !modifiers.isCtrlPressed && !modifiers.isShiftPressed
                    val at = event.changes.firstOrNull()?.uptimeMillis ?: 0L
                    // Only two plain clicks are a double-click: a Ctrl+click and a click are two choices.
                    val twice = plain && at - lastPress[0] <= DOUBLE_CLICK_MS
                    lastPress[0] = if (plain) at else Long.MIN_VALUE / 2
                    when {
                        modifiers.isCtrlPressed -> state.toggleChosen(file)
                        modifiers.isShiftPressed -> state.chooseRun(file)
                        twice -> state.startWith(file)
                        else -> state.chooseOnly(file)
                    }
                }
                .semantics {
                    role = Role.Button
                    selected = chosen
                    onClick(label = "Choose ${file.name} alone") {
                        state.chooseOnly(file)
                        true
                    }
                }
                .testTag("pick-" + file.name)
                .alpha(if (chosen) 1f else 0.35f),
            contentAlignment = Alignment.Center,
        ) {
            val bmp = thumb
            if (bmp != null) {
                Image(bitmap = bmp, contentDescription = file.name, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            } else {
                Text("…", color = Color.White.copy(alpha = 0.4f))
            }
            if (chosen) {
                Surface(
                    color = Room.PRACTICE.pigment.glow,
                    shape = RoundedCornerShape(bottomStart = 6.dp),
                    modifier = Modifier.align(Alignment.TopEnd),
                ) {
                    Text("✓", color = Design.colors.ink, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                }
            }
        }
        Text(
            file.name,
            fontSize = 11.sp,
            color = Design.colors.textSoft.copy(alpha = if (chosen) 0.8f else 0.4f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
