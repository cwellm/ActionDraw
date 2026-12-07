package de.creaflect.actiondraw.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.Button
import androidx.compose.material.DropdownMenu
import androidx.compose.material.DropdownMenuItem
import androidx.compose.material.OutlinedButton
import androidx.compose.material.Text
import androidx.compose.material.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.creaflect.actiondraw.Room
import de.creaflect.actiondraw.image.Pictures
import de.creaflect.actiondraw.practice.PracticeState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * The end of a session (F9.6): what was drawn, and the pictures flagged for another go laid out
 * as prints with a pencil mark — exactly what is worth pinning to a board.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SummaryScreen(state: PracticeState, thumbs: Pictures? = null) {
    val fromBoard = state.sessionFromBoard
    Box(Modifier.fillMaxSize().grain().padding(32.dp), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
            // It scrolls: with the drawings to bring in, a summary can be taller than the window.
            modifier = Modifier.widthIn(max = 760.dp).verticalScroll(rememberScrollState()),
        ) {
            Text(
                if (state.lastSessionCompleted) "Session complete" else "Nice work",
                style = Design.typography.h3,
                color = Design.colors.text,
            )
            Text(
                if (state.lastSessionCompleted) "every pose drawn" else "stopped early, still counted",
                style = Design.hand.copy(fontSize = 26.sp),
                color = Room.PRACTICE.pigment.glow,
            )
            Text(
                "${state.lastSessionPoses} ${if (state.lastSessionPoses == 1) "pose" else "poses"} · ${formatDuration(state.lastSessionSeconds)} drawing",
                fontSize = 20.sp,
                fontWeight = FontWeight.SemiBold,
                color = Design.colors.text,
            )
            Text(
                "${state.unseenCount} of ${state.selectedCount} pictures still unseen in " +
                    if (state.sessionFromBoard) "this choice" else state.drawingFrom,
                fontSize = 13.sp,
                color = Design.colors.muted,
                textAlign = TextAlign.Center,
            )

            // What you flagged for redo is exactly what is worth collecting on a board.
            val flagged = state.sessionFlaggedFiles
            if (flagged.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                Text("Flagged for another go", fontSize = 12.sp, letterSpacing = 1.8.sp, color = Design.colors.muted)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier.testTag("summary-flagged"),
                ) {
                    flagged.take(8).forEachIndexed { i, file -> FlaggedPrint(file, thumbs, tilt = if (i % 2 == 0) -1.5f else 1.2f) }
                }
                if (flagged.size > 8) Text("and ${flagged.size - 8} more", fontSize = 12.sp, color = Design.colors.muted)
            }
            if (flagged.isNotEmpty()) {
                var open by remember { mutableStateOf(false) }
                Box {
                    CrossRoomButton(Room.BOARDS, "Pin ${flagged.size} flagged to a board ▾", Modifier.testTag("summary-pin")) { open = true }
                    DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                        val boards = state.boards()
                        if (boards.isEmpty()) {
                            DropdownMenuItem(onClick = { open = false }) { Text("No boards yet") }
                        }
                        boards.forEach { (name, dir) ->
                            DropdownMenuItem(onClick = {
                                open = false
                                state.pin(dir, flagged)
                            }) { Text(name) }
                        }
                    }
                }
            }
            state.pinNotice?.let {
                Text(it, fontSize = 12.sp, color = Room.CONCEPTS.pigment.glow)
            }

            // Every picture drawn, with your drawing of it to bring in — and laid over it (F10.4).
            val drawn = state.drawnThisSession
            if (drawn.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                Text("Your drawings", fontSize = 12.sp, letterSpacing = 1.8.sp, color = Design.colors.muted)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.testTag("summary-drawn"),
                ) {
                    drawn.takeLast(8).forEach { (file, seconds) -> DrawnPrint(state, file, seconds, thumbs) }
                }
            }

            Spacer(Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = { state.start() }, modifier = Modifier.height(48.dp)) { Text("Go again", fontSize = 16.sp) }
                OutlinedButton(onClick = { state.backToMenu() }, modifier = Modifier.height(48.dp)) {
                    Text(if (fromBoard) "Back to the board" else "Back to Practice")
                }
            }
            Text(
                if (fromBoard) "Enter or Esc → the board" else "Enter or Esc → Practice",
                fontSize = 12.sp,
                color = Design.colors.muted,
            )
        }
    }
}

/** A picture drawn this session as a small print: your drawing of it to bring in, and those kept to compare. */
@Composable
private fun DrawnPrint(state: PracticeState, file: File, seconds: Int, thumbs: Pictures?) {
    val thumb: ImageBitmap? by produceState<ImageBitmap?>(null, file, thumbs) {
        value = thumbs?.let { t -> withContext(Dispatchers.IO) { t.thumbnail(file)?.toComposeImageBitmap() } }
    }
    val kept = remember(file, state.compareView) { state.drawingsOf(file) }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(84.dp).lampShadow(Lift.RESTING).background(Design.colors.paper).paperTooth().padding(5.dp)) {
            thumb?.let { Image(it, contentDescription = file.name, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
                ?: Box(Modifier.fillMaxSize().background(Color(0xFF3A342E)))
        }
        TextButton(onClick = { state.addDrawing(file, seconds) }, modifier = Modifier.testTag("summary-add-" + file.name)) { Text("Add mine…", fontSize = 12.sp) }
        if (kept > 0) {
            TextButton(onClick = { state.openCompare(file) }, modifier = Modifier.testTag("summary-compare-" + file.name)) { Text("Compare ($kept)", fontSize = 12.sp) }
        }
    }
}

/** A flagged picture as a small print, ringed in pencil and marked "again". */
@Composable
private fun FlaggedPrint(file: File, thumbs: Pictures?, tilt: Float) {
    val thumb: ImageBitmap? by produceState<ImageBitmap?>(null, file, thumbs) {
        value = thumbs?.let { t -> withContext(Dispatchers.IO) { t.thumbnail(file)?.toComposeImageBitmap() } }
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.graphicsLayer { rotationZ = tilt }) {
        Box(
            Modifier
                .size(104.dp)
                .lampShadow(Lift.RESTING)
                .background(Design.colors.paper)
                .paperTooth()
                .padding(6.dp),
        ) {
            thumb?.let { Image(it, contentDescription = file.name, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
                ?: Box(Modifier.fillMaxSize().background(Color(0xFF3A342E)))
            // A pencil ring round the corner where the mark is.
            Canvas(Modifier.size(30.dp).align(Alignment.TopEnd)) {
                drawCircle(Color(0xFF2F2B28), size.minDimension / 2.4f, center + Offset(2f, -2f), style = Stroke(1.6.dp.toPx()))
            }
        }
        Text("again", style = Design.hand.copy(fontSize = 19.sp), color = Design.colors.textSoft)
    }
}
