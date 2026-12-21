"""Rate Steps (research/PLAN-timing.md section 5): the reference model and the panel expressions for the text
under the Rate knob.

The trigger engine (shape_trigger.nitro: knob_position, musical_beats, stepped) computes the same lengths as
`musical_beats` / `stepped` here; tests/test_trigger.py checks the engine against this model and
tests/test_ratesteps.py checks the panel expressions (evaluated by Bitwig's own expression compiler) against it.

Knob position t (0..1, 12 o'clock = 0.5): Rate is a log10 parameter over 0.01 .. 100, so t = (RATE + 2) / 4 with
RATE the stored (log10) value, and the engine gets the plain value 10^RATE. Knob right = faster in every mode:
Off, Rate is a speed (2.00 = half the timebase's length; Sync's is 1 bar; Hz: the frequency itself).

Names (2026-12-13, research/PLAN-ui.md): the timebase "Tempo" is shown as "Sync", and the Rate Steps mode that
was shown as "Sync" (the note-length ladder) is "Grid". Labels only: the code says TEMPO and musical, and saved
values are unchanged. Below, "Tempo" is the timebase and "Sync" / "musical" the ladder (shown "Grid").

Timebases: sec, Hz and Tempo (follows the song tempo; one entry instead of bar .. 1/16, since Sync covers the
note lengths). min, ms and kHz went 2026-12-11 (user): Step's settings reach 10 ms .. 10 minutes in sec and up
to 50 kHz in Hz.

Rate Steps mode "Sync" (1) was called "Musical" until 2026-12-11; the code still says musical.

Two Rate Steps popups, one shown (2026-12-11, user: no Sync on sec / Hz): Tempo's RS_MODE (Off / Sync / Step,
default Sync: a new device starts in it) and sec / Hz's RS_FREE (Off / Step, default Step). Each keeps its own
choice when the timebase changes.

Sync (Tempo only): lengths in beats. Each note family has one length per octave [2^o, 2^(o+1))
beats: straight x1, septuplet x8/7, triplet x4/3, dotted x3/2, quintuplet x8/5. So the switched-on lengths,
sorted, form a ladder with index i = F x o + r (F = number of families on, r = the family's rank among them,
smallest first). The knob spreads evenly over the whole ladder: fully left Longest, fully right Shortest
(k = floor(t x (highest - lowest) + 0.5) steps down from Longest). No family on: Straight.

Step: Min + k x Step (k a whole number), never above Max, k = round(t' x (Max - Min) / Step) with t' = 1 - t for
lengths (Max fully left, Min fully right) and t' = t for frequencies (Hz). Every timebase has its own
Step / Min / Max (STEP_SETTINGS: a range that makes sense for its unit, and its own defaults);
shape_stepsel.nitro hands the engine the current timebase's three.

Bitwig's panel expression language has no functions and no casts. Two tricks make clean text possible:
- (x + 6755399441055744.0) - 6755399441055744.0 rounds x to a whole number (1.5 x 2^52: double precision),
- a whole number (as a Double) becomes an Integer, printed without ".0", by adding up its binary digits.
The language has no unary minus either, so no negative constants: write (0-TIMEBASE-3), not (-3-TIMEBASE).
"""
import math

# Families: (expression variable, multiplier in [1, 2), suffix of the name, base note one octave up)
FAMILIES = {
    "straight": ("RS_STR", 1.0, "", False),
    "septuplet": ("RS_SEP", 8.0 / 7.0, "S", True),
    "triplet": ("RS_TRI", 4.0 / 3.0, "T", True),
    "dotted": ("RS_DOT", 1.5, "D", False),
    "quintuplet": ("RS_QUI", 1.6, "Q", True),
}
ASCENDING = ["straight", "septuplet", "triplet", "dotted", "quintuplet"]
SHORTEST = ["1/64", "1/32", "1/16", "1/8", "1/4"]                  # octaves -4 .. 0
LONGEST = ["1 bar", "2 bars", "4 bars", "8 bars", "16 bars"]        # octaves 2 .. 6
SHORTEST_DEFAULT, LONGEST_DEFAULT = 0, 2                           # 1/64 .. 4 bars (Longest 4 bars, 2026-12-13)
MODES = ["Off", "Grid", "Step"]                                    # Tempo's Rate Steps (RS_MODE)
FREE_MODES = ["Off", "Step"]                                       # sec / Hz's Rate Steps (RS_FREE)
FREE_DEFAULT = 1                                                   # Step
TIMEBASES = ["sec", "Hz", "Sync"]                                  # "Sync": the Tempo timebase
TEMPO = 2                                                          # Rate 1.00 = 1 bar; Sync's timebase
OFF, MUSICAL, STEP = 0, 1, 2                                       # MODES (MUSICAL: shown as "Grid")
MODE_DEFAULT = MUSICAL                                             # a new device: Sync on Tempo (2026-12-11)
FREQUENCY_TIMEBASES = (1,)                                         # Hz: the value is a frequency
ROUND = "6755399441055744.0"
STEP_BIAS = 0.001          # Step: k = floor(X + 0.5 + STEP_BIAS), so a knob end exactly between two steps rounds up

# Step settings per timebase: (unit beside Step, lowest, highest, Step, Min, Max defaults). Highest: 10 minutes,
# 50 kHz (Bitwig's own limit), 64 bars; lowest 10 ms.
STEP_SETTINGS = [
    ("s", 0.01, 600.0, 0.5, 0.5, 4.0),
    ("Hz", 0.01, 50000.0, 0.5, 0.5, 8.0),
    ("bars", 0.01, 64.0, 0.5, 0.5, 4.0),
]
STEP_TEXT_UNITS = [" s", " Hz"]                                    # after the number, timebases below Tempo


def step_ids(timebase):
    """Preset identifiers of a timebase's Step, Min, Max."""
    return f"RS_STEP{timebase}", f"RS_MIN{timebase}", f"RS_MAX{timebase}"


def integer_bits(timebase):
    """Binary digits enough for every whole number up to the timebase's highest value."""
    return int(STEP_SETTINGS[timebase][2]).bit_length()


# ---------------------------------------------------------------- model


def knob(rate_log10):
    return min(1.0, max(0.0, (rate_log10 + 2.0) / 4.0))


def off_value(plain_rate, timebase):
    """Rate Steps Off: the length in timebase units (Hz: the frequency), from the plain Rate (a speed)."""
    return plain_rate if timebase in FREQUENCY_TIMEBASES else 1.0 / max(0.0001, plain_rate)


def musical_entry(t, families, shortest, longest):
    """(octave, family) at knob position t: Longest fully left, Shortest fully right."""
    on = [f for f in ASCENDING if families.get(f)] or ["straight"]
    count = len(on)
    lowest = count * (shortest - 4)
    highest = count * (longest + 2) + (1 if on[0] == "straight" else 0) - 1
    index = highest - math.floor(t * (highest - lowest) + 0.5)
    octave, rank = divmod(index, count)
    return octave, on[rank]


def entry_beats(octave, family):
    return 2.0 ** octave * FAMILIES[family][1]


def musical_beats(t, families, shortest, longest):
    return entry_beats(*musical_entry(t, families, shortest, longest))


def note_name(exponent):
    """2^exponent beats: 1/64 .. 1/2, 1 bar, 2 bars .. 32 bars."""
    if exponent <= 1:
        return f"1/{2 ** (2 - exponent)}"
    bars = 2 ** (exponent - 2)
    return "1 bar" if bars == 1 else f"{bars} bars"


def entry_name(octave, family):
    _, _, suffix, up = FAMILIES[family]
    base = note_name(octave + 1 if up else octave)
    return base + (" " + suffix if suffix and "bar" in base else suffix)


def musical_name(t, families, shortest, longest):
    return entry_name(*musical_entry(t, families, shortest, longest))


def stepped(t, size, low, high):
    if size <= 0.0 or high <= low:
        return low
    k = math.floor(t * (high - low) / size + 0.5 + STEP_BIAS)
    return min(high, low + k * size)


def max_first(timebase):
    """Lengths: Max sits at the knob's left end, so the Inspector shows Range Max to Min (frequencies: Min to
    Max), like Sync's Longest to Shortest."""
    return timebase not in FREQUENCY_TIMEBASES


def step_along(t, timebase):
    """Where on Min .. Max the knob is: lengths count down (knob right = shorter), frequencies up."""
    return t if timebase in FREQUENCY_TIMEBASES else 1.0 - t


def step_value(t, timebase, size, low, high):
    return stepped(step_along(t, timebase), size, low, high)


def number_text(value, bits):
    """As the panel expression prints it: hundredths, whole numbers without '.0'."""
    hundredths = round(value * 100.0)
    if hundredths % 100 == 0 and abs(hundredths // 100) < 2 ** bits:
        return str(hundredths // 100)
    return repr(hundredths / 100.0)


def step_text(t, timebase, size, low, high):
    value = step_value(t, timebase, size, low, high)
    text = number_text(value, integer_bits(timebase))
    if timebase < TEMPO:
        return text + STEP_TEXT_UNITS[timebase]
    return text + (" bars" if round(value * 100.0) > 100 else " bar")


# ---------------------------------------------------------------- panel expressions


def _round(source):
    return f"(({source}+{ROUND})-{ROUND})"


def _flag(variable):
    return f"({variable}?1:0)"


def _offset_up(variable, constant):
    """(variable - constant) without negative constants."""
    return f"({variable}-{constant})" if constant >= 0 else f"({variable}+{-constant})"


# No family on counts as Straight (as in the engine).
STRAIGHT_ON = "(RS_STR||!RS_SEP&&!RS_TRI&&!RS_DOT&&!RS_QUI)"


def _family_on(family):
    return STRAIGHT_ON if family == "straight" else FAMILIES[family][0]


def musical_expression():
    """A chain over every length the ladder can hold, longest first. The engine steps k = floor(D + 0.5) down
    from Longest (D = t x (highest - lowest)), so an entry at ladder index i is reached while
    i >= highest - k, which is D < highest - i + 0.5: the first entry on with that bound holding is the one.
    highest - i = F x (RS_LONG + 2 - octave) - 1 + straight - rank. Lengths above Longest never pass (the bound
    is below 0.5), and the shortest entry on always passes (D <= highest - lowest)."""
    flags = {family: _flag(_family_on(family)) for family in ASCENDING}
    count = "(" + "+".join(flags[family] for family in ASCENDING) + ")"
    span = f"({count}*(RS_LONG+6-RS_SHORT)-1+{flags['straight']})"            # highest - lowest
    d = f"(2.0+RATE)/4.0*{span}"
    chain = []
    for octave in range(6, -5, -1):
        for family in reversed(ASCENDING):
            if family != "straight" and octave > 5:          # above Longest (16 bars) for every setting
                continue
            octaves = f"{count}*{_offset_up('RS_LONG', octave - 2)}"
            if family == "straight":
                bound = f"{octaves}+0.5"
            else:
                before = [flags[f] for f in ASCENDING[1:ASCENDING.index(family)]]
                bound = octaves + "".join("-" + flag for flag in before) + "-0.5"
            chain.append(f'{_family_on(family)}&&{d}<{bound}?"{entry_name(octave, family)}"')
    return ":".join(chain) + ':""'


def step_on(timebase):
    """Step is on for this timebase (each timebase group has its own Rate Steps popup)."""
    return "RS_MODE==2" if timebase == TEMPO else "RS_FREE==1"


MUSICAL_VISIBLE = f"RS_MODE==1&&TIMEBASE=={TEMPO}"
TEMPO_SHOWN, FREE_SHOWN = f"TIMEBASE=={TEMPO}", f"TIMEBASE!={TEMPO}"          # which Rate Steps popup
STEP_VISIBLE = f"(({TEMPO_SHOWN}&&RS_MODE==2)||({FREE_SHOWN}&&RS_FREE==1))"
NUMBER_VISIBLE = f"!({MUSICAL_VISIBLE})&&!({STEP_VISIBLE})"


def musical_texts():
    """(is_visible, text): one label."""
    return [(MUSICAL_VISIBLE, musical_expression())]


def step_expression(timebase):
    """Min + k x Step in hundredths, whole numbers as an Integer (no '.0'), then the timebase's unit."""
    size, low, high = step_ids(timebase)
    bits = integer_bits(timebase)
    # knob right = shorter lengths, higher frequencies
    along = "(RATE+2.0)/4.0" if timebase in FREQUENCY_TIMEBASES else "(2.0-RATE)/4.0"
    k = _round(f"{along}*({high}-{low})/{size}+{STEP_BIAS}")
    value = f"({low}+{k}*{size})"
    clamped = f"({high}<={low}?{low}:{value}>{high}?{high}:{value})"
    hundredths = _round(f"{clamped}*100.0")
    whole = f"({hundredths}/100.0)"
    floors = [_round(f"{whole}/{2 ** i}.0-0.4999") for i in range(bits + 1)]
    integer = "+".join(f"({floors[i]}-2.0*{floors[i + 1]}>0.5?{2 ** i}:0)" for i in range(bits))
    is_whole = f"{_round(whole)}=={whole}"
    number = f'({is_whole}?""+({integer}):""+{whole})'
    if timebase < TEMPO:
        unit = f'"{STEP_TEXT_UNITS[timebase]}"'
    else:
        unit = f'({hundredths}>100.0?" bars":" bar")'
    return f"{number}+{unit}"


def step_texts():
    """(is_visible, text) per timebase: one label each, one shown at a time."""
    return [(f"{step_on(tb)}&&TIMEBASE=={tb}", step_expression(tb)) for tb in range(len(STEP_SETTINGS))]


# Inspector
INSPECTOR_ORDER = ["straight", "dotted", "triplet", "quintuplet", "septuplet"]   # the family checkboxes
STEP_UNIT_TEXT = "".join(f'TIMEBASE=={tb}?"{s[0]}":' for tb, s in enumerate(STEP_SETTINGS)) + '""'
MUSICAL_SETTINGS_VISIBLE = f"!{STEP_VISIBLE}"
# Trigger Scan has no clock: the Rate, the timebase and Rate Steps are hidden on the overview (the Scan knob in
# Rate's place) and the Inspector's Rate Steps settings grey out (build.py TRIGGER).
TIMING_ENABLED = "TRIGGER!=3"
MUSICAL_SETTINGS_ENABLED = f"{MUSICAL_VISIBLE}&&{TIMING_ENABLED}"
STEP_SETTINGS_VISIBLE = STEP_VISIBLE
STEP_SETTINGS_ENABLED = TIMING_ENABLED


def rate_steps_caption():
    """The Inspector's caption over the Rate Steps settings: the mode and the timebase, as the overview's popups
    name them ("Rate Steps: Grid (Sync)")."""
    parts = []
    for tb, timebase_name in enumerate(TIMEBASES):
        names, variable = (MODES, "RS_MODE") if tb == TEMPO else (FREE_MODES, "RS_FREE")
        mode = "".join(f'{variable}=={i}?"{n}":' for i, n in enumerate(names[:-1])) + f'"{names[-1]}"'
        parts.append(f'TIMEBASE=={tb}?"Rate Steps: "+({mode})+" ({timebase_name})":')
    return 'TRIGGER==3?"Rate Steps: none (Scan)":' + "".join(parts) + '""'
