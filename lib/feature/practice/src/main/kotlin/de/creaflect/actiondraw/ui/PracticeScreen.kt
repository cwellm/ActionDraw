package de.creaflect.actiondraw.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.Button
import androidx.compose.material.Checkbox
import androidx.compose.material.Divider
import androidx.compose.material.DropdownMenu
import androidx.compose.material.DropdownMenuItem
import androidx.compose.material.Text
import androidx.compose.material.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.creaflect.actiondraw.Partner
import de.creaflect.actiondraw.RampStep
import de.creaflect.actiondraw.Room
import de.creaflect.actiondraw.SessionPlan
import de.creaflect.actiondraw.SessionPlans
import de.creaflect.actiondraw.Showing
import de.creaflect.actiondraw.Stage
import de.creaflect.actiondraw.ViewMode
import de.creaflect.actiondraw.practice.PracticeState
import de.creaflect.actiondraw.samePathAs

/**
 * The Practice room (F9.6): the exercises as index cards taped to the table, and beside them
 * where the pictures come from, the timing — the ramp drawn as graphite bars — and Start.
 * [onHome] is the way back to the palette (none when a test composes the screen on its own).
 */
@Composable
fun PracticeScreen(state: PracticeState, onHome: (() -> Unit)? = null) {
    Column(Modifier.fillMaxSize().grain().padding(horizontal = 24.dp, vertical = 6.dp)) {
        // Where the pictures come from sits in the room's header, leaving the panel to the timing.
        if (onHome != null) RoomHeader(Room.PRACTICE, onHome, actions = { DrawingFrom(state) })
        else DrawingFrom(state)
        Row(
            horizontalArrangement = Arrangement.spacedBy(28.dp),
            modifier = Modifier.fillMaxSize().padding(top = 6.dp, bottom = 18.dp),
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(18.dp),
                modifier = Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(top = 12.dp, end = 8.dp),
            ) {
                Overline("Choose an exercise")
                ExerciseCards(state)
                Text(
                    "Unseen pictures come first; pictures flagged for redo come before anything new.",
                    fontSize = 13.sp,
                    color = Design.colors.muted,
                )
            }
            TimingPanel(state, Modifier.width(360.dp).fillMaxHeight())
        }
    }
}

@Composable
private fun Overline(text: String) {
    Text(text.uppercase(), fontSize = 12.sp, letterSpacing = 1.8.sp, color = Design.colors.muted)
}

/** Each card lies a little askew on the table, as cards do. */
private val CARD_TILT = floatArrayOf(-1f, 0.8f, -0.6f, 0.5f, -0.9f, 0.7f)

@Composable
private fun ExerciseCards(state: PracticeState) {
    val chosen = state.exercise
    Column(verticalArrangement = Arrangement.spacedBy(28.dp), modifier = Modifier.padding(top = 10.dp)) {
        Exercise.entries.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(22.dp), modifier = Modifier.fillMaxWidth()) {
                row.forEach { exercise ->
                    ExerciseCard(exercise, exercise == chosen, onChoose = { state.chooseExercise(exercise) }, Modifier.weight(1f))
                }
            }
        }
    }
}

/** An index card: its drawing, its name, one sentence. The chosen one is lifted and taped in cadmium. */
@Composable
private fun ExerciseCard(exercise: Exercise, chosen: Boolean, onChoose: () -> Unit, modifier: Modifier) {
    val lift by animateFloatAsState(if (chosen) 1f else 0f, spring(dampingRatio = Motion.SETTLE_DAMPING, stiffness = Motion.SETTLE_STIFFNESS))
    val glow = Room.PRACTICE.pigment.glow
    val shape = RoundedCornerShape(2.dp)
    Box(
        modifier.graphicsLayer {
            rotationZ = CARD_TILT[exercise.ordinal]
            translationY = -6.dp.toPx() * lift
            alpha = if (exercise.available) 1f else 0.5f
        },
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind {
                    if (chosen) {
                        val inset = 5.dp.toPx()
                        drawRect(glow, Offset(-inset, -inset), Size(size.width + 2 * inset, size.height + 2 * inset), style = Stroke(2.dp.toPx()))
                    }
                }
                .lampShadow(if (chosen) Lift.LIFTED else Lift.RESTING, shape)
                .clip(shape)
                .background(Design.colors.paper)
                .paperTooth()
                .then(if (exercise.available) Modifier.clickable(role = Role.Button, onClickLabel = exercise.title, onClick = onChoose) else Modifier)
                .semantics {
                    selected = chosen
                    if (!exercise.available) disabled()
                }
                .testTag("exercise-" + exercise.name.lowercase())
                .padding(14.dp),
        ) {
            val design = LocalDesign.current
            Canvas(Modifier.fillMaxWidth().aspectRatio(258f / 124f).background(Color(0xFFECE5D8))) { drawExercise(exercise, design) }
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(exercise.title, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Design.colors.ink)
                if (!exercise.available) Text("coming", style = Design.hand.copy(fontSize = 20.sp), color = Design.colors.inkQuiet)
            }
            Text(exercise.line, fontSize = 13.sp, lineHeight = 18.sp, color = Design.colors.inkQuiet, minLines = 3)
        }
        // A strip of tape across the top edge — cadmium on the chosen card.
        val materials = Design.materials
        val tape = if (chosen) Room.PRACTICE.pigment.mass.copy(alpha = 0.88f) else TapeColor
        Canvas(Modifier.align(Alignment.TopCenter).offset(y = (-10).dp).size(80.dp, 22.dp)) {
            with(materials) { drawTape(center, size, if (chosen) -3f else 2f, seed = exercise.ordinal, color = tape) }
        }
    }
}

/** How long each pose is, the lens to start with, and Start — on the menu, and beside the picker. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TimingPanel(state: PracticeState, modifier: Modifier) {
    val exercise = state.exercise
    val plan = state.rampPlan
    Column(modifier.clip(RoundedCornerShape(12.dp)).background(Design.colors.board).padding(22.dp)) {
        // The settings scroll when the window is short; Start is pinned under them.
        Column(
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
        ) {
            Column {
                Text(exercise.title, fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Design.colors.text)
                Text(exercise.verb, style = Design.hand.copy(fontSize = 22.sp), color = Room.PRACTICE.pigment.glow)
            }
            Overline("Timing")
            val stages = SessionPlans.stagesOf(plan)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SelectChip("Fixed time", plan == null) { state.rampPlan = null }
                // A plan of the person's own made from a built-in — stages, a flicker changed — keeps its chip lit.
                SessionPlans.ALL.forEach { p ->
                    SelectChip(p.name, plan == p || plan?.name?.substringBefore(" · ") == p.name, tag = "plan-" + p.name.lowercase().replace(' ', '-')) {
                        state.rampPlan = p
                    }
                }
            }
            if (plan == null) {
                IntervalSelector(seconds = state.intervalSeconds, onChange = { state.intervalSeconds = it })
            } else {
                RampDrawing(plan)
                if (plan.hasMemorySteps) {
                    Text(
                        "The reference is hidden after the study time — you draw the rest from memory, " +
                            "and it comes back at the end so you can compare.",
                        fontSize = 12.sp,
                        color = Design.colors.muted,
                    )
                }
            }
            val flicker = SessionPlans.flickerOf(plan)
            if (flicker != null && plan != null) {
                FlickerEditor(flicker) { how -> state.rampPlan = SessionPlans.withFlicker(plan, how) }
            }
            if (stages != null && plan != null) {
                // A staged study's lenses are its stages': chosen here, each with its share of the pose.
                StagesEditor(stages) { next -> state.rampPlan = SessionPlans.staged(next, SessionPlans.legsOf(plan)) }
            } else {
                // Any exercise can start with a lens; a lens chosen makes it a lens study.
                Overline("Start with a lens")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    LENSES.forEach { (mode, name) -> LensChoice(mode, name, state.lens.viewMode == mode) { state.lens.viewMode = mode } }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = state.autoAdvance, onCheckedChange = { state.autoAdvance = it })
                Text("Auto-advance to the next picture", fontSize = 14.sp, color = Design.colors.textSoft)
            }
            if (state.lastSessionPoses > 0) {
                Text(
                    "Last session: ${state.lastSessionPoses} poses · ${formatDuration(state.lastSessionSeconds)}",
                    fontSize = 12.sp,
                    color = Design.colors.muted,
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        Button(
            onClick = { state.start() },
            enabled = state.selectedCount > 0,
            modifier = Modifier.fillMaxWidth().height(56.dp).testTag("practice-start"),
        ) {
            Text(if (plan != null) "Start · ${formatDuration(plan.totalSeconds)}" else "Start", fontSize = 18.sp, fontWeight = FontWeight.Bold)
        }
        Text(
            "space pauses · arrows change the picture",
            style = Design.hand.copy(fontSize = 19.sp),
            color = Design.colors.muted,
            modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 6.dp),
        )
    }
}

/**
 * Where the pictures come from, in one line (F12.4): the folders and boards on — one menu of every
 * one, each switched on and off there, more added, one taken off — how many are unseen, and the
 * pictures to choose from them. In the picker ([inPicker]) the pictures are already there.
 */
@Composable
internal fun DrawingFrom(state: PracticeState, inPicker: Boolean = false) {
    var open by remember { mutableStateOf(false) }
    val board = state.practiceBoard
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Drawing from", fontSize = 13.sp, color = Design.colors.muted)
        Box {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .border(1.dp, Design.colors.line, RoundedCornerShape(8.dp))
                    .clickable(role = Role.Button, onClickLabel = "Choose where the pictures come from") { open = true }
                    .padding(horizontal = 12.dp, vertical = 6.dp)
                    .testTag("drawing-from"),
            ) {
                if (board != null) PigmentDab(Room.BOARDS.pigment, size = 10.dp, seed = Room.BOARDS.seed)
                Text(
                    state.drawingFrom,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Design.colors.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 260.dp),
                )
                Text("▾", fontSize = 12.sp, color = Design.colors.muted)
            }
            SourcesMenu(state, open) { open = false }
        }
        if (state.totalCount > 0) {
            Text(
                if (state.selection == null) "${state.unseenCount} of ${state.totalCount} unseen"
                else "${state.unseenCount} of ${state.selectedCount} chosen unseen",
                fontSize = 12.sp,
                color = Design.colors.muted,
            )
            if (!inPicker) {
                TextButton(onClick = { state.openPicker() }, modifier = Modifier.testTag("choose-pictures")) {
                    Text(
                        if (state.selection == null) "Choose pictures… (all ${state.totalCount})"
                        else "Choose pictures… (${state.selectedCount} of ${state.totalCount})",
                    )
                }
            }
        }
    }
}

/**
 * Every folder and board the room draws from, each ticked while it is on — a click switches it,
 * × takes it off the list (nothing in it is touched) — then a folder or a board to add.
 */
@Composable
private fun SourcesMenu(state: PracticeState, expanded: Boolean, onDismiss: () -> Unit) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        state.sources.forEach { source ->
            val name = state.nameOf(source)
            DropdownMenuItem(onClick = { state.switch(source, !source.on) }, modifier = Modifier.testTag("source-$name")) {
                Text(if (source.on) "✓" else "", fontSize = 14.sp, color = Room.PRACTICE.pigment.glow, modifier = Modifier.width(18.dp))
                if (source.board) {
                    PigmentDab(Room.BOARDS.pigment, size = 10.dp, seed = Room.BOARDS.seed)
                    Spacer(Modifier.width(8.dp))
                }
                Text(name, color = if (source.on) Design.colors.text else Design.colors.muted)
                if (!source.dir.isDirectory) Text("  not found", fontSize = 12.sp, color = Design.colors.muted)
                Spacer(Modifier.width(16.dp))
                Text(
                    "×",
                    fontSize = 16.sp,
                    color = Design.colors.muted,
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .clickable(role = Role.Button, onClickLabel = "Take $name off the list") { state.remove(source) }
                        .padding(horizontal = 6.dp)
                        .testTag("source-remove-$name"),
                )
            }
        }
        if (state.sources.isNotEmpty()) Divider()
        DropdownMenuItem(onClick = {
            onDismiss()
            addFolder(state)
        }, modifier = Modifier.testTag("source-folder")) { Text("Add a folder…") }
        state.boards().filter { board -> state.sources.none { it.board && it.dir.samePathAs(board.dir) } }.forEach { board ->
            DropdownMenuItem(onClick = { state.addBoard(board) }, modifier = Modifier.testTag("source-board-" + board.name)) {
                PigmentDab(Room.BOARDS.pigment, size = 10.dp, seed = Room.BOARDS.seed)
                Spacer(Modifier.width(8.dp))
                Text("Add " + board.name)
            }
        }
    }
}

/**
 * How a flicker goes (F10.2): what the picture trades places with — the next picture, its mirror,
 * its notan — how often, from 0.35 s (never three swaps a second) to 5 s, and cut or faded.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FlickerEditor(how: Showing.Flicker, onChange: (Showing.Flicker) -> Unit) {
    Overline("Flicker")
    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.testTag("flicker")) {
        Text("Trades places with", fontSize = 12.sp, color = Design.colors.muted)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Partner.entries.forEach { partner ->
                SelectChip(partnerWords(partner).replaceFirstChar { it.uppercase() }, how.partner == partner, tag = "flicker-partner-" + partner.name.lowercase()) {
                    onChange(how.copy(partner = partner))
                }
            }
        }
        Text("Every", fontSize = 12.sp, color = Design.colors.muted)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Showing.Flicker.STEPS_MS.forEach { ms ->
                SelectChip(SessionPlans.seconds(ms), how.everyMs == ms, tag = "flicker-every-$ms") { onChange(how.copy(everyMs = ms)) }
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            SelectChip("Cut", !how.fade, tag = "flicker-cut") { onChange(how.copy(fade = false)) }
            SelectChip("Fade", how.fade, tag = "flicker-fade") { onChange(how.copy(fade = true)) }
        }
    }
}

/**
 * A staged study's stages, in order: each its lens — any of the tray's, or none, the picture itself
 * — and its share of every pose, in tenths; one more, up to four, or one fewer, down to two.
 */
@Composable
private fun StagesEditor(stages: List<Stage>, onChange: (List<Stage>) -> Unit) {
    Overline("Stages")
    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag("stages")) {
        stages.forEachIndexed { i, stage ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag("stage-$i")) {
                Text("${i + 1}", fontSize = 13.sp, color = Design.colors.muted, modifier = Modifier.width(14.dp))
                StageLens(i, stage.lens) { onChange(relens(stages, i, it)) }
                Spacer(Modifier.weight(1f))
                StageButton("−", "stage-less-$i", "Less of the pose for stage ${i + 1}") { onChange(reshare(stages, i, -STAGE_STEP)) }
                Text("${stage.percent} %", fontSize = 13.sp, color = Design.colors.text, modifier = Modifier.width(40.dp).testTag("stage-share-$i"))
                StageButton("+", "stage-more-$i", "More of the pose for stage ${i + 1}") { onChange(reshare(stages, i, STAGE_STEP)) }
                if (stages.size > 2) StageButton("×", "stage-remove-$i", "Take stage ${i + 1} out") { onChange(removeStage(stages, i)) }
            }
        }
        if (stages.size < MOST_STAGES) {
            TextButton(onClick = { onChange(addStage(stages)) }, modifier = Modifier.testTag("stage-add")) { Text("+ a stage") }
        }
    }
}

/** A stage's lens, chosen from a menu of the tray's lenses. */
@Composable
private fun StageLens(i: Int, lens: ViewMode, onChoose: (ViewMode) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .border(1.dp, Design.colors.line, RoundedCornerShape(6.dp))
                .clickable(role = Role.Button, onClickLabel = "Choose stage ${i + 1}'s lens") { open = true }
                .padding(horizontal = 10.dp, vertical = 4.dp)
                .testTag("stage-lens-$i"),
        ) {
            Text(lensName(lens), fontSize = 14.sp, color = Design.colors.text)
            Text("▾", fontSize = 11.sp, color = Design.colors.muted)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            LENSES.forEach { (mode, _) ->
                DropdownMenuItem(onClick = {
                    open = false
                    onChoose(mode)
                }, modifier = Modifier.testTag("stage-lens-$i-" + mode.name.lowercase())) { Text(lensName(mode)) }
            }
        }
    }
}

/** A small round button of the stages: a sign, and what it does said for a screen reader. */
@Composable
private fun StageButton(sign: String, tag: String, label: String, onClick: () -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(26.dp)
            .clip(RoundedCornerShape(13.dp))
            .border(1.dp, Design.colors.line, RoundedCornerShape(13.dp))
            .clickable(role = Role.Button, onClickLabel = label, onClick = onClick)
            .testTag(tag),
    ) { Text(sign, fontSize = 14.sp, color = Design.colors.text) }
}

/** The ramp drawn as graphite bars, one per pose, each as tall as its pose is long; the first in cadmium. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RampDrawing(plan: SessionPlan) {
    val bars = rampBars(plan)
    val starts = plan.steps.runningFold(0) { at, step -> at + step.count }
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(Color(0xFF1A1715)).padding(14.dp).testTag("ramp"),
    ) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            plan.steps.forEachIndexed { leg, step ->
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(3.dp), modifier = Modifier.height(92.dp)) {
                        repeat(step.count) { k ->
                            val i = starts[leg] + k
                            Box(
                                Modifier
                                    .width(6.dp)
                                    .height(18.dp + 72.dp * bars[i])
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(if (i == 0) Room.PRACTICE.pigment.glow else Color(0xFF8C8377)),
                            )
                        }
                    }
                    Text(legLabel(step), style = Design.hand.copy(fontSize = 17.sp), color = Design.colors.muted)
                }
            }
        }
        Text("${plan.totalPoses} poses · ${formatDuration(plan.totalSeconds)}", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Design.colors.text)
    }
}

private fun legLabel(step: RampStep): String =
    formatTime(step.seconds) + " × " + step.count + (step.studySeconds?.let { " · look ${it}s" } ?: "")

/** A lens to start the session with, as a small slide. */
@Composable
private fun LensChoice(mode: ViewMode, name: String, chosen: Boolean, onChoose: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
        modifier = Modifier
            .clickable(role = Role.Button, onClickLabel = name, onClick = onChoose)
            .semantics { selected = chosen }
            .testTag("start-lens-" + mode.name.lowercase())
            .padding(2.dp),
    ) {
        val ring = Room.PRACTICE.pigment.glow
        Canvas(
            Modifier
                .size(40.dp)
                .drawBehind { if (chosen) drawRect(ring, Offset(-3f, -3f), Size(size.width + 6f, size.height + 6f), style = Stroke(2.dp.toPx())) }
                .clip(RoundedCornerShape(6.dp)),
        ) { drawLensSign(mode) }
        Text(name, fontSize = 11.sp, color = if (chosen) Design.colors.text else Design.colors.muted)
    }
}
