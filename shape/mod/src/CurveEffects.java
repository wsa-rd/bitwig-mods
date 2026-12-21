package io.github.shape.points;

/**
 * The curve effects of the mod slots (research/PLAN-curve-effects.md): a slot set to an effect (M<n>_FX) changes
 * the whole curve as far as its amount says. The height effects here are shape_fxheight.nitro's, the same
 * formulas (tests/test_fxheight.py compares the two), so the editor draws what plays. Plain Java on purpose:
 * the tests compile this file on its own.
 */
final class CurveEffects {
    /**
     * M<n>_FX codes, what slot n does: the items of the indexed parameter (the selector under the knob) in this
     * order (build.py MODES). Off: nothing; Morph: up to 4 targets, points and segments (Points,
     * research/PLAN-morph.md; until 2026-12-13 two items, Point and Shape); the rest: curve effects
     * (Delay: shape_trigger.nitro holds the player after each start; Skew Early "Early", Skew Late "Late":
     * shape_pos.nitro reads the curve at another place; the time effects leave the curve's line as drawn, the
     * dot shows where it plays. Reverse: shape_fxheight.nitro blends the curve with its mirror image, drawn).
     * Phase and Smooth (research/PLAN-ui.md, 2026-12-13): the old Phase and Smoothing knobs as slot choices
     * (shape_trigger.nitro: where the curve starts; shape_lag.nitro: the output's smoothing); handled like
     * the time effects here (the line as drawn).
     */
    static final int NONE = 0, MORPH = 1, FOLD = 2, INVERT = 3, STEPS = 4, DELAY = 5, SKEW_EARLY = 6,
            SKEW_LATE = 7, REVERSE = 8, PHASE = 9, SMOOTH = 10;
    static final String[] NAMES = {"Off", "Morph", "Fold", "Invert", "Steps", "Delay", "Early", "Late",
            "Reverse", "Phase", "Smooth"};

    private CurveEffects() {
    }

    static boolean isHeight(int code) {
        return code == FOLD || code == INVERT || code == STEPS;
    }

    /** Rounds half away from zero (shape_fxheight.nitro `nearest`). */
    static double nearest(double x) {
        return x < 0.0 ? -Math.floor(0.5 - x) : Math.floor(x + 0.5);
    }

    /** One height effect on a curve value (0..1) at amount `amount`; amount 0 or another code: v as it is. */
    static double height(double v, int code, double amount, boolean bipolar) {
        double a = Math.max(0.0, Math.min(1.0, amount));
        if (a <= 0.0 || !isHeight(code)) return v;
        double shaped;
        if (code == FOLD) {
            double middle = bipolar ? 0.5 : 0.0;
            double s = middle + (v - middle) * (1.0 + 3.0 * a);
            double t = s - 2.0 * Math.floor(s / 2.0); // 0..2: up, then back down
            shaped = t > 1.0 ? 2.0 - t : t;
        } else if (code == INVERT) {
            shaped = v + a * (1.0 - 2.0 * v);
        } else {
            double n = Math.floor(Math.pow(2.0, 1.0 + 4.0 * (1.0 - a)) + 0.5);
            if (bipolar) {
                double m = Math.max(1.0, Math.floor(n / 2.0));
                shaped = 0.5 + nearest((v - 0.5) * 2.0 * m) / (2.0 * m);
            } else {
                shaped = nearest(v * (n - 1.0)) / (n - 1.0);
            }
        }
        return Math.max(0.0, Math.min(1.0, shaped));
    }

    /**
     * Reverse: the mirror image's weight, the Reverse slots folded together in slot order (shape_fxheight.nitro
     * `flip`: w + a - 2 w a, so two at 100 % flip back). 0: none.
     */
    static double flipWeight(int[] codes, double[] amounts) {
        double w = 0.0;
        for (int s = 0; s < codes.length; s++) {
            if (codes[s] != REVERSE) continue;
            double a = Math.max(0.0, Math.min(1.0, amounts[s]));
            w = w + a - 2.0 * w * a;
        }
        return w;
    }

    /** Every slot's height effect, in slot order (M1 first). */
    static double heights(double v, int[] codes, double[] amounts, boolean bipolar) {
        for (int s = 0; s < codes.length; s++) v = height(v, codes[s], amounts[s], bipolar);
        return v;
    }

    /**
     * For tests/test_fxheight.py: "code amount bipolar value" per line in, the effect's value per line out; a line
     * "w a1 a2 a3 a4" (Reverse slots' amounts, 4 slots, a negative amount = not a Reverse slot): flipWeight.
     */
    public static void main(String[] args) throws java.io.IOException {
        java.io.BufferedReader in = new java.io.BufferedReader(new java.io.InputStreamReader(System.in));
        StringBuilder out = new StringBuilder();
        for (String line; (line = in.readLine()) != null; ) {
            String[] f = line.trim().split("\\s+");
            if (f.length == 5 && f[0].equals("w")) {
                int[] codes = new int[4];
                double[] amounts = new double[4];
                for (int s = 0; s < 4; s++) {
                    amounts[s] = Double.parseDouble(f[s + 1]);
                    codes[s] = amounts[s] < 0.0 ? NONE : REVERSE;
                }
                out.append(flipWeight(codes, amounts)).append('\n');
                continue;
            }
            if (f.length < 4) continue;
            out.append(height(Double.parseDouble(f[3]), Integer.parseInt(f[0]), Double.parseDouble(f[1]),
                    "1".equals(f[2]))).append('\n');
        }
        System.out.print(out);
    }
}
