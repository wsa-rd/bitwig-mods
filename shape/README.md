# Shape

A curve modulator for Bitwig Studio on Bitwig's own curve editor (the one Segments uses), with one Trigger
selector (notes from any track, an LFO with Transport Sync, a Fire button, Scan) and four mod knobs M1-M4.

Shape has two parts, both in [wsa-rd/bitwig-mods](https://github.com/wsa-rd/bitwig-mods): the device
`Shape.bwmodulator` and the companion Patchbay mod `shape` (listed as "Devices: Shape"). Install both
([how](https://github.com/wsa-rd/bitwig-mods#install)). Without the mod the device only plays from
notes, and Morph and the curve drawing are missing.

Tested with Bitwig Studio 6.1.7 on Windows (x64) with Patchbay 0.36.0-dev.17.

## Mod knobs M1-M4

Up to 4 mods (M1..M4) per Shape device, one per knob under the
editor, each in its own colour (M1 red, M2 blue, M3 white, M4 purple: Bitwig's Freq Split colours, white for its
yellow, which the curve already is). The selector under each knob says what that knob does: **Off**, **Morph**,
**Fold**, **Invert**, **Steps**, **Delay**, **Early**, **Late**, **Reverse**, **Phase**, **Smooth**. No right-click menus, no MOD
button: the selectors are the one way in.

**Morph** (change the curve's shape: up to 4 targets per knob, points or segments):

1. Pick **Morph** under a knob, e.g. M1. The editor goes into **modulate mode**, like Bitwig's mapping mode: a
   frame in M1's colour, the curve as it sounds now (the curve as drawn stays faint behind it), and a hollow ring
   in M1's colour on every point and every segment middle M1 can take. M1's targets show as handles: a faint
   point with M1's dot in it (a segment target: M1's dot where its middle goes), a dashed line from the point.
2. Drag a point: it becomes one of M1's targets and goes where you drag it. While the mouse is held the curve
   shows M1 at 100 % (the shape you are setting); let go and it snaps back to the shape as it sounds now, the
   target stays as a handle to drag again.
   Sideways it catches at the other points' places and at its own; keep dragging and it goes past. When it plays
   it never passes a neighbour: a point that does not move is a wall, points moving into each other stop together,
   a fast one that catches a slower one stays with it. A grey dotted line marks where a point will stop.
3. Drag a segment middle (or **Alt+drag** the segment, as in Bitwig): a segment target, the bend follows the mouse.
4. Click a target and press **Delete** (or Backspace): that target goes; the real point stays. Dragging a point
   back onto its own place does the same. With 4 targets the rings go; a 5th drag does nothing.
5. **Esc** leaves modulate mode. Picking **Morph** again on a Morph knob goes back in; picking it on another knob
   switches to that one. A knob left with no targets goes back to Off.

In the normal view the curve is drawn as it sounds: map any modulator to the knob or to a coloured dot, and the
yellow points move with their coloured dots in them, where they really are stays as a faint shadow. Dots of
several knobs on one point are drawn as one dot split in their colours. Dragging a dot up / down sets its knob
(in a modulator's mapping mode: the modulation amount). Several knobs on one point or segment add up.

**Off** removes all of a knob's targets (the knob back to 0). Every drag is one undo step, so are a pick and a
Delete.

The targets follow their points: insert or delete other points and each target stays on its point; delete a
modulated point and its targets go (a knob left with none goes to Off). Load another curve and the targets stay on
the same point numbers with the same moves; a target whose point the new curve does not have goes.

The engine holds up to 16 targets, but each crowded stretch of the curve (the points that move together, their
neighbours) holds at most 8 targets and 9 points, and all of them together must fit into the engine's three parts. A target that would not fit is
refused while you draw it (the drag does nothing; BitwigStudio.log says why).

Removing a target leaves a modulator mapped to its knob mapped. The curve and its presets stay Bitwig's; the
targets are saved with the device (parameters M1_* .. M4_*, M<n>T<j>_*, MP*_*), never in the curve.

## Curve effects

**Fold**, **Invert**, **Steps**, **Delay**, **Early**, **Late** and **Reverse** under a knob: the knob changes the
whole curve, as far as it is
turned (0 % = the curve as drawn). The effects work without the mod too (the device reads the selector); the mod
draws them.

- **Fold**: the curve grows up to 4 x (from the bottom; with Bipolar on, from the middle) and folds back down at
  the top (and up at the bottom).
- **Invert**: fades the curve to upside down; at 50 % it is flat in the middle.
- **Steps**: the heights snap to steps: 32 just above 0 %, 8 at 50 %, 2 at 100 % (with Bipolar on the middle is
  always a step).
- **Delay**: time added before the first point. After each start (a note) the curve
  waits on its start for the knob's time, then plays as drawn: 100 % = one curve length (what Rate sets; in
  tempo with Sync). The white dot waits on the first point (with Phase: where Phase starts it). Turning the
  knob while it waits lengthens or shortens the wait; once the curve plays, the knob does nothing until the next
  start. Two Delay slots add up. The line in the editor stays as drawn. LFO and Scan have no start: no Delay
  there.
- **Early** / **Late** (skew): the points come earlier (the curve starts fast, ends slow) or later (starts slow,
  ends fast). The start, the end, the hold point (Hold) and the loop markers (Looping, Ping Pong; the loop in
  the LFO) stay put: each stretch between them is bent on its own, so the sustain level and the loop's joins don't
  change. 100 %: a quarter of a stretch's time covers about 68 % of it. The line stays as drawn; the white dot
  shows it: it speeds up and slows down along the line. Several slots apply in slot order.
- **Reverse**: flips the curve left to right, faded in by the knob: 100 % = the curve's mirror image, 50 % = the
  curve and its mirror mixed (a symmetric curve), in between a fade (like Invert, sideways). The Morph
  targets flip with it. The line is drawn flipped and the dot still runs left to right; the loop and hold
  markers stay where they are (the dot keeps to them), and so do Bitwig's point handles (they are no longer on
  the line). Two Reverse slots at 100 % flip back.

Two more choices are settings rather than effects:

- **Phase**: where the curve starts (Note and Trigger: the curve starts this far in after each start; LFO: the LFO
  is shifted by it, with Transport Sync against the song position). 0 .. 100 % of the curve (of the loop in the LFO
  modes). Two Phase slots add up (past 100 % it goes round). Nothing in Scan (the Scan knob is the place there).
- **Smooth**: smooths the output, like Segments' smoothing: fully left 0.01 ms (none), 12 o'clock 10 ms, fully
  right 10 s. Two Smooth slots: the longer counts. No Smooth slot: no smoothing (the default).

With an Early or Late slot (at any amount) the curve's value comes from the curve's copy the mod keeps (the
same one the LFO and Scan read), at the place Shape's own player model gives, not from Bitwig's player.
Reverse reads the mirror from a second copy.

Picking an effect for a knob that had Morph targets removes them (Undo brings them back); the knob keeps
its value, and a modulator mapped to it stays mapped. Several effects apply in slot order, M1 first, after
Morph. The curve is drawn with the effects (as they sound now).

## Trigger modes

The mod makes the selector at the top of the device the **Trigger** selector too. Its menu: **Note >** (a submenu
with Bitwig's own list: Device Notes, note inputs, tracks), **LFO**, **Trigger** and **Scan**. It shows the note
source ("Device" for Device Notes) or the Trigger's name. Picking a note source switches back to Note (one undo
step). Without the mod the selector only offers the note sources.

- **Note**: notes start the curve (Device Notes, or the notes of the chosen track / input).
- **LFO**: the curve loops on its own, between the loop markers. The play-triangle button beside the selector
  (**Transport Sync**) locks it to the song position.
- **Trigger**: the **Fire** button beside the selector plays the curve once: click it or map a modulator onto it
  (it fires when the modulation rises past 50 %). One-shot only: the mod sets One-shot and the play-mode buttons
  are hidden.
- **Scan**: the **Scan** knob (in the Rate knob's place) is the place on the curve: modulate it to scan through.

The mod also keeps the device in step:

- **Per-voice**: LFO, Trigger and a chosen note source run once for the whole device, so the mod turns Bitwig's
  Per-voice off for them and back on with Note + Device Notes (same undo step). Scan leaves it as it is.
- **Curve copies**: the LFO, Scan, Early / Late and Reverse read hidden copies of the curve. The mod copies the
  curve into them whenever it changes (points, a loaded curve). Without the mod they read the default curve.
- **Loop markers and play mode**: the LFO loops between the curve's loop markers; the mod tells the device where
  they are, the play mode and the hold point (the white dot follows them). Switching to **LFO** while One-shot or
  Hold is on sets **Loop**.
- **Bipolar**: with Bipolar on, the editor fills the curve from the middle like Bitwig's own bipolar curves.
