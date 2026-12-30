# ActionDraw

A small desktop tool for **action drawing**, in three parts:

- **Draw** — point it at a folder of reference images and it shows them one at a time, in random
  order, on a timer, to practice and improve your drawing skills.
- **Idea Boards** — collect material (drawings, photos, studies) into boards with notes, groups
  and tags, then draw from any selection.
- **Concepts** — a thing that lives once (a character, a creature, a landscape) in a folder of
  its own, with pictures, notes, links and Markdown documents, linked onto any number of boards.
- **Live Sketch** — a page, a pencil, a colour, a pen: sketch with pressure and speed as with
  graphite, undo, save the picture with its strokes, hand it to a board or a concept.
- **Colour** — the colour wheel with its harmonies, palettes side by side and a contrast
  checker, every colour's hex a click away from the clipboard.

Built with Compose for Desktop (Kotlin/JVM), so the same code runs on Windows and Linux
(e.g. ArchLinux). How it looks and where it is going: [CONCEPT.md](CONCEPT.md). To build it and
start it, in one command: [QUICK_SETUP.md](QUICK_SETUP.md).

## The palette — home

ActionDraw opens on a porcelain mixing palette. Each of its six wells is a room — **Practice**
(the timed sessions below), **Boards**, **Concepts**, **Sketch** (Live Sketch), **Lens** (any
picture seen through a lens, with no clock running) and **Collage** (pictures cut apart on a
cutting mat). The centre well says what the chosen room is for and offers its next step: *Set up a
session*, *Open* the board you had open last, *All concepts*, *New sketch* or *Continue the
sketch*, *Open a picture*, *New collage* or *Continue* the one kept last.

- A click chooses a well, a second click (or the centre's button) opens it. The arrow keys and
  `Tab` turn the palette, `Enter` opens. The well you chose is remembered for the next start.
- `Esc` climbs out of any room, and from the top of a room it lands back on the palette; so does
  the small palette button at the start of every room's header.
- **Your things**, **Settings** and **Hotkeys** sit in the palette's top right corner.
- **The pencil** beside the palette is the **quick start**: pick it up — a click on it, or `Q` —
  and the Practice room opens straight on its pictures, the timing beside them (see *Quick start*
  below).
- A room opens as its colour spreads from the well like watercolour, and drains back into it on
  the way home. While you draw, Live Sketch's header, tray and paper and a session's controls step back — in a
  pose the picture grows into the controls' room — and bring the pointer to them and they return. **Settings → Reduce motion** keeps all of this to short
  fades; until it is set, it follows Windows' *Show animations*.

### Where your things are
- **Your things**, in the palette's corner (also **Settings → Show…**), lists where everything of
  yours lives: the homes of the **boards**, **concepts**, **sketches** and **collages**, and the
  **drawing folder** Practice draws from — each with **Open** (in Explorer) and **Change…**.
- On the first start it opens by itself and asks once. **Choose a library folder…** puts
  everything in one folder, with *Boards*, *Concepts*, *Sketches* and *Collages* inside — folders
  already there (also *ActionDraw Boards*, …) are taken as they are, the others made; **Keep as it
  is** leaves the homes where they are. Later, **Put everything in one folder…** does the same.
  Changing a home moves nothing: boards and concepts made so far stay listed where they are;
  sketches and collages are opened from their old folder.
- It is all kept in `~/.actiondraw`, not beside the app: moved, updated or reinstalled, the app
  still finds everything.
- A place chosen and not found — a drive not connected, a folder moved — is said quietly under the
  palette's links and on the page, with **Look for it…**, whose folder dialog opens as near to
  where it was as is still there. Nothing kept in it is forgotten meanwhile: not the boards and
  concepts recorded, not the recent ones. Found elsewhere, what was kept inside it follows; where
  the whole drive moved — `D:\Library\Boards` found at `E:\Library\Boards` — the other homes and the
  drawing folder on it are found with it.

## Draw — timed reference practice

### Sessions & timing
- The palette's **Practice** well opens the room: choose an exercise from the cards (*Action
  drawing*, *Lens studies*, *From memory*, *Flicker*, *Staged*, *Compare*), the timing beside them — a ramp is drawn as one bar
  per pose — and **Start**. In a pose the picture has the room: the **ensō** over its corner
  closes as the time runs out (a click on it pauses, and paused, the time per picture can be set);
  **Stop** and what is running sit at the top left; under the ensō, ‹ › and round buttons
  for **Redo**, **Hide**, **Sketch** and **Pin**. One **tray** along the bottom holds the lenses as
  glass slides, each showing the picture through itself, and the knobs — Light, Blur, Mirror,
  Flip, Invert, Shards, Grid, Glass. What a lens or a knob can be set to opens right above it;
  a click on the chosen slide again, or ×, puts it away.
- **Drawing from** is one menu of every **folder** and **board** the room draws from, any number
  of them together: a click switches one on or off, × takes it off the list (nothing in it is
  touched), *Add a folder…* and the boards add more. A board brings its own pictures and its
  concepts'; seen and redo stay with each source's own folder. Any exercise can **start with a
  lens**; choosing one makes it a lens study.
- Images are shown in **random order**. The folders and boards — and which are on — are
  **remembered across restarts** (`~/.actiondraw/settings.properties`), and so are the timing and
  the lens of the last session; one that cannot be found is not forgotten — the palette says so,
  and *Where your things are* looks for it.
- **Fixed time per image**: 30 s to 10 min in 30 s steps, then up to 60 min in coarser steps.
  Adjust it **while paused** mid-session — the elapsed time is left untouched.
- **Gesture ramps**: predefined life-drawing structures that advance from short poses to longer
  ones — *Quick warm-up*, *Classic gesture*, *Long studies*.
- **Auto-advance** toggle (`A`): on = the timer moves to the next image at 0; off = the countdown
  is informational only, runs into "+overtime", and switching stays manual.
- **Session summary** at the end: poses drawn and total time.
- **Memory drawing** (*From memory* ramp): the reference is up for a study time, then goes away
  and you draw from what you kept. It comes back when the drawing time is up so you can see what
  you missed — that comparison is the point, so a memory pose waits for you rather than advancing
  on its own. `H` peeks while it is hidden, and covers an ordinary reference so any picture can be
  worked this way.
- **Compare** — your drawing laid over its picture, which is how proportion errors are found:
  - **Your drawings are kept beside the picture**, in its folder — `.actiondraw_attempts.json` and
    copies in `_drawings/` — whether it is a drawing folder's or a board's, so they travel with it.
    Each is dated, with the time it took where that is known.
  - **Ways in**: *Add my drawing…* (a photo of the paper, a scan, a page from another program) on
    every session's summary — *Your drawings*, each picture drawn with *Add mine…* and *Compare* —
    and at the end of every pose of the *Compare* card's plan (three of five minutes, one of ten),
    which waits there for it. A sketch saved over a picture is a drawing of it by itself; saved
    again, it takes its own place. From any other room — a board card, the Lens, a collage —
    *Compare* opens it, and Back returns there.
  - **Comparing**: the drawing over the picture or the picture over the drawing, at a strength
    (`↑` / `↓`, `S` swaps); **lined up by two points** — two on the picture, the same two on the
    drawing, kept with the drawing (`L`); the whole **mirrored** (`M`); a **flicker** between the
    two (`F`); and every drawing of the picture, oldest first, to choose from or take away — one
    subject over months.
- **Flicker** (the *Flicker* card, the *Flicker* plan): the picture and its partner trade places —
  the next picture (two pictures a pose, both counted as drawn, the pool moving on by two), the
  picture's own mirror, or its notan — every second by default, as a hard cut or a short fade. Draw
  what stays. On the timing panel: what it trades places with, how often (0.35 s to 5 s — never
  three swaps a second), cut or fade. In a pose `↑` / `↓` make it a step faster or slower, kept for
  next time; Space stops it on the frame that is up; `R` flags the picture that is up. A single
  picture trades places with its mirror. *Flicker warm-up* mixes four minute-long flickers with
  three ordinary poses. Under *Reduce motion* a fade is a cut.
- **Staged studies** (the *Staged* card, the *Staged studies* plan): one pose in stages — notan for
  the masses, edge for the contour, then the full picture — a third of the pose each, over three
  poses of three minutes and two of six. On the timing panel each stage's lens is chosen from all
  the lenses (*The picture* is none), its share moved in tenths (`−` / `+`, taken from the stage
  after it), a stage added (split off the last) or taken out, two to four. Three seconds before a
  stage gives way the note under the ensō lights up, and the picture dips and comes back as the
  next lens comes on (not under *Reduce motion*). Stages of your own are kept as they are, for the
  next start and on a board. `←` / `→` still go to the previous or next picture.
- **Poses in phases**: a pose can run in phases — the picture, nothing (memory drawing's study
  and drawing beats are two), or the picture through a lens of its own. The ensō is open where one
  phase gives way to the next, so what is coming can be read ahead, and under it the phase is
  named with the one to come (*Notan — Edge in 12s*). A lens picked during a phase stays until the
  next; your own lens comes back after. A plan of your own is kept as it is — in the settings and
  in a board's session — not only by its name.

### Reference views & filters
- **View modes** (mutually exclusive; number row `1`–`9`): None, **Black & white**,
  **Squint** (low contrast), **Sepia**, **Posterize**, **Pixelate**, **Edge** (outline),
  **Silhouette** (threshold), and **Notan** (2/3-value study, also on `N`).
- **Colour temperature**: one slider from cool daylight through neutral to warm lamplight
  (`,` cooler, `.` warmer, `0` neutral). It is an adjustment rather than a mode, so it stacks on
  whatever else is on — a Notan study can still be lit warm.
- **Independent toggles**: **Blur** (`B`), **Mirror** (`M`), **Upside down** (`U`),
  **Invert** (`I`), and **Defraction** (`D`) — a cubist shard mosaic, re-rolled randomly every
  time it is switched on.
- **Adjustable parameters** via sliders under the view row: blur radius, posterize bands,
  pixelate block size, silhouette threshold, notan values (2/3) and threshold, defraction shard
  size and strength.
- **Proportion grids** (`G` cycles): **Thirds**, **Phi** (golden section), **Diagonal** — each
  with a centre cross.

### Zoom — a part as the picture
Zoom into the part you are drawing, and that part *is* the picture: every lens, the light, the
knobs, the grid — the thirds divide the part — the glass and the forms work on it as on a picture
of its own. With no glass in hand, the **wheel** zooms in and out about the pointer, **drag out**
a rectangle to zoom into exactly that part (and again, to go further in), and **`Shift`+drag**
moves the part you are zoomed into. `+` and `−` zoom in and out about the middle. The whole
picture waits in the bottom left corner as a small print with the part ringed: click it, press
`Z`, right-click the picture or press `Esc`, and you are back to the whole. A new pose starts whole.
In the Lens room the views side by side show the same part, and a saved view is the part at its
own size.

### The glass — drawing through a lens
A reading glass to hold over the picture. The **Glass** knob in the tray (or `L`) takes it up: a
round glass with a rim and a handle follows the pointer and shows what is under it larger —
the wheel magnifies (×1.25 to ×12), `Shift`+wheel makes the glass itself larger. Its optic is
chosen from six cross-sections in its settings, above the knob (`O` turns to the next):

- **Plain** — flat glass: larger, nothing bent. A plain zoom.
- **Convex** — a magnifier: the middle swells, the rim draws in.
- **Concave** — the middle shrinks away, the rim stretches.
- **Fisheye** — near in the middle, the edges bending round a much wider field.
- **Cylinder** — a glass rod: stretched one way, untouched the other.
- **Prism** — flat, but the colours part towards the rim.

**Set it down**: a click puts the glass down on the point under it, and that part of the picture
fills the view, as large as the glass showed it; drag out a rectangle instead and exactly that
part fills it. Down, a drag slides the picture under the glass and the wheel comes nearer about
the pointer. The whole picture waits in the corner as a small print with the part ringed: click
it — or right-click, or `Esc` — and you are back to the whole. The lenses, the light and the
knobs work through the glass as on the picture; a new pose starts whole. Drawing what a bulge or
a pinch shows, rather than what you know is there, is the exercise.

### Quick start: choosing the pictures
- **The picker** — the palette's pencil, `Q` there, or Practice → *Choose pictures…* — shows the
  pictures of every folder and board that is on, flat, under each one's name, read as they are
  each time it opens: pictures added since are there, those taken away are gone. Beside them the
  timing and the lens as last set, and **Start** (`Enter`); `Esc` goes to the exercises.
- **A click** chooses that picture alone — a single picture is a whole session; **Ctrl+click** adds
  or takes away, **Shift+click** a run, a **double-click** draws it at once. *All*, *None*, and
  *all* / *none* over each source. The choice is not kept for next time: the folders are, and the
  pictures are chosen anew. A picture in two sources is drawn once.
- **Remembers what you've drawn**: shown images are recorded per folder in
  `.actiondraw_seen.txt` and skipped next time. Once every (selected) image has been shown, the
  cycle resets — for the current selection only.
- **Redo flags** (`R`): flag an image mid-session and it resurfaces first next session; the flag
  clears once the image has been redrawn. Stored per folder in `.actiondraw_redo.txt`.
- Both state files are plain text inside the image folder — safe to delete for a fresh start.

### Display
- **Fullscreen** (`F`): the picture fills the entire screen with only the ensō over its corner.
  `Esc` steps back one thing at a time — the glass lifted, the glass put away, fullscreen left —
  and only then stops the session.

## Idea Boards — collect your material

A **board** is a folder raised to a curated collection: images and plain-text notes as cards,
organised into groups (or placed freely), described by captions, stars and tags. Everything the
board knows lives in one file next to the pictures — `.actiondraw_board.json`. Delete it and you
still have an ordinary folder of images; the board never renames, moves or deletes your files.

On the board the pictures are prints on paper: pinned through on the free canvas, or taped when
they are sketches you can continue, so the two are told apart at a glance. Notes are yellow slips
or ruled sheets, links index cards held by a paperclip, and a card borrowed from a concept wears
the concept's green tab. A group is drawn round its cards in graphite, its name lettered on a
paper tag pinned in the group's colour; what is selected is marked in ultramarine. *Plain* is the
graphite table, *cork* and *papyrus* stay.

**The ring.** Right-click a card and porcelain buttons open round it, each leading into a room and
carrying its pigment: **Draw these** (Practice), **Sketch over** — Live Sketch with the picture
beside the page, or *Continue sketch* for one Live Sketch made — **To a collage** (laid on the
collage as a piece to cut from), **Check the values** (the Lens), **Its colours** (the Colour
room, a palette of the picture's colours), **Compare** (Practice), **To a concept** (any concept;
linked onto the board if it is not yet, and the cards become the concept's), **Tag** and
**Group**. The middle button, *More…*,
opens the full menu with every other command. The arrows or `Tab` go round the ring, `Enter`
takes a button, `Esc` closes it.

### Getting started
- A board's header says where you are — *Boards ▾ / Drachenbuch* — with the search in the
  middle; on the right, the surface as a swatch of cork, papyrus or the graphite table,
  *Concepts ▾*, *+*, *⋯* and **Draw from this board**. Grid | Free and the zoom (− % +; the
  percentage fits every card) sit in the bottom left corner, **Contents** in the bottom right.
  Cards are put down a degree or two askew, as by hand; the rotate handle turns them on from there.
- The palette's **Boards** well opens the board you had open last, or the board list:
  a tile per board with its cover picture, counts and path, plus **New board…** and **Explore…**
  for a board folder elsewhere.
- New boards are created under the **boards home** (`~/ActionDraw Boards` by default), which the
  picker lets you change.
- **Deleting a board** (the *Delete…* link on its tile) removes the board but leaves the folder
  and every picture in it — the board file is ActionDraw's, the pictures are yours. Ticking
  *Also delete the folder* erases them too, which is the one destructive thing the app does; it
  refuses to touch a folder that is not a board, your home folder, or the boards home itself.
- Boards are made first and filled afterwards: a card exists because you put it there, never
  because a file happened to be in the folder.

### Collecting
- **Drag & drop** files or folders from Explorer, **paste** with `Ctrl+V` (a file list, or an
  image copied in a browser — it is written out as PNG), or use **Import…**.
- Material from outside is copied into the board's `_imported/` folder, so a board is
  self-contained; files that already live inside the board folder are referenced where they are.
- **`Ctrl+C`** puts the selected pictures on the clipboard as files — paste them in Explorer and
  you get copies. A notes-only selection copies as plain text.

### Settings and hotkeys
- **Settings** and **Hotkeys** are links in the palette's top right corner, and
  entries in every board's **⋯** menu. On the palette, Settings leads to *Where your things are*
  and holds whether dragged cards snap to their neighbours' centre lines — **off**
  unless you switch it on — and Hotkeys lists every shortcut for the palette, the session, the board and the sketch.
  Inside a board, both show only what pertains to the board: *Board settings* (boards home,
  snapping) and the board's hotkeys.
- Pressing **Enter** in a name field confirms it: a new group or board, a rename, a caption,
  tags, a link's address or title, a concept's name or kind. Where a name is all there is to
  type, Enter is the Save button.

### The header
- One line: the board's **name** (click it to rename) · **Boards ▾** · **Concepts ▾** · **↑ Parent** when nested ·
  **Grid | Free** · **Search** · **Contents** · **+ ▾** (new note, new link, group, import,
  paste) · **⋯** (theme, snap, float strip, wallpaper, contact sheet, session recipe, shortcuts,
  immersive, close). Tag chips appear under it only when the board has tags, and the action bar
  at the bottom — draw, view, group, palette, copy, move to — appears only while something is
  selected. An empty board is just the board.

### Wallpaper
- **⋯ → Wallpaper…** gives a board a picture behind the cards: choose one, or
  right-click a picture already on the board and *Use as wallpaper*. It is copied into the board's
  `_wallpaper/` folder, so it moves with the board and is never offered back as a card. Fit it as
  *cover*, *tile* or *centre*; dim it so the cards stay readable; blur it if it is busy. On the
  canvas it drifts at a third of the camera's pace, so the board reads as a surface the cards lie
  on. The theme's texture shows through wherever it does not reach, and the contact sheet leaves
  it out — the sheet is the material.

### Boards inside boards
- A board made **inside another board's folder** is a sub-board of it. Nothing extra is stored —
  it simply follows from where the folders are — and nesting goes as deep as you like, each board
  belonging to the nearest one above it.
- **Boards ▾** in a board's header lists every board, nested under the one it belongs to: jump
  straight there, make a **new sub-board here**, or go to the full list. A sub-board also shows
  **↑ Parent** for one tap back up.
- **Move…** on a board tile (or *Move this board…* in **Boards ▾**) puts a board anywhere in the
  tree at any time — under another board, or back out to the top. Its folder moves with it, taking
  its pictures and any boards nested inside; the board on screen follows its folder, so nothing
  has to be reopened. A board cannot be moved into itself or into one of its own sub-boards, and
  a name already taken at the destination gets a folder of its own rather than merging.
- Deleting a board's folder takes any board nested inside it, and the dialog says how many before
  you confirm. *Remove board* (keeping the folder) leaves them alone — they simply become boards
  in their own right.

### Where boards live
- A board is a folder plus a `.actiondraw_board.json` sidecar, and ActionDraw records which folder
  belongs to which board in `~/.actiondraw/boards.json`. The board's name is therefore not tied to
  its folder's name: if the folder name is taken, the board gets one beside it (`Test (2)`) and
  keeps the name you gave it.
- **Change home…** sets where *new* boards are created. Boards you already have stay exactly where
  they are and stay in the list — moving the home adds a place to look, it never hides or moves
  anything.
- A board folder deleted in Explorer is forgotten; one whose whole place is out of reach — a drive
  not connected — is kept, and listed again when it is back. Pointed at where its home moved, the
  boards recorded there follow, with their names and nesting.
- **Delete…** on a board tile follows whose folder it is. A folder ActionDraw created for the board
  is deleted along with it; a folder that was already yours — one you opened with *Explore…* — is
  kept, and only stops being a board. The tick in the dialog lets you choose the other way in
  either case, and the destructive path refuses anything that is not a board folder, your home
  folder, the boards home itself, or a drive root.

### Organising
- **Two layouts** per board, switchable in the header:
  - **Grid** — cards in collapsible group sections (unassigned cards sit in the **Inbox**), each
    with its own colour and per-group ordering.
  - **Free** — a pan/zoom canvas where every card has its own position, size and rotation.
    `Shift`+drag pulls a rubber band over several cards, and dragged cards snap to their
    neighbours' centre lines (toggle with the **Snap** chip).
    Groups show as a tinted, outlined frame with a name label. The frame is shaped to the cards
    — the union of their padded boxes, rounded off, so an L-shaped arrangement gets an L-shaped
    frame — and the space between pictures of one group is always covered: pull a picture away
    and the frame stretches with it as a full band, never thinning to a line. Only the frame
    answers: click it
    (or the label) to select the whole group, drag it to move the group as one, drag a card
    inside it to move just that card, and right-click it to draw, rename, recolour or delete
    it. A click in the empty corner of an L lands on the board, not the group. The label stays
    in view even when the group runs off the edge of the window. Grouped cards carry a small dot
    in their group's colour. A group only shows once it holds something.
- **Two kinds of note** (`N`, or **+ ▾**). A **document note** shows only its title on the board
  — its first `# heading`, else its first line — and a click opens the whole note in a popup,
  rendered in a small Markdown: `# headings`, `**bold**`, `*italic*`, `` `code` ``, `-` and `1.`
  lists, `---` rules, and `[text](url)` links that open in your browser. A **post-it** shows all
  of its text exactly as typed, in a written hand, on paper sized to the text. Either way the
  note stays plain text in the board file, with a paper colour and an optional heading style;
  **link cards** (`L`): the title, underlined, and a click opens it in your browser (select one
  with Ctrl+click, a drag, or right-click); *Fetch preview* on the right-click menu saves the
  picture the page advertises beside the title; one-line **captions** (`F2`), **stars** (`S`)
  and **tags** (`T`) with an AND-filter chip bar, and a **search box** that matches file names,
  captions, tags, note text and link addresses.
- **Palettes** (`P`): the dominant colours of a picture as swatches with hex values; **Pin to the
  board** puts them beside the picture as a taped card of swatches, lettered with whose they are.
- **Grouping**: select cards and press `G` (or *Group (n)* in the action bar) to make a group of
  them. In grid mode a section's name selects that group's cards
- **Adding a card to a group later**: on the canvas, drag it onto one of the group's *pictures*
  and let go — the frame brightens while a drop would file, and a line at the top says what
  happened. Letting go merely near a group, or in the space between its pictures, files nothing:
  a card only joins a group when you put it *on* the group. Or right-click → **Add to ‹group›**
  (*Move to* when it is in another group already). In grid mode, drag it onto the group's header.
- **Right-click a card → Remove from ‹group›** takes it out of its group: into the parent when it
  was in a subgroup, otherwise into the Inbox.
- **Subgroups**, one level deep: when you group a selection or make a new group, the dialog
  offers *Inside…* a top-level group; a group's menu has *Move into…* and *Make top-level*. A
  subgroup is an indented section under its parent in grid mode and a lighter area inside the
  parent's on the canvas. The parent counts, draws, selects and drags its subgroups' cards as
  its own; collapsing the parent folds them away. *Dissolve* on a subgroup lifts its cards into
  the parent; deleting a parent lifts its subgroups to the top level. Anything deeper than one
  level in a board file is flattened on load — the way to group on the canvas. With nothing selected the same command starts an empty
  group. `Ctrl`+`Shift`+`G` takes cards back out, and a group left holding nothing disappears by
  itself.
- **Contents drawer** (`Ctrl`+`D`, or the *Contents* button): everything on the board as a list,
  grouped, with thumbnails. Collapse a group, click a row to select it and bring the camera to
  it, or use a group's *Select · Draw · Rename · Ungroup*.
- **Reorder by dragging** a card onto another within its group, or with the menu and keyboard
  below.
- **View large** (`Space`, or the View button): the selected pictures fill the screen. With more
  than one it is a **carousel** — drag sideways, use the chevrons, the wheel, `←`/`→`, or click a
  thumbnail in the filmstrip. With nothing selected it shows everything on the board.
- **Reordering** via right-click or `Ctrl`+`↑`/`↓` (`+Shift` goes all the way): in Grid this is
  the position within the group, in Free the stacking order (send that note behind the photo).
- **Themes** per board: **cork** (default), **papyrus**, **plain** — generated textures, no
  bundled assets.
- **Immersive** (`F` or ⛶): fullscreen with all chrome hidden, for browsing on a second monitor.
  Whenever the window is not fullscreen, every menu stays visible.
- **Float strip**: a small always-on-top window showing the selection — one picture big with a
  filmstrip underneath — so a reference stays visible while you paint in another program. It is a
  carousel too: drag sideways or use the wheel to flip through the selection.
- **Contact sheet…**: renders the selection (or the whole board) as one printable PNG.
- New boards can start from a **template** (Creature design, Character sheet, Environment,
  Anatomy practice) instead of empty.

### Drawing from a board
- **Draw selection** (`Enter`) or a group's **Draw** button starts an ordinary practice session
  with exactly those pictures — every filter, ramp and grid applies as usual.
- **Practice badges** mark what you have drawn (`✓`) and what you flagged to redo (`⟳`), and two
  **smart sections** — *⟳ Redo* and *Never drawn* — sit above the groups with their own Draw
  buttons. They are views: a card stays in its own group.
- A **session recipe** per board ("Drachenbuch is always 60 s in Notan") remembers interval or
  ramp, auto-advance, view mode and grid, and applies to every session started from that board.
  Without one, the Practice room's settings are used.
- **Pin**, under the ensō, files the picture on screen onto a board; the summary offers to pin
  the pictures you flagged for redo.
- Board sessions open in **their own window**: the board stays visible behind them, closing the
  window aborts the drawing, and the summary offers **Back to board**.
- Seen/redo state for a board lives in the board folder, keyed by relative path.
- Cards remember their picture by content as well as by path, so renaming or moving a file
  outside the app keeps its caption, tags, group and position.

## Concepts — things that live once

A **board** is a place; a **concept** is a thing: this character, this creature, this landscape.
Things recur across places, and copying their pictures onto every board lets the copies drift
apart. A concept lives once, in a folder of its own, and is **linked** onto any number of boards.

### A concept
- The palette's **Concepts** well opens the list: kraft folios grouped by *kind* (character, creature,
  landscape, prop, colour — a label with suggestions, not a fixed set), each with a cover, its
  counts, and how many boards link it. **New concept…** makes a folder under the concepts home
  (`~/ActionDraw Concepts` by default; **Change home…** moves it, and existing concepts stay where
  they are and stay listed).
- A concept holds **pictures** (copied into its `_imported/` folder, exactly as a board does),
  **notes**, **links** and **documents** — Markdown files in its `_docs/` folder, rendered on the
  concept's page and edited in a text box with a live preview. **+ ▾** adds any of them.
- **Grid | Free** in the header, as a board has: *Free* places the cards by hand — drag a card to
  move it, drag empty space to pan, the wheel zooms about the cursor, `Ctrl`+wheel resizes the
  selected cards. The arrangement and the viewport are the concept's own, kept in its file, and
  never reach the boards that link it.
- Every dialog puts the cursor in its first field, so typing starts at once; a name field
  confirms on **Enter**.
- Everything the concept knows lives in `.actiondraw_concept.json` next to its files, and
  `~/.actiondraw/concepts.json` records which folder belongs to which concept, by id — so a
  concept keeps its identity wherever its folder goes, and a concept folder found under the home
  is adopted as it is found.
- **Delete…** names the boards the concept is linked on before it agrees, takes it off them, and
  deletes the folder — or, with the tick cleared, only the sidecar, leaving the files.
- `Esc` closes a dialog, then the concept, then the list.

### On a board
- **Concepts ▾** in a board's header lists every concept: *Link ‹name›* puts it on the board, a
  linked one (⧉) jumps to it. **Boards…** on the concept's page does the same from the other
  side, with a tick per board.
- A linked concept is a **group of its own** on the board, marked ⧉ and outlined in dashes: the
  concept itself, not a copy. Add a picture to the concept and every board that links it has the
  picture; remove one and it is gone everywhere. The group cannot be renamed, recoloured, nested
  or dissolved from the board, and its cards cannot be removed, moved out or captioned there —
  the one thing to do with the group is **Unlink**, which takes it off this board and touches
  nothing in the concept.
- Everything a board does *with* cards works on a concept group: draw from it, view it large,
  put it in the float strip, search it, star and tag its cards. Place, stars and tags are the
  board's own opinions and stay with the board; the picture, caption and text follow the concept.
- **Dropping the board's own card onto a concept group** (or *Move to ⧉ ‹name›*) adds it to the
  concept: the picture is copied into the concept's folder, and the borrowed card takes the
  board's card's place — here and on every other board that links the concept.
- Practice memory of a borrowed card (drawn, never drawn, redo) is kept per board, like
  everything else a board remembers about its cards.

## Lens — any picture, seen differently

The session's lenses without a session: open any picture — a file (*Open a picture…*, `Ctrl+O`),
the clipboard (*Paste*, `Ctrl+V`), or with **Check the values** a board's card (on its ring and in
its menu), a concept's picture, a sketch's page or a collage — and look at it through the same tray
as a pose's, with no clock running: all nine view modes, the light, blur, invert, mirror and upside
down, the proportion grids. Back returns to where it came from.

- **Alone, beside the original, or two lenses at once.** Two start different — the second as Edge,
  or Notan where the first is Edge — until it is turned; click a side's name, or press `Tab`, to
  choose the lens the tray and the keys work.
- **Zoom.** As in a pose: the wheel, a part dragged out or `+` `−` zoom into the picture, and the
  part is the picture for every lens, the glass and the forms; `Shift`+drag moves it, `Z` or the
  print in the corner shows the whole again. Side by side, both views show the same part, and a
  saved view is the part at its own size.
- **The glass.** A reading glass taken up from the tray (`L`) follows the pointer and magnifies
  ×1.25–×12 (wheel; `Shift`+wheel its size). Six optics, as cross-sections of their glass (`O`
  turns): plain, convex, concave, fisheye, cylinder, prism. A click sets it down on that point, a
  drag on a part, which then fills the view; the print in the corner, a right click or `Esc` goes
  back to the whole. `W` lays it over the whole picture instead, bending all of it about a centre a
  click moves; the wheel bends it more or less. The optic, size and bend are kept between runs.
- **Forms.** `P`, or the *Form* knob, puts the picture on a sphere, a cylinder, a cone, a torus, a
  **block** — the family between ball and box, its ends and its round each square, round or pointed,
  its height and depth on sliders — a page tilted away, a **relief** raised by a greyscale picture
  (the picture's own values, or another), or a chrome ball reflecting it all round. Drag to turn it
  like a globe; *Straighten* returns it; the lamp lights it from above to the left, or not. Every lens
  works on the form too — a sphere in notan.
- **Out.** *Save the view…* (`Ctrl+S`) writes it as a PNG at the picture's own size, the lens's
  sizes grown with it and the grid and the glass left behind; *Pin to a board* puts it on the board
  chosen beside its original. **Sketch over** and **To a collage** take the picture on.

The header folds into menus where the window is narrow (*Open ▾*, *Send ▾*, *Picture ▾*, *More ▾*),
so nothing is cut and the picture's name keeps its room.

## Live Sketch — a page, a pencil, a pen

The drawing engine lives in its own module, `lib/sketch-engine`, with no Compose in it: pen samples
in, pixels out ([docs/Pencil-Engine-Architecture.md](docs/Pencil-Engine-Architecture.md)). Pen
pressure never reaches Compose, so on Windows the app hooks its own window through Windows Ink
and reads pressure, tilt and rotation straight from the pen, alongside the mouse events
everything else keeps using. Without a pen, the mouse draws at one middling pressure.

### The page
The page lies in the middle of the table, taped at its corners; the **pencil tray** on its left
holds the tools, the **paper** on its right, a status line under it says what the pen is doing and
how near the page is (click the zoom to fit). While you draw, the header, the tray and the paper
step back; come up to any of them and they are there.

- The palette's **Sketch** well opens a page straight away — A4 at 150 dpi, or the size you
  chose last. **File ▾ → New…** (or `Ctrl`+`N`) offers A5, A4 or A3 at 150 or 300 dpi,
  portrait or landscape, or a width × height in pixels; white, cream, grey or toned paper;
  **smooth**, **medium** or **rough** — the tooth: a light line stays whole on smooth paper and
  breaks up on rough. The paper beside the page shows the three as swatches of their own tooth
  and the four shades as chips: either changes the page under its strokes. The page is fitted into the view; the wheel zooms about the cursor — with or without `Ctrl`, so
  the XPPen's dial in its zoom setting zooms too — `+` `−` zoom, `Ctrl`+`0` fits again,
  `Space`+drag or the middle button pans.
- Seven tools on one model, lying in the tray with their keys, the one in hand slid out: the leads **H · HB · 4B** (`1` `2` `3`), a **0.5** mm mechanical
  pencil (`4`, one width whatever the pressure), **Charcoal** (`5`, wide, black under a light
  hand, all tooth), a **Fineliner** (`6`, one width, one blackness, no tooth) and a **Brush**
  pen (`7`, a hair to a broad stroke from pressure, no tooth). The leads differ in more than width: a hard lead
  barely widens and never goes black, a soft one opens up under pressure and reaches solid dark;
  speed lightens, soft leads most. The mark is made of dabs of paper grain, so light pressure
  catches only the tops of the tooth. Lean the pen and you draw with the side of the lead: the
  mark stretches along the lean, lightens and skims the tooth — a shading stroke, not a line.
  The **rubber** (`E`), at the bottom of the tray: **soft** by default, a pass
  lifts part of the graphite and two or three clear a light mark; **hard** takes it all at once
  (the chip under it switches). Size with `[` `]`, the slider under the tray, or `Shift`+wheel.
  **Shade with the side (tilt)** can be turned off: a leaning pen then draws upright. **Preset**
  picks a tuning kept by name, or *None* for the tool as it comes.
  The colour swatch there opens a picker: a saturation/value square, a hue strip, hex, recent colours.
- **Undo / Redo** (`Ctrl`+`Z` / `Ctrl`+`Y`) replay the strokes; there is no limit but memory.
- **Back** (or `Esc`) keeps the sketch: it is still there when you come back, for as long as
  the app runs. Only starting another sketch or closing the app asks about unsaved strokes.
- **Pen** under the tray folds out, over the page, what the pen reports — pressure, tilt, rotation, contact,
  sample rate — and **Record samples** appends every reading to `~/.actiondraw/pen-samples.csv`.
  It also shows the last key or wheel event in words, so what a tablet's dial sends can be read off.
  If it reads **Pen ⚠**, the strokes are arriving as a mouse, at one pressure: in the XPPen
  driver, enable Windows Ink and restart ActionDraw.
  **Tune** folds out every number of the current lead, live, for finding what feels like a
  pencil — the tilt's stretch and lightening among them. **Save as preset…** keeps the lead as
  tuned under a name of your own: a chip under the tray from then on, in
  `~/.actiondraw/settings.properties`.
  The numbers that survive go into [LEARNINGS.md](LEARNINGS.md).

### Saving, and into the loop
- **Save** (`Ctrl`+`S`) writes `<name>.png` — the picture — and `<name>.sketch.json` — the
  strokes, to continue later — into `~/ActionDraw Sketches`; a first save suggests
  "Sketch <date time>", so `Ctrl`+`S` and `Enter` is all it takes. **Save as…** picks name and
  folder, and will not overwrite another sketch.
- **Open…** (`Ctrl`+`O`) lists the sketches saved or opened lately, wherever they are, and can
  browse for any `.sketch.json`: the page comes back with every stroke, and undo goes on.
- **To a board** (in the header, with the boards' blue dab) saves into a board's folder and puts the picture on the board as a card, the
  `.sketch.json` beside it; **To a concept** the same into a concept's folder, so every board that
  links the concept has the sketch. A name already there gets `(2)`, never overwritten.
- A sketched picture carries its strokes along: **Continue in Live Sketch** on its card (right
  click) on a board, or **Continue sketch** on a concept's page, opens them again; **Back**
  returns to the board or the concept.
- **Sketch** beside *Pin* in a drawing session pauses the session and opens Live Sketch with the
  picture on screen kept beside the page, under the paper. **Show the reference underneath**
  lays it on the page itself, between the paper and the graphite, at a strength you set — or
  **over** the strokes, to check them against it; the saved picture never includes it (click the
  reference for a larger view over the
  page, **Put away** to put it away); **Back**
  returns to the paused session. The paper beside the monitor, digitised.

## Collage — cut and compose

Pictures laid on a green cutting mat, to test whether a scene holds. A picture comes onto the mat
with **To a collage** — on a board's card and its ring, a concept's picture, a pose, Sketch's and
the Lens's headers — or with *Add a picture…* and *Paste*; it lies whole in the middle, to cut
from. Drag a piece to move it, its round handle to turn it (`Shift`: in steps of 15°), its corner
to grow it; **Flip**, **Forward** and **Backward** on the left work the chosen piece, and the list
on the right shows the pieces from the top of the stack down — a click chooses one, a double click
renames it, a drag restacks it, × takes it away. Every change is kept at once in
`<name>.collage.json` (in `~/ActionDraw Collages` unless it was opened from elsewhere) and can be
undone. *Collage ▾* starts a new one and opens the recent ones; click the name to rename it.

The tools are down the left. **Scissors** cut a piece the way paper is cut: a drag across it cuts
freehand as you let go, `Shift` keeps the cut straight, and clicks lay corners for straight cuts —
click the first corner again to cut all the way round a part, the last one (or `Enter`) to stop
there. The path marches in Naples yellow while you make it. A cut from edge to edge parts the
piece, as often as it goes through; a cut round a part cuts it out and leaves a hole, the scissors
coming in from the nearest edge. The scissors cut the chosen piece, else the topmost the cut goes
through; every part lies where it lay, the largest keeps the name, and the part cut off is chosen.
**Tear** parts a piece along a drag with a ragged edge instead. **Tape** lays a strip of masking
tape along a drag, or a short one with a click; the pictures it lies across are held together and
move, turn, grow and flip as one, until the tape is taken away.
Turn on **All layers** (`L`) and the scissors and the tear go through every picture under the cut
at once — each parted as it would be on its own, as one change to undo.

Under the mat is the **source drawer**: a board or a concept to draw from on its left (each a menu
of the others), its pictures beside it as small prints. Click a print to lay it on the mat, or drag
it out and let go where it should lie — as often as you like, each time a new piece to cut from.

The ways out are in the header, under *Send ▾*: **Sketch over** and **Check the values** take the
collage into Live Sketch as the picture to draw over, or into the Lens, **Its colours** into the
Colour room as a palette, **Compare** into Practice; **Pin to a board** pins it to the board
chosen; *Collage ▾ → Save as picture* (`Ctrl+S`) just saves it. Each draws the collage flat — its
pieces as they lie, without their shadows, on paper, cut to the space they cover — and saves it as
`<name>.png` beside the collage, again as it is now each time. *Add a picture…* and *Paste* are in
*Collage ▾* too.

## Colour — harmonies and contrast

A room for choosing colours, with everything on one screen at once. On the left the **wheel**:
round it the hues, out from its centre the saturation, at the brightness of the slider below it.
The **painter's wheel** is the default — red, yellow and blue a third of the way round, so red's
complement is green, yellow's violet and blue's orange, as on a paintbox and on Adobe Color's
wheel; **light's wheel** (RGB, HSB) puts cyan across from red. A press on the wheel puts the base
colour there; a press on one of the palette's markers takes it, and dragging it turns the whole
harmony. Or type or paste the base as hex (`#3A6EA6`, or `#36A` and Enter).

Under the wheel, **every harmony of the base colour** at once, a row each — analogous,
monochromatic, triad, complementary, split complementary, double split complementary, square,
tetradic, compound, shades — and **custom**, where every colour is dragged on its own; a click
takes one for the palette. Those with an angle in them have a **spread**. Two more are built in
OKLab, where equal steps look equal: a **tonal ramp** (one hue in even steps of lightness, the base
among them) and a **gradient** to an end colour of its own. **Even lightness** makes a harmony's
hues equally light to the eye — in HSB yellow looks far lighter than blue at the same settings.
A custom palette's colours can be **locked together**: one dragged takes the others along.

In the middle the **palettes**, one below the other, up to eight: each colour with its hex, its
RGB and its value (L*). **A click on a colour copies its hex**; *Copy all* copies the palette's,
one per line; a right click copies it as CSS or puts it into the checker. *+ Add a palette* adds
one from the colour across the wheel, with the same harmony — two monochromatic ones side by
side, a warm one and a cool one; a click on a palette gives it the wheel, where the others' markers
show faintly. A palette's bottom edge **drawn down makes its swatches taller**; ▾ folds it to a
strip; its ⋯ menu copies it, saves it as a GIMP/Krita palette (GPL), Adobe swatches (ASE),
Photoshop swatches (ACO), CSS or a PNG swatch sheet, or **pins it onto a board** as a card; *Save
all ▾* saves every palette in one file. *From hex codes…* makes a palette of the hex codes in
any text pasted in. Under the chosen palette four sliders change it **whole**: turn, saturation,
brightness, cool–warm. **Generate** (or `Space`) makes a new palette of the chosen harmony; in a
custom palette the colours with their corner ring filled are kept. **View ▾** shows everything
as it is, as values (greys of its lightness), or as a viewer with protanopia, deuteranopia or
tritanopia sees it, or with the milder protanomaly, deuteranomaly or tritanomaly at a severity —
the hex values stay the colours' own. **Gamut mask** lays a triangle or a long diamond on the
wheel (James Gurney's colour wheel masking): drag its middle to move it, its first corner to turn
and size it; what lies outside is dimmed, a palette colour outside is ringed, and *Palette of it*
makes a palette of what it shows. *From a picture…* — or **Its colours** in any other room —
takes a picture's dominant colours and an accent, with markers on the picture to drag elsewhere.
`Ctrl`+`Z` / `Ctrl`+`Y` undo and redo.

Under the palettes the **workbench**, a tool at a time: *Mixing* (two colours mixed as light and
as paint — blue and yellow make grey in one and green in the other), *Variations* (shades, tints,
tones, neighbours, cooler and warmer; a click takes one), *Proportions* (60·30·10, even, or
Itten's contrast of extension), *Simultaneous contrast* (one colour on every ground), *On a
picture* (the palette as a small landscape by its values), *Contrast ramp* (the hue at the ratios
1.5 to 10 against the checker's background), *Limited palette* (Zorn's paints and others, and what
each two mix to) and the *Library* (palettes kept under a name, from a palette's ⋯ menu).

On the right, past a divider that moves, the **contrast checker**: text and background, as hex,
picked from the palette or — the text — from a row of greys in even steps of lightness, or
from a picker of its own behind each colour's square; a sample of the text on the background; WCAG 2's contrast ratio, cut and never
rounded, and what it passes — AA and AAA for normal and large text, 3:1 for shapes and controls;
both colours' lightness and how far apart they are, with the pair in grey — what holds apart in
a drawing; APCA's contrast beside WCAG's as a second opinion (a draft for WCAG 3); and every pair
of the chosen palette as a grid of ratios — all of them, or only those that pass 3, 4.5 or 7 — a
click putting one into the checker. The room is kept as it was left.

## Keyboard shortcuts

### Session

| Key | Action |
|---|---|
| `Space` | play / pause — whichever button was clicked last |
| `T` | the picture's whole time again, still running (paused, it stays paused) |
| `←` / `→` | previous / next image |
| `↑` / `↓` | a flicker a step faster / slower |
| `1`–`9` | view mode (None … Notan) |
| `N` | Notan view |
| `,` / `.` / `0` | cooler light · warmer light · neutral |
| `H` | hide the reference · peek at it while drawing from memory |
| wheel · drag · `Shift`+drag | zoom in about the pointer · into the part dragged out · move the part (no glass in hand) |
| `+` / `−` · `Z` | zoom in / out (the glass nearer / further, when it is in hand) · the whole picture again |
| `B` / `I` / `D` / `M` / `U` | blur / invert / defraction / mirror / upside down |
| `G` | cycle proportion grid |
| `R` | toggle redo flag |
| `A` | toggle auto-advance |
| `F` | toggle fullscreen |
| `L` · `O` · `+` / `−` | the glass: take up / put away · next optic · nearer / further |
| `Esc` | lift the glass · put it away · the whole picture · leave fullscreen · stop session · from the picker to the exercises · close the summary |
| `Enter` | in the picker: start · close the summary |

### Board

| Key | Action |
|---|---|
| click · `Ctrl`+click · `Shift`+click | select · toggle · range |
| `Ctrl`+`A` / `C` / `V` | select all · copy · paste |
| `←` `→` `↑` `↓` | move focus (Grid) · nudge the selected card (Free) |
| `Ctrl`+`↑`/`↓` | reorder one step (`+Shift`: all the way); drag a card for free placing |
| `Space` | view the selection large (carousel) |
| wheel · `+` / `−` · `0` | in the large view: zoom about the pointer · zoom in / out · fit again (a tablet dial counts as the wheel; once zoomed, drag pans) |
| `←` `→` · `Home` / `End` · `Space` | in the large view: flip · first / last picture · close |
| `Enter` | draw the selection |
| `N` / `L` | new note · new link |
| `G` (or `Ctrl`+`G`) / `Ctrl`+`Shift`+`G` | group the selection · ungroup it |
| `Ctrl`+`D` | contents drawer |
| `S` / `T` / `P` / `F2` | star · tags · palette · caption |
| `Del` | remove card from the board (the file stays) |
| `F` | immersive mode |
| `Esc` | leave immersive · close the large view · close the board |

In **Free** layout the mouse does the rest: drag a card to move it, drag the corner handle (or
`Ctrl`+wheel) to resize, the top handle (or `Shift`+wheel) to rotate; drag a group by its name
tag or its frame to move it whole (a click on either selects it); drag empty space to pan,
`Shift`+drag it to rubber-band a selection, and use the wheel to zoom. In **Grid** layout a card
can be dragged onto another to reorder it, or onto a group header to file it there.

More ideas and the filter backlog live in [IDEAS.md](IDEAS.md); the board's design notes are in
[docs/IdeaBoard-Shaping.md](docs/IdeaBoard-Shaping.md) and planned work in [ROADMAP.md](ROADMAP.md).

### Lens

The lens's own keys are the session's (`1`–`9`, `N`, the light, `B` `I` `D` `M` `U`, `G`) and work
on the lens chosen.

| Key | Action |
|---|---|
| `Ctrl+O` / `Ctrl+V` / `Ctrl+S` | open a picture · look at the clipboard's · save the view |
| `Tab` | the other lens, while two are compared |
| wheel · drag · `Shift`+drag · `+` / `−` · `Z` | with no glass in hand: zoom in about the pointer · into the part dragged out · move the part · zoom in / out · the whole picture again |
| `L` · `O` · `+` / `−` | the glass: take up / put away · next optic · nearer / further |
| `W` | the glass over the whole picture, or back in hand |
| `P` | the picture on the next form, or off it |
| `Esc` | lift the glass · put it away · take the picture off its form · the whole picture · back |

### Live Sketch

| Key | Action |
|---|---|
| `1` – `7` · `E` | H · HB · 4B · 0.5 · charcoal · fineliner · brush · the rubber |
| `[` `]` · `Shift`+wheel | thinner · thicker (by the character, so AltGr+8/9 on a German keyboard) |
| wheel (`Ctrl` or not) · `+` `−` (`Ctrl` or not, numpad too) · `Ctrl`+`0` | zoom about the cursor · zoom · fit the page |
| `Space`+drag · middle drag | pan |
| `Ctrl`+`Z` / `Ctrl`+`Y` | undo / redo |
| `Ctrl`+`S` · `Ctrl`+`N` · `Ctrl`+`O` | save · new sketch · open a sketch |
| `Esc` | close a dialog · back (the sketch stays) |

### Collage

| Key | Action |
|---|---|
| `M` / `S` / `R` / `T` | Move · scissors · tear · tape |
| `Enter` | cut along the corners clicked so far |
| `L` | cut and tear through every layer, or one alone |
| `←` `↑` `→` `↓` | move the chosen piece (`Shift`: further) |
| `Q` / `E` | turn it (`Shift`: by 15°) |
| `F` | flip it over |
| `PgUp` / `PgDn` or `]` / `[` | bring it forward · send it backward |
| `Del` | take it away |
| `Ctrl+N` / `Ctrl+O` / `Ctrl+V` | a new collage · add a picture · paste one |
| `Ctrl+S` | save the collage as a picture beside it |
| `Ctrl+Z` / `Ctrl+Y` | undo · redo |
| `Esc` | drop the cut · let go of the piece · Move again · back |

### Colour

| Key | Action |
|---|---|
| click a colour | copy its hex (right click: as CSS, or into the checker) |
| `Space` | a new palette of the chosen harmony (kept colours stay) |
| `Ctrl`+`Z` / `Ctrl`+`Y` (`Ctrl`+`Shift`+`Z`) | undo / redo |
| `Enter` in a hex field | take the short form too (`#36A`) |
| `Esc` | back where you came from |

## Going online

ActionDraw is an offline application with exactly one exception: *Fetch preview* on a link card.
Choosing it asks first, then makes a single plain GET to that address, reads the picture the page
advertises for sharing (`og:image`, else `twitter:image`) and saves it into the board's
`_previews/` folder. Only `http` and `https` are followed, at most 8 MB, with short timeouts, no
cookies and no referrer.

The cost is the ordinary one: the site learns that you opened the link. That is why it is never
automatic, never done in the background, and always one card at a time. Afterwards the picture is
a normal file in your board folder and the board works offline again. *Remove preview* takes it
back off the card.

Nothing else in the app makes a network request — no updates, no telemetry, no fonts or icons
loaded from anywhere. In the code, only the `lib/network` module can make one, and it refuses
any address that is not `http` or `https` before anything is sent.

## Image formats

JPEG, PNG, GIF, BMP and **WebP** are decoded by the bundled Skia. **AVIF** works too, through an
ImageIO plugin that ships with the app (`io.github.nemanjastokuca:avif-imageio-native-reader`,
libavif/libdav1d as prebuilt JNI binaries, ~7 MB, x86-64 Windows/macOS/Linux).

Decoding runs through `ImageDecoder`: Skia first, ImageIO as a fallback. Formats that need a
plugin are only advertised when a reader is actually installed, so a board never shows a card
whose picture cannot be drawn — drop in a HEIC reader and `.heic` files start working with no code
change. Remove the AVIF line from [lib/core/io/build.gradle.kts](lib/core/io/build.gradle.kts) and
`.avif` files simply stop being offered; nothing else breaks.

An import that leaves something out (unreadable format, or a picture already on the board) says so
on the board instead of silently ignoring the drop.

## How the code is laid out
Gradle modules, each depending only on the ones below it. How they fit, with a diagram, is
[docs/Architecture.md](docs/Architecture.md); M10 in the [roadmap](ROADMAP.md) built them.

In three groups — `lib` for what an application builds on, `device` for the hardware it talks to,
`app` for the applications on top:

- `lib/domain` — the API: boards and their cards, concepts, the session's vocabulary and the
  rules on them; `Lib`, through which everything is got and kept; what the lib needs from its
  host (clipboard, file dialogs, browser, pen); and the rooms and the seams between them — the
  boards and the concepts as the other rooms reach them, and the hand-off seam along which a
  picture goes into another room
- `lib/data` — `FileLib`, the domain over the files: boards' and concepts' folders and their
  sidecars, the registries, settings, thumbnails, practice history, link previews — writing off
  the UI thread, and the only module that reaches the files or the network
- `lib/core/model` — how things are stored: the sidecars' and registries' format, field for
  field what the files on disk hold
- `lib/core/io` — files: the app's own folders (`AppDirs`), writing a file whole or not at all,
  moving and deleting folders, listing and decoding pictures
- `lib/core/lifecycle` — the lib's run: its scope and dispatcher, the writes it must not lose, the
  memory it holds while running, closing down cleanly
- `lib/network` — the one way online: an HTTP GET for `http` and `https` only, with a size cap
- `lib/sketch-engine` — the drawing engine: pen samples in, pixels out
- `lib/design/contract` — the design system's contract: what a screen may ask of the design it is
  drawn in (colours, pigments, type, materials, chrome), read through the theme; each room in its
  colours (`RoomTheme`); and the UI kit's basics (motion, the chrome that steps back)
- `lib/design/atelier` — the default design: the atelier of [CONCEPT.md](CONCEPT.md), and its
  fonts
- `lib/lens` — how a picture is seen: the lenses, the knobs, the grids and the glass, with the
  tray, the picture and the keys that work them — shared by every room that shows a picture
- `lib/feature/practice`, `board`, `concept`, `sketch`, `lens`, `collage` — the rooms: each one's state and
  logic over the domain, its screens on the design contract; none knows another
- `device/pen` — the pen's own input: Windows Ink, through JNA, filling the domain's `PenSource`
- `app/desktop` — the app: the palette, the windows, the rooms put together, the desktop's
  clipboard, dialogs, browser and pen, and the start-up
- `build-logic` — the modules' shared Gradle setup: `actiondraw.kotlin-library`,
  `actiondraw.skia` and `actiondraw.compose`

## Requirements
- JDK 17 (a `JAVA_HOME` pointing at a JDK 17 install) — only for running from source and
  building. The native installers below bundle their own Java runtime.

## Run
To build the app once and start it like any other, `build.ps1` (Windows) or `build.sh` puts it
into `dist/ActionDraw` — see [QUICK_SETUP.md](QUICK_SETUP.md). From source, for development:
```sh
./gradlew run        # on Windows: gradlew.bat run
```

## Test

Set `ACTIONDRAW_POINTER_LOG=1` before `gradlew run` and every pointer event that reaches a
board's canvas, with every decision its gestures take, is appended to
`~/.actiondraw/pointer.log` — the way to see what a real mouse or pen delivers when a drag
misbehaves on one machine only. Unset, it costs nothing.
```sh
./gradlew test
```

## Checks on every pull request
Two GitHub Actions run on every pull request and on `main`, and `main` only takes a pull request
whose checks have passed:

- **Tests** (`.github/workflows/tests.yml`) — every module's tests, on Windows, where the app's
  fonts and pen are measured; the reports and the room screenshots are kept as the run's
  artifacts.
- **Lint** (`.github/workflows/lint.yml`) — ktlint over every Kotlin file, with the rules in
  `.editorconfig`: the IntelliJ IDEA style, hygiene on (imports, indentation, spacing, naming),
  wrapping left to the code.

```sh
./gradlew ktlintCheck    # what the Lint check runs
./gradlew ktlintFormat   # fixes most of what it finds
```

## Build a native installer
```sh
./gradlew packageMsi    # Windows installer
./gradlew packageDeb    # Debian/Linux package
```

The installers land in `app/desktop/build/compose/binaries/main/`.

Step-by-step guides, including install/upgrade/uninstall verification:
[Windows (MSI)](docs/Packaging-Windows.md) ·
[ArchLinux (pacman package via PKGBUILD)](docs/Packaging-ArchLinux.md).
