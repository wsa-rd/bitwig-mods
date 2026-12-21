package io.github.shape.points;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

import bitwig.obf.ATz;   // a fixed text (or icon name) for a widget property
import bitwig.obf.IfL;   // a point of a curve: value, phase, curvature
import bitwig.obf.NIJ;   // a source routing component (the note sidechain, GcI): DIi() its routing
import bitwig.obf.JW;    // a text (or icon name) a widget shows
import bitwig.obf.NVD;   // a listener (eventOccurred)
import bitwig.obf.OMh;   // the generated base of a control atom (a device parameter): its preset identifier
import bitwig.obf.QZE;   // a curve as the curve editor sees it (rkd implements it): points, move, value at phase
import bitwig.obf.RnT;   // a curve atom's play mode: beI One-shot (straight), Gef Hold, sCA Loop, MgQ Ping-pong
import bitwig.obf.UTs;   // the generated base of a curve: hold point / loop markers (point numbers, 255: none)
import bitwig.obf.VPu;   // a value type: range, normalized <-> plain, its zero's place (aU_), value text
import bitwig.obf.e3A;   // the curve atom: its value types (beI 0..1, Gef -1..1 = Bipolar)
import bitwig.obf.aSP;   // the curve editor / curve display widget (curve_atom_display_element)
import bitwig.obf.aSR;   // the curve editor's bend of a segment (Alt+drag: "curve.bend_segment")
import bitwig.obf.aSW;   // the curve editor's drag of a point (the pressed point, start places, move, end)
import bitwig.obf.aTH;   // a click tool on a widget's x and y properties (beI / Gef)
import bitwig.obf.aUl;   // a display point widget (a mod's dot): its model, place, colour, redraw
import bitwig.obf.aUn;   // a display point's click tool (a press on a mod's dot): unz = the widget
import bitwig.obf.SZB;   // a colour (MgQ/BBg/unz/Anf: red, green, blue, alpha; Heb(): lightness; Anf(h, s, l): moved)
import bitwig.obf.biD;   // a routing chooser widget (base): its menu (beI(dMt)), a pick (nhI / XUO -> Heb)
import bitwig.obf.biG;   // a routing chooser's menu builder: Gef(menu) fills a menu with Bitwig's sources
import bitwig.obf.biI;   // a source chooser widget (a note sidechain's chooser): dYz() its routing
import bitwig.obf.biL;   // the source chooser's menu builder: Gef its chooser
import bitwig.obf.dDu;   // a popup chooser widget: its label (lT_: text l_, icon gNZ)
import bitwig.obf.dLy;   // a menu entry
import bitwig.obf.dMt;   // a popup menu (beI(text, submenu), beI(text, action), Gef(entry): the current one)
import bitwig.obf.byM;   // the generated base of a curve point: its fields and their setters
import bitwig.obf.CHK;   // the generated base of a boolean parameter: scr(Z) = its value set (in the undo step)
import bitwig.obf.cbF;   // a boolean parameter (boolean_value_atom)
import bitwig.obf.dtm;   // a menu entry that can be the menu's current one
import bitwig.obf.dqz;   // a window's input handler: key presses (beI(eqr)), the focused widget (byf())
import bitwig.obf.dwe;   // a widget that takes keys
import bitwig.obf.eqr;   // a key press
import bitwig.obf.eqt;   // Bitwig's keys (u2C: Esc, jao: Delete, Q1: Backspace)
import bitwig.obf.eqv;   // a press's modifier keys
import bitwig.obf.eqy;   // a mouse button press
import bitwig.obf.obo;   // a curve point as the curve editor sees it (IfL implements it)
import bitwig.obf.mMZ;   // the generated base of a curve atom: its curve (iUU), preset identifier, play mode
import bitwig.obf.jN;    // a routing (the note chooser's): BZt() its source, null = none (Device Notes)
import bitwig.obf.rkd;   // a curve (resource): its points, its selection of points
import bitwig.obf.xdh;   // a decimal parameter (decimal_value_atom)
import bitwig.obf.xxu;   // the generated base of an indexed parameter (indexed_value_atom, lpr): unz() its value
import bml.api.Arg;
import bml.api.At;
import bml.api.Bml;
import bml.api.Hook;
import bml.api.Return;
import bml.api.This;
import com.bitwig.graphics.ijY;                          // a widget's graphics: colour, path, circle, fill, stroke
import com.bitwig.flt.document.core.master.device.QFr; // a modulator: Per-voice (rcd / XUO, as the Inspector; dvk: possible)
import com.bitwig.flt.document.core.master.device.dZe; // a device or modulator: its child components
import com.bitwig.flt.widget.core.timeline.VKQ;         // rounds a place to the pixel grid (Gef(D))
import com.bitwig.ramona.core.JDx;                      // an observable property (addListener)
import com.bitwig.ramona.core.jyE;                      // every document object: ancestors, undo steps
import com.bitwig.ramona.core.qAF;                      // a decimal property (J_(): its owner)

import io.github.shape.points.MorphMath.Target;

/**
 * Shape mod slots M1..M4 (research/PLAN-morph.md). A slot set to Morph has up to 4 targets: a point of the
 * curve moved to a new place, or a segment bent to a new curvature. Its knob (M<n>_AMT) morphs the curve into
 * them: 0 the curve as drawn, 1 every target reached. Several slots add up; points never pass each other when
 * it plays (MorphMath.settle: a still point is a wall, points meeting stop together).
 *
 * The device has the parameters (shape/build.py): per slot M<n>_AMT (the amount, the modulation target) and
 * M<n>_FX (the selector under the knob: Off, Morph or a curve effect, CurveEffects codes); per target
 * M<n>T<j>_PT (0 none, point number + 1 for a point target, -(point number + 1) for the segment from that point),
 * _BX / _BY (the point, or a segment's halfway place: where its dot is at amount 0), _EX / _EY (the target place,
 * or the halfway place on the target shape) and _DC (a segment target's curvature change); for the engine parts
 * (shape_morph.nitro) MP<p>_KP / KC / TG / TC (MorphMath.engineInputs); MP_EDIT (modulate mode on) and MP_SLOT
 * (its slot, 1..4). Everything but the amounts and the selectors is written here.
 *
 * Modulate mode (like Bitwig's own mapping mode): picking Morph in a slot's selector (again, too) turns it on for
 * that slot. The editor shows the curve with that slot at 100 %, the curve as drawn faint, a frame, a hollow ring
 * on every point and segment middle the slot can still take, and its targets with dashed lines from their points.
 * Dragging a point makes (or moves) the slot's target on it: no real point moves. It may go past its neighbours
 * (catching at their places first; a dotted line shows where it will stop). Alt+drag (Bitwig's bend), or a drag
 * of a segment middle, bends a segment: a shape target. A drag back onto the point's shadow removes the target;
 * so does Delete after clicking it. A 5th target, or one the engine cannot hold, is refused. Esc leaves.
 *
 * The play view draws the curve as it sounds (every slot at its modulated amount): a point some slot moves is
 * drawn where it sounds, its real place stays as a faint shadow (Bitwig's own drag edits it there). The slots'
 * coloured dots (display points, 4 per slot) sit where their targets sound, split like a pie where several slots
 * share a point; dragging or mapping a dot is its slot's amount.
 *
 * Targets belong to points: when the curve is edited (points inserted, deleted, moved) a target follows its point;
 * a target whose point is deleted goes, and a slot that loses its last target goes back to Off. A curve loaded in
 * place of it (a preset) keeps the targets by point number.
 *
 * Writes go inside the edit that caused them (hooks on Bitwig's own setters of curve points and parameters, and
 * on its drags), so they are one undo step with the user's own change. Modulation never changes the document:
 * Bitwig runs it in the engine.
 *
 * Timing (Trigger modes, research/PLAN-timing.md section 8): the engine's LFO modes need the loop markers'
 * places on the curve and whether the play mode is Ping-pong (LOOP_START, LOOP_END, LFO_PINGPONG, kept in step
 * here: Bitwig's curve data can't reach the engine); the playhead dot follows the player by its play mode and
 * the hold point's place too (PLAY_MODE, HOLD_AT). Free, Transport, Scan and Skew read the curve with a second curve
 * atom (LOOKUP, transfer kind), Reverse its mirror with a third (MIRROR): each gets a copy of the curve whenever
 * the curve changes (a curve can't be shared across kinds). The LFOs loop: with Trigger Free or Transport the play mode is Loop or Ping-pong, so
 * switching to an LFO with One-shot or Hold on sets Loop, and One-shot or Hold chosen while an LFO runs goes
 * back to Loop (the overview hides One-shot and Hold then; a click where they were lands here). Trigger (the Fire
 * button) plays One-shot only: switching to it sets One-shot, and any other play mode goes back to One-shot (the
 * overview shows no play modes then). (Rate Steps needs
 * nothing here: Sync and sec / Hz have their own Rate Steps popups.)
 *
 * Curve effects (research/PLAN-curve-effects.md): a slot's selector can be a curve effect instead; then the knob
 * changes the whole curve (Fold, Invert, Steps, Reverse: shape_fxheight.nitro; Delay: shape_trigger.nitro;
 * Early, Late: shape_pos.nitro; the engines read M<n>_FX themselves). Picking one removes the slot's targets
 * (the same undo step), and the curve is drawn with the effects that change its line (the height effects and
 * Reverse: CurveEffects, the engine's formulas; the time effects leave the line, the dot shows them).
 */
public final class Points {
    static final Bml.Mod MOD = Bml.mod("shape");

    static final int SLOTS = 4, PER_SLOT = 4;
    /** A target's kind (by the sign of M<n>T<j>_PT). */
    static final int NONE = 0, POINT = 1, SHAPE = 2;
    /**
     * Trigger (TRIGGER): 0 Note, 1 Free, 2 Transport, 3 Scan (shown so since 2026-12-13, research/PLAN-ui.md; were
     * Notes, LFO Free, LFO Sync, Scan: the same values, so the code keeps the old names).
     */
    static final int NOTES = 0, LFO_FREE = 1, LFO_SYNC = 2, TRIGGER_FIRE = 4;
    /**
     * By value; 4 Trigger (the Fire button, research/PLAN-trigger-button.md, 2026-12-13). Later the same day
     * Free and Transport became one "LFO" (1) with the Transport Sync button (SYNC) beside the selector; a saved
     * 2 (Transport, from before the button) still plays song-synced and is shown as "LFO" too.
     */
    static final String[] TRIGGER_NAMES = {"Note", "LFO", "LFO", "Scan", "Trigger"};
    /** The selector menu's order after "Note >" (the user's: LFO, Trigger, Scan). */
    static final int[] MENU_ORDER = {LFO_FREE, TRIGGER_FIRE, 3};
    /** Trigger's button (a modulatable switch) and the switch a click flips instead (FIRE_TAP, hidden). */
    static final String FIRE_ID = "FIRE", FIRE_TAP_ID = "FIRE_TAP";
    /** LFO's Transport Sync button (on: the LFO follows the song position). */
    static final String SYNC_ID = "SYNC";
    /**
     * Kept here (2026-12-20): EXT_NOTES = the note chooser has a source other than Device Notes (the engine then
     * takes only its notes); PV_RESTORE = Per-voice was turned off here for LFO, Trigger or such a source, to be
     * turned back on with Note on Device Notes.
     */
    static final String EXT_ID = "EXT_NOTES", PV_ID = "PV_RESTORE";
    /** The note chooser's label with Device Notes chosen (its menu entry is the device's no-choice label). */
    static final String DEVICE_LABEL = "Device";
    static final String PLAYER_ID = "CURVE", LOOKUP_ID = "LOOKUP", MIRROR_ID = "MIRROR";
    static final Set<String> TIMING_IDS = Set.of("TRIGGER", "LOOP_START", "LOOP_END", "LFO_PINGPONG", "PLAY_MODE",
            "HOLD_AT", "BIPOLAR", FIRE_ID, FIRE_TAP_ID, SYNC_ID, EXT_ID, PV_ID);
    /** The undo step of Esc in modulate mode. */
    static final String LEAVE_MODULATE = "Shape: Leave Modulate Mode";
    /** Editor units: a dragged point catches at another point's place this close; a press this close hits a segment middle. */
    static final long CATCH = 8, MIDDLE_HIT = 9;
    /**
     * The slots' colours (build.py SLOT_COLORS: Bitwig's display colours red, blue, white, purple) until a slot's dot
     * has been drawn: then Bitwig's own (Instance.slotColor).
     */
    static final float[][] SLOT_RGB = {{1.0f, 0x1e / 255f, 0x40 / 255f}, {0x3a / 255f, 0x84 / 255f, 0xe9 / 255f},
            {1.0f, 1.0f, 1.0f}, {0x8d / 255f, 0x74 / 255f, 1.0f}};

    /** Nothing to do with Shape (no mod parameters next to the curve). */
    private static final Map<rkd, Boolean> NOT_OURS = Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<rkd, Instance> BY_CURVE = Collections.synchronizedMap(new WeakHashMap<>());
    /** The slots' amount parameters (M<n>_AMT): their device and slot, so a dot (bound to one) finds its slot. */
    private static final Map<xdh, Owner> AMOUNTS = Collections.synchronizedMap(new WeakHashMap<>());
    /** Our own writes are running: the hooks ignore them. */
    private static boolean writing;
    private static final Set<String> LOGGED = Collections.synchronizedSet(new java.util.HashSet<>());

    private record Owner(WeakReference<Instance> in, int slot) {
    }

    /** A slot's dot (one per target): its device, slot and target. */
    record Dot(Instance in, int slot, int target) {
    }

    /** A point drag in modulate mode (UI thread): the pressed point's target follows the mouse. */
    private static final class Drag {
        final rkd curve;
        final Instance in;
        final IfL point;
        final int slot;
        final aSP widget;
        /** Where the point was drawn when pressed (the target's place, or the point's). */
        double startX, startY;
        boolean moved, refused;
        /** The phase it caught at (another point's place, or its own), or NaN. */
        double caught = Double.NaN;

        Drag(rkd curve, Instance in, IfL point, int slot, aSP widget) {
            this.curve = curve;
            this.in = in;
            this.point = point;
            this.slot = slot;
            this.widget = widget;
        }
    }

    /**
     * A bend in modulate mode (Alt+drag, or a drag of a segment middle): the bent segment becomes (or is) a shape
     * target. Side 0: the segment from the pressed point; side 1: the one before it (Alt+drag on a point bends
     * both, mirrored, as Bitwig does).
     */
    private static final class Bend {
        final rkd curve;
        final Instance in;
        final int slot;
        final IfL[] segments = new IfL[2];
        final int[] target = {-1, -1};
        final boolean[] refused = new boolean[2];
        final double[] startDc = new double[2];

        Bend(rkd curve, Instance in, int slot, IfL segment, IfL before) {
            this.curve = curve;
            this.in = in;
            this.slot = slot;
            segments[0] = segment;
            segments[1] = before;
        }
    }

    private static Drag drag;
    private static Bend bend;
    /** The curve being drawn right now (UI thread): the curve as it sounds, or null. */
    private static Model drawing;
    /** The editor's points being drawn right now (UI thread), or null: Bitwig's own. */
    private static Layer layer;

    private Points() {
    }

    // ------------------------------------------------------------------ hooks (Bitwig's own setters)

    @Hook(id = "point-value", target = byM.class, method = "unz(D)V", at = At.BEFORE_RETURN)
    public static void pointValue(@This byM point) {
        pointChanged(point);
    }

    @Hook(id = "point-phase", target = byM.class, method = "ymo(D)V", at = At.BEFORE_RETURN)
    public static void pointPhase(@This byM point) {
        pointChanged(point);
    }

    @Hook(id = "point-curvature", target = byM.class, method = "iMb(D)V", at = At.BEFORE_RETURN)
    public static void pointCurvature(@This byM point) {
        pointChanged(point);
    }

    /** The curve's points were loaded, added or removed. */
    @Hook(id = "curve-points", target = rkd.class, method = "zzi()V", at = At.BEFORE_RETURN)
    public static void curvePoints(@This rkd curve) {
        if (writing) return;
        try {
            Instance in = instanceFor(curve);
            if (in != null) in.follow();
        } catch (Throwable t) {
            once("curve-points", "following the curve's points failed", t);
        }
    }

    /** A loop marker was set (Bitwig's own setters, also the editor's marker drags): the engine's copy follows. */
    @Hook(id = "loop-start", target = UTs.class, method = "y3f(I)V", at = At.BEFORE_RETURN)
    public static void loopStart(@This UTs curve) {
        markerChanged(curve);
    }

    @Hook(id = "loop-end", target = UTs.class, method = "fmw(I)V", at = At.BEFORE_RETURN)
    public static void loopEnd(@This UTs curve) {
        markerChanged(curve);
    }

    /** The hold point was set: the playhead dot's copy of its place follows. */
    @Hook(id = "hold-point", target = UTs.class, method = "SQL(I)V", at = At.BEFORE_RETURN)
    public static void holdPoint(@This UTs curve) {
        markerChanged(curve);
    }

    private static void markerChanged(UTs changed) {
        if (writing || !(changed instanceof rkd curve)) return;
        try {
            Instance in = instanceFor(curve);
            if (in != null) in.inStep("Shape: Loop Markers", in::follow);
        } catch (Throwable t) {
            once("loop-marker", "following the loop markers failed", t);
        }
    }

    /**
     * A curve atom's play mode was set: an LFO keeps Loop or Ping-pong, Trigger keeps One-shot; the engine learns
     * about Ping-pong.
     */
    @Hook(id = "play-mode", target = mMZ.class, method = "MgQ(LRnT;)V", at = At.BEFORE_RETURN)
    public static void playMode(@This mMZ atom) {
        if (writing) return;
        try {
            rkd c = atom.iUU(); // its curve
            Instance in = c == null ? null : instanceFor(c);
            if (in == null || !in.isPlayer(atom)) return;
            in.inStep("Shape: Play Mode", () -> {
                in.loopForLfo();
                in.follow();
            });
        } catch (Throwable t) {
            once("play-mode", "following the play mode failed", t);
        }
    }

    /**
     * An indexed parameter was set by the user: a mod slot's selector (M<n>_FX: Instance.modeChosen); Trigger
     * LFO with One-shot or Hold sets Loop; Trigger (the Fire button) sets One-shot.
     */
    @Hook(id = "indexed-value", target = xxu.class, method = "scr(I)V", at = At.BEFORE_RETURN)
    public static void indexedValue(@This xxu parameter) {
        if (writing) return;
        String id;
        try {
            id = parameter.az_(); // preset identifier
        } catch (Throwable t) {
            once("indexed", "reading a parameter's identifier failed", t);
            return;
        }
        if (id != null && id.length() == 5 && id.startsWith("M") && id.endsWith("_FX")) {
            try {
                Instance in = instanceForParameter(parameter);
                if (in == null) return;
                for (int s = 0; s < SLOTS; s++) {
                    if (in.fx[s] == parameter) in.modeChosen(s, parameter.unz()); // its value, just set
                }
            } catch (Throwable t) {
                once("mode", "following a mod slot's selector failed", t);
            }
            return;
        }
        if ("TRIGGER".equals(id)) {
            try {
                int value = parameter.unz(); // its value, just set
                Instance in = instanceForParameter(parameter);
                if (in == null || in.trigger != parameter) return;
                boolean timing = value == LFO_FREE || value == LFO_SYNC || value == TRIGGER_FIRE;
                in.inStep(value == TRIGGER_FIRE ? "Shape: Trigger One-shot"
                        : timing ? "Shape: LFO Loops" : "Shape: Per-voice", () -> {
                    if (timing) {
                        in.loopForLfo();
                        in.follow(); // the play mode's copy (PLAY_MODE) too
                    }
                    in.followVoices(); // LFO, Trigger: one curve for the device; Note (Device Notes): Per-voice back
                });
            } catch (Throwable t) {
                once("trigger", "following the Trigger (play mode, Per-voice) failed", t);
            }
        }
    }

    /**
     * Morph picked again in a slot's selector that says Morph already: Bitwig's setter returns early on an unchanged
     * value (xxu.scr: no undo step, and BEFORE_RETURN hooks run at the final return only), so indexed-value never
     * sees it. Picking Morph again enters that slot's modulate mode (research/PLAN-morph.md R7).
     */
    @Hook(id = "indexed-pick", target = xxu.class, method = "scr(I)V", at = At.ENTRY)
    public static void indexedPick(@This xxu parameter, @Arg(0) int value) {
        if (writing || value != CurveEffects.MORPH) return;
        try {
            if (parameter.unz() != value) return; // a change: indexed-value follows it
            String id = parameter.az_(); // preset identifier
            if (id == null || id.length() != 5 || !id.startsWith("M") || !id.endsWith("_FX")) return;
            Instance in = instanceForParameter(parameter);
            if (in == null) return;
            for (int s = 0; s < SLOTS; s++) {
                if (in.fx[s] == parameter) in.morphPickedAgain(s);
            }
        } catch (Throwable t) {
            once("indexed-pick", "entering modulate mode on Morph picked again failed", t);
        }
    }

    /**
     * A switch (boolean parameter) was set by the user (CHK.scr, inside the click's undo step: cbF.BBg opened it).
     * A click on Fire, Trigger's button, that turned it on becomes one press: Fire goes back off and FIRE_TAP
     * flips (the engine starts the curve on a flip, and on Fire's rising edge, which a mapped modulator makes).
     * Modulation never sets the document, so only clicks (and automation writing Fire on) come here.
     */
    @Hook(id = "switch-value", target = CHK.class, method = "scr(Z)V", at = At.BEFORE_RETURN)
    public static void switchValue(@This CHK parameter) {
        if (writing || !(parameter instanceof cbF fire)) return;
        try {
            if (SYNC_ID.equals(fire.az_())) { // Transport Sync: a saved Transport (2) becomes LFO + the button
                dZe module = (dZe) fire.BBg(dZe.class);
                Instance in = module == null ? null : instanceForModule(module);
                if (in != null && in.sync == fire) in.syncClicked();
                return;
            }
            if (!FIRE_ID.equals(fire.az_()) || !fire.Anf()) return; // Fire, just turned on
            dZe module = (dZe) fire.BBg(dZe.class);
            Instance in = module == null ? null : instanceForModule(module);
            if (in != null && in.fire == fire) in.fireClicked();
        } catch (Throwable t) {
            once("fire", "turning a click on Fire into one press failed", t);
        }
    }

    /** The Shape instance a parameter belongs to, or null. */
    static Instance instanceForParameter(xxu parameter) {
        dZe module = (dZe) parameter.BBg(dZe.class);
        return module == null ? null : instanceForModule(module);
    }

    // ------------------------------------------------------------------ the one Trigger selector

    /*
     * Shape shows one selector on top: Bitwig's own note-source chooser (the note sidechain's), which also
     * chooses the Trigger. Its menu: "Note >" (a submenu holding Bitwig's own list: Device Notes, then the note
     * inputs and tracks), then LFO, Trigger and Scan. Its label: the note source with Trigger Note
     * ("Device" for the device's own notes), else the Trigger's name. Picking a note source sets Trigger Note
     * (one undo step). Other routing choosers are left alone.
     */

    /** A routing chooser's menu is being filled: a Shape note chooser gets the Trigger entries around it. */
    @Hook(id = "source-menu", target = biD.class, method = "beI(LdMt;)V", at = At.REPLACE_CALL,
          callOwner = biG.class, call = "Gef(LdMt;)V", occurrence = 1)
    public static void sourceMenu(biG builder, dMt menu) {
        biI chooser = builder instanceof biL list ? list.Gef : null; // the chooser the menu belongs to
        Instance in = null;
        try {
            in = instanceForChooser(chooser);
        } catch (Throwable t) {
            once("source-menu", "finding the Shape device of a note chooser failed", t);
        }
        if (in == null) {
            builder.Gef(menu); // Bitwig's own menu, as it is
            return;
        }
        dMt notes = dMt.MgQ(chooser); // a submenu of the chooser
        builder.Gef(notes);           // Bitwig's own list goes into it
        menu.beI(TRIGGER_NAMES[NOTES], notes);
        int now = in.trigger.unz(); // Trigger
        for (int t : MENU_ORDER) {
            if (t == TRIGGER_FIRE && in.fire == null) continue; // a device from before the Fire button
            int value = t;
            Instance target = in;
            dLy entry = menu.beI(TRIGGER_NAMES[t], () -> target.chooseTrigger(value));
            boolean current = value == now || (value == LFO_FREE && now == LFO_SYNC); // a saved Transport: LFO
            if (current && entry != null) menu.Gef((dtm) entry); // the current one, as Bitwig marks it
        }
    }

    /** A note source picked in the menu (an entry's action): with a Shape chooser it also sets Trigger Note. */
    @Hook(id = "source-pick", target = biD.class, method = "nhI(Ljava/lang/Object;)V", at = At.REPLACE_CALL,
          callOwner = biD.class, call = "Heb(Ljava/lang/Object;)V", occurrence = 1)
    public static void sourcePick(biD chooser, Object source) {
        pickSource(chooser, source);
    }

    @Hook(id = "source-pick-entry", target = biD.class, method = "XUO(Ljava/lang/Object;)V", at = At.REPLACE_CALL,
          callOwner = biD.class, call = "Heb(Ljava/lang/Object;)V", occurrence = 1)
    public static void sourcePickEntry(biD chooser, Object source) {
        pickSource(chooser, source);
    }

    private static void pickSource(biD chooser, Object source) {
        Instance in = null;
        try {
            in = instanceForChooser(chooser);
        } catch (Throwable t) {
            once("source-pick", "finding the Shape device of a note chooser failed", t);
        }
        if (in == null) {
            chooser.Heb(source); // Bitwig's own pick
            return;
        }
        Instance target = in;
        boolean external = source != null; // null: Device Notes (the chooser's no-choice entry)
        in.inStep(in.trigger.unz() == NOTES ? "Shape: Note Source" : "Shape: Trigger Note", () -> {
            chooser.Heb(source);
            try {
                target.sourceChosen(external); // EXT_NOTES: only the chosen source's notes trigger
                target.setTrigger(NOTES);      // indexed-value follows
                target.followVoices();         // a chosen source: one curve; Device Notes: Per-voice back
            } catch (Throwable t) {
                once("source-chosen", "following the chosen note source failed", t);
            }
        });
    }

    /** A popup chooser's label text: a Shape note chooser shows the Trigger, or "Device" for Device Notes. */
    @Hook(id = "chooser-text", target = dDu.class, method = "l_(Ljava/lang/Object;)LJW;", at = At.WRAP_RETURN,
          allReturns = true)
    public static JW chooserText(@Return JW text, @This dDu chooser, @Arg(0) Object value) {
        if (!(chooser instanceof biI)) return text;
        try {
            Instance in = instanceForChooser(chooser);
            if (in == null) return text;
            in.chooserShown(chooser);
            int now = in.trigger.unz();
            if (now != NOTES && now > 0 && now < TRIGGER_NAMES.length) return ATz.beI(TRIGGER_NAMES[now]);
            if (value == null) return ATz.beI(DEVICE_LABEL);
        } catch (Throwable t) {
            once("chooser-text", "labelling a Shape note chooser failed", t);
        }
        return text;
    }

    /** Its icon: none for the LFOs and Scan, the notes icon for Device Notes (Bitwig's own: a cross). */
    @Hook(id = "chooser-icon", target = dDu.class, method = "lT_()V", at = At.REPLACE_CALL,
          callOwner = dDu.class, call = "gNZ(Ljava/lang/Object;)LJW;", occurrence = 1)
    public static JW chooserIcon(dDu chooser, Object value) {
        JW icon = chooser.gNZ(value); // Bitwig's own
        if (!(chooser instanceof biI)) return icon;
        try {
            Instance in = instanceForChooser(chooser);
            if (in == null) return icon;
            if (in.trigger.unz() != NOTES) return ATz.beI(""); // no icon (Bitwig hides an empty one)
            if (value == null) return ATz.beI("routing_notes.svg");
        } catch (Throwable t) {
            once("chooser-icon", "the icon of a Shape note chooser failed", t);
        }
        return icon;
    }

    /** The Shape device (with Trigger modes) whose note chooser this widget is, or null. */
    static Instance instanceForChooser(Object widget) {
        if (!(widget instanceof biI chooser)) return null;
        Object routing = chooser.dYz(); // the note sidechain's routing it shows
        if (!(routing instanceof jyE document)) return null;
        Object module = document.BBg(dZe.class); // the device or modulator holding it
        Instance in = module instanceof dZe m ? instanceForModule(m) : null;
        return in != null && in.trigger != null ? in : null;
    }

    private static java.lang.reflect.Method relabel;

    /** Redoes a chooser's label (Bitwig's dDu.lT_, protected and overridden: reached by reflection). */
    static void relabel(dDu chooser) {
        try {
            if (relabel == null) {
                java.lang.reflect.Method m = dDu.class.getDeclaredMethod("lT_");
                m.setAccessible(true);
                relabel = m;
            }
            relabel.invoke(chooser);
        } catch (Throwable t) {
            once("relabel", "relabelling a Shape note chooser failed", t);
        }
    }

    private static void pointChanged(byM changed) {
        if (writing) return;
        if (!(changed instanceof IfL point)) return;
        try {
            Instance in = instanceFor(point);
            if (in != null) in.follow();
        } catch (Throwable t) {
            once("point", "following the curve failed", t);
        }
    }

    // ------------------------------------------------------------------ modulate mode: drags make targets

    /**
     * A drag of a curve point starts (Bitwig's aSW: the undo step is open, the pressed point selected). In
     * modulate mode it moves the slot's target on that point instead of the point.
     */
    @Hook(id = "drag-start", target = aSW.class, method = "BBg()V", at = At.BEFORE_RETURN)
    public static void dragStart(@This aSW handler) {
        drag = null;
        try {
            if (!(handler.Gef instanceof IfL point)) return; // the pressed point
            Instance in = instanceFor(point);
            int s = in == null ? -1 : in.editSlot();
            if (s < 0) return;
            rkd curve = (rkd) point.BBg(rkd.class);
            if (curve == null || curve.Hqm().indexOf(point) < 0) return;
            Drag d = new Drag(curve, in, point, s, handler.beI);
            in.startDrag(d);
            drag = d;
        } catch (Throwable t) {
            once("drag-start", "starting a modulate drag failed", t);
        }
    }

    /** The drag ends (before Bitwig commits its undo step): a target dragged back onto its point goes. */
    @Hook(id = "drag-end", target = aSW.class, method = "unz()V", at = At.ENTRY)
    public static void dragEnd(@This aSW handler) {
        Drag d = drag;
        drag = null;
        if (d == null) return;
        try {
            d.in.dragDone(d);
        } catch (Throwable t) {
            once("drag-done", "ending a modulate drag failed", t);
        }
        d.in.redraw();
    }

    /** Bitwig's move of a point during a drag with "move following points" (a modifier held). */
    @Hook(id = "drag-move-following", target = aSW.class, method = "beI(LdLk;)V", at = At.REPLACE_CALL,
          callOwner = QZE.class, call = "beI(IDDD)V", occurrence = 1)
    public static void dragMoveFollowing(QZE curve, int index, double phase, double value, double curvature) {
        dragMove(curve, index, phase, value, curvature);
    }

    /** Bitwig's move of a point during a drag (every selected point, by the same distance). */
    @Hook(id = "drag-move", target = aSW.class, method = "beI(LdLk;)V", at = At.REPLACE_CALL,
          callOwner = QZE.class, call = "beI(IDDD)V", occurrence = 2)
    public static void dragMoveSelected(QZE curve, int index, double phase, double value, double curvature) {
        dragMove(curve, index, phase, value, curvature);
    }

    /**
     * Outside modulate mode: Bitwig's own move. In modulate mode no real point moves: the pressed point's move (the
     * mouse's place, grid-snapped by Bitwig; Bitwig keeps no neighbour in the way, research/PLAN-morph.md R1) is
     * its target's place.
     */
    private static void dragMove(QZE curve, int index, double phase, double value, double curvature) {
        Drag d = drag;
        if (d == null || d.curve != curve) {
            curve.beI(index, phase, value, curvature);
            return;
        }
        try {
            if (index == curve.Hqm().indexOf(d.point)) d.in.dragTarget(d, phase, value);
        } catch (Throwable t) {
            once("drag-move", "moving a target failed", t);
        }
    }

    /** A bend starts (Alt+drag, or a drag of a segment middle in modulate mode; Bitwig's aSR: the undo step is open). */
    @Hook(id = "bend-start", target = aSR.class, method = "BBg()V", at = At.BEFORE_RETURN)
    public static void bendStart(@This aSR handler) {
        bend = null;
        try {
            if (!(handler.sCA instanceof IfL point)) return; // the point the bent segment starts at
            Instance in = instanceFor(point);
            int s = in == null ? -1 : in.editSlot();
            if (s < 0) return;
            IfL before = handler.MgQ instanceof IfL b ? b : null; // Alt+drag on a point: the segment before it too
            bend = new Bend((rkd) point.BBg(rkd.class), in, s, point, before);
        } catch (Throwable t) {
            once("bend-start", "starting a modulate bend failed", t);
        }
    }

    @Hook(id = "bend-end", target = aSR.class, method = "unz()V", at = At.ENTRY)
    public static void bendEnd(@This aSR handler) {
        Bend b = bend;
        bend = null;
        if (b == null) return;
        try {
            b.in.bendDone(b);
        } catch (Throwable t) {
            once("bend-done", "ending a modulate bend failed", t);
        }
        b.in.redraw();
    }

    /** Bitwig's new curvature for the bent segment. */
    @Hook(id = "bend-move", target = aSR.class, method = "beI(LdLk;)V", at = At.REPLACE_CALL,
          callOwner = QZE.class, call = "beI(IDDD)V", occurrence = 1)
    public static void bendMove(QZE curve, int index, double phase, double value, double curvature) {
        bendSide(0, curve, index, phase, value, curvature);
    }

    /** Alt+drag on a point also bends the segment before it (mirrored). */
    @Hook(id = "bend-move-before", target = aSR.class, method = "beI(LdLk;)V", at = At.REPLACE_CALL,
          callOwner = QZE.class, call = "beI(IDDD)V", occurrence = 2)
    public static void bendMoveBefore(QZE curve, int index, double phase, double value, double curvature) {
        bendSide(1, curve, index, phase, value, curvature);
    }

    private static void bendSide(int side, QZE curve, int index, double phase, double value, double curvature) {
        Bend b = bend;
        if (b == null || b.curve != curve) {
            curve.beI(index, phase, value, curvature);
            return;
        }
        try {
            b.in.bendTarget(b, side, curvature);
        } catch (Throwable t) {
            once("bend-move", "bending a target failed", t);
        }
    }

    /**
     * The point under the mouse (bitwig.jar aSP.unz(DD): one call for presses, hover and menus; tolerances in
     * curve units). In modulate mode: the points where they are drawn (a target at its place), and only those
     * the slot can take (its targets; every point while it has fewer than 4).
     */
    @Hook(id = "hit-point", target = aSP.class, method = "unz(DD)Lobo;", at = At.REPLACE_CALL,
          callOwner = QZE.class, call = "beI(DDDD)Lobo;", occurrence = 1)
    public static obo hitPoint(QZE curve, double phase, double value, double phaseTolerance, double valueTolerance) {
        try {
            if (curve instanceof rkd c) {
                Instance in = instanceFor(c);
                if (in != null && in.editSlot() >= 0) return in.hit(c, phase, value, phaseTolerance, valueTolerance);
            }
        } catch (Throwable t) {
            once("hit-point", "finding the point under the mouse failed", t);
        }
        return curve.beI(phase, value, phaseTolerance, valueTolerance);
    }

    /** The last press on a curve editor in modulate mode (UI thread), and the segment middle it landed on (or null). */
    private static WeakReference<aSP> pressWidget = new WeakReference<>(null);
    private static WeakReference<IfL> middlePress = new WeakReference<>(null);
    /** The device whose editor (in modulate mode) got the last press: Delete never deletes its real points. */
    private static WeakReference<Instance> modulatePress = new WeakReference<>(null);

    /**
     * A press on the curve editor (bitwig.jar aSP.Gef(eqw, D, D, eqv, I): it picks the click tool, first asking for
     * the point under the mouse, aSP.unz(x, y) in pixels). In modulate mode the target under the mouse is picked
     * (Delete removes it), and a segment middle under it noted (press-segment). (Not an ENTRY hook: BML's code
     * inserted there breaks the method's stack map, "bad offset for Uninitialized"; a call replacement keeps
     * every offset.)
     */
    @Hook(id = "press-point", target = aSP.class, method = "Gef(Leqw;DDLeqv;I)Ldtt;", at = At.REPLACE_CALL,
          callOwner = aSP.class, call = "unz(DD)Lobo;", occurrence = 1)
    public static obo pressPoint(aSP widget, double x, double y) {
        pressWidget = new WeakReference<>(null);
        middlePress = new WeakReference<>(null);
        try {
            if (widget.WYl() instanceof rkd c) { // the curve it shows
                Instance in = instanceFor(c);
                if (in != null && in.editSlot() >= 0) {
                    modulatePress = new WeakReference<>(in);
                    pressWidget = new WeakReference<>(widget);
                    in.pickAt(widget, c, x, y);
                    middlePress = new WeakReference<>(in.segmentAt(widget, c, x, y));
                }
            }
        } catch (Throwable t) {
            once("press-point", "picking a target failed", t);
        }
        return widget.unz(x, y);
    }

    /**
     * Where the press lands on no point, Bitwig looks up the segment under it (aSP.Anf(D), by phase) and bends it
     * when Alt is held (new aSR(widget, segment, null)). In modulate mode a press on a segment middle (where the
     * slot can bend: its target there, or a ring) is that segment, as if with Alt (research/PLAN-morph.md R10).
     */
    @Hook(id = "press-segment", target = aSP.class, method = "Gef(Leqw;DDLeqv;I)Ldtt;", at = At.REPLACE_CALL,
          callOwner = aSP.class, call = "Anf(D)Lobo;", occurrence = 1)
    public static obo pressSegment(aSP widget, double x) {
        IfL middle = middlePress.get();
        if (middle != null && pressWidget.get() == widget) return middle;
        return widget.Anf(x);
    }

    /** The Alt check for that segment (the 2nd in the method; the 1st is for a point). */
    @Hook(id = "press-bend", target = aSP.class, method = "Gef(Leqw;DDLeqv;I)Ldtt;", at = At.REPLACE_CALL,
          callOwner = eqv.class, call = "BBg()Z", occurrence = 2)
    public static boolean pressBend(eqv modifiers) {
        IfL middle = middlePress.get();
        middlePress = new WeakReference<>(null);
        return middle != null || modifiers.BBg();
    }

    // ------------------------------------------------------------------ keys: Esc leaves modulate mode, Delete a target

    /** The key press a window is handling is Esc / Delete or Backspace (UI thread). */
    private static boolean escapeDown, deleteDown;
    /** The target clicked last (UI thread; its dot, or in modulate mode the target itself); any other press forgets it. */
    private static WeakReference<Instance> picked = new WeakReference<>(null);
    private static int pickedSlot = -1, pickedTarget = -1;
    /** The dot pressed: drawn as selected while its target is picked. */
    private static WeakReference<aUl> pickedWidget = new WeakReference<>(null);

    /**
     * A key press reaches a Bitwig window (bitwig.jar dqz.beI(eqr)). There Esc first closes a popup, cancels a
     * drag or ends text input, and any key goes to an open popup first; only then does the key go on to the
     * focused widget (dqz.byf(), its one call there), where Bitwig's shortcuts (Delete...) run.
     */
    @Hook(id = "key-press", target = dqz.class, method = "beI(Leqr;)V", at = At.ENTRY)
    public static void keyPress(@Arg(0) eqr event) {
        Object key = event == null ? null : event.BBg();
        escapeDown = key == eqt.u2C;
        deleteDown = key == eqt.jao || key == eqt.Q1;
    }

    /**
     * A key nothing else in the window took. Esc: modulate mode off (the key then goes on as before). Delete /
     * Backspace right after a click on a target (its dot, or in modulate mode the target): that target is removed
     * and the key goes no further (so it deletes nothing else: no device, no curve point). In modulate mode Delete
     * never deletes a real point.
     */
    @Hook(id = "key-escape", target = dqz.class, method = "beI(Leqr;)V", at = At.REPLACE_CALL,
          callOwner = dqz.class, call = "byf()Ldwe;", occurrence = 1)
    public static dwe keyTarget(dqz window) {
        if (escapeDown) {
            escapeDown = false;
            try {
                leaveModulate();
            } catch (Throwable t) {
                once("key-escape", "leaving modulate mode on Esc failed", t);
            }
        }
        if (deleteDown) {
            deleteDown = false;
            Instance in = picked.get();
            int s = pickedSlot, j = pickedTarget;
            if (in != null && in.alive() && s >= 0 && j >= 0 && in.kind(s, j, null) != NONE) {
                unpick();
                try {
                    in.removeTarget(s, j);
                    once("key-delete-done", "a target was removed on Delete", null);
                } catch (Throwable t) {
                    once("key-delete", "removing a target on Delete failed", t);
                }
                return null; // the key is used: dqz.beI(eqr) returns when there is no focused widget
            }
            Instance editing = modulatePress.get();
            if (editing != null && editing.alive() && editing.editSlot() >= 0) return null;
        }
        return window.byf();
    }

    /** Any mouse press in a window forgets the picked target (a press on a target picks it again, just after). */
    @Hook(id = "mouse-press", target = dqz.class, method = "beI(Leqy;)V", at = At.ENTRY)
    public static void mousePress(@Arg(0) eqy event) {
        unpick();
        modulatePress = new WeakReference<>(null);
    }

    static void pick(Instance in, int slot, int target, aUl widget) {
        aUl was = pickedWidget.get();
        picked = new WeakReference<>(in);
        pickedSlot = slot;
        pickedTarget = target;
        pickedWidget = new WeakReference<>(widget);
        if (was != null && was != widget) repaint(was);
        if (widget != null) repaint(widget);
        if (in != null) in.redraw();
    }

    private static void unpick() {
        aUl was = pickedWidget.get();
        Instance in = picked.get();
        picked = new WeakReference<>(null);
        pickedSlot = -1;
        pickedTarget = -1;
        pickedWidget = new WeakReference<>(null);
        if (was != null) repaint(was);
        if (in != null && in.editSlot() >= 0) in.redraw();
    }

    static boolean isPicked(Instance in, int slot, int target) {
        return target >= 0 && picked.get() == in && pickedSlot == slot && pickedTarget == target;
    }

    /** The display point's own redraw (what its attribute setters call; built widgets only). */
    private static void repaint(aUl widget) {
        try {
            widget.EVg();
        } catch (Throwable t) {
            once("repaint", "redrawing a mod's dot failed", t);
        }
    }

    /**
     * A left press on a display point (a slot's dot) picks its target. Bitwig's window, on any press, asks the
     * widget under the mouse for its click tool, makes it the active tool and starts it (bitwig.jar dqz.beI(eqy)
     * -> dqz.beI(dtt, eqw, eqv) -> dtt.BBg()); a display point (aUl.Gef(eqw, D, D, eqv, I)) hands out aUn when the
     * press is on its dot (aUn.unz: the widget). This runs on a plain click too.
     */
    @Hook(id = "point-press", target = aUn.class, method = "BBg()V", at = At.BEFORE_RETURN)
    public static void pointPress(@This aUn handler) {
        try {
            aUl widget = handler.unz;
            Dot d = widget == null ? null : dotOf(widget);
            if (d != null) {
                pick(d.in(), d.slot(), d.target(), widget);
                once("point-press-mod", "a target's dot was clicked (Delete removes it)", null);
                return;
            }
            var model = widget == null ? null : widget.hdB();
            Object xAtom = model == null ? null : model.PJ3(), yAtom = model == null ? null : model.ZRB();
            aTH tool = handler;
            qAF x = tool.beI, y = tool.Gef;
            once("point-press-other", "a display point was clicked that is no target's (its atoms: " + kindName(xAtom)
                    + ", " + kindName(yAtom) + "; its properties' owners: " + kindName(x == null ? null : x.J_())
                    + ", " + kindName(y == null ? null : y.J_()) + ")", null);
        } catch (Throwable t) {
            once("point-press", "picking a target failed", t);
        }
    }

    private static String kindName(Object o) {
        return o == null ? "none" : o.getClass().getName();
    }

    /**
     * The dot a display point is, or null: it is bound to a slot's amount (its x atom) and placed by its target's
     * parameters (offset BX / BY, gain EX - BX / EY - BY: aUp.Q1 / iOJ and u2C / xpL, the values the panel
     * expressions set).
     */
    static Dot dotOf(aUl widget) {
        var model = widget.hdB();
        Object atom = model == null ? null : model.PJ3(); // its x atom
        if (!(atom instanceof xdh amount)) return null;
        Owner owner = AMOUNTS.get(amount);
        Instance in = owner == null ? null : owner.in().get();
        if (in == null || !in.alive()) return null;
        int s = owner.slot(), best = -1;
        double bestScore = 1e-4;
        double ox = widget.Q1(), gx = widget.iOJ(), oy = widget.u2C(), gy = widget.xpL();
        for (int j = 0; j < PER_SLOT; j++) {
            if (in.kind(s, j, null) == NONE) continue;
            double bx = in.tbx[s][j].Anf(), by = in.tby[s][j].Anf();
            double gainX = in.tex[s][j].Anf() - bx, gainY = in.tey[s][j].Anf() - by;
            double score = Math.min(Math.abs(ox - bx) + Math.abs(gx - gainX), Math.abs(gx - bx) + Math.abs(ox - gainX))
                    + Math.min(Math.abs(oy - by) + Math.abs(gy - gainY), Math.abs(gy - by) + Math.abs(oy - gainY));
            if (score < bestScore) {
                bestScore = score;
                best = j;
            }
        }
        if (best < 0) {
            once("dot-unknown", "a slot's dot matches none of its targets (drawn where Bitwig puts it)", null);
            return null;
        }
        in.dots.add(widget);
        return new Dot(in, s, best);
    }

    /** The dot being drawn right now (UI thread; noted on entry), and the picked one's graphics. */
    private static aUl drawingWidget;
    private static Dot drawingDot;
    private static ijY pickedGraphics;

    /**
     * A display point is drawn (aUl.beI(ijY)): note which dot it is (its place and pie come from that), and
     * Bitwig's colour for its slot. The graphics are noted on entry: at the method's last return its frame no
     * longer holds the argument (BML's deep verify: "Bad local variable type" for an @Arg there).
     */
    @Hook(id = "draw-point-start", target = aUl.class, method = "beI(Lcom/bitwig/graphics/ijY;)V", at = At.ENTRY)
    public static void drawPointStart(@This aUl widget, @Arg(0) ijY g) {
        pickedGraphics = widget == pickedWidget.get() ? g : null;
        drawingWidget = widget;
        drawingDot = null;
        try {
            Dot d = dotOf(widget);
            drawingDot = d;
            if (d != null) {
                var style = widget.wtb();
                if (style != null) d.in().learnColor(d.slot(), style.beI(widget));
            }
        } catch (Throwable t) {
            once("draw-dot", "finding a dot's target failed", t);
        }
    }

    /**
     * The picked dot is drawn as Bitwig's curve editor draws a selected point (bitwig.jar
     * aSP.beI(ijY, SZB, SZB, D, D, Z, Z)): a disc 4 units across in the point's colour with a disc 3 units across
     * in that colour, lightness moved by 0.5 toward the middle, inside it: a ring.
     */
    @Hook(id = "draw-point", target = aUl.class, method = "beI(Lcom/bitwig/graphics/ijY;)V", at = At.BEFORE_RETURN)
    public static void drawPoint(@This aUl widget) {
        ijY g = pickedGraphics;
        pickedGraphics = null;
        drawingWidget = null;
        drawingDot = null;
        if (g == null || widget != pickedWidget.get()) return;
        try {
            double x = widget.Anf == aUl.iMb ? dotPlace(widget, false, true) : widget.Anf;
            double y = widget.byf == aUl.iMb ? dotPlace(widget, false, false) : widget.byf;
            var style = widget.wtb();
            SZB color = style != null ? style.beI(widget) : SZB.Gef;
            SZB inner = color.Anf(0f, 0f, color.Heb() >= 0.5f ? -0.5f : 0.5f);
            double unit = g.sCA();
            g.sCA(color);
            g.Gef(x, y, 4.0 * unit);
            g.scr();
            g.sCA(inner);
            g.Gef(x, y, 3.0 * unit);
            g.scr();
        } catch (Throwable t) {
            once("draw-point", "drawing the picked dot failed", t);
        }
    }

    /**
     * Where a dot is drawn and pressed (aUl.Bqk(Z) / ymo(Z): Bitwig's place from its amount, offset and gain):
     * where its target sounds, so it stays on its yellow point when neighbours stop it or other slots move the
     * same point (research/PLAN-morph.md R9). Bitwig maps the place to the widget with BBg (x) / unz (y), rounded
     * by VKQ.Gef.
     */
    @Hook(id = "dot-x", target = aUl.class, method = "beI(Lcom/bitwig/graphics/ijY;)V", at = At.REPLACE_CALL,
          callOwner = aUl.class, call = "Bqk(Z)D", occurrence = 1)
    public static double dotX(aUl widget, boolean modulated) {
        return dotPlace(widget, modulated, true);
    }

    @Hook(id = "dot-y", target = aUl.class, method = "beI(Lcom/bitwig/graphics/ijY;)V", at = At.REPLACE_CALL,
          callOwner = aUl.class, call = "ymo(Z)D", occurrence = 1)
    public static double dotY(aUl widget, boolean modulated) {
        return dotPlace(widget, modulated, false);
    }

    @Hook(id = "dot-press-x", target = aUl.class, method = "Gef(Leqw;DDLeqv;I)Ldtt;", at = At.REPLACE_CALL,
          callOwner = aUl.class, call = "Bqk(Z)D", occurrence = 1)
    public static double dotPressX(aUl widget, boolean modulated) {
        return dotPlace(widget, modulated, true);
    }

    @Hook(id = "dot-press-y", target = aUl.class, method = "Gef(Leqw;DDLeqv;I)Ldtt;", at = At.REPLACE_CALL,
          callOwner = aUl.class, call = "ymo(Z)D", occurrence = 1)
    public static double dotPressY(aUl widget, boolean modulated) {
        return dotPlace(widget, modulated, false);
    }

    static double dotPlace(aUl widget, boolean modulated, boolean x) {
        double bitwig = x ? widget.Bqk(modulated) : widget.ymo(modulated);
        try {
            Dot d = widget == drawingWidget ? drawingDot : dotOf(widget);
            double[] at = d == null ? null : d.in().dotAt(d.slot(), d.target());
            if (at == null) return bitwig;
            return VKQ.Gef(x ? widget.BBg(at[0]) : widget.unz(at[1]));
        } catch (Throwable t) {
            once("dot-place", "placing a dot where its target sounds failed", t);
            return bitwig;
        }
    }

    /**
     * The dot's disc (aUl.beI(ijY): a circle, then filled): where several slots move one point (or bend one
     * segment), each slot's dot is its slice of one pie, in slot order.
     */
    @Hook(id = "dot-disc", target = aUl.class, method = "beI(Lcom/bitwig/graphics/ijY;)V", at = At.REPLACE_CALL,
          callOwner = ijY.class, call = "Gef(DDD)V", occurrence = 1)
    public static void dotDisc(ijY g, double x, double y, double radius) {
        Dot d = drawingDot;
        try {
            int[] share = d == null ? null : d.in().share(d.slot(), d.target());
            if (share != null && share[1] > 1) {
                double a0 = -Math.PI / 2.0 + 2.0 * Math.PI * share[0] / share[1];
                g.Gef(x, y); // move to the middle
                g.beI(x, y, radius, a0, a0 + 2.0 * Math.PI / share[1]); // the slice's arc
                return;
            }
        } catch (Throwable t) {
            once("dot-pie", "drawing a dot's slice failed", t);
        }
        g.Gef(x, y, radius);
    }

    /** Every Shape device in modulate mode leaves it (each its own undo step). */
    private static void leaveModulate() {
        List<Instance> editing = new ArrayList<>();
        synchronized (BY_CURVE) {
            for (Instance candidate : BY_CURVE.values()) {
                if (candidate.alive() && candidate.editing()) editing.add(candidate);
            }
        }
        for (Instance in : editing) in.stopModulate();
    }

    // ------------------------------------------------------------------ the curve drawn as it sounds

    /** Bitwig's curve widget builds the curve's line (and its fill): note the slots' curve for this pass. */
    @Hook(id = "draw-curve", target = aSP.class, method = "beI(Lcom/bitwig/graphics/ijY;LQZE;DD)V", at = At.ENTRY)
    public static void drawCurve(@This aSP widget, @Arg(1) QZE curve) {
        drawing = null;
        try {
            if (!(curve instanceof rkd r)) return;
            Instance in = instanceFor(r);
            if (in == null) return;
            in.shownIn(widget);
            drawing = in.model(r);
        } catch (Throwable t) {
            once("draw-curve", "reading the slots for drawing failed", t);
        }
    }

    /** The curve's value at a phase, per pixel: with every slot applied. */
    @Hook(id = "draw-value", target = aSP.class, method = "beI(Lcom/bitwig/graphics/ijY;LQZE;DD)V",
          at = At.REPLACE_CALL, callOwner = QZE.class, call = "beI(DI)D", occurrence = 1)
    public static double drawValue(QZE curve, double phase, int index) {
        double value = curve.beI(phase, index);
        Model m = drawing;
        return m == null || m.curve != curve ? value : m.value(phase, value);
    }

    /** The phase at the line's left edge (Bitwig looks up the point at or before it): noted for draw-start. */
    @Hook(id = "draw-start-phase", target = aSP.class, method = "beI(Lcom/bitwig/graphics/ijY;LQZE;DD)V",
          at = At.REPLACE_CALL, callOwner = QZE.class, call = "Gef(D)Lobo;", occurrence = 1)
    public static obo drawStartPhase(QZE curve, double phase) {
        drawingFrom = phase;
        return curve.Gef(phase);
    }

    private static double drawingFrom;

    /**
     * Where the line starts (moveTo at the left edge, before the first pixel's lineTo at the same x): the moved
     * curve's value there. Bitwig uses the value of the point at or before the edge; when a mod moves a point
     * that shares the edge's phase (an instant attack: points 1 and 2 both at phase 0, point 2 moved right),
     * that value differs from the first pixel's and draws a vertical line at the left edge.
     */
    @Hook(id = "draw-start", target = aSP.class, method = "beI(Lcom/bitwig/graphics/ijY;LQZE;DD)V",
          at = At.REPLACE_CALL, callOwner = obo.class, call = "beI()D", occurrence = 1)
    public static double drawStart(obo point) {
        double value = point.beI();
        Model m = drawing;
        if (m == null) return value;
        try {
            return m.startValue(point, value, drawingFrom);
        } catch (Throwable t) {
            once("draw-start", "the curve's start value failed", t);
            return value;
        }
    }

    /**
     * Points one pixel steps over (several points inside one pixel, e.g. an instant step): Bitwig draws a vertex at
     * each one's own value; with mods, the moved curve's value there.
     */
    @Hook(id = "draw-skipped", target = aSP.class, method = "beI(Lcom/bitwig/graphics/ijY;LQZE;DD)V",
          at = At.REPLACE_CALL, callOwner = obo.class, call = "beI()D", occurrence = 2)
    public static double drawSkipped(obo point) {
        double value = point.beI();
        Model m = drawing;
        return m == null ? value : m.vertexValue(point, value);
    }

    // ------------------------------------------------------------------ the editor's points, drawn where they sound

    /*
     * Bitwig draws the curve's points in aSP.Heb(ijY): for each point (in order) aSP.beI(ijY, colour, inner, x, y,
     * selected, hovered) at its own place, then once more for one point on top. In the play view a point some slot
     * moves is drawn where it sounds, and a faint shadow where it really is; in modulate mode every point gets its
     * shadow, the slot's targets are drawn at their places with the slot's colour inside, and the frame, the faint
     * curve as drawn, the rings, the dashed and the dotted lines are drawn first (under the points).
     */

    /** The points layer starts: plan it (and in modulate mode draw what goes under the points). */
    @Hook(id = "draw-points-start", target = aSP.class, method = "Heb(Lcom/bitwig/graphics/ijY;)V", at = At.ENTRY)
    public static void drawPointsStart(@This aSP widget, @Arg(0) ijY g) {
        layer = null;
        try {
            if (!(widget.WYl() instanceof rkd c)) return; // the curve it shows
            Instance in = instanceFor(c);
            if (in == null) return;
            Model m = drawing != null && drawing.curve == c ? drawing : in.model(c);
            Layer l = in.layer(widget, c, m);
            if (l == null) return;
            l.drawUnder(g);
            layer = l;
        } catch (Throwable t) {
            once("draw-layer", "drawing the modulate view failed", t);
        }
    }

    /** One of the curve's points, in order. */
    @Hook(id = "draw-curve-point", target = aSP.class, method = "Heb(Lcom/bitwig/graphics/ijY;)V",
          at = At.REPLACE_CALL, callOwner = aSP.class, call = "beI(Lcom/bitwig/graphics/ijY;LSZB;LSZB;DDZZ)V",
          occurrence = 1)
    public static void drawCurvePoint(aSP widget, ijY g, SZB color, SZB inner, double x, double y, boolean selected,
                                      boolean hovered) {
        Layer l = layer;
        if (l == null || l.widget != widget) {
            bitwigPoint(widget, g, color, inner, x, y, selected, hovered);
            return;
        }
        try {
            l.point(g, l.next++, color, inner, x, y, selected, hovered);
        } catch (Throwable t) {
            once("draw-curve-point", "drawing a point where it sounds failed", t);
            bitwigPoint(widget, g, color, inner, x, y, selected, hovered);
        }
    }

    /** The point Bitwig draws once more, on top (found by its place). */
    @Hook(id = "draw-curve-point-again", target = aSP.class, method = "Heb(Lcom/bitwig/graphics/ijY;)V",
          at = At.REPLACE_CALL, callOwner = aSP.class, call = "beI(Lcom/bitwig/graphics/ijY;LSZB;LSZB;DDZZ)V",
          occurrence = 2)
    public static void drawCurvePointAgain(aSP widget, ijY g, SZB color, SZB inner, double x, double y,
                                           boolean selected, boolean hovered) {
        Layer l = layer;
        int i = l == null || l.widget != widget ? -1 : l.pointAt(x, y);
        if (i < 0) {
            bitwigPoint(widget, g, color, inner, x, y, selected, hovered);
            return;
        }
        try {
            l.point(g, i, color, inner, x, y, selected, hovered);
        } catch (Throwable t) {
            once("draw-curve-point", "drawing a point where it sounds failed", t);
            bitwigPoint(widget, g, color, inner, x, y, selected, hovered);
        }
    }

    /**
     * A curve point as Bitwig draws it (bitwig.jar aSP.beI(ijY, SZB, SZB, D, D, Z, Z)): selected, a white halo
     * (20 %, radius 10 units); a disc in the curve's colour (radius 4); hovered, an inner disc (radius 3).
     */
    static void bitwigPoint(aSP widget, ijY g, SZB color, SZB inner, double x, double y, boolean selected,
                            boolean hovered) {
        if (selected) {
            g.beI(1.0, 1.0, 1.0, 0.2);
            g.Gef(x, y, (double) widget.wGt(10L));
            g.scr();
        }
        g.sCA(color);
        g.Gef(x, y, (double) widget.wGt(4L));
        g.scr();
        if (hovered) {
            g.sCA(inner);
            g.Gef(x, y, (double) widget.wGt(3L));
            g.scr();
        }
    }

    // ------------------------------------------------------------------ Bipolar, drawn as Bitwig draws it

    /*
     * Shape keeps its curve atom unipolar (Bipolar is done in shape_lag), so Bitwig's curve widget would
     * draw it as 0..1. Bitwig draws a bipolar curve atom (its value type e3A.Gef, -1..1) like this (bitwig.jar
     * aSP): the fill runs from the line to the type's zero (aSP.scr(ijY): VPu.aU_(), the middle) with the
     * gradient lightest there, and a point's value text (aSP.MgQ(DD) -> BBg(DD), the drag popup) reads -100 %
     * .. +100 %. The line, grid, handles and the value <-> y mapping (aSP.Gef(D) / sCA(D)) stay as they are: the
     * points' values are normalized 0..1 either way. So with Bipolar on, those three places get the bipolar type.
     */

    /** The fill's zero line. */
    @Hook(id = "fill-bipolar", target = aSP.class, method = "scr(Lcom/bitwig/graphics/ijY;)V",
          at = At.REPLACE_CALL, callOwner = aSP.class, call = "XzC()LVPu;", occurrence = 1)
    public static VPu fillValueType(aSP widget) {
        return shownValueType(widget);
    }

    /** A point's value as text: normalized -> plain. */
    @Hook(id = "text-bipolar", target = aSP.class, method = "MgQ(DD)Ljava/lang/String;",
          at = At.REPLACE_CALL, callOwner = aSP.class, call = "XzC()LVPu;", occurrence = 1)
    public static VPu textValueType(aSP widget) {
        return shownValueType(widget);
    }

    /** A point's value as text: plain -> "-50.0 %". */
    @Hook(id = "format-bipolar", target = aSP.class, method = "BBg(DD)Ljava/lang/String;",
          at = At.REPLACE_CALL, callOwner = aSP.class, call = "XzC()LVPu;", occurrence = 1)
    public static VPu formatValueType(aSP widget) {
        return shownValueType(widget);
    }

    /** The widget's value type; Bitwig's bipolar one when it shows a Shape curve with Bipolar on. */
    static VPu shownValueType(aSP widget) {
        VPu type = widget.vlg().CtA(); // what XzC() returns: the display element's value type
        try {
            if (widget.WYl() instanceof rkd curve) {
                Instance in = instanceFor(curve);
                if (in != null && in.bipolar != null && in.bipolar.Anf()) return e3A.Gef;
            }
        } catch (Throwable t) {
            once("bipolar-type", "reading Bipolar for the curve display failed", t);
        }
        return type;
    }

    /**
     * The curve as it is drawn: the targets applied at given amounts (MorphMath.morph, the engine's rule: exact here),
     * then Reverse and the height effects (CurveEffects).
     */
    static final class Model {
        final rkd curve;
        final List<IfL> points;
        /** The curve's points as drawn, and where they go (the same array when nothing moves). */
        final double[][] base, moved;
        /** The slots' curve effects (null: no height effect at work), their amounts, and Bipolar. */
        final int[] fxCodes;
        final double[] fxAmounts;
        final boolean bipolar;
        /** Reverse: the mirror image's weight (0: none, 1: flipped left to right). */
        final double flip;

        Model(rkd curve, List<IfL> points, double[][] base, double[][] moved, int[] fxCodes, double[] fxAmounts,
              boolean bipolar, double flip) {
            this.curve = curve;
            this.points = points;
            this.base = base;
            this.moved = moved;
            this.fxCodes = fxCodes;
            this.fxAmounts = fxAmounts;
            this.bipolar = bipolar;
            this.flip = flip;
        }

        /** The curve as it plays at x: the targets on Bitwig's own value, Reverse, then the height effects. */
        double value(double x, double native_) {
            return heights(flipped(x, morphed(x, native_)));
        }

        /** The morphed curve minus the curve as drawn, added to Bitwig's own value (as shape_fxheight adds it). */
        private double morphed(double x, double native_) {
            if (moved == base) return native_;
            double m = MorphMath.value(moved, x), b = MorphMath.value(base, x);
            return m == b ? native_ : clamp01(native_ + m - b);
        }

        /** Reverse (shape_fxheight.nitro): the value v at x blended with the morphed curve at 1 - x. */
        private double flipped(double x, double v) {
            if (flip <= 0.0) return v;
            double m = clamp01(MorphMath.value(moved, 1.0 - x));
            return (1.0 - flip) * v + flip * m;
        }

        /** The height effects, in slot order (shape_fxheight.nitro). */
        private double heights(double v) {
            return fxCodes == null ? v : CurveEffects.heights(v, fxCodes, fxAmounts, bipolar);
        }

        /**
         * The line's start at phase `from`, where the first pixel draws value(from, Bitwig's value in the start
         * point's segment). Unchanged by the targets there: the point's own value, as Bitwig draws it.
         */
        double startValue(obo point, double native_, double from) {
            int k = points.indexOf(point);
            if (k < 0) return heights(flipped(from, native_));
            double nativeAt = ((QZE) curve).beI(from, point.unz());
            double v = morphed(from, nativeAt);
            return heights(flipped(from, v == nativeAt ? native_ : v));
        }

        /**
         * A point a pixel steps over: its morphed value where it stayed in place, otherwise the morphed curve at
         * its phase (it has left this pixel, so its own value would draw a spike).
         */
        double vertexValue(obo point, double native_) {
            int k = points.indexOf(point);
            if (k < 0) return heights(native_);
            double x = base[k][0];
            if (moved == base) return heights(flipped(x, native_));
            return heights(flipped(x, moved[k][0] == x ? moved[k][1] : MorphMath.value(moved, x)));
        }
    }

    /** One pass of the editor's points layer (aSP.Heb): where each point is drawn, and the modulate view. */
    static final class Layer {
        final aSP widget;
        final Instance in;
        final int n, edit;
        /**
         * The points as drawn by Bitwig (their real places), and where this layer draws them: where they sound
         * in the curve drawn (modulate mode: the slots at their amounts now; while a drag or bend is held, the
         * slot at 100 %).
         */
        final double[][] base, shown;
        /** Modulate mode: the curve with the slot at 100 % (where the points stop), else null. */
        final double[][] view;
        /** Modulate mode: each point's target place in the slot (null: none), drawn as a handle. */
        final double[][] target;
        /** Modulate mode: the slot's target on each point / on the segment from it (-1: none). */
        final int[] pointTarget, shapeTarget;
        final boolean full;
        final double unit;
        /** The next point Bitwig draws (in order). */
        int next;

        Layer(aSP widget, Instance in, double[][] base, double[][] shown, double[][] view, double[][] target,
              int edit) {
            this.widget = widget;
            this.in = in;
            this.base = base;
            this.shown = shown;
            this.view = view;
            this.target = target;
            this.edit = edit;
            n = base.length;
            unit = widget.wGt(1000L) / 1000.0;
            pointTarget = new int[n];
            shapeTarget = new int[n];
            java.util.Arrays.fill(pointTarget, -1);
            java.util.Arrays.fill(shapeTarget, -1);
            if (edit >= 0) {
                for (int i = 0; i < n; i++) {
                    pointTarget[i] = in.targetOn(edit, i, POINT);
                    shapeTarget[i] = i + 1 < n ? in.targetOn(edit, i, SHAPE) : -1;
                }
            }
            full = edit >= 0 && in.count(edit) >= PER_SLOT;
        }

        double px(double phase) {
            return widget.BBg(phase);
        }

        double py(double value) {
            return widget.Gef(value);
        }

        /** The point Bitwig draws at (x, y) (its real place), or -1. */
        int pointAt(double x, double y) {
            for (int i = 0; i < n; i++) {
                if (Math.abs(px(base[i][0]) - x) < 0.5 && Math.abs(py(base[i][1]) - y) < 0.5) return i;
            }
            return -1;
        }

        /** Point i (Bitwig draws it at (x, y), its real place). */
        void point(ijY g, int i, SZB color, SZB inner, double x, double y, boolean selected, boolean hovered) {
            if (i < 0 || i >= n) {
                bitwigPoint(widget, g, color, inner, x, y, selected, hovered);
                return;
            }
            double sx = px(shown[i][0]), sy = py(shown[i][1]);
            boolean away = Math.abs(sx - x) > 2.0 || Math.abs(sy - y) > 2.0;
            if (edit < 0) {
                if (!away) {
                    bitwigPoint(widget, g, color, inner, x, y, selected, hovered);
                    return;
                }
                shadow(g, color, x, y, selected); // the real point: Bitwig's drag moves it here
                bitwigPoint(widget, g, color, inner, sx, sy, false, false);
                return;
            }
            if (away) shadow(g, color, x, y, false); // the real point, where the drawn curve has moved it from
            // the target: a handle (a faint point with the slot's dot)
            boolean handle = pointTarget[i] >= 0 && target[i] != null;
            double tx = handle ? px(target[i][0]) : sx, ty = handle ? py(target[i][1]) : sy;
            boolean apart = Math.abs(tx - sx) > 2.0 || Math.abs(ty - sy) > 2.0;
            // Bitwig's hover and selection mark what the mouse takes: the handle (research/PLAN-morph.md 15)
            bitwigPoint(widget, g, color, inner, sx, sy, selected && !apart, hovered && !apart);
            if (handle) {
                if (apart) {
                    shadow(g, color, tx, ty, selected);
                    if (hovered) disc(g, inner, tx, ty, (double) widget.wGt(3L));
                }
                disc(g, in.slotColor(edit), tx, ty, 2.6 * unit);
                if (isPicked(in, edit, pointTarget[i])) ring(g, WHITE, tx, ty, 6.0 * unit, 0.9 * unit);
            }
        }

        private void shadow(ijY g, SZB color, double x, double y, boolean selected) {
            if (selected) {
                g.beI(1.0, 1.0, 1.0, 0.2);
                g.Gef(x, y, (double) widget.wGt(10L));
                g.scr();
            }
            disc(g, alpha(color, 0.3f), x, y, (double) widget.wGt(4L));
        }

        /**
         * Modulate mode, under the points: the frame in the slot's colour, the curve as drawn (faint), dashed lines
         * from the points (segment middles) to their targets, dotted lines where a target stops (grey) or the drag
         * caught (slot colour), the rings where the slot can still take a target, the segment targets.
         */
        void drawUnder(ijY g) {
            if (edit < 0) return;
            SZB slot = in.slotColor(edit);
            SZB curveColor = widget.Xit(); // the curve's colour
            double left = px(0.0), right = px(1.0), top = py(1.0), bottom = py(0.0);
            g.sCA(slot);
            g.BBg(1.5 * unit);
            double inset = 0.75 * unit;
            g.Gef(left + inset, top + inset);
            g.beI(right - inset, top + inset);
            g.beI(right - inset, bottom - inset);
            g.beI(left + inset, bottom - inset);
            g.beI(left + inset, top + inset);
            g.wLf();
            g.sCA(alpha(curveColor, 0.3f));
            g.BBg(1.2 * unit);
            g.Gef(left, py(MorphMath.value(base, 0.0)));
            for (double x = left + 1.0; x <= right; x += 1.0) g.beI(x, py(MorphMath.value(base, widget.s_(x))));
            g.wLf();
            g.BBg(1.0 * unit);
            g.beI(new double[] {3.0 * unit, 2.5 * unit});
            g.sCA(slot);
            for (int i = 0; i < n; i++) {
                if (pointTarget[i] < 0 || target[i] == null) continue;
                g.Gef(px(base[i][0]), py(base[i][1]));
                g.beI(px(target[i][0]), py(target[i][1]));
                g.wLf();
            }
            for (int j = 0; j + 1 < n; j++) { // a segment target: from the segment's middle to its bent middle
                if (shapeTarget[j] < 0) continue;
                double bx = (base[j][0] + base[j + 1][0]) / 2.0, vx = (view[j][0] + view[j + 1][0]) / 2.0;
                g.Gef(px(bx), py(MorphMath.value(base, bx)));
                g.beI(px(vx), py(MorphMath.value(view, vx)));
                g.wLf();
            }
            g.beI(new double[] {2.0 * unit, 2.5 * unit});
            for (int i = 0; i < n; i++) {
                if (pointTarget[i] < 0 || target[i] == null || Math.abs(px(view[i][0]) - px(target[i][0])) <= 1.5) {
                    continue;
                }
                g.beI(0.75, 0.75, 0.75, 0.8);
                g.Gef(px(view[i][0]), top);
                g.beI(px(view[i][0]), bottom);
                g.wLf();
            }
            Drag d = drag;
            if (d != null && d.in == in && !Double.isNaN(d.caught)) {
                g.beI(new double[] {0.8 * unit, 2.0 * unit});
                g.sCA(slot);
                g.Gef(px(d.caught), top);
                g.beI(px(d.caught), bottom);
                g.wLf();
            }
            g.beI(new double[0]);
            for (int i = 0; i < n; i++) { // where a press makes a new target: the real point
                if (pointTarget[i] < 0 && !full) ring(g, slot, px(base[i][0]), py(base[i][1]), 6.5 * unit, 1.0 * unit);
            }
            for (int j = 0; j + 1 < n; j++) { // a segment target at its bent middle, the others on the curve drawn
                double[][] curve = shapeTarget[j] >= 0 ? view : shown;
                double mx = (curve[j][0] + curve[j + 1][0]) / 2.0;
                double x = px(mx), y = py(MorphMath.value(curve, mx));
                if (shapeTarget[j] >= 0) {
                    disc(g, slot, x, y, 2.6 * unit);
                    if (isPicked(in, edit, shapeTarget[j])) ring(g, WHITE, x, y, 4.8 * unit, 0.9 * unit);
                } else if (!full) {
                    ring(g, slot, x, y, 3.2 * unit, 0.9 * unit);
                }
            }
        }

        private static void disc(ijY g, SZB color, double x, double y, double radius) {
            g.sCA(color);
            g.Gef(x, y, radius);
            g.scr();
        }

        private static void ring(ijY g, SZB color, double x, double y, double radius, double width) {
            g.sCA(color);
            g.BBg(width);
            g.Gef(x, y, radius);
            g.wLf();
        }
    }

    static final SZB WHITE = new SZB(1.0f, 1.0f, 1.0f, 1.0f);

    /** A colour at `alpha` times its own opacity. */
    static SZB alpha(SZB color, float alpha) {
        return new SZB(color.MgQ(), color.BBg(), color.unz(), color.Anf() * alpha);
    }

    static double clamp01(double v) {
        return Math.max(0.0, Math.min(1.0, v));
    }

    static double clamp(double v, double lo, double hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    // ------------------------------------------------------------------ devices

    /** The Shape instance a curve point (or curve) belongs to, or null. */
    static Instance instanceFor(jyE object) {
        rkd curve = object instanceof rkd r ? r : (rkd) object.BBg(rkd.class); // nearest curve above it
        if (curve == null || NOT_OURS.containsKey(curve)) return null;
        Instance in = BY_CURVE.get(curve);
        if (in != null) {
            if (in.followPending) firstFollow(in);
            return in;
        }
        dZe module = (dZe) curve.BBg(dZe.class); // the device or modulator holding the curve
        if (module == null) return null;          // not attached yet: ask again later
        in = Instance.find(module, curve);
        if (in == null) {
            NOT_OURS.put(curve, Boolean.TRUE);
            return null;
        }
        BY_CURVE.put(curve, in);
        MOD.log("Shape curve found");
        firstFollow(in);
        return in;
    }

    /** The Shape instance of a device or modulator (by its curve atom CURVE), or null. */
    static Instance instanceForModule(dZe module) {
        for (List<?> list : childLists(module)) {
            for (Object child : list) {
                if (child instanceof mMZ atom && PLAYER_ID.equals(atom.az_())) {
                    rkd c = atom.iUU(); // its curve
                    return c == null ? null : instanceFor(c);
                }
            }
        }
        return null;
    }

    /** A module's child components and its other lists (whichever holds the parameters and atoms). */
    static List<List<?>> childLists(dZe module) {
        return List.of(module.ogS(), module.Ktd(), module.mYH(), module.aKN(), module.FyV());
    }

    /**
     * A curve loaded or shown for the first time: bring the slots to its points (by number) once the event that
     * made it is over (a draw pass or a load must not write). Nothing differs (a project as saved): no write, no
     * undo step. A device just being placed has no event queue yet (dZe.P_() null, live rev 21e: NPE): then on
     * the next call that finds this curve.
     */
    private static void firstFollow(Instance in) {
        dZe module = in.module.get();
        var events = module == null ? null : module.P_();
        if (events == null) {
            in.followPending = true;
            return;
        }
        in.followPending = false;
        events.runAsNextEvent(() -> {
            try {
                in.followInUndoStep();
            } catch (Throwable t) {
                once("first-follow", "bringing the slots to a loaded curve failed", t);
            }
            try {
                in.followSourceInUndoStep();
            } catch (Throwable t) {
                once("first-source", "following the note source and Per-voice failed", t);
            }
        });
    }

    static void once(String key, String message, Throwable t) {
        if (!LOGGED.add(key)) return;
        if (t == null) MOD.log(message);
        else MOD.log(message, t);
    }

    private static List<IfL> points(rkd curve) {
        List<IfL> out = new ArrayList<>();
        for (Object o : curve.Hqm()) { // the curve's points, in order
            if (o instanceof IfL p) out.add(p);
        }
        return out;
    }

    /** Parameter values to write, applied together (only those that differ). */
    private static final class Writes {
        final Map<xdh, Double> values = new LinkedHashMap<>();

        void put(xdh parameter, double value) {
            values.put(parameter, value);
        }

        double get(xdh parameter) {
            Double pending = values.get(parameter);
            return pending != null ? pending : parameter.Anf();
        }

        boolean changes() {
            for (Map.Entry<xdh, Double> e : values.entrySet()) {
                if (e.getKey().Anf() != e.getValue()) return true;
            }
            return false;
        }

        void apply() {
            boolean was = writing;
            writing = true;
            try {
                for (Map.Entry<xdh, Double> e : values.entrySet()) set(e.getKey(), e.getValue());
            } finally {
                writing = was;
            }
        }

        /** Sets a parameter as the user would (its gui value, clamped to its range), if it differs. */
        private static void set(xdh parameter, double value) {
            if (parameter.Anf() == value) return; // its value
            parameter.c_(value - parameter.GwM()); // change the gui value by the difference
        }
    }

    /** One Shape device: its curve and its mod parameters. */
    static final class Instance {
        private final WeakReference<rkd> curve;
        private final WeakReference<dZe> module;
        /** Per slot: its amount and its selector (M<n>_FX; null: a device from before the curve effects). */
        final xdh[] amt = new xdh[SLOTS];
        final xxu[] fx = new xxu[SLOTS];
        /** Per slot and target: M<n>T<j>_PT, BX, BY, EX, EY, DC. */
        final xdh[][] tpt = new xdh[SLOTS][PER_SLOT], tbx = new xdh[SLOTS][PER_SLOT], tby = new xdh[SLOTS][PER_SLOT],
                tex = new xdh[SLOTS][PER_SLOT], tey = new xdh[SLOTS][PER_SLOT], tdc = new xdh[SLOTS][PER_SLOT];
        /** The engine parts' inputs (MP<p>_KP0..8, KC0..4, TG0..7, TC0..2: MorphMath.partInputs' order). */
        final xdh[][] engine = new xdh[MorphMath.PARTS][MorphMath.INPUTS];
        /** Modulate mode (MP_EDIT) and its slot (MP_SLOT: 1..4, 0 none). */
        final cbF edit;
        final xdh editSlotParam;
        final cbF bipolar;
        /** Each target's point (a segment target: the point its segment starts at), as of the last follow. */
        @SuppressWarnings({"unchecked", "rawtypes"})
        private final WeakReference<IfL>[][] at = new WeakReference[SLOTS][PER_SLOT];
        /** The curve's points at the last follow: if none of them is left, a new curve was loaded. */
        private Set<IfL> known = Collections.newSetFromMap(new WeakHashMap<>());
        /** The first follow is still to be queued (the device had no event queue yet). */
        private volatile boolean followPending;
        /** Timing: Trigger, the loop markers' places, Ping-pong (null: a device from before the Trigger modes). */
        final xxu trigger;
        final xdh loopStart, loopEnd, pingpong;
        /** For the playhead dot: the play mode, the hold point's place (null: a device from before them). */
        final xdh playMode, holdAt;
        /** The curve atoms: the player (CURVE, the curve edited), the lookup and the mirror (copies), or null. */
        private final WeakReference<mMZ> player, lookup, mirror;
        /** Trigger's button and the switch its clicks flip (null: a device from before the Fire button). */
        final cbF fire, fireTap;
        /** LFO's Transport Sync button (null: a device from before it). */
        final cbF sync;
        /** A note source other than Device Notes chosen; Per-voice to turn back on (null: a device from before them). */
        final cbF extNotes, pvRestore;
        /** The slots' dots seen so far (redrawn when the curve as it sounds changes). */
        final Set<aUl> dots = Collections.newSetFromMap(new WeakHashMap<>());
        /** The slots' colours as Bitwig draws their dots (null: not seen yet). */
        private final SZB[] colors = new SZB[SLOTS];

        private Instance(rkd curve, dZe module, Map<String, Object> found) {
            this.curve = new WeakReference<>(curve);
            this.module = new WeakReference<>(module);
            trigger = found.get("TRIGGER") instanceof xxu t ? t : null;
            loopStart = found.get("LOOP_START") instanceof xdh a ? a : null;
            loopEnd = found.get("LOOP_END") instanceof xdh b ? b : null;
            pingpong = found.get("LFO_PINGPONG") instanceof xdh c ? c : null;
            playMode = found.get("PLAY_MODE") instanceof xdh d ? d : null;
            holdAt = found.get("HOLD_AT") instanceof xdh e ? e : null;
            player = new WeakReference<>(found.get(PLAYER_ID) instanceof mMZ m ? m : null);
            lookup = new WeakReference<>(found.get(LOOKUP_ID) instanceof mMZ m ? m : null);
            mirror = new WeakReference<>(found.get(MIRROR_ID) instanceof mMZ m ? m : null);
            cbF tap = found.get(FIRE_TAP_ID) instanceof cbF t2 ? t2 : null;
            fire = tap != null && found.get(FIRE_ID) instanceof cbF f2 ? f2 : null;
            fireTap = tap;
            sync = found.get(SYNC_ID) instanceof cbF s2 ? s2 : null;
            extNotes = found.get(EXT_ID) instanceof cbF e2 ? e2 : null;
            pvRestore = found.get(PV_ID) instanceof cbF p2 ? p2 : null;
            for (int s = 0; s < SLOTS; s++) {
                String p = "M" + (s + 1);
                amt[s] = (xdh) found.get(p + "_AMT");
                fx[s] = found.get(p + "_FX") instanceof xxu f ? f : null;
                for (int j = 0; j < PER_SLOT; j++) {
                    String t = p + "T" + (j + 1) + "_";
                    tpt[s][j] = (xdh) found.get(t + "PT");
                    tbx[s][j] = (xdh) found.get(t + "BX");
                    tby[s][j] = (xdh) found.get(t + "BY");
                    tex[s][j] = (xdh) found.get(t + "EX");
                    tey[s][j] = (xdh) found.get(t + "EY");
                    tdc[s][j] = (xdh) found.get(t + "DC");
                    at[s][j] = new WeakReference<>(null);
                }
            }
            for (int p = 0; p < MorphMath.PARTS; p++) {
                List<String> ids = engineIds(p);
                for (int i = 0; i < MorphMath.INPUTS; i++) engine[p][i] = (xdh) found.get(ids.get(i));
            }
            bipolar = found.get("BIPOLAR") instanceof cbF b ? b : null;
            edit = (cbF) found.get("MP_EDIT");
            editSlotParam = (xdh) found.get("MP_SLOT");
            for (int s = 0; s < SLOTS; s++) AMOUNTS.put(amt[s], new Owner(new WeakReference<>(this), s));
        }

        /** Engine part p's parameter ids, in MorphMath.partInputs' order. */
        static List<String> engineIds(int p) {
            String part = "MP" + (p + 1) + "_";
            List<String> ids = new ArrayList<>(MorphMath.INPUTS);
            for (int i = 0; i < MorphMath.KEYS; i++) ids.add(part + "KP" + i);
            for (int j = 0; j < (MorphMath.KEYS + 1) / 2; j++) ids.add(part + "KC" + j);
            for (int t = 0; t < MorphMath.TARGETS; t++) ids.add(part + "TG" + t);
            for (int m = 0; m < 3; m++) ids.add(part + "TC" + m);
            return ids;
        }

        static Instance find(dZe module, rkd curve) {
            Map<String, Object> found = new java.util.HashMap<>();
            // child components and the module's other lists (whichever holds the parameters)
            for (List<?> list : childLists(module)) {
                for (Object child : list) {
                    if (child instanceof OMh atom) {
                        String id = atom.az_(); // preset identifier
                        if (id != null && (id.startsWith("M") || TIMING_IDS.contains(id))) found.put(id, child);
                    } else if (child instanceof mMZ atom) {
                        String id = atom.az_(); // a curve atom's preset identifier
                        if (PLAYER_ID.equals(id) || LOOKUP_ID.equals(id) || MIRROR_ID.equals(id)) found.put(id, child);
                    }
                }
            }
            // The lookup's and the mirror's curves are copies kept here, not the curve the user edits.
            for (String copyId : List.of(LOOKUP_ID, MIRROR_ID)) {
                if (found.get(copyId) instanceof mMZ copy && (copy.iUU() == curve || copy.G1p() == curve)) return null;
            }
            List<String> decimals = new ArrayList<>();
            for (int s = 1; s <= SLOTS; s++) {
                decimals.add("M" + s + "_AMT");
                for (int j = 1; j <= PER_SLOT; j++) {
                    for (String key : List.of("PT", "BX", "BY", "EX", "EY", "DC")) decimals.add("M" + s + "T" + j + "_" + key);
                }
            }
            for (int p = 0; p < MorphMath.PARTS; p++) decimals.addAll(engineIds(p));
            decimals.add("MP_SLOT");
            for (String id : decimals) {
                if (!(found.get(id) instanceof xdh)) return null;
            }
            if (!(found.get("MP_EDIT") instanceof cbF)) return null;
            return new Instance(curve, module, found);
        }

        /** Modulate mode is on (MP_EDIT). */
        boolean editing() {
            return edit.Anf(); // its value
        }

        /** The device is still there (its curve and module not collected). */
        boolean alive() {
            return curve.get() != null && module.get() != null;
        }

        /** The slot in modulate mode (a Morph slot), or -1: the play view. */
        int editSlot() {
            if (!editing()) return -1;
            int s = (int) Math.round(editSlotParam.Anf()) - 1;
            return s >= 0 && s < SLOTS && effect(s) == CurveEffects.MORPH ? s : -1;
        }

        /** Slot s's curve effect (CurveEffects codes: Off, Morph or an effect). */
        int effect(int s) {
            return fx[s] == null ? CurveEffects.NONE : fx[s].unz(); // its value
        }

        double amount(int s) {
            return amt[s].odI().getDoubleValue(); // modulated amount
        }

        // ---- targets

        private static int kindOf(double target) {
            return target > 0.5 ? POINT : target < -0.5 ? SHAPE : NONE;
        }

        /** Target j of slot s: NONE, POINT or SHAPE. */
        int kind(int s, int j, Writes w) {
            return kindOf(value(tpt[s][j], w));
        }

        /** Its point's number (a segment target: the point its segment starts at). */
        int number(int s, int j, Writes w) {
            return (int) Math.round(Math.abs(value(tpt[s][j], w))) - 1;
        }

        private static double value(xdh parameter, Writes w) {
            return w == null ? parameter.Anf() : w.get(parameter);
        }

        /** How many targets slot s has. */
        int count(int s) {
            return count(s, null);
        }

        int count(int s, Writes w) {
            int c = 0;
            for (int j = 0; j < PER_SLOT; j++) {
                if (kind(s, j, w) != NONE) c++;
            }
            return c;
        }

        /** Slot s's target of this kind on point (segment) k, or -1. */
        int targetOn(int s, int k, int kind) {
            for (int j = 0; j < PER_SLOT; j++) {
                if (kind(s, j, null) == kind && number(s, j, null) == k) return j;
            }
            return -1;
        }

        /** Slot s's first free target, or -1 (it has 4). */
        int freeTarget(int s) {
            for (int j = 0; j < PER_SLOT; j++) {
                if (kind(s, j, null) == NONE) return j;
            }
            return -1;
        }

        /** The curve's points: per point its phase, value and curvature. */
        static double[][] curvePoints(List<IfL> pts) {
            double[][] out = new double[pts.size()][];
            for (int i = 0; i < out.length; i++) {
                IfL p = pts.get(i);
                out[i] = new double[] {p.MgQ(), p.beI(), p.BBg()}; // phase, value, curvature
            }
            return out;
        }

        /**
         * The Morph slots' targets on the curve's points (`where` gets each one's slot and target number), as the
         * engine and the drawing use them.
         */
        List<Target> targets(int count, Writes w, List<int[]> where) {
            List<Target> out = new ArrayList<>();
            for (int s = 0; s < SLOTS; s++) {
                if (effect(s) != CurveEffects.MORPH) continue;
                for (int j = 0; j < PER_SLOT; j++) {
                    int kind = kind(s, j, w), k = number(s, j, w);
                    if (kind == NONE || k < 0 || k >= count || kind == SHAPE && k + 1 >= count) continue;
                    if (kind == POINT) {
                        out.add(Target.point(s, k, value(tex[s][j], w) - value(tbx[s][j], w),
                                value(tey[s][j], w) - value(tby[s][j], w)));
                    } else {
                        out.add(Target.bend(s, k, value(tdc[s][j], w)));
                    }
                    if (where != null) where.add(new int[] {s, j});
                }
            }
            return out;
        }

        /** A new target of slot s on point (segment) k still lets the engine hold every target. */
        boolean fitsWith(int count, int s, int k, boolean shape) {
            List<Target> list = targets(count, null, null);
            list.add(shape ? Target.bend(s, k, 0.0) : Target.point(s, k, 0.0, 0.0));
            return MorphMath.plan(count, list) != null;
        }

        /** Every target brought to the curve's points, the engine's parameters written. */
        void follow() {
            rkd c = curve.get();
            if (c == null) return;
            Writes w = new Writes();
            followInto(c, w);
            w.apply();
            selectorsOff();
            copyToLookup(c);
        }

        /** follow(), in an undo step of its own if anything changes. */
        void followInUndoStep() {
            rkd c = curve.get();
            dZe m = module.get();
            if (c == null || m == null) return;
            Writes w = new Writes();
            followInto(c, w);
            if (!w.changes() && !lookupDiffers(c) && dropped.isEmpty()) return;
            boolean started = m.beI("Shape: Follow Curve"); // opens an undo step (false: one is open)
            try {
                w.apply();
                selectorsOff();
                copyToLookup(c);
            } finally {
                if (started) m.xgz(); // closes it
            }
        }

        /** Slots followInto left without targets (their points are gone): their selectors go to Off after the writes. */
        private final List<Integer> dropped = new ArrayList<>();

        private void selectorsOff() {
            for (int s : dropped) setEffect(s, CurveEffects.NONE);
            dropped.clear();
        }

        private void followInto(rkd c, Writes w) {
            dropped.clear();
            List<IfL> pts = points(c);
            boolean edited = false;
            for (IfL p : pts) {
                if (known.contains(p)) {
                    edited = true;
                    break;
                }
            }
            for (int s = 0; s < SLOTS; s++) {
                int had = count(s, w);
                for (int j = 0; j < PER_SLOT; j++) {
                    int kind = kind(s, j, w);
                    if (kind == NONE) {
                        at[s][j] = new WeakReference<>(null);
                        continue;
                    }
                    IfL p = resolve(s, j, pts, edited, w);
                    if (p == null || kind == SHAPE && pts.indexOf(p) + 1 >= pts.size() || sameAsEarlier(s, j, p, kind, w)) {
                        clearTarget(s, j, w); // its point is gone (deleted, or not on the loaded curve)
                        continue;
                    }
                    at[s][j] = new WeakReference<>(p);
                    if (kind == POINT) placePoint(s, j, p, pts, Double.NaN, Double.NaN, w);
                    else placeShape(s, j, p, pts, value(tdc[s][j], w), w);
                }
                if (had > 0 && count(s, w) == 0 && effect(s) == CurveEffects.MORPH && editSlot() != s) dropped.add(s);
            }
            keys(pts, w);
            markers(c, pts, w);
            Set<IfL> now = Collections.newSetFromMap(new WeakHashMap<>());
            now.addAll(pts);
            known = now;
        }

        /**
         * Target j of slot s on the curve: the point it had (if still there), else by its number (a newly loaded
         * curve). `edited`: the curve was edited, not replaced, so a target whose point is gone has no point.
         */
        private IfL resolve(int s, int j, List<IfL> pts, boolean edited, Writes w) {
            IfL p = at[s][j].get();
            if (p != null && pts.contains(p)) return p;
            if (p != null && edited) return null;
            int k = number(s, j, w);
            return k >= 0 && k < pts.size() ? pts.get(k) : null;
        }

        /** An earlier target of the same slot already sits there (one per point and kind). */
        private boolean sameAsEarlier(int s, int j, IfL p, int kind, Writes w) {
            for (int i = 0; i < j; i++) {
                if (at[s][i].get() == p && kind(s, i, w) == kind) return true;
            }
            return false;
        }

        /**
         * Point target j of slot s on point p. Its place goes to (endX, endY), or (NaN) keeps its way from the
         * point (the point moved, or the curve was loaded); anywhere in 0..1, past the neighbours too (it stops
         * there when it plays). The first point only moves up and down.
         */
        private void placePoint(int s, int j, IfL p, List<IfL> pts, double endX, double endY, Writes w) {
            int k = pts.indexOf(p);
            double px = p.MgQ(), py = p.beI(); // phase, value
            double tx = Double.isNaN(endX) ? px + (w.get(tex[s][j]) - w.get(tbx[s][j])) : endX;
            double ty = Double.isNaN(endY) ? py + (w.get(tey[s][j]) - w.get(tby[s][j])) : endY;
            w.put(tpt[s][j], k + 1);
            w.put(tbx[s][j], px);
            w.put(tby[s][j], py);
            w.put(tex[s][j], k == 0 ? px : clamp01(tx));
            w.put(tey[s][j], clamp01(ty));
            w.put(tdc[s][j], 0.0);
        }

        /** Segment target j of slot s on the segment from point p: curvature change `dc`; its dot halfway across. */
        private void placeShape(int s, int j, IfL p, List<IfL> pts, double dc, Writes w) {
            int k = pts.indexOf(p);
            IfL q = pts.get(k + 1);
            double c = p.BBg(), d = clamp(dc, -2.0, 2.0);
            double target = clamp(c + d, -1.0, 1.0);
            double middle = (p.MgQ() + q.MgQ()) / 2.0;
            w.put(tpt[s][j], -(k + 1));
            w.put(tbx[s][j], middle);
            w.put(tby[s][j], MorphMath.halfway(p.beI(), q.beI(), c));
            w.put(tex[s][j], middle);
            w.put(tey[s][j], MorphMath.halfway(p.beI(), q.beI(), target));
            w.put(tdc[s][j], d);
        }

        /** Target j of slot s removed. */
        private void clearTarget(int s, int j, Writes w) {
            w.put(tpt[s][j], 0.0);
            w.put(tbx[s][j], 0.5);
            w.put(tby[s][j], 0.5);
            w.put(tex[s][j], 0.5);
            w.put(tey[s][j], 0.5);
            w.put(tdc[s][j], 0.0);
            at[s][j] = new WeakReference<>(null);
        }

        /** Every target of slot s removed; its amount back to 0 unless `keepAmount`. */
        private void clearSlot(int s, Writes w, boolean keepAmount) {
            for (int j = 0; j < PER_SLOT; j++) clearTarget(s, j, w);
            if (!keepAmount) w.put(amt[s], 0.0);
        }

        /**
         * The engine parts' inputs (MorphMath.engineInputs). Targets the engine cannot hold (after an edit of the
         * curve joined two stretches: say a still point between them was deleted) go, the last ones first.
         */
        private void keys(List<IfL> pts, Writes w) {
            double[][] base = curvePoints(pts);
            List<int[]> where = new ArrayList<>();
            List<Target> list = targets(pts.size(), w, where);
            double[][] inputs = MorphMath.engineInputs(base, list);
            while (inputs == null && !list.isEmpty()) {
                int[] last = where.remove(where.size() - 1);
                list.remove(list.size() - 1);
                clearTarget(last[0], last[1], w);
                MOD.log("M" + (last[0] + 1) + ": a target went (the engine can't hold that many in a row)");
                inputs = MorphMath.engineInputs(base, list);
            }
            if (inputs == null) inputs = MorphMath.engineInputs(base, List.of());
            for (int p = 0; p < MorphMath.PARTS; p++) {
                for (int i = 0; i < MorphMath.INPUTS; i++) w.put(engine[p][i], inputs[p][i]);
            }
        }

        // ---- timing (Trigger modes)

        boolean timed() {
            return trigger != null && loopStart != null && loopEnd != null && pingpong != null;
        }

        boolean isPlayer(mMZ atom) {
            return atom != null && atom == player.get();
        }

        /** Runs an edit inside the open undo step, or in one of its own when none is open. */
        void inStep(String title, Runnable edit) {
            dZe m = module.get();
            if (m == null) return;
            boolean started = m.beI(title); // opens an undo step (false: one is open: the edit joins it)
            try {
                edit.run();
            } finally {
                if (started) m.xgz(); // closes it
            }
        }

        /**
         * The loop markers' places on the curve (curve units) and Ping-pong, for the engine's LFO modes; the play
         * mode (0 One-shot, 1 Hold, 2 Loop, 3 Ping-pong) and the hold point's place, for the playhead dot.
         */
        private void markers(rkd c, List<IfL> pts, Writes w) {
            if (!timed() || pts.isEmpty()) return;
            int first = c.nhI(), last = c.XUO(); // the loop markers' point numbers (255: none)
            double from = (first >= 0 && first < pts.size() ? pts.get(first) : pts.get(0)).MgQ();
            double to = (last >= 0 && last < pts.size() ? pts.get(last) : pts.get(pts.size() - 1)).MgQ();
            w.put(loopStart, clamp01(from));
            w.put(loopEnd, clamp01(Math.max(from, to)));
            mMZ p = player.get();
            RnT mode = p == null ? null : p.XnJ(); // the play mode
            w.put(pingpong, mode == RnT.MgQ ? 1.0 : 0.0);
            if (playMode != null && mode != null) {
                w.put(playMode, mode == RnT.Gef ? 1.0 : mode == RnT.sCA ? 2.0 : mode == RnT.MgQ ? 3.0 : 0.0);
            }
            if (holdAt != null) {
                int hold = c.JTf(); // the hold point's number (255: none: hold at the end)
                w.put(holdAt, hold >= 0 && hold < pts.size() ? clamp01(pts.get(hold).MgQ()) : 1.0);
            }
        }

        /**
         * With Trigger Free or Transport, One-shot and Hold give way to Loop (an LFO loops). With Trigger
         * (the Fire button, user 2026-12-13: "only one-shot"), every play mode gives way to One-shot.
         */
        void loopForLfo() {
            if (!timed()) return;
            int mode = trigger.unz(); // Trigger
            if (mode != LFO_FREE && mode != LFO_SYNC && mode != TRIGGER_FIRE) return;
            mMZ p = player.get();
            if (p == null) return;
            RnT now = p.XnJ(); // the play mode
            RnT wanted;
            if (mode == TRIGGER_FIRE) {
                if (now == RnT.beI) return; // One-shot already
                wanted = RnT.beI;
            } else {
                if (now != RnT.beI && now != RnT.Gef) return; // One-shot, Hold
                wanted = RnT.sCA; // Loop
            }
            boolean was = writing;
            writing = true;
            try {
                p.MgQ(wanted); // as the mode buttons set it
            } finally {
                writing = was;
            }
            MOD.log("Trigger " + TRIGGER_NAMES[mode] + ": play mode set to " + (wanted == RnT.beI ? "One-shot" : "Loop"));
        }

        // ---- the one Trigger selector (the note chooser)

        /** The note chooser widgets showing this device: relabelled when Trigger changes (also by undo). */
        private final Set<dDu> choosers = Collections.newSetFromMap(new WeakHashMap<>());
        private boolean triggerListening;

        void chooserShown(dDu chooser) {
            choosers.add(chooser);
            if (triggerListening || trigger == null) return;
            triggerListening = true;
            trigger.Bqk(event -> { // Trigger's value changed
                for (dDu c : List.copyOf(choosers)) {
                    if (c != null) relabel(c);
                }
            });
        }

        /**
         * Trigger chosen in the note chooser's menu: one undo step (LFO with One-shot / Hold also sets Loop). LFO
         * picked on a saved Transport (2): LFO with Transport Sync on, so it keeps following the song.
         */
        void chooseTrigger(int value) {
            if (trigger == null || !alive()) return;
            boolean fromTransport = value == LFO_FREE && trigger.unz() == LFO_SYNC && sync != null;
            if (fromTransport) {
                inStep("Shape: Trigger LFO", () -> {
                    setSwitch(sync, true);
                    setTrigger(LFO_FREE);
                });
                return;
            }
            inStep("Shape: Trigger " + TRIGGER_NAMES[value], () -> setTrigger(value));
        }

        /**
         * The Transport Sync button was set (a click: its undo step is open). A saved Transport (2) plays synced
         * whatever the button shows; it becomes LFO (1), so from now on the button decides.
         */
        void syncClicked() {
            if (trigger != null && trigger.unz() == LFO_SYNC) setTrigger(LFO_FREE);
        }

        /** Sets Trigger as its popup would (Bitwig's setter: the undo action; the indexed-value hook follows). */
        void setTrigger(int value) {
            if (trigger.unz() != value) trigger.beI(value);
        }

        /** A click turned Fire on: Fire back off and FIRE_TAP flipped, in the click's undo step (one press). */
        void fireClicked() {
            if (fire == null || fireTap == null) return;
            setSwitch(fire, false);
            setSwitch(fireTap, !fireTap.Anf());
        }

        // ---- Per-voice and the note source (2026-12-20)

        /*
         * Bitwig runs a per-voice modulator only inside voices, and voices exist only while the device's own notes
         * play: per voice the LFO, the Fire button and a chosen note source did nothing without a device note, and
         * every device note made a new voice whose curve started (live 2026-12-20). They run one curve for the
         * whole device: picking LFO or Trigger, or a note source other than Device Notes, turns Bitwig's Per-voice
         * off (in the same undo step, as the Inspector's own line sets it) and PV_RESTORE notes that it was on;
         * Note on Device Notes turns it back on. Scan keeps Per-voice as it is (a per-voice modulator on the Scan
         * knob scans per voice). Per-voice turned on by hand in LFO or Trigger stays on until the next pick.
         * EXT_NOTES tells the engine that a source is chosen, so only its notes trigger.
         */

        /** Bitwig's modulator holding this device (its Per-voice line), or null. */
        QFr modulator() {
            dZe m = module.get();
            Object q = m == null ? null : m.BBg(QFr.class);
            if (!(q instanceof QFr r)) {
                once("modulator", "no modulator above a Shape device: Per-voice left alone", null);
                return null;
            }
            return r;
        }

        /** The note chooser's routing (the note sidechain's), or null. */
        jN routing() {
            dZe m = module.get();
            if (m == null) return null;
            for (List<?> list : childLists(m)) {
                for (Object child : list) {
                    if (child instanceof NIJ n) return n.DIi();
                }
            }
            return null;
        }

        /** LFO, Trigger, and Note from a chosen source: one curve for the whole device, never per voice. */
        static boolean oneCopy(int mode, boolean external) {
            return mode == LFO_FREE || mode == LFO_SYNC || mode == TRIGGER_FIRE || (mode == NOTES && external);
        }

        /** Per-voice as Trigger and the note source want it (inside an open undo step). */
        void followVoices() {
            if (trigger == null || pvRestore == null) return;
            QFr q = modulator();
            if (q == null) return;
            int mode = trigger.unz(); // Trigger
            boolean external = extNotes != null && extNotes.Anf();
            if (oneCopy(mode, external)) {
                if (!q.rcd()) return; // Per-voice off already
                q.XUO(false);         // as the Inspector's line sets it (joins the open undo step)
                setSwitch(pvRestore, true);
                MOD.log("Per-voice off: " + (mode == NOTES ? "note source chosen" : "Trigger " + mode));
            } else if (pvRestore.Anf()) {
                setSwitch(pvRestore, false);
                if (!q.rcd() && q.dvk()) { // possible: a polyphonic device
                    q.XUO(true);
                    MOD.log("Per-voice back on: Trigger " + mode);
                }
            }
        }

        /** A note source was picked in the chooser (inside its undo step): EXT_NOTES (null source: Device Notes). */
        void sourceChosen(boolean external) {
            if (extNotes != null) setSwitch(extNotes, external);
        }

        /**
         * A device loaded or shown for the first time: EXT_NOTES as the chooser's routing says (a project from
         * before it) and Per-voice as Trigger wants it (a project saved per voice in LFO), in an undo step of its
         * own only if anything changes.
         */
        void followSourceInUndoStep() {
            if (trigger == null || extNotes == null || pvRestore == null) return;
            jN r = routing();
            boolean external = r != null ? r.BZt() != null : extNotes.Anf(); // its source (null: Device Notes)
            QFr q = modulator();
            boolean voicesOff = q != null && q.rcd() && oneCopy(trigger.unz(), external);
            if (extNotes.Anf() == external && !voicesOff) return;
            inStep("Shape: Trigger Settings", () -> {
                setSwitch(extNotes, external);
                followVoices();
            });
        }

        /** The copies' curves (the lookup's, the mirror's) that exist. */
        private List<rkd> copies() {
            List<rkd> out = new ArrayList<>(2);
            for (WeakReference<mMZ> ref : List.of(lookup, mirror)) {
                mMZ atom = ref.get();
                rkd l = atom == null ? null : atom.iUU();
                if (l != null) out.add(l);
            }
            return out;
        }

        /** A copy differs from the curve. */
        private boolean lookupDiffers(rkd c) {
            for (rkd l : copies()) {
                if (copyDiffers(l, c)) return true;
            }
            return false;
        }

        /** The copy l differs from the curve (number of points, places, values, shapes). */
        private boolean copyDiffers(rkd l, rkd c) {
            if (l == null || l == c) return false;
            List<IfL> a = points(c), b = points(l);
            if (a.size() != b.size()) return true;
            for (int i = 0; i < a.size(); i++) {
                IfL p = a.get(i), q = b.get(i);
                if (p.MgQ() != q.MgQ() || p.beI() != q.beI() || p.BBg() != q.BBg()) return true;
            }
            return false;
        }

        /** The lookup and the mirror get a copy of the curve (inside the open undo step). */
        private void copyToLookup(rkd c) {
            for (rkd l : copies()) copyTo(l, c);
        }

        /**
         * A copy of the curve into l: as many points (added at the end or removed from the end), then every
         * point's place, value and shape. Each point object gets one point's values, so the copy is right however
         * the copy orders its points meanwhile.
         */
        private void copyTo(rkd l, rkd c) {
            if (l == null || l == c || !copyDiffers(l, c)) return;
            boolean was = writing;
            writing = true;
            try {
                List<IfL> source = points(c);
                for (int guard = 0; points(l).size() < source.size() && guard < 256; guard++) {
                    l.MgQ(1.0, 0.0); // adds a point (phase, value), at the end
                }
                for (int guard = 0; points(l).size() > source.size() && guard < 256; guard++) {
                    l.sCA(points(l).size() - 1); // removes the last point
                }
                for (int pass = 0; pass < 2 && copyDiffers(l, c); pass++) {
                    List<IfL> copy = points(l);
                    for (int i = 0; i < source.size() && i < copy.size(); i++) {
                        IfL from = source.get(i), to = copy.get(i);
                        to.ymo(from.MgQ()); // phase
                        to.unz(from.beI()); // value
                        to.iMb(from.BBg()); // curvature
                    }
                }
                if (copyDiffers(l, c)) once("lookup-copy", "a copy of the curve still differs", null);
            } finally {
                writing = was;
            }
        }

        // ---- edits (each inside the user's own edit, or an undo step of its own)

        /** Where target j of slot s on point k is drawn in modulate mode: its place (a point target), else the point's. */
        double[] drawnPlace(int s, int k, List<IfL> pts) {
            IfL p = pts.get(k);
            int j = s < 0 ? -1 : targetOn(s, k, POINT);
            if (j < 0) return new double[] {p.MgQ(), p.beI()};
            return new double[] {k == 0 ? p.MgQ() : tex[s][j].Anf(), tey[s][j].Anf()};
        }

        /** A drag starts on d.point in modulate mode: where it is drawn; its target (if it has one) is picked. */
        void startDrag(Drag d) {
            rkd c = curve.get();
            if (c == null) return;
            List<IfL> pts = points(c);
            int k = pts.indexOf(d.point);
            double[] place = drawnPlace(d.slot, k, pts);
            d.startX = place[0];
            d.startY = place[1];
            int j = targetOn(d.slot, k, POINT);
            if (j >= 0) pick(this, d.slot, j, null);
        }

        /**
         * The drag moved d.point to (phase, value) (the mouse; inside the drag's undo step): that is its target's
         * place. The target is made on the first move (refused when the slot has 4, or the engine could not hold
         * it). Sideways it catches at the other points' places (where they are drawn) and at its own, within CATCH.
         */
        void dragTarget(Drag d, double phase, double value) {
            if (d.refused) return;
            rkd c = curve.get();
            if (c == null) return;
            List<IfL> pts = points(c);
            int k = pts.indexOf(d.point), s = d.slot;
            if (k < 0) return;
            if (!d.moved) {
                if (phase == d.startX && value == d.startY) return; // not moved yet
                d.moved = true;
            }
            int j = targetOn(s, k, POINT);
            if (j < 0) {
                j = freeTarget(s);
                if (j < 0 || !fitsWith(pts.size(), s, k, false)) {
                    d.refused = true;
                    MOD.log("M" + (s + 1) + ": no new target there (" + (j < 0 ? "it has 4" : "the engine can't hold it")
                            + ")");
                    return;
                }
            }
            double px = d.point.MgQ(), py = d.point.beI();
            double rx = k == 0 ? px : clamp01(phase), ry = clamp01(value);
            d.caught = Double.NaN;
            if (k != 0 && d.widget != null) {
                double best = d.widget.wGt(CATCH), mouse = d.widget.BBg(rx);
                for (int i = 0; i < pts.size(); i++) {
                    double candidate = i == k ? px : drawnPlace(s, i, pts)[0];
                    double distance = Math.abs(d.widget.BBg(candidate) - mouse);
                    if (distance < best) {
                        best = distance;
                        d.caught = candidate;
                    }
                }
                if (!Double.isNaN(d.caught)) rx = d.caught;
            }
            Writes w = new Writes();
            at[s][j] = new WeakReference<>(d.point);
            placePoint(s, j, d.point, pts, rx, ry, w);
            keys(pts, w);
            w.apply();
            pick(this, s, j, null);
            redraw();
        }

        /** The drag ended: a target dragged back onto its point (caught there, within CATCH up or down) goes. */
        void dragDone(Drag d) {
            if (!d.moved || d.refused) return;
            rkd c = curve.get();
            if (c == null) return;
            List<IfL> pts = points(c);
            int k = pts.indexOf(d.point), j = k < 0 ? -1 : targetOn(d.slot, k, POINT);
            if (j < 0) return;
            int s = d.slot;
            boolean home = Math.abs(tex[s][j].Anf() - tbx[s][j].Anf()) < 1e-9 && (d.widget == null
                    || Math.abs(d.widget.Gef(tey[s][j].Anf()) - d.widget.Gef(tby[s][j].Anf())) < d.widget.wGt(CATCH));
            if (!home) return;
            Writes w = new Writes();
            clearTarget(s, j, w);
            keys(pts, w);
            w.apply();
            MOD.log("M" + (s + 1) + ": a target was dragged back onto its point and went");
        }

        /**
         * A bend moved side `side` of b to `curvature` (Bitwig's, from the segment's own): that change (from the
         * target's own change, if the segment is a target already) is the slot's shape target on that segment.
         */
        void bendTarget(Bend b, int side, double curvature) {
            IfL segment = b.segments[side];
            if (segment == null || b.refused[side]) return;
            rkd c = curve.get();
            if (c == null) return;
            List<IfL> pts = points(c);
            int k = pts.indexOf(segment), s = b.slot;
            if (k < 0 || k + 1 >= pts.size()) return; // the last point starts no segment
            double own = segment.BBg();
            if (b.target[side] < 0) {
                if (curvature == own) return; // not moved yet
                int j = targetOn(s, k, SHAPE);
                if (j < 0) {
                    j = freeTarget(s);
                    if (j < 0 || !fitsWith(pts.size(), s, k, true)) {
                        b.refused[side] = true;
                        MOD.log("M" + (s + 1) + ": no new target there (" + (j < 0 ? "it has 4" : "the engine can't hold it")
                                + ")");
                        return;
                    }
                    b.startDc[side] = 0.0;
                } else {
                    b.startDc[side] = tdc[s][j].Anf();
                }
                b.target[side] = j;
            }
            int j = b.target[side];
            Writes w = new Writes();
            at[s][j] = new WeakReference<>(segment);
            placeShape(s, j, segment, pts, b.startDc[side] + (curvature - own), w);
            keys(pts, w);
            w.apply();
            pick(this, s, j, null);
            redraw();
        }

        /** The bend ended: a segment bent back to its own shape is no target any more. */
        void bendDone(Bend b) {
            rkd c = curve.get();
            if (c == null) return;
            Writes w = new Writes();
            boolean any = false;
            for (int side = 0; side < 2; side++) {
                int j = b.target[side];
                if (j < 0 || kind(b.slot, j, null) != SHAPE || Math.abs(tdc[b.slot][j].Anf()) >= 0.01) continue;
                clearTarget(b.slot, j, w);
                any = true;
            }
            if (!any) return;
            keys(points(c), w);
            w.apply();
        }

        /**
         * Modulate mode: the point drawn under the mouse (within Bitwig's tolerances, curve units), of those the
         * slot can take (its targets; every point while it has fewer than 4), or null.
         */
        obo hit(rkd c, double phase, double value, double phaseTolerance, double valueTolerance) {
            int s = editSlot();
            List<IfL> pts = points(c);
            boolean full = s >= 0 && count(s) >= PER_SLOT;
            IfL best = null;
            double bestDistance = Double.MAX_VALUE;
            for (int i = 0; i < pts.size(); i++) {
                if (full && targetOn(s, i, POINT) < 0) continue;
                double[] place = drawnPlace(s, i, pts);
                double dx = Math.abs(place[0] - phase), dy = Math.abs(place[1] - value);
                if (dx > phaseTolerance || dy > valueTolerance) continue;
                double distance = (phaseTolerance > 0.0 ? dx / phaseTolerance : 0.0)
                        + (valueTolerance > 0.0 ? dy / valueTolerance : 0.0);
                if (distance < bestDistance) {
                    bestDistance = distance;
                    best = pts.get(i);
                }
            }
            return best;
        }

        /** The points as they sound now: every Morph slot at its modulated amount (MorphMath). */
        private double[][] currentView(List<IfL> pts) {
            double[] amounts = new double[SLOTS];
            for (int t = 0; t < SLOTS; t++) amounts[t] = effect(t) == CurveEffects.MORPH ? amount(t) : 0.0;
            return MorphMath.morph(curvePoints(pts), targets(pts.size(), null, null), amounts);
        }

        /**
         * Modulate mode: a drag or bend of this device's targets is held (it moved something). Only then the editor
         * shows the slot at 100 % (the target being set); let go, the curve is drawn as it sounds again.
         */
        boolean previewing() {
            Drag d = drag;
            Bend b = bend;
            return d != null && d.in == this && d.moved && !d.refused
                    || b != null && b.in == this && (b.target[0] >= 0 || b.target[1] >= 0);
        }

        /** The curve with the edit slot at 100 % (modulate mode), as MorphMath gives it. */
        private double[][] editView(int s, List<IfL> pts) {
            double[] amounts = new double[SLOTS];
            amounts[s] = 1.0;
            return MorphMath.morph(curvePoints(pts), targets(pts.size(), null, null), amounts);
        }

        /** A press in modulate mode at (x, y) (widget pixels): the slot's target drawn there is picked, else none. */
        void pickAt(aSP widget, rkd c, double x, double y) {
            int s = editSlot();
            if (s < 0) return;
            List<IfL> pts = points(c);
            double reach = widget.wGt(10L);
            for (int i = 0; i < pts.size(); i++) {
                int j = targetOn(s, i, POINT);
                if (j < 0) continue;
                double[] place = drawnPlace(s, i, pts);
                if (Math.hypot(widget.BBg(place[0]) - x, widget.Gef(place[1]) - y) < reach) {
                    pick(this, s, j, null);
                    return;
                }
            }
            int j = segmentTargetAt(widget, pts, s, x, y);
            if (j >= 0) pick(this, s, j, null);
        }

        /** The segment target of slot s whose middle is drawn at (x, y), or -1. */
        private int segmentTargetAt(aSP widget, List<IfL> pts, int s, double x, double y) {
            IfL segment = middleAt(widget, pts, s, x, y);
            return segment == null ? -1 : targetOn(s, pts.indexOf(segment), SHAPE);
        }

        /**
         * The segment (its first point) whose middle is drawn at (x, y) in modulate mode, or null: a segment target
         * at its bent middle (the slot at 100 %), the others on the curve as it sounds now (Layer.drawUnder).
         */
        private IfL middleAt(aSP widget, List<IfL> pts, int s, double x, double y) {
            if (pts.size() < 2) return null;
            double[][] view = editView(s, pts), now = currentView(pts);
            double best = widget.wGt(MIDDLE_HIT);
            IfL out = null;
            for (int j = 0; j + 1 < pts.size(); j++) {
                double[][] curve = targetOn(s, j, SHAPE) >= 0 ? view : now;
                double mx = (curve[j][0] + curve[j + 1][0]) / 2.0;
                double distance = Math.hypot(widget.BBg(mx) - x, widget.Gef(MorphMath.value(curve, mx)) - y);
                if (distance < best) {
                    best = distance;
                    out = pts.get(j);
                }
            }
            return out;
        }

        /**
         * A press at (x, y) in modulate mode lands on a segment middle the slot can bend (its target there, or a
         * ring while it has fewer than 4): that segment, else null.
         */
        IfL segmentAt(aSP widget, rkd c, double x, double y) {
            int s = editSlot();
            if (s < 0) return null;
            List<IfL> pts = points(c);
            IfL segment = middleAt(widget, pts, s, x, y);
            if (segment == null) return null;
            if (targetOn(s, pts.indexOf(segment), SHAPE) < 0 && count(s) >= PER_SLOT) return null;
            return segment;
        }

        /** Delete on a target: it goes (an undo step of its own); a slot left without targets goes to Off, except in modulate mode. */
        void removeTarget(int s, int j) {
            dZe m = module.get();
            rkd c = curve.get();
            if (m == null || c == null) return;
            boolean started = m.beI("Remove M" + (s + 1) + " Target");
            try {
                Writes w = new Writes();
                clearTarget(s, j, w);
                keys(points(c), w);
                w.apply();
                if (count(s) == 0 && editSlot() != s && effect(s) == CurveEffects.MORPH) setEffect(s, CurveEffects.NONE);
            } finally {
                if (started) m.xgz();
            }
            redraw();
        }

        /**
         * Slot s's selector (M<n>_FX) was set to `mode` by the user (inside the selector's undo step). Off: the slot
         * empties (the knob back to 0). Morph: modulate mode for this slot. A curve effect: its targets go (the
         * knob keeps its value).
         */
        void modeChosen(int s, int mode) {
            rkd c = curve.get();
            if (c == null) return;
            String name = mode >= 0 && mode < CurveEffects.NAMES.length ? CurveEffects.NAMES[mode] : "?";
            inStep("M" + (s + 1) + ": " + name, () -> {
                if (mode != CurveEffects.MORPH) {
                    Writes w = new Writes();
                    clearSlot(s, w, mode != CurveEffects.NONE);
                    keys(points(c), w);
                    w.apply();
                    if (editing() && Math.round(editSlotParam.Anf()) - 1 == s) leave();
                } else {
                    enterModulate(s);
                }
            });
            MOD.log("M" + (s + 1) + ": " + name);
            redraw();
        }

        /** Morph picked again in slot s's selector: its modulate mode (an undo step of its own). */
        void morphPickedAgain(int s) {
            if (editSlot() == s) return;
            inStep("M" + (s + 1) + ": Modulate", () -> enterModulate(s));
            MOD.log("M" + (s + 1) + ": modulate mode");
            redraw();
        }

        /** Modulate mode for slot s; a slot that was in it with no targets goes back to Off. */
        private void enterModulate(int s) {
            int before = editSlot();
            if (before >= 0 && before != s && count(before) == 0) setEffect(before, CurveEffects.NONE);
            Writes w = new Writes();
            w.put(editSlotParam, s + 1);
            w.apply();
            setSwitch(edit, true);
        }

        /** Modulate mode off; its slot goes back to Off if it has no targets. */
        private void leave() {
            int before = editSlot();
            Writes w = new Writes();
            w.put(editSlotParam, 0.0);
            w.apply();
            setSwitch(edit, false);
            if (before >= 0 && count(before) == 0) setEffect(before, CurveEffects.NONE);
        }

        /** Esc: modulate mode off, an undo step of its own. */
        void stopModulate() {
            dZe m = module.get();
            if (m == null) return;
            boolean started = m.beI(LEAVE_MODULATE);
            try {
                leave();
            } finally {
                if (started) m.xgz();
            }
            redraw();
        }

        /** Sets M<n>_FX as its selector would (joins the open undo step). */
        private void setEffect(int s, int code) {
            if (fx[s] == null || fx[s].unz() == code) return;
            boolean was = writing;
            writing = true;
            try {
                fx[s].beI(code);
            } finally {
                writing = was;
            }
        }

        private static void setSwitch(cbF parameter, boolean value) {
            boolean was = writing;
            writing = true;
            try {
                if (parameter.Anf() != value) parameter.BBg(value); // as the user sets it (joins the open undo step)
            } finally {
                writing = was;
            }
        }

        // ---- drawing

        /** The curve widgets showing this device's curve: redrawn when an amount or a target changes. */
        private final Set<aSP> widgets = Collections.newSetFromMap(new WeakHashMap<>());
        private boolean listening;

        void shownIn(aSP widget) {
            widgets.add(widget);
            if (listening) return;
            listening = true;
            NVD redraw = event -> redraw();
            List<JDx> properties = new ArrayList<>();
            for (int s = 0; s < SLOTS; s++) {
                properties.add(amt[s].odI()); // modulated value
                for (int j = 0; j < PER_SLOT; j++) {
                    for (xdh p : List.of(tpt[s][j], tex[s][j], tey[s][j], tdc[s][j])) properties.add(p.rw3()); // plain values
                }
            }
            properties.add(edit.GwM());
            properties.add(editSlotParam.rw3());
            if (bipolar != null) properties.add(bipolar.GwM());
            for (JDx property : properties) property.addListener(redraw);
            for (xxu effect : fx) {
                if (effect != null) effect.Bqk(event -> redraw()); // its value changed (a pick, an undo)
            }
        }

        void redraw() {
            for (aSP widget : List.copyOf(widgets)) {
                if (widget != null) widget.OCx(); // repaint
            }
            for (aUl dot : List.copyOf(dots)) {
                if (dot != null) repaint(dot);
            }
        }

        void learnColor(int s, SZB color) {
            if (color != null) colors[s] = color;
        }

        /** Slot s's colour: Bitwig's for its dots once one was drawn, else build.py's. */
        SZB slotColor(int s) {
            SZB c = colors[s];
            return c != null ? c : new SZB(SLOT_RGB[s][0], SLOT_RGB[s][1], SLOT_RGB[s][2], 1.0f);
        }

        /**
         * The curve as it is drawn: every Morph slot at its modulated amount; in the play view with the curve
         * effects too. In modulate mode, only while a drag or bend is held: the slot at 100 % and nothing else
         * (the target being set); let go, it snaps back to the curve as it sounds (user 2026-12-13). Null when
         * the curve is drawn as it is.
         */
        Model model(rkd c) {
            List<IfL> pts = points(c);
            double[][] base = curvePoints(pts);
            int edit = editSlot();
            boolean preview = edit >= 0 && previewing();
            double[] amounts = new double[SLOTS];
            for (int s = 0; s < SLOTS; s++) {
                if (effect(s) != CurveEffects.MORPH) continue;
                amounts[s] = preview ? (s == edit ? 1.0 : 0.0) : amount(s);
            }
            List<Target> targets = targets(pts.size(), null, null);
            boolean any = false;
            for (Target t : targets) any |= amounts[t.slot()] > 0.0;
            int[] codes = new int[SLOTS];
            double[] fxAmounts = new double[SLOTS];
            boolean heights = false;
            double flip = 0.0;
            if (edit < 0) {
                for (int s = 0; s < SLOTS; s++) {
                    codes[s] = effect(s);
                    if (!CurveEffects.isHeight(codes[s]) && codes[s] != CurveEffects.REVERSE) continue;
                    fxAmounts[s] = amount(s);
                    heights |= CurveEffects.isHeight(codes[s]) && fxAmounts[s] > 0.0;
                }
                flip = CurveEffects.flipWeight(codes, fxAmounts);
            }
            if (!any && !heights && flip <= 0.0) return null;
            return new Model(c, pts, base, any ? MorphMath.morph(base, targets, amounts) : base, heights ? codes : null,
                    fxAmounts, bipolar != null && bipolar.Anf(), flip);
        }

        /** The editor's points layer for this pass, or null (Bitwig's own points: nothing moves them). */
        Layer layer(aSP widget, rkd c, Model m) {
            List<IfL> pts = points(c);
            if (pts.isEmpty()) return null;
            int s = editSlot();
            double[][] base = curvePoints(pts);
            if (s < 0) return m == null || m.moved == m.base ? null : new Layer(widget, this, base, m.moved, null, null, -1);
            double[][] view = editView(s, pts);
            double[][] target = new double[pts.size()][];
            for (int i = 0; i < target.length; i++) target[i] = targetOn(s, i, POINT) >= 0 ? drawnPlace(s, i, pts) : null;
            return new Layer(widget, this, base, previewing() ? view : currentView(pts), view, target, s);
        }

        /**
         * Where target j of slot s sounds now (the play view: every Morph slot at its modulated amount): its
         * point's place, or a segment target's middle on the curve. Null: not drawn by us.
         */
        double[] dotAt(int s, int j) {
            rkd c = curve.get();
            int kind = kind(s, j, null);
            if (c == null || kind == NONE || effect(s) != CurveEffects.MORPH) return null;
            List<IfL> pts = points(c);
            int k = number(s, j, null);
            if (k < 0 || k >= pts.size() || kind == SHAPE && k + 1 >= pts.size()) return null;
            double[][] moved = currentView(pts);
            if (kind == POINT) return new double[] {moved[k][0], moved[k][1]};
            double x = (moved[k][0] + moved[k + 1][0]) / 2.0;
            return new double[] {x, MorphMath.value(moved, x)};
        }

        /**
         * Target j of slot s shares its point (segment) with other Morph slots: {its place among them, how many}
         * (in slot order), for the dot's pie slice. Null: it is alone.
         */
        int[] share(int s, int j) {
            int kind = kind(s, j, null), k = number(s, j, null);
            if (kind == NONE) return null;
            int index = 0, count = 0;
            for (int t = 0; t < SLOTS; t++) {
                if (effect(t) != CurveEffects.MORPH || targetOn(t, k, kind) < 0) continue;
                if (t == s) index = count;
                count++;
            }
            return count > 1 ? new int[] {index, count} : null;
        }
    }
}
