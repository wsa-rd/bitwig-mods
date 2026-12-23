# Shape

A curve modulator for Bitwig Studio, built on Bitwig's own curve editor (the one Segments uses). Draw a curve, choose
what starts it, and use up to four mod knobs to change it while it plays.

<img src="shape.gif" width="320" alt="Turning a mod knob moves a point of the curve">

Shape has two parts, the device `Shape.bwmodulator` and the Patchbay mod "Devices: Shape".
[Install both](https://github.com/wsa-rd/bitwig-mods#install).

**On this page:** [Trigger](#trigger) · [Mod knobs](#mod-knobs) · [Timing](#timing) ·
[Technical notes](#technical-notes)

## Trigger

The selector at the top of the device sets what starts the curve.

| Trigger | What it does |
| --- | --- |
| **Note** | Notes start the curve. The submenu is Bitwig's own list: Device Notes, note inputs, or the notes of any track. |
| **LFO** | The curve loops on its own, between the loop markers. The play-triangle button beside the selector (**Transport Sync**) locks it to the song position. |
| **Trigger** | The **Fire** button beside the selector plays the curve once. Click it, or map a modulator onto it: it fires when the modulation rises past 50 %. |
| **Scan** | The **Scan** knob, in the Rate knob's place, is the position on the curve. Modulate it to scan through. |

The selector shows the note source ("Device" for Device Notes) or the Trigger's name. Picking a note source switches
back to Note.

## Mod knobs

There are four knobs under the editor, M1 to M4, each in its own colour: M1 red, M2 blue, M3 white, M4 purple. The
selector under a knob sets what it does. You can turn the knobs by hand or modulate them.

| Mod | What the knob does |
| --- | --- |
| **Off** | Nothing |
| [**Morph**](#morph) | Moves points and bends segments towards targets you set |
| [**Fold**](#fold) | Grows the curve and folds it back at the edges |
| [**Invert**](#invert) | Fades the curve to upside down |
| [**Steps**](#steps) | Snaps the heights to steps |
| [**Delay**](#delay) | Waits before the curve starts |
| [**Early** / **Late**](#early-and-late) | Shifts the points earlier or later |
| [**Reverse**](#reverse) | Flips the curve left to right |
| [**Phase**](#phase) | Sets where the curve starts |
| [**Smooth**](#smooth) | Smooths the output |

Several mods apply in slot order, M1 first, after Morph. The editor draws the curve with Morph and the effects as it
sounds now; the timing mods (Delay, Early, Late) leave the line as drawn.

### Morph

Each knob can move up to 4 targets, which are points or segments.

1. **Pick Morph** under a knob, e.g. M1. The editor goes into **modulate mode**, with a frame in M1's colour. A hollow
   ring marks every point and segment middle M1 can take. The curve shows as it sounds now, with the drawn curve
   faint behind it.
2. **Drag a point** to where it should go at 100 %. While you hold the mouse, the curve shows M1 at 100 %. When you
   let go, it returns to how it sounds now, and the target stays as a handle you can drag again.
3. **Drag a segment middle** (or **Alt+drag** the segment, as in Bitwig) to bend it.
4. **Remove a target** by clicking it and pressing **Delete** or Backspace, or by dragging a point back onto its own
   place. The real point stays.
5. **Press Esc** to leave modulate mode. Pick **Morph** again to go back in, or pick it on another knob to switch to
   that one.

Good to know:

- **Coloured dots:** in the normal view, the points move with their coloured dots in them, and a faint shadow shows
  where they really are. Drag a dot up or down to set its knob, or, in a modulator's mapping mode, the modulation
  amount. You can also map a modulator to a dot.
- **Several knobs on one point or segment** add up. Their dots are drawn as one dot split in their colours.
- **Sideways drags** catch at the other points' places and at the point's own. Keep dragging to go past.
- **Points never pass each other** when the curve plays. A point that does not move is a wall, points moving into each
  other stop together, and a fast one that catches a slower one stays with it. A grey dotted line marks where a point
  will stop.
- **With 4 targets** on a knob the rings go, and a 5th drag does nothing.
- **Off** removes all of a knob's targets and sets the knob back to 0. A knob left with no targets goes to Off.
- **Picking another mod** for a Morph knob also removes its targets, but the knob keeps its value.

### Fold

The curve grows up to 4 x from the bottom and folds back down at the top. With Bipolar on it grows from the middle
and folds at the bottom too.

### Invert

Fades the curve to upside down. At 50 % it is flat in the middle.

### Steps

Snaps the heights to steps: 32 just above 0 %, 8 at 50 %, 2 at 100 %. With Bipolar on, the middle is always a step.

### Delay

After each start, the curve waits on its start for the knob's time, then plays as drawn. 100 % = one curve length
(what Rate sets, in tempo with Sync).

- The white dot waits on the first point, or where Phase starts it.
- Turning the knob while it waits changes the wait. Once the curve plays, the knob does nothing until the next start.
- Two Delay slots add up.
- LFO and Scan have no start, so Delay does nothing there.

### Early and Late

**Early** makes the curve start fast and end slow, **Late** start slow and end fast. At 100 %, Early covers about 68 %
of a stretch in a quarter of its time.

- The start, the end, the hold point (Hold) and the loop markers (Looping, Ping Pong, LFO) stay put. Each stretch
  between them is bent on its own, so the sustain level and the loop's joins don't change.
- The line stays as drawn. The white dot shows the effect by speeding up and slowing down.
- Several slots apply in slot order.

### Reverse

Fades the curve into its mirror image, left to right. At 100 % it is fully mirrored, at 50 % the curve and its mirror
are mixed equally, which gives a symmetric curve.

- Morph targets flip with it.
- The line is drawn flipped, and the dot still runs left to right.
- The loop and hold markers and Bitwig's point handles stay where they are, so the handles are no longer on the line.
- Two Reverse slots at 100 % flip back.

### Phase

Sets where the curve starts, from 0 to 100 % of the curve (of the loop in LFO).

- **Note and Trigger:** the curve starts this far in after each start.
- **LFO:** the LFO is shifted by it, with Transport Sync against the song position.
- **Scan:** no effect, as the Scan knob sets the place.
- Two Phase slots add up, and past 100 % it goes round.

### Smooth

Smooths the output, like Segments' smoothing: fully left 0.01 ms (none), 12 o'clock 10 ms, fully right 10 s. With two
Smooth slots the longer one counts. Without a Smooth slot there is no smoothing.

## Timing

The **Rate** knob sets how long the curve takes; turning it right is always faster. The two selectors beside it set the
unit and how the knob moves. Scan has no timing, so these controls are hidden there.

### Timebase (left of Rate)

| Timebase | Rate sets |
| --- | --- |
| **Sync** (default) | A length that follows the song tempo |
| **sec** | A length in seconds |
| **Hz** | A frequency |

Sync follows the *tempo*. To lock an LFO to the song *position* as well, turn on **Transport Sync**.

### Rate Steps (right of Rate)

| Rate Steps | How the knob moves | Available with |
| --- | --- | --- |
| **Off** | Smoothly. Rate is a speed: in Sync, 1.00 = 1 bar and 2.00 = half a bar. In Hz it is the frequency. | Sync, sec, Hz |
| **Grid** | Through note lengths | Sync (default) |
| **Step** | In even steps | Sync, sec (default), Hz (default) |

The settings for Grid and Step are in the Inspector:

- **Grid:** choose the note families (Straight, Dotted, Triplet, Quintuplet, Septuplet) and the range. The longest
  length can be 1 to 16 bars (default 4 bars), the shortest 1/64 to 1/4 (default 1/64).
- **Step:** choose the step size and the range. Each timebase keeps its own settings:

| Timebase | Default step | Default range | Limits |
| --- | --- | --- | --- |
| **Sync** | 0.5 bars | 0.5 to 4 bars | 0.01 to 64 bars |
| **sec** | 0.5 s | 0.5 to 4 s | 0.01 to 600 s |
| **Hz** | 0.5 Hz | 0.5 to 8 Hz | 0.01 to 50000 Hz |

### Play modes

The buttons under the editor are Bitwig's play modes: **One-shot**, **Hold**, **Looping** and **Ping Pong**.

| Trigger | Play modes |
| --- | --- |
| **Note** | All four |
| **LFO** | Looping and Ping Pong |
| **Trigger** | One-shot only (buttons hidden) |
| **Scan** | None (buttons hidden) |

[Delay](#delay), [Early and Late](#early-and-late) and [Phase](#phase) also change the timing, from a mod knob.

## Technical notes

### Compatibility

Tested with Patchbay 0.36.0-dev.17 on Bitwig Studio 6.1.7 (Windows x64) and Bitwig Studio 6.1.10 (Linux).

### Without the mod

The device only plays from notes, and the Trigger selector only offers the note sources. Morph and the curve drawing
are missing. The curve effects still work, but are not drawn, and Early, Late and Reverse use the default curve instead
of yours.

### Per-voice

LFO, Trigger and a chosen note source run once for the whole device. The mod turns Bitwig's Per-voice off for them, and
back on with Note + Device Notes (same undo step). Scan leaves it as it is.

### Bipolar

With Bipolar on, the editor fills the curve from the middle, like Bitwig's own bipolar curves.

### Morph targets

- **Editing the curve:** targets stay on their points when you insert or delete others. Delete a point and its targets
  go too.
- **Loading another curve:** targets stay on the same point numbers. Targets without a matching point are removed.
- **Limits:** up to 16 targets in total, and fewer where many points move close together. A target that would not fit
  is refused while you draw it.
- **Saving, undo and mappings:** targets are saved with the device, not in the curve. Every change can be undone, and
  mapped modulators stay mapped.
