"""Build Shape v2: Bitwig's own Segments curve (curve atom, envelope mode,
with its native editor, hold / loop / ping-pong and release) triggered by a
small Nitro engine that adds a note-sidechain input.

  device notes ─┬─ note sidechain chooser (passthru) ─┐
                └─────────────────────────────────────┴─ shape_trigger (Nitro) ─ phase ─┐
                                                                  └──── note triggers ─────┴─ curve atom ──┐
                 clock, pos, gate, play mode, Skew ─ shape_pos (Nitro) ─ dot x ─ lookup curve atom ─────┤
                                                                     └─ 1 - dot x ─ mirror curve atom ─────┤
                                          player or lookup (pick from shape_pos) ─ shape_pick (Nitro) ─┤
   Morph targets (amounts M<n>_AMT + what the mod writes) ─ shape_morph (Nitro, 3 parts) ─ deltas ──────┤
                                                                     └─ the same at 1 - x (Reverse) ───────┤
   curve + deltas, effects (Reverse: blend with the mirror; Fold / Invert / Steps) ─ shape_fxheight ─ value ┤
            Bipolar, Amount, Smooth (the Smooth slots) ─ shape_lag (Nitro) ─ modulation out ────────────────┘
                                       dot x (pos), y (fxheight value) ─ polyphonic observer (playhead dot)

Morph (research/PLAN-morph.md): a mod slot set to Morph in its selector has up to 4 targets, each a point moved
to a new place or a segment bent to a new curvature; its amount M<n>_AMT (a modulation target, default 0) morphs
them all from the curve as it is (0) to the targets (1). The user drags points and segments in the editor while
the slot is in modulate mode (picking Morph enters it, Esc leaves); the Shape mod (BML, shape/mod) turns
those drags into targets and writes what the engine needs. shape_morph runs in up to 3 parts (30 audio inputs
each at most): the mod splits the curve's changed stretches between them. The curve and its presets stay
Bitwig's; the targets are ours (saved with the device, by point number, so they stay on a newly loaded curve).
A slot can instead hold a curve effect (research/PLAN-curve-effects.md), picked in the selector under its knob:
then its knob changes the whole curve. Height effects Fold, Invert, Steps (shape_fxheight, after the Morph
targets; before them Reverse: the curve blended with its mirror, read by a second copy of the curve at 1 - x);
time effects Delay (shape_trigger: the clock waits after a start) and Skew Early / Late (shape_pos: where
the curve is read; the lookup gives the value there). Two more slot choices are settings, not effects
(2026-12-13, research/PLAN-ui.md): Phase (shape_trigger: where the curve starts / the LFO's shift) and Smooth
(shape_lag: the output's smoothing; no Smooth slot, no smoothing).

Curve atom ports (from Bitwig's e3A.bn_, envelope mode, modulator version):
  in 0 "phase" (audio), in 1 "Note Trigger" (NoteTriggerEvent), out 0 "out", out 1 "phase", out 2 "Is Alive".

Per-voice, the one switch (as in stock Segments; 2026-12-20 the own Polyphonic checkbox was removed, user: "only
Per-Voice, that automatically includes voice stacking + polyphony"):
  Per-voice = Bitwig's own line at the top of the Inspector (the modulator's is_polyphonic_mode; a device can
  neither rename nor hide it). can_be_polyphonic lets it be switched on in a polyphonic device; then every
  component marked is_polyphonic runs once per voice (engine, curve, output stage, dots, output, and Rate /
  Amount / Scan so they can be modulated per voice), the rest once, and each voice copy follows its own note
  (notes in parallel). With voice stacking each stacked voice is a voice of its own: its own curve on its own
  Rate, its own white dot. Off: one copy, all notes.
Modulator root proxies (bitwig.jar Mmq): 0 "Device Audio In", 1 "Notes (POLY/MONO)" (per voice: that voice's
notes), 2 "All Notes (MONO)", 3 "Voice Stack Index", 4 "Voice Stack Size", 5 "Voice Seed".
No Bitwig factory document is an input.
"""
from __future__ import annotations

import argparse
import hashlib
import json
from pathlib import Path
import sys
from tempfile import TemporaryDirectory

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE))

from docparts import (BLUEPRINT, DOMAIN_LOG10, UNIT_NONE, UNIT_PERCENT, UNIT_SECONDS,  # noqa: E402
                      boolean,
                      check_read_order, decimal, indexed,
                      item_base, nitro_atom, obj, owned, proxy, settings, v)
import compiler_profiles  # noqa: E402
import ratesteps  # noqa: E402
import project_contracts  # noqa: E402
from devices.common.document_graph import iter_owned_objects, run  # noqa: E402
from devices.common.hybrid_controls import compiled_ports  # noqa: E402

INPUTS = BLUEPRINT / "local/host-tools/windows-x86_64-bitwig-6.1.7/compiler-inputs.json"
NOTE_TRIGGER_EVENT_TYPE = "{i8, i8, i8, i8}"      # %NoteTriggerEvent in Bitwig's emitted IR

# Curve atom enums (bitwig.jar: inh, RnT)
CURVE_KIND_CYCLE, CURVE_KIND_ENVELOPE, CURVE_KIND_TRANSFER = 0, 1, 2
ENVELOPE_STRAIGHT, ENVELOPE_HOLD, ENVELOPE_LOOP, ENVELOPE_PING_PONG = 0, 1, 2, 3
ENVELOPE_DEFAULT = ENVELOPE_STRAIGHT     # One-shot: a note plays the curve once
CURVE_ID = "CURVE"           # curve atom preset_identifier; also the prefix of its panel expression variables
# Curve atom attribute ids (bitwig.jar: ORn) and outports (e3A.bn_: 0 out, 1 phase, 2 Is Alive)
ATTR_ENVELOPE_BEHAVIOR = 14215
CURVE_OUT, CURVE_PHASE = 0, 1

# Panel style enums, serialized ids (bitwig.jar: nqM panel_label_style, jmX panel_button_style,
# kLs panel_number_field_style, Gpo panel_popup_style, QLE text alignment, uB font)
LABEL_TEXT, LABEL_ICON = 0, 1
BUTTON_BORDERLESS, BUTTON_CHECKBOX = 2, 4         # ids: BUTTON 0, DISPLAY_BUTTON 1, BORDERLESS 2, INSIDE_DISPLAY 3,
                                                  # CHECKBOX 4, BORDERLESS_HOVER 5, UNDERLINE 6
NUMBER_IN_DISPLAY = 1
POPUP_BUTTON, POPUP_PLAIN = 0, 7
SLIDER_DISPLAY = 0                     # panel_slider_style (bitwig.jar lgH): DISPLAY 0, IN_DISPLAY 1, WITH_FRAME 2
ALIGN_LEFT, ALIGN_CENTER, ALIGN_RIGHT = 0, 1, 2
FONT_NORMAL, FONT_BOLD = 0, 1
# Knobs (bitwig.jar iM3 panel_knob_style, yiX panel_knob_size): style NORMAL 0 .. DARKEST 3; size ids NORMAL 0,
# SMALL 1, LARGE 2, HUGE 3
KNOB_STYLE_NORMAL = 0
KNOB_NORMAL, KNOB_SMALL = 0, 1
# display_color ids (bitwig.jar RCp): RED 0, ORANGE 1, YELLOW 2, GREEN 3, BLUE 4, PURPLE 5, WHITE 6, BLACK 7,
# LIGHT_GREY 8, LIME 9, MINT 10, TURQUOISE 11, DARK_GREY 12, GREY 13, DEFAULT 999. Bitwig's own
# modulators draw knobs, values and toggles orange and the curve, mode and Poly yellow.
ORANGE, YELLOW, WHITE, LIGHT_GREY, GREY, DEFAULT_COLOR = 1, 2, 6, 8, 13, 999
RED, BLUE, PURPLE, BLACK = 0, 4, 5, 7
# One colour per mod slot M1..M4 (knob arc, dot, handle, path line): told apart by colour, not by number. The
# colours of Bitwig's Freq Split bands, in its order, but white for its yellow (the curve itself is yellow).
SLOT_COLORS = (RED, BLUE, WHITE, PURPLE)
# Sections (Bitwig's own devices, e.g. a Bitwig-saved device): an empty grid_panel_item drawn behind the items
# that belong together, border style FILLED with corner radius 1, brightness DARK: the dark grey boxes of Bitwig's
# devices (bitwig.jar BdS panel_border_style: NONE 0, FILLED 1, STROKED 2; dOo panel_container_brightness ids:
# DARK 0, NORMAL 1, BRIGHTER 2, DISPLAY 3, BRIGHT 4, DARKER 5; DARKER is black, live rev 21d).
BORDER_FILLED = 1
BRIGHTNESS_DARK = 0
BRIGHTNESS_DISPLAY = 3                # a display's own dark background (the editor, like Bitwig's LFO displays)
BUTTON_BOX = 0                        # panel_button_style BUTTON: a boxed button, lit when on (Polymer's MIX / AM)
# Panel item attribute ids for panel expressions (panel_expression 1728: expression#6274, attribute_id#6316,
# panel_item#6275): is_visible 6309, is_enabled 6310, toggle_button_panel_item is_selected 6719.
ATTR_IS_VISIBLE, ATTR_IS_ENABLED = 6309, 6310
ATTR_TEXT = 6219                      # label_panel_item text
NUMBER_NORMAL = 0                     # panel_number_field_style NORMAL (Bitwig's own Inspector number fields)
# display_point_panel_item (bitwig.jar cKj; widget aUl draws it at offset + value * gain per axis): attribute ids
ATTR_OFFSET_X, ATTR_OFFSET_Y, ATTR_GAIN_X, ATTR_GAIN_Y = 6500, 6501, 6991, 6992
MP_EDIT_ID = "MP_EDIT"                 # modulate mode: drags in the editor make one slot's Morph targets
MP_SLOT_ID = "MP_SLOT"                 # the slot in modulate mode (1..4; 0 none)
SLOTS = 4                              # mod slots M1..M4
TARGETS_PER_SLOT = 4                   # Morph targets per slot (user 2026-12-13: "max 4 targets")
DEVICE_HEIGHT = 53                     # the height of Bitwig's device panels (Bitwig-saved devices): a taller
                                       # Detail panel makes the whole device chain taller
# The Morph engine (shape_morph.nitro): PARTS copies, each with MORPH_KEYS key points and MORPH_TARGETS targets
# (the mod writes MP<p>_KP<i> / KC<j> / TG<t> / TC<m>, packed; tests/morphpack.py is the reference).
MORPH_PARTS, MORPH_KEYS, MORPH_TARGETS = 3, 9, 8
CODES_EMPTY = 127 * (1 + 128 + 16384)  # MP<p>_TC0 / TC1 with no target (code 127)
CODES_LAST_EMPTY = 127 * (1 + 128)     # MP<p>_TC2 with no target and no key
# Mod slots (research/PLAN-curve-effects.md): M<n>_FX, the items in the engines' and the mod's code order
# (shape_morph.nitro: Morph; shape_fxheight.nitro: Fold, Invert, Steps, Reverse; shape_trigger.nitro:
# Delay; shape_pos.nitro: Skew Early "Early", Skew Late "Late"; CurveEffects.java). Short names: the selector is
# 8 units wide. Phase (shape_trigger) and Smooth (shape_lag) are the old Phase and Smoothing knobs, moved
# into the slots (2026-12-13, research/PLAN-ui.md). Morph took the place of Point and Shape (2026-12-13,
# research/PLAN-morph.md): the codes after it moved down by one, no migration (the user's choice).
MODES = ("Off", "Morph", "Fold", "Invert", "Steps", "Delay", "Early", "Late",
         "Reverse", "Phase", "Smooth")  # M<n>_FX: what slot n does
PACKED_MAX = 2 ** 24 - 1               # packed parameters are whole numbers below 2^24 (exact in the engine's f32)
DOT_SIZE = 5.0                         # playhead dot diameter (px at 100 %); Bitwig's default is 3
# Icons: panel icon_name is a file in Bitwig's resources/icons/device (the widget loads "device/" + name).
ICON_BIPOLAR = "bipolar.svg"

# Play-mode icons, drawn like Segments' mode row (One-shot, Hold, Looping, Ping Pong): our own 18 x 11 px
# shapes on one baseline (1 px shafts with filled half arrowheads, a ring arc with a dot), lit in Segments'
# yellow, unlit in its light grey (colors and proportions measured from a screenshot of Segments' panel).
# The curve atom's enum has no icons, so these are image items over the native button group (which still
# takes the clicks); panel expressions show the lit or unlit image from the curve atom's own expression
# variables (bitwig.jar e3A: <preset id>_envelope_behavior and the constants <preset id>_straight / _hold /
# _loop / _ping_pong).
MODE_ICON_LIT, MODE_ICON_UNLIT = "#ffde42", "#c3c3c3"
_SHAFT_TOP, _HEAD_UP = "M1 4H17V5H1Z", "M13 0L17 4H13Z"            # upper arrow, head above at the right
_SHAFT_LOW = "M1 6H17V7H1Z"
MODE_ICONS = (   # (curve atom constant, filled path, stroked path)
    ("straight", f"{_SHAFT_TOP}{_HEAD_UP}", ""),
    ("hold", "M8 9C8 8.45 8.45 8 9 8C9.55 8 10 8.45 10 9C10 9.55 9.55 10 9 10C8.45 10 8 9.55 8 9Z",
     "M2.5 9.5C2.5 5.91 5.41 3 9 3C12.59 3 15.5 5.91 15.5 9.5"),
    ("loop", f"{_SHAFT_TOP}{_HEAD_UP}{_SHAFT_LOW}M13 7H17L13 11Z", ""),          # lower head below, right
    ("ping_pong", f"{_SHAFT_TOP}{_HEAD_UP}{_SHAFT_LOW}M1 7H5V11Z", ""),          # lower head below, left
)


def mode_icon_svg(filled: str, stroked: str, color_hex: str) -> str:
    stroke = (f'<path d="{stroked}" fill="none" stroke="{color_hex}" stroke-width="1.3"/>' if stroked else "")
    return ('<svg xmlns="http://www.w3.org/2000/svg" width="18" height="11" viewBox="0 0 18 11">'
            f'<path d="{filled}" fill="{color_hex}"/>{stroke}</svg>')

# Index order is the engine's (shape_trigger.nitro): Hz / kHz count cycles per second.
TIMEBASES = ratesteps.TIMEBASES       # sec, Hz, Sync (TIMEBASE_TEMPO; the old "hold" is Trigger Scan now)
TIMEBASE_TEMPO = ratesteps.TEMPO
# Trigger (research/PLAN-timing.md sections 2-4): what drives the curve. Chosen in the one selector on top
# (Bitwig's note chooser; the Shape mod adds "Note >" with the note sources, Free, Transport and Scan).
# Shown as Note / Free / Transport / Scan since 2026-12-13 (research/PLAN-ui.md: were Notes / LFO Free / LFO
# Sync / Scan; the same values, so saved devices load as they were). The code keeps NOTES / LFO_FREE / LFO_SYNC.
# Trigger (4, 2026-12-13, research/PLAN-trigger-button.md): the Fire button starts the curve; listed between
# Transport and Scan in the selector's menu (the mod's order), value 4 so saved Scan stays 3.
# LFO (2026-12-13, user: Free and Transport in one mode, a sync button beside the selector): value 1 (was Free)
# with the Transport Sync button (SYNC) off runs on its own, on follows the song position (as Transport did).
# Value 2 (Transport) leaves the menu; a saved one still plays song-synced and is shown as "LFO" by the mod.
TRIGGERS = ["Note", "LFO", "LFO Transport", "Scan", "Trigger"]
TRIGGER_ID, PHASE_ID = "TRIGGER", "PHASE"
TRIGGER_NOTES, TRIGGER_LFO, TRIGGER_LFO_TRANSPORT, TRIGGER_SCAN, TRIGGER_FIRE = 0, 1, 2, 3, 4
FIRE_ID, FIRE_TAP_ID = "FIRE", "FIRE_TAP"
ICON_FIRE = "trigger.svg"    # Bitwig's own up arrow (resources/icons/device), as on Grid's Trigger module
SYNC_ID = "SYNC"             # LFO: the Transport Sync button
# Kept by the Shape mod (2026-12-20, live: LFO and Fire needed a device note, device notes triggered with an
# external source chosen): EXT_NOTES = the note chooser has a source other than Device Notes (the engine then
# takes only the chooser's notes); PV_RESTORE = the mod turned Bitwig's Per-voice off for LFO, Trigger or that
# source and turns it back on with Note on Device Notes.
EXT_NOTES_ID, PV_RESTORE_ID = "EXT_NOTES", "PV_RESTORE"
# Its play triangle: our own, smaller than Bitwig's transport_play.svg (13 px, filling the box; user 2026-12-13:
# "a bit smaller, centered in the middle of the box"): 7 x 8 px on a 17 px canvas like Bitwig's icons, nudged
# half a pixel right of the box's centre so it looks centred (a triangle's weight sits on its flat side). An
# image item over the empty boxed button (which still takes the clicks and lights up), as the mode icons do:
# light grey off, dark on the lit box.
SYNC_ICON_PATH = "M5.5 4.5L12.5 8.5L5.5 12.5Z"
SYNC_ICON_LIT, SYNC_ICON_UNLIT = "#1e1e1e", "#c3c3c3"


def sync_icon_svg(color_hex: str) -> str:
    return ('<svg xmlns="http://www.w3.org/2000/svg" width="17" height="17" viewBox="0 0 17 17">'
            f'<path d="{SYNC_ICON_PATH}" fill="{color_hex}"/></svg>')
LOOKUP_ID = "LOOKUP"         # the lookup curve atom: the curve's copy (kept by the mod) read at x (LFO Sync, Scan)
MIRROR_ID = "MIRROR"         # the mirror curve atom: a second copy (kept by the mod) read at 1 - x (Reverse)

# Default curve: attack, decay to the hold point, release (phase, value, curvature).
DEFAULT_POINTS = ((0.0, 0.0, 0.0), (0.08, 1.0, 0.45), (0.45, 0.45, -0.45), (0.7, 0.45, 0.0), (1.0, 0.0, -0.45))
DEFAULT_HOLD = 2


def color(value: int) -> dict:
    """A display_color as Bitwig writes it: Byte up to 127, Int16 above (DEFAULT 999)."""
    return v("Byte", value) if value < 128 else v("Int16", value)


def typed_ports(ast: bytes, value_types: dict[str, str]) -> dict:
    """compiled_ports() plus Bitwig's descriptors for value ports and NoteTriggerEvent outputs."""
    _, ports = compiled_ports(ast, native_note_abi=True)
    for port in ports[True]:
        if port["kind#8561"] == 3:
            kind = value_types[port["name#8557"]]
            port["channel_count#8559"] = 0
            port["event_type#8566"], port["event_size#8565"] = ("i32", 4) if kind == "i32" else ("i1", 1)
    for port in ports[False]:
        if port["kind#8561"] == 2:
            port["channel_count#8559"] = 0
            port["event_type#8566"], port["event_size#8565"] = NOTE_TRIGGER_EVENT_TYPE, 4
    return ports


def curve(points, hold, kind=CURVE_KIND_ENVELOPE):
    return obj(4735, "curve", {
        "curve_kind#13869": v("Byte", kind),
        "is_grid_active#13894": v("Bool", True), "grid_x#13825": v("Byte", 16), "grid_y#13826": v("Byte", 8),
        "tool#13877": v("Byte", 0),
        "points#13827": v("ObjectList", owned(*(obj(4734, "curve_point", {
            "value#13821": v("Double", value), "phase#13822": v("Double", phase),
            "curvature#13823": v("Double", curvature),
        }) for phase, value, curvature in points))),
        # Only an envelope curve has a hold point and loop markers; Bitwig writes 255 (none) for the others.
        # The loop markers span the whole curve (first to last point), so Loop / Ping-pong play all of it.
        "hold_point_index#14216": v("Byte", hold if kind == CURVE_KIND_ENVELOPE else 255),
        "loop_start_index#13925": v("Byte", 0 if kind == CURVE_KIND_ENVELOPE else 255),
        "loop_end_index#13926": v("Byte", len(points) - 1 if kind == CURVE_KIND_ENVELOPE else 255),
        "name#13835": v("String", "Shape"), "creator#13857": v("String", "Shape"),
        "description#13859": v("String", ""), "category#13858": v("String", "Envelope"),
        "tags#13990": v("String", ""),
    })


def curve_value_type():
    # As Bitwig writes it for a curve atom (loaded and re-saved with Bitwig's own writer).
    return obj(123, "decimal_value_type", {
        "is_periodic#16666": v("Bool", False), "min#292": v("Double", 0.0), "max#293": v("Double", 1.0),
        "default_value#891": v("Double", 0.0), "domain#294": v("Byte", 0), "engine_domain#295": v("Byte", 0),
        "value_origin#3014": v("Byte", 0), "pixel_step_size#1988": v("Double", -1.0), "unit#296": v("Byte", 1),
        "parameter_smoothing#4433": v("Bool", True), "allow_automation_curves#4434": v("Bool", True),
    })


def document(project: dict, trigger_bin: bytes, trigger_ast: bytes, pos_bin: bytes, pos_ast: bytes,
             pick_bin: bytes, pick_ast: bytes,
             morph_bin: bytes, morph_ast: bytes, fxheight_bin: bytes, fxheight_ast: bytes,
             lag_bin: bytes, lag_ast: bytes, stepsel_bin: bytes, stepsel_ast: bytes) -> dict:
    bindings = []

    def ref(target, *, list_entry=False):
        wrapper = {"ObjectRef": 0} if list_entry else v("ObjectRef", 0)
        bindings.append((wrapper, "ObjectRef" if list_entry else "value", target))
        return wrapper

    def wire(target, port=0):
        return {"Object": obj(105, "inport_connection", {
            "source_component#248": ref(target), "outport_index#249": v("Byte", port),
            "unconnected_value#6443": v("Double", 0.0),
        })}

    def empty_wire():
        return {"Object": obj(105, "inport_connection", {
            "source_component#248": v("NullObject"), "outport_index#249": v("Byte", 0),
            "unconnected_value#6443": v("Double", 0.0),
        })}

    identity = project["identity"]
    name = project["name"]
    device_uuid = identity["uuid"]

    proxies = [
        proxy(242, "audio_port", {"channel_count#372": v("Byte", 2), "oversampling#13324": v("Byte", 0)}),
        proxy(61, "note_port", {"oversampling#13326": v("Byte", 0)}),
        proxy(61, "note_port", {"oversampling#13326": v("Byte", 0)}),
        *(proxy(219, "", {"oversampling#13326": v("Byte", 0)}) for _ in range(3)),
    ]
    # 1 "Notes (POLY/MONO)": all notes, or per voice that voice's notes; 2 "All Notes (MONO)": always all notes.
    note_proxy, note_proxy_b = proxies[1], proxies[2]

    def owner(proxy_component):
        # The first connection that uses a root proxy owns it; later uses and the root's
        # proxy list refer back to it (Bitwig resolves references while reading).
        return {"Object": obj(105, "inport_connection", {
            "source_component#248": v("Object", proxy_component), "outport_index#249": v("Byte", 0),
            "unconnected_value#6443": v("Double", 0.0),
        })}

    label = obj(1754, "string_panel_value", {
        "settings#6194": settings(), "preset_identifier#6387": v("String", "SEGMENTS_PLUS_LABEL"),
        "value#6391": v("String", name),
    })
    transport = obj(1839, "transport_component", {
        "settings#6194": settings(), "use_double_precision_beattime#10070": v("Bool", True),
    })
    sidechain = obj(860, "note_sidechain_routing_component", {
        # Its one (optional) "Passthru" inport gets all of the device's notes ("All Notes (MONO)"): with no
        # source chosen ("Device notes") the chooser passes them on. It stays mono: per voice, the engine
        # tells this passthru (it matches its own notes_b) from a chosen source.
        "settings#6194": settings([owner(note_proxy_b)]), "preset_identifier#4341": v("String", "SIDECHAIN"),
        "no_choice_label#4347": v("String", "Device Notes"),
        "should_compensate_delay#7161": v("Bool", True), "should_prevent_sleeping#14628": v("Bool", False),
    })
    # Like Segments' RATE (stored 0.0 = 1.00): log10 domain, 0.01 fully left, 1.00 at 12 o'clock, 100 fully
    # right. The engine domain is linear, so the Nitro gets the plain rate. A speed: right = faster (2.00 = half
    # the timebase's length; Hz: the frequency).
    rate = decimal("Rate", "RATE", -2.0, 2.0, 0.0, UNIT_NONE, 2, domain=DOMAIN_LOG10)
    amount = decimal("Amount", "AMOUNT", 0, 1, 1.0, UNIT_PERCENT, 1)
    timebase = indexed("Timebase", "TIMEBASE", TIMEBASES, default=TIMEBASE_TEMPO)
    single = boolean("Single Trigger", "SINGLE_TRIGGER", False)
    bipolar = boolean("Bipolar", "BIPOLAR", False)
    for atom in (single, bipolar):    # boolean atoms carry one unconnected inport in Bitwig's form
        atom["fields"]["settings#6194"] = settings([empty_wire()])
    # Smoothing is a mod slot choice since 2026-12-13 (Smooth: shape_lag; the LAG parameter is gone, saved
    # values are dropped: no Smooth slot, no smoothing).
    # Per voice when Bitwig's Per-voice is on (like Key Quantizer's modulatable input): each voice, stacked
    # voices too, has its own value, so modulation (Voice Stack, velocity, ...) can set them apart.
    for atom in (rate, amount):
        atom["fields"]["settings#6194"] = settings(polyphonic=True)
    # Trigger: Note (default) / LFO / Scan / Trigger (LFO: was Free and Transport). Scan: the place on the curve, the knob in Rate's place
    # (PHASE: the old Phase parameter, so a saved Scan keeps its place; Phase itself is a mod slot choice since
    # 2026-12-13, and a saved Phase outside Scan is dropped). Per voice and modulatable, like Rate (a modulator on
    # Scan scans the shape). Default fully left.
    trigger_param = indexed("Trigger", TRIGGER_ID, TRIGGERS, TRIGGER_NOTES)
    # Trigger: the Fire button, right of the selector. A modulatable on / off parameter (Bitwig's own trigger
    # atom, Grid's Trigger, is no parameter: nothing can be mapped onto it, bitwig.jar nKn lacks Ae2 / Wrh). The
    # engine starts the curve on Fire's rising edge (a mapped modulator past 50 %). A click goes through the
    # Shape mod: Fire stays off and FIRE_TAP (hidden) flips instead, so one click is one start and one undo
    # step (without the mod a click latches Fire: every second click starts).
    fire = boolean("Fire", FIRE_ID, False)
    fire["fields"]["allow_modulation#7490"] = v("Bool", True)
    fire_tap = boolean("Fire Tap", FIRE_TAP_ID, False)
    fire_tap["fields"]["allow_automation#7489"] = v("Bool", False)
    # LFO: Transport Sync, the button right of the selector (play triangle): off = the LFO runs on its own (notes
    # and the song do nothing to it), on = it follows the song position (press play: on the project's bars).
    # A plain on / off setting (automatable, not modulated), kept when the Trigger changes.
    sync = boolean("Transport Sync", SYNC_ID, False)
    # Set by the Shape mod only (no panel control, not automated or modulated): EXT_NOTES, a note source
    # other than the device's own is chosen (only its notes trigger); PV_RESTORE, Per-voice to turn back on.
    ext_notes = boolean("External Notes", EXT_NOTES_ID, False)
    pv_restore = boolean("Per-voice Restore", PV_RESTORE_ID, False)
    for atom in (ext_notes, pv_restore):
        atom["fields"]["allow_automation#7489"] = v("Bool", False)
    for atom in (fire, fire_tap, sync, ext_notes, pv_restore):
        atom["fields"]["settings#6194"] = settings([empty_wire()])
    phase = decimal("Scan", PHASE_ID, 0, 1, 0.0, UNIT_PERCENT, 1)
    phase["fields"]["settings#6194"] = settings(polyphonic=True)

    # Rate Steps (the popup right of Rate; research/PLAN-timing.md section 5, ratesteps.py): Off = the smooth
    # Rate knob, Grid = the knob steps through note lengths from Longest (left) to Shortest (right) (timebase
    # Sync only), Step = Min + k x Step in the timebase's unit. Sync has its own popup (Off / Grid / Step, default
    # Grid), sec and Hz theirs (Off / Step, default Step). Settings, not modulation targets.
    rate_steps = indexed("Rate Steps (Sync)", "RS_MODE", ratesteps.MODES, ratesteps.MODE_DEFAULT)
    rate_steps_free = indexed("Rate Steps (sec, Hz)", "RS_FREE", ratesteps.FREE_MODES, ratesteps.FREE_DEFAULT)
    families = {name: boolean(name.capitalize(), ratesteps.FAMILIES[name][0], name == "straight")
                for name in ratesteps.ASCENDING}
    shortest = indexed("Shortest", "RS_SHORT", ratesteps.SHORTEST, ratesteps.SHORTEST_DEFAULT)
    longest = indexed("Longest", "RS_LONG", ratesteps.LONGEST, ratesteps.LONGEST_DEFAULT)
    for atom in families.values():
        atom["fields"]["settings#6194"] = settings([empty_wire()])
    # Step: every timebase its own Step / Min / Max, limited to what makes sense for its unit (ratesteps.
    # STEP_SETTINGS); shape_stepsel hands the engine the current timebase's three.
    step_settings = []
    for tb, (_, lowest, highest, size, low, high) in enumerate(ratesteps.STEP_SETTINGS):
        unit = ratesteps.TIMEBASES[tb]
        triple = [decimal(f"{label} ({unit})", identifier, lowest, highest, default, UNIT_NONE, 2)
                  for label, identifier, default in zip(("Step", "Step Min", "Step Max"), ratesteps.step_ids(tb),
                                                        (size, low, high))]
        for atom in triple:
            atom["fields"]["allow_modulation#7490"] = v("Bool", False)
        step_settings.append(triple)
    rate_step_params = (rate_steps, rate_steps_free, *families.values(), shortest, longest,
                        *(atom for triple in step_settings for atom in triple))

    # Mod slots M1..M4 and their Morph targets (research/PLAN-morph.md): Shape's own, saved with the device,
    # never in the curve. A slot set to Morph has up to 4 targets, each a point of the native curve moved to a new
    # place or a segment bent to a new curvature; its amount morphs them all. In modulate mode (MP_EDIT, entered by
    # picking Morph) drags of points and segments make the slot's targets (the Shape mod turns Bitwig's drags
    # into these parameters, and keeps them in step while the curve is edited).
    # Per slot n:
    #   M<n>_AMT     how far (0..1, default 0: the native curve): the modulation target (knob M<n>, its dots)
    #   M<n>_FX      what the slot does (MODES): Off, Morph, or a curve effect (the selector under the knob)
    # Per target j of slot n (M<n>T<j>_...):
    #   PT           what it moves: 0 none, point number + 1 (a point target), -(point number + 1) (a segment
    #                target: the segment from that point). By number, so a newly loaded curve keeps the targets
    #                whose points it has.
    #   BX, BY       where its dot is at amount 0 (the point; a segment target: halfway across the segment)
    #   EX, EY       where its dot goes at amount 1 (the point's target place; a segment target: halfway across
    #                the segment, on the target shape)
    #   DC           a segment target's curvature change (-2..2; 0 for a point target)
    # For the engine (shape_morph, MORPH_PARTS parts): MP<p>_KP<i> / KC<j> (key points: phase, value,
    # curvature, link), MP<p>_TG<t> (targets: a place or a curvature), MP<p>_TC<m> (target codes, key count),
    # packed (tests/morphpack.py).
    # MP_EDIT: modulate mode (no panel control: the mod sets it); MP_SLOT the slot in it (1..4).
    # Not automated or modulated (the editor and the mod set them). Once per device (not per voice): only the
    # amounts are per voice, like Rate and Amount.
    def hidden_decimal(label_text, identifier, minimum, maximum, default):
        atom = decimal(label_text, identifier, minimum, maximum, default, UNIT_NONE, 2)
        atom["fields"]["allow_automation#7489"] = v("Bool", False)    # set by the editor and the mod only
        atom["fields"]["allow_modulation#7490"] = v("Bool", False)
        return atom

    slots = []
    for n in range(1, SLOTS + 1):
        slot = {"AMT": decimal(f"Mod {n}", f"M{n}_AMT", 0, 1, 0.0, UNIT_PERCENT, 1, f"M{n}")}
        slot["AMT"]["fields"]["settings#6194"] = settings(polyphonic=True)
        slot["targets"] = []
        for j in range(1, TARGETS_PER_SLOT + 1):
            target = {}
            for key, text, minimum, maximum, default in (
                    ("PT", "Target", -1024, 1024, 0), ("BX", "Base X", 0, 1, 0.5), ("BY", "Base Y", 0, 1, 0.5),
                    ("EX", "End X", 0, 1, 0.5), ("EY", "End Y", 0, 1, 0.5), ("DC", "Bend", -2, 2, 0)):
                target[key] = hidden_decimal(f"Mod {n} Target {j} {text}", f"M{n}T{j}_{key}", minimum, maximum,
                                             default)
            slot["targets"].append(target)
        slots.append(slot)
    # M<n>_FX: what slot n does (MODES): Off, Morph (its targets: picking it enters modulate mode), or a curve
    # effect on the whole curve. The selector under the slot's knob; not automated or modulated; an indexed value,
    # so the engines get the exact code.
    effects = []
    for n in range(1, SLOTS + 1):
        effect = indexed(f"Mod {n} Mode", f"M{n}_FX", MODES, 0)
        effect["fields"]["allow_automation#7489"] = v("Bool", False)
        effects.append(effect)
    morph_parts = []
    for p in range(1, MORPH_PARTS + 1):
        part = {}
        for i in range(MORPH_KEYS):
            part[f"kp{i}"] = hidden_decimal(f"Morph {p} Key {i}", f"MP{p}_KP{i}", 0, PACKED_MAX, 0)
        for j in range((MORPH_KEYS + 1) // 2):
            part[f"kc{j}"] = hidden_decimal(f"Morph {p} Key Shape {j}", f"MP{p}_KC{j}", 0, PACKED_MAX, 0)
        for t in range(MORPH_TARGETS):
            part[f"tg{t}"] = hidden_decimal(f"Morph {p} Target {t}", f"MP{p}_TG{t}", 0, PACKED_MAX, 0)
        for m, default in enumerate((CODES_EMPTY, CODES_EMPTY, CODES_LAST_EMPTY)):
            part[f"tc{m}"] = hidden_decimal(f"Morph {p} Codes {m}", f"MP{p}_TC{m}", 0, PACKED_MAX, default)
        morph_parts.append(part)
    # The loop markers' places on the curve and Ping-pong, for the LFO modes, and the play mode and the hold
    # point's place, for the playhead dot (shape_pos follows the player by them): the mod keeps them in step
    # with the curve and its play mode (Bitwig's curve data can't reach the engine). Defaults: the default
    # curve's (markers on the first and last point, its hold point, One-shot).
    loop_start_param = hidden_decimal("Loop Start", "LOOP_START", 0, 1, 0.0)
    loop_end_param = hidden_decimal("Loop End", "LOOP_END", 0, 1, 1.0)
    pingpong_param = hidden_decimal("Ping-pong", "LFO_PINGPONG", 0, 1, 0.0)
    play_mode_param = hidden_decimal("Play Mode", "PLAY_MODE", 0, 3, float(ENVELOPE_DEFAULT))
    hold_at_param = hidden_decimal("Hold At", "HOLD_AT", 0, 1, DEFAULT_POINTS[DEFAULT_HOLD][0])
    loop_params = (loop_start_param, loop_end_param, pingpong_param, play_mode_param, hold_at_param)
    mp_edit = boolean("MOD", MP_EDIT_ID, False)
    mp_edit["fields"]["settings#6194"] = settings([empty_wire()])
    mp_edit["fields"]["allow_automation#7489"] = v("Bool", False)
    mp_slot = hidden_decimal("Modulate Slot", MP_SLOT_ID, 0, SLOTS, 0)
    mod_params = (*(slot["AMT"] for slot in slots), *(a for slot in slots for t in slot["targets"] for a in t.values()),
                  *effects, *(a for part in morph_parts for a in part.values()), mp_edit, mp_slot)

    # Step settings of the current timebase (shape_stepsel.nitro: size0..2, low0..2, high0..2, timebase)
    stepsel_ports = typed_ports(stepsel_ast, {"timebase": "i32"})
    stepsel_sources = {"timebase": lambda: wire(timebase)}
    for tb, triple in enumerate(step_settings):
        for kind, atom in zip(("size", "low", "high"), triple):
            stepsel_sources[f"{kind}{tb}"] = lambda atom=atom: wire(atom)
    stepsel = nitro_atom(stepsel_bin, stepsel_ports, [stepsel_sources[p["name#8557"]]() for p in stepsel_ports[True]],
                         polyphonic=False)
    stepsel_outputs = {p["name#8557"]: p["index#8560"] for p in stepsel_ports[False]}
    assert [stepsel_outputs[n] for n in ("step_size", "step_min", "step_max")] == [0, 1, 2]

    # Trigger engine: inputs in declaration order of shape_trigger.nitro
    trigger_ports = typed_ports(trigger_ast, {"timebase": "i32", "single": "bool",
                                              "rate_steps": "i32", "rate_steps_free": "i32", "shortest": "i32", "longest": "i32",
                                              "trigger_mode": "i32", "playing": "bool",
                                              "fire": "bool", "fire_tap": "bool", "transport_sync": "bool",
                                              "ext_notes": "bool",
                                              **{f"fx{n}": "i32" for n in range(1, SLOTS + 1)},
                                              **{f"fam_{name}": "bool" for name in ratesteps.ASCENDING}})
    sources = {"rate": lambda: wire(rate), "beats_per_frame": lambda: wire(transport, 2),
               "step_size": lambda: wire(stepsel, 0), "step_min": lambda: wire(stepsel, 1),
               "step_max": lambda: wire(stepsel, 2), "rate_steps": lambda: wire(rate_steps),
               "rate_steps_free": lambda: wire(rate_steps_free),
               "shortest": lambda: wire(shortest), "longest": lambda: wire(longest),
               **{f"fam_{name}": (lambda atom=atom: wire(atom)) for name, atom in families.items()},
               "timebase": lambda: wire(timebase), "single": lambda: wire(single),
               "notes": lambda: owner(note_proxy), "notes_b": lambda: wire(note_proxy_b),
               "sc_notes": lambda: wire(sidechain, 0),
               # transport_component: 0 playing (value), 1 beat_time (song position, double), 2 beats per frame
               "playing": lambda: wire(transport, 0), "beat_time": lambda: wire(transport, 1),
               "scan_pos": lambda: wire(phase), "trigger_mode": lambda: wire(trigger_param),
               "loop_start": lambda: wire(loop_start_param), "loop_end": lambda: wire(loop_end_param),
               "pingpong": lambda: wire(pingpong_param),
               "fire": lambda: wire(fire), "fire_tap": lambda: wire(fire_tap),
               "transport_sync": lambda: wire(sync), "ext_notes": lambda: wire(ext_notes)}
    for n, (slot, effect) in enumerate(zip(slots, effects), 1):          # Delay, Phase: the slots' amounts, modes
        sources[f"amt{n}"] = lambda atom=slot["AMT"]: wire(atom)
        sources[f"fx{n}"] = lambda atom=effect: wire(atom)
    trigger_outputs = {p["name#8557"]: p["index#8560"] for p in trigger_ports[False]}
    # The shared copy (2026-12-13, live: per voice Free / Transport started over with every note): the same
    # engine once for the whole device (not per voice), no notes; its pos output (the LFOs' place in the cycle)
    # is every voice's shared_base, so a new voice joins the running LFO instead of starting it.
    shared_sources = {**sources, "notes": empty_wire, "notes_b": empty_wire, "sc_notes": empty_wire,
                      "shared_base": empty_wire}
    shared_clock = nitro_atom(trigger_bin, trigger_ports,
                              [shared_sources[p["name#8557"]]() for p in trigger_ports[True]], polyphonic=False)
    sources["shared_base"] = lambda: wire(shared_clock, trigger_outputs["pos"])
    trigger = nitro_atom(trigger_bin, trigger_ports, [sources[p["name#8557"]]() for p in trigger_ports[True]],
                         polyphonic=True)
    outputs = {p["name#8557"]: p["index#8560"] for p in trigger_ports[False]}

    def make_curve_atom(connections, kind, identifier, polyphonic):
        return obj(4733, "curve_atom", {
            "settings#6194": settings(connections, polyphonic=polyphonic),
            "channel_count#607": v("Byte", 0), "oversampling#608": v("Byte", 0),
            "curve_kind#13870": v("Byte", kind),
            "resource#13810": v("Object", curve(DEFAULT_POINTS, DEFAULT_HOLD, kind)),
            "preset_identifier#13812": v("String", identifier),
            "resource_category_filter#13813": v("String", ""), "resource_creator_filter#13814": v("String", ""),
            "use_specified_value_type#13904": v("Bool", False),
            # Bipolar is done in shape_lag, so the curve display keeps its 0..1 scale.
            "bipolar#13909": v("Bool", False), "allow_bipolar_change_by_user#14180": v("Bool", False),
            "link_bipolar#14738": v("Bool", False), "reflect#14728": v("Bool", False),
            "envelope_behavior#14215": v("Byte", ENVELOPE_DEFAULT),
            "value_type#13908": v("Object", curve_value_type()),
            "module_oversampling#13989": v("Bool", False), "ignore_preset_anti_alias#14404": v("Bool", False),
            "anti_alias#14147": v("Bool", False), "adaa_degree#14150": v("Byte", 1),
            "phase_unit#14470": v("Byte", 0),
        })

    curve_phase = wire(trigger, outputs["phase"])

    curve_atom = make_curve_atom([curve_phase, wire(trigger, outputs["trig"])], CURVE_KIND_ENVELOPE, CURVE_ID,
                                 True)
    # Where the curve is read (shape_pos): the player's place, the lookup's x (LFO Sync, Scan: it comes on the
    # trigger engine's output 0, the player's clock in the other modes; at most 3 audio outputs per Nitro
    # component, NITRO014), bent by the time curve effects (Skew, Reverse: M<n>_FX with the slots' amounts).
    pos_ports = typed_ports(pos_ast, {f"fx{n}": "i32" for n in range(1, SLOTS + 1)})
    pos_sources = {
        "ramp": lambda: wire(trigger, outputs["phase"]), "pos": lambda: wire(trigger, outputs["pos"]),
        "state": lambda: wire(trigger, outputs["state"]),
        "loop_start": lambda: wire(loop_start_param), "loop_end": lambda: wire(loop_end_param),
        "play_mode": lambda: wire(play_mode_param), "hold_at": lambda: wire(hold_at_param)}
    for n, (slot, effect) in enumerate(zip(slots, effects), 1):
        pos_sources[f"amt{n}"] = lambda atom=slot["AMT"]: wire(atom)
        pos_sources[f"fx{n}"] = lambda atom=effect: wire(atom)
    position = nitro_atom(pos_bin, pos_ports, [pos_sources[p["name#8557"]]() for p in pos_ports[True]],
                          polyphonic=True)
    pos_outputs = {p["name#8557"]: p["index#8560"] for p in pos_ports[False]}

    # The lookup: a curve atom that reads its curve at x (transfer kind: value at x = input, live check C8), x =
    # shape_pos's place. A curve can't be shared across kinds (C1): the mod keeps this copy in step with the
    # curve. shape_pick takes its value instead of the player's in LFO Sync and Scan and with a Skew slot
    # (shape_pos says which).
    lookup = make_curve_atom([wire(position, pos_outputs["dot_x"])], CURVE_KIND_TRANSFER, LOOKUP_ID, True)
    # The mirror (Reverse): a second copy of the curve, kept by the mod too, read at 1 - x (shape_pos).
    mirror = make_curve_atom([wire(position, pos_outputs["mirror_x"])], CURVE_KIND_TRANSFER, MIRROR_ID, True)
    pick_ports = typed_ports(pick_ast, {})
    pick_sources = {"curve": lambda: wire(curve_atom, CURVE_OUT), "lookup": lambda: wire(lookup, CURVE_OUT),
                    "pick": lambda: wire(position, pos_outputs["pick"])}
    picker = nitro_atom(pick_bin, pick_ports, [pick_sources[p["name#8557"]]() for p in pick_ports[True]],
                        polyphonic=True)
    pick_outputs = {p["name#8557"]: p["index#8560"] for p in pick_ports[False]}

    # Morph (shape_morph): MORPH_PARTS copies of the engine part, each with its own packed data (the mod splits
    # the curve's changed stretches between them); every part sees the playhead x and the slots' amounts.
    morph_ports = typed_ports(morph_ast, {f"fx{n}": "i32" for n in range(1, SLOTS + 1)})
    morphs = []
    for part in morph_parts:
        morph_sources = {"x": lambda: wire(position, pos_outputs["dot_x"])}
        for n, (slot, effect) in enumerate(zip(slots, effects), 1):
            morph_sources[f"amt{n}"] = lambda atom=slot["AMT"]: wire(atom)
            morph_sources[f"fx{n}"] = lambda atom=effect: wire(atom)
        for key, atom in part.items():
            morph_sources[key] = lambda atom=atom: wire(atom)
        morphs.append(nitro_atom(morph_bin, morph_ports,
                                 [morph_sources[p["name#8557"]]() for p in morph_ports[True]], polyphonic=True))
    morph_outputs = {p["name#8557"]: p["index#8560"] for p in morph_ports[False]}

    # The curve plus the Morph parts' outputs, Reverse (the curve blended with its mirror), then the height curve
    # effects (Fold, Invert, Steps), in slot order.
    fxheight_ports = typed_ports(fxheight_ast, {**{f"fx{n}": "i32" for n in range(1, SLOTS + 1)}, "bipolar": "bool"})
    fxheight_sources = {"curve": lambda: wire(picker, pick_outputs["value"]), "bipolar": lambda: wire(bipolar),
                        "mirror": lambda: wire(mirror, CURVE_OUT)}
    for p, morph in enumerate(morphs, 1):
        fxheight_sources[f"delta{p}"] = lambda atom=morph: wire(atom, morph_outputs["delta"])
        fxheight_sources[f"mirror_delta{p}"] = lambda atom=morph: wire(atom, morph_outputs["mirror_delta"])
    for n, (slot, effect) in enumerate(zip(slots, effects), 1):
        fxheight_sources[f"amt{n}"] = lambda atom=slot["AMT"]: wire(atom)
        fxheight_sources[f"fx{n}"] = lambda atom=effect: wire(atom)
    fxheight = nitro_atom(fxheight_bin, fxheight_ports,
                          [fxheight_sources[p["name#8557"]]() for p in fxheight_ports[True]], polyphonic=True)
    fxheight_outputs = {p["name#8557"]: p["index#8560"] for p in fxheight_ports[False]}

    lag_ports = typed_ports(lag_ast, {**{f"fx{n}": "i32" for n in range(1, SLOTS + 1)}, "bipolar": "bool"})
    lag_sources = {"curve": lambda: wire(fxheight, fxheight_outputs["out"]),
                   "amount": lambda: wire(amount), "bipolar": lambda: wire(bipolar)}
    for n, (slot, effect) in enumerate(zip(slots, effects), 1):          # Smooth: the slots' amounts and modes
        lag_sources[f"amt{n}"] = lambda atom=slot["AMT"]: wire(atom)
        lag_sources[f"fx{n}"] = lambda atom=effect: wire(atom)
    smoother = nitro_atom(lag_bin, lag_ports, [lag_sources[p["name#8557"]]() for p in lag_ports[True]],
                          polyphonic=True)
    lag_outputs = {p["name#8557"]: p["index#8560"] for p in lag_ports[False]}

    # Playhead dot: Bitwig's polyphonic observer drawn as a dot in a curve display, x = the curve position
    # from shape_pos (it follows the player: the player's clock under its play mode, loop markers and hold
    # point), y = the curve value with the mod slots and curve effects applied (the dot rides the curve as it
    # plays). One
    # observer per display (slot and editor). Per voice it observes every voice: one white dot per playing
    # voice, like Segments; stacked voices on different Rates show apart.
    def playhead_observer(identifier):
        return obj(1815, "polyphonic_observer_atom", {
            "settings#6194": settings([wire(position, pos_outputs["dot_x"]),
                                       wire(fxheight, fxheight_outputs["out"])], polyphonic=True),
            "channel_count#607": v("Byte", 0), "oversampling#608": v("Byte", 0),
            "dimensions#6533": v("Byte", 2), "preset_identifier#10303": v("String", identifier),
        })
    slot_dot, editor_dot = playhead_observer("PLAYHEAD"), playhead_observer("PLAYHEAD_EDITOR")

    source = obj(1929, "", {
        "settings#6194": settings([wire(smoother, lag_outputs["out"])], polyphonic=True),
        "channel_count#607": v("Byte", 0), "oversampling#608": v("Byte", 0),
        "port_color#10378": v("Byte", 6), "name#3639": v("String", name),
        "preset_identifier#3640": v("String", "SEGMENTS_PLUS_SOURCE"),
        "display_settings#5452": v("StringToObjectMap", []),
        "name_panel_value#6842": ref(label),
    })

    # ---------------------------------------------------------- panels
    # Two panels, like Segments: a small slot (curve thumbnail + mapping button) and the
    # overview (opened with the slot's ">"), with the note-sidechain chooser on top.
    def base(x, y, width, height, tooltip=""):
        return item_base(x, y, width, height, tooltip)

    # Knobs, values, the Amount bar and the displays carry no hover tooltip; knobs show no value popup
    # (their values are printed next to or under them).
    def knob(atom, x, y, width, height, size=KNOB_SMALL, value_popup=False, tint=ORANGE):
        # Bitwig's own modulator knobs: normal body, orange value arc (a mod slot's knob: the slot's colour).
        # The size is a theme style (bitwig.jar aWc: "small" .. "huge"; SMALL is the smallest), drawn the same
        # size whatever the cell: knobs side by side need 7 units each, or they overlap.
        return obj(1687, "knob_panel_item", {
            **base(x, y, width, height), "data_model#6220": ref(atom),
            "attribute_id#11012": v("Byte", 255), "title#6241": v("String", ""),
            "knob_size#6223": v("Byte", size), "knob_style#7055": v("Byte", KNOB_STYLE_NORMAL),
            "label_color#7056": color(DEFAULT_COLOR), "pie_color#7057": color(tint),
            "show_value_popup#10569": v("Bool", value_popup), "show_value_popup_above#12359": v("Bool", False),
        })

    def popup(atom, x, y, width, tooltip, attribute=457, height=3, style=POPUP_PLAIN, tint=DEFAULT_COLOR):
        return obj(1714, "popup_chooser_panel_item", {
            **base(x, y, width, height, tooltip), "data_model#6220": ref(atom),
            "attribute_id#11012": v("Int16", attribute),
            "label_style#6262": v("Byte", LABEL_TEXT), "style#6266": v("Byte", style),
            "color#7528": color(tint),
        })

    def toggle(atom, x, y, width, tooltip, title="", icon="", tint=ORANGE, font=FONT_NORMAL,
               style=BUTTON_BORDERLESS, height=3):
        return obj(1702, "toggle_button_panel_item", {
            **base(x, y, width, height, tooltip), "data_model#6220": ref(atom),
            "attribute_id#11012": v("Byte", 255),
            "title#6241": v("String", title), "icon_name#6239": v("String", icon),
            "style#6240": v("Byte", style),
            "label_style#6267": v("Byte", LABEL_ICON if icon else LABEL_TEXT), "invert_value#6552": v("Bool", False),
            "is_selected#6719": v("Bool", False), "color#7527": color(tint), "font#7530": v("Byte", font),
        })

    def button_group(atom, x, y, width, tooltip, attribute, height=3, label_style=LABEL_TEXT):
        # One button per mode, the active one lit (like Segments' mode row). With LABEL_ICON and an enum
        # without icons (the curve atom's) the buttons draw nothing but still switch the mode.
        return obj(1712, "button_group_chooser_panel_item", {
            **base(x, y, width, height, tooltip), "data_model#6220": ref(atom),
            "attribute_id#11012": v("Int16", attribute),
            "is_horizontal#6255": v("Bool", True), "break_count#6256": v("Byte", 0),
            "label_style#6257": v("Byte", label_style), "button_style#7548": v("Byte", BUTTON_BORDERLESS),
            "color#10143": color(YELLOW),
        })

    def image(svg, x, y, width, height, tint, visible=True):
        # Field set and order as Bitwig writes an image item (svg_data drawn centered in its cell).
        fields = {**base(x, y, width, height), "is_visible#6309": v("Bool", visible),
                  "horizontal_alignment#6400": v("Byte", 1), "vertical_alignment#6401": v("Byte", 1),
                  "filename#6258": v("String", ""), "svg_data#6259": v("String", svg),
                  "color#6521": color(tint), "scale#6767": v("Double", 1.0), "opacity#6768": v("Double", 1.0)}
        return obj(1719, "image_panel_item", fields)

    def expression(source, item, attribute):
        return obj(1728, "panel_expression", {
            "expression#6274": v("String", source), "attribute_id#6316": v("Int16", attribute),
            "panel_item#6275": ref(item),
        })

    def mode_row(x, y, cell):
        # Segments' mode row: native buttons (clicks), then per mode a lit and an unlit icon on top,
        # one of them shown by a panel expression on the curve atom's envelope behavior.
        items = [button_group(curve_atom, x, y, cell * len(MODE_ICONS), "Play mode", ATTR_ENVELOPE_BEHAVIOR,
                              label_style=LABEL_ICON)]
        expressions = []
        for index, (constant, filled, stroked) in enumerate(MODE_ICONS):
            is_default = index == ENVELOPE_DEFAULT
            for lit in (True, False):
                icon = image(mode_icon_svg(filled, stroked, MODE_ICON_LIT if lit else MODE_ICON_UNLIT),
                             x + index * cell, y, cell, 3, YELLOW if lit else LIGHT_GREY,
                             visible=is_default == lit)
                items.append(icon)
                test = "==" if lit else "!="
                expressions.append(expression(f"{CURVE_ID}_envelope_behavior {test} {CURVE_ID}_{constant}",
                                              icon, ATTR_IS_VISIBLE))
        return items, expressions

    def display(x, y, width, height, elements, editor=False):
        # Defaults as Bitwig writes them; the editor gets horizontal scroll/zoom (no ruler: no 0 / 1 above it) and
        # a dark display background of its own (FILLED, brightness DISPLAY), like the displays of Bitwig's LFOs.
        return obj(1804, "display_panel_item", {
            **base(x, y, width, height), "items#6221": v("ObjectList", owned(*elements)),
            "help_group_id#10681": v("String", ""),
            "border_style#6228": v("Byte", BORDER_FILLED if editor else 0),
            "corner_radius#10212": v("Byte", 1 if editor else 0),
            "gradient_top#10213": v("Bool", False), "gradient_bottom#10214": v("Bool", False),
            "title#6242": v("String", ""), "show_title#6243": v("Bool", False),
            "title_color#6522": v("Byte", 6), "brightness#6245": v("Byte", BRIGHTNESS_DISPLAY if editor else 0),
            "x_min#6504": v("Double", 0.0), "x_max#6505": v("Double", 1.0), "x_domain#6506": v("Byte", 0),
            "x_unit#6507": v("Byte", 1), "y_min#6508": v("Double", 0.0), "y_max#6509": v("Double", 1.0),
            "y_domain#6510": v("Byte", 0), "y_unit#6511": v("Byte", 1), "use_meter_mode#6737": v("Bool", False),
            "left_margin_visible#10289": v("Bool", True), "right_margin_visible#10290": v("Bool", True),
            "top_margin_visible#10291": v("Bool", True), "bottom_margin_visible#10292": v("Bool", True),
            "has_horizontal_ruler#14223": v("Bool", False), "can_scroll_and_zoom_x#13958": v("Bool", editor),
            # Zoom and scroll in the drawn curve, but not past its end.
            "can_scroll_beyond_content_x#13965": v("Bool", False),
            "can_scroll_and_zoom_y#13966": v("Bool", False), "can_scroll_beyond_content_y#13967": v("Bool", False),
        })

    def curve_view(interactive, component=None):
        return obj(4763, "curve_atom_display_element_panel_item", {
            "layout_settings#6226": v("NullObject"), "is_visible#6309": v("Bool", True),
            "is_enabled#6310": v("Bool", True), "tooltip_text#6867": v("String", ""),
            "help_id#10543": v("String", ""), "help_location#10546": v("Byte", 0),
            "component#7561": ref(component or curve_atom), "interactive#13889": v("Bool", interactive),
            "color#6518": v("Byte", 2), "can_use_tools#13897": v("Bool", interactive),
            "show_gradient#14010": v("Bool", True), "display_panel#13997": v("NullObject"),
            "popup_controls_panel#13994": v("NullObject"),
        })

    def playhead_view(observer, dot_color=WHITE, dot_size=DOT_SIZE):
        # The dot: x = curve position, y = curve value, in the display's own coordinates. Bitwig clamps it
        # into the display, so it always sits on the curve (at its end once the curve has finished).
        return obj(1816, "display_polyphonic_observer_panel_item", {
            "layout_settings#6226": v("NullObject"), "is_visible#6309": v("Bool", True),
            "is_enabled#6310": v("Bool", True), "tooltip_text#6867": v("String", ""),
            "help_id#10543": v("String", ""), "help_location#10546": v("Byte", 0),
            "is_interactive#6499": v("Bool", False), "limit_to_display_range#11117": v("Bool", False),
            "color#6518": color(dot_color), "press_action#10779": v("String", ""),
            "release_action#10888": v("String", ""),
            "label#6496": v("String", ""), "component#6513": ref(observer),
            "numeric_domain_x#6553": v("Byte", 0), "numeric_domain_y#6554": v("Byte", 0),
            "numeric_domain_z#6555": v("Byte", 0), "scope_mode#6715": v("Bool", False),
            "scope_is_vertical#11095": v("Bool", False), "draw_x_line#6895": v("Bool", False),
            "draw_y_line#6896": v("Bool", False), "dot_size#6897": v("Double", dot_size),
            "show_modulated_dot_size#12365": v("Bool", False), "time_axis_is_linear#12377": v("Bool", False),
            "time_axis_range_millis#12378": v("Int16", 3000),
        })

    # The Morph targets in the editor (research/PLAN-morph.md): one dot per target (up to 16), Bitwig's own display
    # points, each in its slot's colour (SLOT_COLORS), like its knob under the editor (no numbers), so a slot with
    # several targets has several dots of its colour:
    #   - bound to M<n>_AMT on both axes, drawn at offset + amount * gain (bitwig.jar aUl) with offset = where it
    #     is at amount 0 (M<n>T<j>_BX / BY) and gain = (EX - BX, EY - BY) (panel expressions drive both: aRI binds
    #     any item attribute to an expression on it). So it moves with the modulated amount (show_modulated_value):
    #     a point target's dot from the point to its target place (the mod draws it where the point sounds when a
    #     neighbour stops it), a segment target's dot halfway across its segment. Dragging it changes the amount
    #     (Bitwig's drag writes x then y to the same parameter: the vertical drag counts); in a modulator's mapping
    #     mode that is the modulation amount.
    #   - hidden in modulate mode (MP_EDIT): there the mod draws the slot's targets itself, and a press on a point
    #     reaches Bitwig's editor (the mod turns that drag into a target).
    #   The curve itself is drawn by Bitwig's widget; the mod draws it as it sounds (every slot at its modulated
    #   amount; in modulate mode the slot at 100 %), so the shape shows what plays.
    #   Offset, gain, interpolation parameter and label are stored at Bitwig's defaults (0, 1, 0, "") and
    #   changed only by panel expressions on parameters: in a zoomable display (the editor) a display point
    #   that gets any other stored value recomputes its place while it is still being built, before it has a
    #   display, and Bitwig crashes (bitwig.jar aTG.BBg: NullPointerException; live rev 18 with a stored gain,
    #   live rev 21 with a stored label: aUl.Gef(String) -> EVg). Expressions on parameters are applied once
    #   the point is shown (dwF.sCA defers observable bindings). tools/exprcheck guards both rules.
    def display_point(x_atom, y_atom, show_modulated, interactive, point_color):
        return obj(1806, "display_point_panel_item", {
            "layout_settings#6226": v("NullObject"), "is_visible#6309": v("Bool", True),
            "is_enabled#6310": v("Bool", True), "tooltip_text#6867": v("String", ""),
            "help_id#10543": v("String", ""), "help_location#10546": v("Byte", 0),
            "is_interactive#6499": v("Bool", interactive), "limit_to_display_range#11117": v("Bool", True),
            "color#6518": color(point_color), "press_action#10779": v("String", ""),
            "release_action#10888": v("String", ""),
            "label#6496": v("String", ""), "offset_x#6500": v("Double", 0.0),
            "offset_y#6501": v("Double", 0.0), "component_x#6512": ref(x_atom), "component_y#6513": ref(y_atom),
            "show_modulated_value#6730": v("Bool", show_modulated), "interpolation#6893": v("Byte", 0),
            "interpolation_parameter#6894": v("Double", 0.0), "gain_x#6991": v("Double", 1.0),
            "gain_y#6992": v("Double", 1.0), "point_style#13594": v("Byte", 0),
        })

    point_items, point_expressions = [], []
    for n, slot in enumerate(slots, 1):
        tint = SLOT_COLORS[n - 1]
        for j in range(1, TARGETS_PER_SLOT + 1):
            t = f"M{n}T{j}_"
            dot = display_point(slot["AMT"], slot["AMT"], True, True, tint)
            point_items.append(dot)
            # M<n>T<j>_PT is exactly 0 for an empty target. (No unary minus on a number: Bitwig's expression
            # compiler rejects `-0.5`.)
            point_expressions += [
                expression(f"({t}PT != 0.0) && !{MP_EDIT_ID}", dot, ATTR_IS_VISIBLE),
                expression(f"{t}BX + 0.0", dot, ATTR_OFFSET_X),      # not a bare name: that would make the
                expression(f"{t}BY + 0.0", dot, ATTR_OFFSET_Y),      # offset the drag target (aUl.BBg)
                expression(f"{t}EX - {t}BX", dot, ATTR_GAIN_X),
                expression(f"{t}EY - {t}BY", dot, ATTR_GAIN_Y),
            ]
    # The editor's playhead dot: hidden in modulate mode (the editor then shows the slot at 100 %, not what plays).
    editor_playhead = playhead_view(editor_dot)
    point_expressions.append(expression(f"!{MP_EDIT_ID}", editor_playhead, ATTR_IS_VISIBLE))

    def slider(atom, x, y, width, height):
        return obj(1685, "slider_panel_item", {
            **base(x, y, width, height), "data_model#6220": ref(atom),
            "is_horizontal#6244": v("Bool", False), "allow_jump#11134": v("Bool", True),
            "style#6263": v("Byte", SLIDER_DISPLAY), "color#7525": color(ORANGE),
            "show_value_popup#10599": v("Bool", True), "show_value_popup_above#12358": v("Bool", False),
        })

    def number(atom, x, y, width, tint=DEFAULT_COLOR, align=ALIGN_CENTER, height=3):
        return obj(1713, "number_field_panel_item", {
            **base(x, y, width, height), "data_model#6220": ref(atom),
            "attribute_id#11012": v("Int16", 712), "style#6540": v("Byte", NUMBER_IN_DISPLAY),
            "show_value_bar#6581": v("Bool", False), "color#7526": color(tint),
            "text_alignment#10029": v("Byte", align), "value_text#10034": v("String", ""),
            "multi#10142": v("Bool", False), "is_integer#10294": v("Bool", False),
        })

    def title(text, x, y, width, height=3):
        return obj(1683, "label_panel_item", {
            **base(x, y, width, height),
            "horizontal_alignment#6400": v("Byte", 1), "vertical_alignment#6401": v("Byte", 1),   # centered
            "text#6219": v("String", text),
            "color#6520": color(YELLOW), "font#7188": v("Byte", FONT_BOLD), "vertical#10780": v("Bool", False),
        })

    def caption(text, x, y, width, height=3, tint=DEFAULT_COLOR, align=0, visible=True):
        # Plain text (Bitwig's own Inspector captions: normal font, left), or a text a panel expression writes.
        return obj(1683, "label_panel_item", {
            **base(x, y, width, height), "is_visible#6309": v("Bool", visible),
            "horizontal_alignment#6400": v("Byte", align), "vertical_alignment#6401": v("Byte", 1),
            "text#6219": v("String", text),
            "color#6520": color(tint), "font#7188": v("Byte", FONT_NORMAL), "vertical#10780": v("Bool", False),
        })

    def section(x, y, width, height, corner=1):
        # A box behind items that belong together (see BORDER_FILLED); the items are the panel's own, on top.
        # A box the size of the panel (corner 0) is the panel's dark background, like Bitwig's own modulators
        # (Wavetable LFO: the whole panel in the dark grey of these boxes).
        return obj(1681, "grid_panel_item", {
            **base(x, y, width, height),
            "items#6221": v("ObjectList", owned()), "help_group_id#10681": v("String", ""),
            "border_style#6228": v("Byte", BORDER_FILLED), "corner_radius#10212": v("Byte", corner),
            "gradient_top#10213": v("Bool", False), "gradient_bottom#10214": v("Bool", False),
            "title#6242": v("String", ""), "show_title#6243": v("Bool", False),
            "title_color#6522": v("Byte", 6), "brightness#6245": v("Byte", BRIGHTNESS_DARK),
        })

    def grid(items):
        return obj(1681, "grid_panel_item", {
            "layout_settings#6226": v("NullObject"), "is_visible#6309": v("Bool", True),
            "is_enabled#6310": v("Bool", True), "tooltip_text#6867": v("String", ""),
            "help_id#10543": v("String", ""), "help_location#10546": v("Byte", 0),
            "items#6221": v("ObjectList", owned(*items)), "help_group_id#10681": v("String", ""),
            "border_style#6228": v("Byte", 0), "corner_radius#10212": v("Byte", 0),
            "gradient_top#10213": v("Bool", False), "gradient_bottom#10214": v("Bool", False),
            "title#6242": v("String", ""), "show_title#6243": v("Bool", False),
            "title_color#6522": v("Byte", 6), "brightness#6245": v("Byte", 0),
        })

    def panel(panel_name, width, height, items, expressions=()):
        return obj(1680, "panel", {
            "layout_settings#6226": v("NullObject"), "is_visible#6309": v("Bool", True),
            "is_enabled#6310": v("Bool", True), "tooltip_text#6867": v("String", ""),
            "help_id#10543": v("String", ""), "help_location#10546": v("Byte", 0),
            "name#6211": v("String", panel_name), "root_item#6212": v("Object", grid(items)),
            "width#6232": v("Byte", width), "height#6233": v("Byte", height),
            "width_is_resizeable#10404": v("Bool", False), "height_is_resizeable#10405": v("Bool", False),
            "expressions#6277": v("ObjectList", owned(*expressions)),
        })

    main = panel("Main", 17, 17, [
        display(0, 0, 17, 12, [curve_view(False), playhead_view(slot_dot)]),
        obj(1717, "mapping_source_panel_item", {
            **base(6, 12, 5, 4), "data_model#6220": ref(source), "attribute_id#11012": v("Byte", 255),
            "title#6241": v("String", ""), "filename#6258": v("String", ""),
        }),
    ])

    # Overview (research/PLAN-ui.md, agreed 2026-12-13), laid out like Segments: folder + yellow title on top,
    # then the one selector (note source and Trigger), curve with the Amount bar, mode icon row with +/-, the Rate
    # row (Timebase popup left of the Rate knob, Rate Steps popup right of it, the Rate text under the knob),
    # then the mod knobs M1..M4 with their selectors. DEVICE_HEIGHT units tall, like Bitwig's devices. Colours
    # like Bitwig's own modulators (Wavetable LFO): the whole panel dark (a box the panel's size behind it all),
    # the editor a dark display, boxed popups (Timebase, Rate Steps; the M selectors plain, see below), orange
    # values, the title yellow.
    # Mode icons sit where Segments has them: 6-column cells centered at 6, 12, 18 and 24.
    background = section(0, 0, 35, DEVICE_HEIGHT, corner=0)
    modes, _ = mode_row(3, 25, 6)                       # its icon expressions: below, with the Trigger
    # Mod knobs (no box of their own: the whole panel is dark): the slots' amounts M1..M4 (map a modulator here
    # or to the dot of the same colour; no captions, like Bitwig's own knob rows), greyed while a slot is Off.
    # Under each knob, in its colour, the slot's selector (M<n>_FX): Off, Morph, Fold, Invert, Steps, Delay,
    # Early, Late, Reverse (research/PLAN-curve-effects.md), Phase, Smooth (research/PLAN-ui.md). Morph
    # (research/PLAN-morph.md): the mod puts the slot in modulate mode, where drags of points and segments make its
    # targets (Esc leaves). No MOD button and no right-click menus: the selectors are the one way in. A
    # small knob is drawn at its theme size whatever its cell, wider than 6 units: 8 units per knob. The
    # selectors stay PLAIN (live 2026-12-13: Bitwig's boxed popup style pads the text, so 8 units no longer
    # read, and ignores the slot colour; plain shows "Reverse" whole and in the slot's colour).
    mod_strip, mod_strip_expressions = [], []
    for n, slot in enumerate(slots, 1):
        amount_knob = knob(slot["AMT"], 2 + 8 * (n - 1), 42, 8, 6, value_popup=True,
                           tint=SLOT_COLORS[n - 1])
        mode = popup(effects[n - 1], 2 + 8 * (n - 1), 48, 8,
                     f"M{n}: Off, Morph (drag points and segments to where the knob takes them, up to 4; "
                     f"Esc when done), a curve effect, Phase (where the curve starts) or Smooth (the "
                     f"output's smoothing, 12 o'clock 10 ms)",
                     height=4, tint=SLOT_COLORS[n - 1])
        mod_strip += [amount_knob, mode]
        mod_strip_expressions.append(expression(f"M{n}_FX != 0", amount_knob, ATTR_IS_ENABLED))
    # What the Trigger leaves out is hidden, not greyed (research/PLAN-ui.md): Scan has no clock (the Scan knob
    # and its value in Rate's place; no Timebase, no Rate Steps, no play modes); the LFO loops (only
    # Loop and Ping Pong, in their places; a click where One-shot / Hold were is set back to Loop by the mod);
    # Trigger plays One-shot only (no play modes; the mod sets One-shot).
    notes_only, timing = f"{TRIGGER_ID}=={TRIGGER_NOTES}", ratesteps.TIMING_ENABLED
    scan_only = f"{TRIGGER_ID}=={TRIGGER_SCAN}"
    fire_only, not_fire = f"{TRIGGER_ID}=={TRIGGER_FIRE}", f"{TRIGGER_ID}!={TRIGGER_FIRE}"
    # LFO: 1, or a saved 2 (Transport, before the Transport Sync button)
    lfo_only = f"({TRIGGER_ID}=={TRIGGER_LFO}||{TRIGGER_ID}=={TRIGGER_LFO_TRANSPORT})"
    # A button right of the selector (Fire in Trigger, Transport Sync in LFO): the selector is shorter then.
    has_button = f"({fire_only}||{lfo_only})"
    # Trigger (the Fire button) plays One-shot only (user, 2026-12-13): no play modes shown, like Scan.
    modes_shown = f"({timing}&&{not_fire})"
    # The text under the Rate knob: its value (Rate Steps Off), or in the same place, one shown at a time, the
    # length the knob steps to (Grid: "1/4T"; Step: "1.5 bars", "0.5 s"); in Scan, the Scan value.
    rate_number = number(rate, 13, 38, 9, tint=ORANGE)
    # Grid: one label; Step: one per timebase (each reads its own timebase's settings).
    rate_texts = [rate_number]
    rate_text_expressions = [expression(f"({ratesteps.NUMBER_VISIBLE})&&{timing}", rate_number, ATTR_IS_VISIBLE)]
    for visible, text in ratesteps.musical_texts() + ratesteps.step_texts():
        label_item = caption("", 13, 38, 9, tint=ORANGE, align=1, visible=False)
        rate_texts.append(label_item)
        rate_text_expressions += [expression(f"({visible})&&{timing}", label_item, ATTR_IS_VISIBLE),
                                  expression(text, label_item, ATTR_TEXT)]
    rate_knob = knob(rate, 13, 29, 9, 9, KNOB_NORMAL)
    scan_knob = knob(phase, 13, 29, 9, 9, KNOB_NORMAL)
    scan_number = number(phase, 13, 38, 9, tint=ORANGE)
    for item in (scan_knob, scan_number):
        item["fields"]["is_visible#6309"] = v("Bool", False)          # the default Trigger is Note
    timebase_popup = popup(timebase, 2, 31, 8, "Timebase: the unit of Rate (sec, Hz, or Sync: follows the song "
                           "tempo, Rate 1.00 = 1 bar)", height=4, style=POPUP_BUTTON)
    rate_steps_popup = popup(rate_steps, 25, 31, 8, "Rate Steps: Off = smooth Rate; Grid = note lengths "
                             "from Longest (left) to Shortest (right), set in the Inspector; Step = even steps",
                             height=4, style=POPUP_BUTTON)
    free_steps_popup = popup(rate_steps_free, 25, 31, 8, "Rate Steps: Off = smooth Rate; Step = even steps in "
                             "the timebase's unit, set in the Inspector", height=4, style=POPUP_BUTTON)
    free_steps_popup["fields"]["is_visible#6309"] = v("Bool", False)    # the default timebase is Sync
    trigger_expressions = [expression(timing, rate_knob, ATTR_IS_VISIBLE),
                           expression(scan_only, scan_knob, ATTR_IS_VISIBLE),
                           expression(scan_only, scan_number, ATTR_IS_VISIBLE),
                           expression(timing, timebase_popup, ATTR_IS_VISIBLE),
                           expression(f"{ratesteps.TEMPO_SHOWN}&&{timing}", rate_steps_popup, ATTR_IS_VISIBLE),
                           expression(f"{ratesteps.FREE_SHOWN}&&{timing}", free_steps_popup, ATTR_IS_VISIBLE)]
    mode_buttons, *mode_images = modes
    trigger_expressions.append(expression(modes_shown, mode_buttons, ATTR_IS_VISIBLE))
    # The icons' own expressions (lit or unlit) get the Trigger's condition added (one is_visible each).
    mode_expressions = []
    for index, icon in enumerate(mode_images):          # lit and unlit icon per mode, in MODE_ICONS order
        constant = MODE_ICONS[index // 2][0]
        test = "==" if index % 2 == 0 else "!="
        shown = notes_only if index // 2 < 2 else modes_shown
        mode_expressions.append(expression(f"{CURVE_ID}_envelope_behavior {test} {CURVE_ID}_{constant} && {shown}",
                                           icon, ATTR_IS_VISIBLE))
    def note_chooser(width, visible):
        # The one selector on top (research/PLAN-timing.md section 2): Bitwig's own default element for a
        # routing component (REK.a_), a popup chooser with default style and color, bound to the component. The
        # Shape mod makes its menu "Note >" (Bitwig's list: Device Notes, note inputs, tracks), LFO,
        # Trigger, Scan, and its label the Trigger (Note: the source; "Device" for Device Notes).
        # Two of them, one shown: full width, or shorter with LFO and Trigger, their button at its right end.
        return obj(1714, "popup_chooser_panel_item", {
            **base(1, 4, width, 4, "Trigger: Note (Device Notes or a track's notes), LFO (runs on its own; "
                                   "the play button beside it locks it to the song position), Trigger (the "
                                   "button starts the curve; "
                                   "map a modulator onto it) or Scan (the knob is the place on the curve)"),
            "is_visible#6309": v("Bool", visible),
            "data_model#6220": ref(sidechain), "attribute_id#11012": v("Byte", 255),
            "label_style#6262": v("Byte", LABEL_TEXT), "style#6266": v("Byte", POPUP_BUTTON),
            "color#7528": color(DEFAULT_COLOR),
        })

    chooser_full, chooser_short = note_chooser(33, True), note_chooser(28, False)    # the default Trigger: Note
    # LFO: Transport Sync, the same boxed button in the same place as Fire (lit = follows the song position).
    # The box is empty (no icon, no title): our own smaller play triangle is drawn over it, lit or unlit.
    sync_button = toggle(sync, 30, 4, 4, "Transport Sync: off, the LFO runs on its own; on, it follows the song "
                                         "position (press play: on the project's bars)", style=BUTTON_BOX, height=4)
    sync_button["fields"]["is_visible#6309"] = v("Bool", False)
    sync_icon_lit = image(sync_icon_svg(SYNC_ICON_LIT), 30, 4, 4, 4, BLACK, visible=False)
    sync_icon_unlit = image(sync_icon_svg(SYNC_ICON_UNLIT), 30, 4, 4, 4, LIGHT_GREY, visible=False)
    # Trigger: Fire, Bitwig's boxed button with its own trigger icon (Grid's Trigger module's up arrow), in line
    # with the Amount bar and Bipolar below it.
    fire_button = toggle(fire, 30, 4, 4, "Fire: starts the curve (map a modulator onto it: it fires when the "
                                         "modulation rises past 50 %)", icon=ICON_FIRE, style=BUTTON_BOX, height=4)
    fire_button["fields"]["is_visible#6309"] = v("Bool", False)
    trigger_expressions += [expression(f"!{has_button}", chooser_full, ATTR_IS_VISIBLE),
                            expression(has_button, chooser_short, ATTR_IS_VISIBLE),
                            expression(fire_only, fire_button, ATTR_IS_VISIBLE),
                            expression(lfo_only, sync_button, ATTR_IS_VISIBLE),
                            expression(f"{lfo_only}&&{SYNC_ID}", sync_icon_lit, ATTR_IS_VISIBLE),
                            expression(f"{lfo_only}&&!{SYNC_ID}", sync_icon_unlit, ATTR_IS_VISIBLE)]
    detail = panel("Detail", 35, DEVICE_HEIGHT, [
        background,
        obj(4767, "curve_atom_browse_button_panel_item", {
            **base(1, 0, 4, 3, "Browse curves"), "data_model#6220": ref(curve_atom),
        }),
        title(name, 5, 0, 25),
        chooser_full,  # the one selector: note source and Trigger
        chooser_short,
        fire_button,
        sync_button,
        sync_icon_lit,
        sync_icon_unlit,
        display(1, 9, 29, 15, [curve_view(True), editor_playhead, *point_items], editor=True),
        slider(amount, 31, 9, 3, 15),

        *modes,
        toggle(bipolar, 30, 25, 4, "Bipolar", icon=ICON_BIPOLAR),

        # Timebase left of Rate, Rate Steps right of it (one of two popups: Sync's, sec / Hz's); Scan in Rate's
        # place.
        timebase_popup,
        rate_knob,
        scan_knob,
        rate_steps_popup,
        free_steps_popup,
        *rate_texts,
        scan_number,
        *mod_strip,
    ], mode_expressions + point_expressions + mod_strip_expressions + rate_text_expressions + trigger_expressions)

    # Inspector (generic_module inspector_panel#9820, shown in Bitwig's Inspector for the selected module):
    # a panel in the panels list, referenced like a Bitwig-saved device does it. 6-unit rows, as there. Dark
    # like the overview (a box the panel's size behind it).
    # CHECKBOX style: Bitwig builds its own checkbox widget (bitwig.jar aWQ: dot + the title as text beside it).
    # Rows: Single Trigger. Per-voice is Bitwig's own line above this panel, the one polyphony switch (no own
    # Polyphonic since 2026-12-20).
    # Rate Steps: the Timebase and Rate Steps popups are on the overview (2026-12-13); here a caption names the
    # mode and timebase ("Rate Steps: Grid (Sync)"), then the settings. Grid and Step settings take the same
    # rows, one set shown at a time (Off shows Grid's, greyed). Grid's settings grey out unless the timebase is
    # Sync, and all grey out in Scan.
    def number_setting(atom, x, y, width, tooltip):
        item = number(atom, x, y, width)
        item["fields"]["style#6540"] = v("Byte", NUMBER_NORMAL)
        item["fields"]["tooltip_text#6867"] = v("String", tooltip)
        return item

    row0 = 12                                   # the first settings row, under the caption
    musical_items = [toggle(atom, 1, row0 + 6 * row, 36, f"Grid: {atom['fields']['name#374']['value']} lengths",
                            title=atom["fields"]["name#374"]["value"], tint=DEFAULT_COLOR,
                            style=BUTTON_CHECKBOX, height=6)
                     for row, atom in enumerate(families[name] for name in ratesteps.INSPECTOR_ORDER)]
    # Range in the knob's order: Longest (fully left) to Shortest (fully right)
    range_y = row0 + 6 * len(ratesteps.INSPECTOR_ORDER) + 1
    musical_items += [caption("Range", 1, range_y, 8, 4),
                      popup(longest, 9, range_y, 12, "Grid: the longest length (Rate fully left)", height=4,
                            style=POPUP_BUTTON),
                      caption("to", 21, range_y, 4, 4, align=1),
                      popup(shortest, 25, range_y, 12, "Grid: the shortest length (Rate fully right)", height=4,
                            style=POPUP_BUTTON)]
    step_unit = caption("", 22, row0, 15, 4)
    step_items = [caption("Step", 1, row0, 8, 4), step_unit, caption("Range", 1, row0 + 5, 8, 4),
                  caption("to", 21, row0 + 5, 4, 4, align=1)]
    # The number fields: the current timebase's own Step / Min / Max (one set shown at a time). Range in the
    # knob's order: lengths Max to Min (Max fully left), Hz Min to Max.
    step_fields = []
    for tb, (size, low, high) in enumerate(step_settings):
        unit, lowest, highest = ratesteps.STEP_SETTINGS[tb][:3]
        limits = f"{lowest:g} .. {highest:g} {unit}"
        if ratesteps.max_first(tb):
            left = number_setting(high, 9, row0 + 5, 12, f"Step: the longest, Rate fully left ({limits})")
            right = number_setting(low, 25, row0 + 5, 12, f"Step: the shortest, Rate fully right ({limits})")
        else:
            left = number_setting(low, 9, row0 + 5, 12, f"Step: the lowest, Rate fully left ({limits})")
            right = number_setting(high, 25, row0 + 5, 12, f"Step: the highest, Rate fully right ({limits})")
        step_fields.append((tb, [number_setting(size, 9, row0, 12, f"Step: the step ({limits})"), left, right]))
    for item in step_items + [f for _, fields in step_fields for f in fields]:
        item["fields"]["is_visible#6309"] = v("Bool", False)
    inspector_expressions = [expression(ratesteps.STEP_UNIT_TEXT, step_unit, ATTR_TEXT)]
    for tb, fields in step_fields:
        inspector_expressions += [expression(f"{ratesteps.step_on(tb)}&&TIMEBASE=={tb}", item, ATTR_IS_VISIBLE)
                                  for item in fields]
    for item in musical_items:
        inspector_expressions += [expression(ratesteps.MUSICAL_SETTINGS_VISIBLE, item, ATTR_IS_VISIBLE),
                                  expression(ratesteps.MUSICAL_SETTINGS_ENABLED, item, ATTR_IS_ENABLED)]
    for item in step_items:
        inspector_expressions += [expression(ratesteps.STEP_SETTINGS_VISIBLE, item, ATTR_IS_VISIBLE),
                                  expression(ratesteps.STEP_SETTINGS_ENABLED, item, ATTR_IS_ENABLED)]
    for _, fields in step_fields:
        inspector_expressions += [expression(timing, item, ATTR_IS_ENABLED) for item in fields]
    # Single Trigger: Note only, and greyed while Per-voice is on (like stock Segments: every note has a voice of
    # its own then, so it does nothing; the engine ignores it per voice). PER_VOICE is the modulator's own panel
    # variable (bitwig.jar Mmq.beI(boolean, BiConsumer): QFr.qaW, the Per-voice switch).
    note_rows = [toggle(single, 1, 1, 36, "Single Trigger", title="Single Trigger", tint=DEFAULT_COLOR,
                        style=BUTTON_CHECKBOX, height=6)]
    inspector_expressions += [expression(f"{notes_only}&&!PER_VOICE", item, ATTR_IS_ENABLED) for item in note_rows]
    rate_steps_caption = caption("Rate Steps: Grid (Sync)", 1, 7, 36, 4)
    inspector_expressions.append(expression(ratesteps.rate_steps_caption(), rate_steps_caption, ATTR_TEXT))
    inspector_height = range_y + 5
    inspector = panel("Inspector", 38, inspector_height, [
        section(0, 0, 38, inspector_height, corner=0),
        *note_rows,
        rate_steps_caption,
        *musical_items, *step_items, *(f for _, fields in step_fields for f in fields),
    ], inspector_expressions)

    description = ("Curve envelope with a note-sidechain trigger (choose a source at the top and its "
                   "notes trigger the curve), free or song-synced LFO modes, a Fire button and Scan.")
    children = [label, transport, sidechain, rate, timebase, single, bipolar, amount,
                trigger_param, fire, fire_tap, sync, ext_notes, pv_restore, phase, *rate_step_params, *mod_params, *loop_params, stepsel, shared_clock, trigger,
                curve_atom, position, lookup, mirror, picker, *morphs, fxheight, smoother, slot_dot, editor_dot,
                source]
    body = obj(1735, "modulator_contents", {
        "settings#6194": v("NullObject"),
        "child_components#173": v("ObjectList", owned(*children)),
        "panels#6213": v("ObjectList", owned(main, detail, inspector)),
        "proxy_in_ports#177": v("ObjectList", [
            ref(p, list_entry=True) if p is note_proxy or p is note_proxy_b else {"Object": p} for p in proxies]),
        "proxy_out_ports#178": v("ObjectList", []),
        "fft_order#6566": v("Byte", 0), "analysis_fft_order#11047": v("Byte", 11),
        "analysis_fft_fall_speed#11110": v("Byte", 1),
        "context_menu_panel#6834": v("NullObject"), "inspector_panel#9820": ref(inspector),
        "device_revision#13647": v("Byte", project["revision"]), "device_UUID#6369": v("Uuid", device_uuid),
        "device_name#6370": v("String", name), "description#6371": v("String", description),
        "creator#6372": v("String", identity["creator"]), "comment#6373": v("String", ""),
        "keywords#6374": v("String", "shape envelope sidechain msegs curve"),
        "category#6375": v("String", identity["category"]),
        "has_been_modified#6376": v("Bool", True), "detail_panel#6695": ref(detail),
        # Per-voice (Bitwig's own line at the top of the Inspector): switchable in a polyphonic device, on by
        # default there like Segments.
        "accent_color#9796": v("Byte", ORANGE), "can_be_polyphonic#6707": v("Bool", True),
        "should_be_polyphonic_by_default#6724": v("Bool", True),
        "should_enable_perform_mode_by_default#6725": v("Bool", False),
    })
    ids = {id(item): index for index, item in enumerate(iter_owned_objects(body), 1)}
    for wrapper, key, target in bindings:
        wrapper[key] = ids[id(target)]
    check_read_order(body)

    revision = hashlib.sha1(f"{device_uuid}/{project['revision']}".encode()).hexdigest()
    meta_fields = {
        "application_version_name": v("String", project["target"]["bitwigVersion"]), "branch": v("String", ""),
        "comment": v("String", ""), "creator": v("String", identity["creator"]),
        "device_category": v("String", identity["category"]), "device_creator": v("String", identity["creator"]),
        "device_description": v("String", description),
        "device_id": v("String", f"modulator:{device_uuid}"), "device_name": v("String", name),
        "device_uuid": v("Uuid", device_uuid), "is_polyphonic": v("Bool", True),
        "revision_id": v("String", revision), "revision_no": v("Int32", project["revision"]),
        "tags": v("String", "shape envelope sidechain msegs curve"),
        "type": v("String", "application/bitwig-modulator"),
    }
    return {
        "header": {"format_version": 3, "serialization_format": 2, "document_version": 200,
                   "object_offset": 0, "resources_offset": 0, "flags": 0},
        "metadata": {**obj(4, "meta", meta_fields), "wide_names": [False] * len(meta_fields)},
        "body": body, "meta_nonce": "0" * 32, "body_nonce": "0" * 32,
    }


def main() -> int:
    cli = argparse.ArgumentParser(description=__doc__)
    cli.add_argument("--out", type=Path)
    cli.add_argument("--project-file", type=Path, default=HERE / "bitwig-project.json")
    args = cli.parse_args()
    project = project_contracts.load(args.project_file.resolve())
    inputs, profile = compiler_profiles.validate_inputs(INPUTS)
    compiler_profiles.require_target(profile, project["target"])
    codec, _ = compiler_profiles.document_parser(inputs, profile)
    output = (args.out or HERE / project["output"]["path"]).resolve()
    output.parent.mkdir(parents=True, exist_ok=True)
    with TemporaryDirectory(prefix="shape-", dir=output.parent) as temporary:
        staging = Path(temporary)
        compiled = {}
        for stem in ("shape_trigger", "shape_pos", "shape_pick", "shape_morph", "shape_fxheight",
                     "shape_lag", "shape_stepsel"):
            target = staging / f"{stem}.nitrobin"
            compiler_profiles.compile_source(HERE / f"{stem}.nitro", target, INPUTS)
            binary = target.read_bytes()
            compiled[stem] = (binary, compiler_profiles.unpack_ast(binary, profile))
        source = staging / "document.json"
        source.write_text(json.dumps(document(project, *compiled["shape_trigger"], *compiled["shape_pos"],
                                              *compiled["shape_pick"], *compiled["shape_morph"], *compiled["shape_fxheight"],
                                              *compiled["shape_lag"],
                                              *compiled["shape_stepsel"])),
                          encoding="utf-8")
        candidate = staging / output.name
        run([str(codec), "from-json", str(source), str(candidate)])
        candidate.replace(output)
    print(f"{hashlib.sha256(output.read_bytes()).hexdigest()}  {output}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
