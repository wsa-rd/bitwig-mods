package io.github.shape.points;

import java.util.ArrayList;
import java.util.List;

/**
 * Morph's maths (research/PLAN-morph.md): where the curve's points go when the slots' targets are applied, and
 * the packed data the engine parts (shape_morph.nitro) read. The same rules and numbers as
 * shape/tests/morphpack.py, which the engine's tests use; tests/test_morph.py compiles and runs this class
 * (main) and compares. No Bitwig types here, so it compiles on its own.
 *
 * A curve here is double[n][3]: per point its phase, value and curvature (of the segment it starts).
 */
final class MorphMath {
    /** Key points and targets per engine part, engine parts (copies of shape_morph in the device). */
    static final int KEYS = 9, TARGETS = 8, PARTS = 3;
    /** One engine part's inputs: KP0..8, KC0..4, TG0..7, TC0..2 (in this order). */
    static final int INPUTS = KEYS + (KEYS + 1) / 2 + TARGETS + 3;
    static final int EMPTY_CODE = 127;

    private MorphMath() {
    }

    /**
     * A target of slot `slot` (0..3): point `number` moved by (dx, dy) (a point target), or the segment from
     * point `number` bent by dx (a shape target: dx is its curvature change, dy unused).
     */
    record Target(int slot, boolean shape, int number, double dx, double dy) {
        static Target point(int slot, int number, double dx, double dy) {
            return new Target(slot, false, number, dx, dy);
        }

        static Target bend(int slot, int number, double dc) {
            return new Target(slot, true, number, dc, 0.0);
        }
    }

    /** One engine part's share: key point numbers in curve order, per key 1 when the segment from it changes, targets. */
    record Part(List<Integer> keys, List<Integer> links, List<Target> targets) {
    }

    static double clamp(double v, double lo, double hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    /** Bitwig's segment shape (bitwig.jar rkd): q(u) = u (1 + c) - c u^2, applied twice; c the left point's curvature. */
    static double shape(double u, double c) {
        double a = u * (1.0 + c) - c * u * u;
        return a * (1.0 + c) - c * a * a;
    }

    /** A segment's value halfway across (where a shape target's dot sits). */
    static double halfway(double v0, double v1, double c) {
        return v0 + (v1 - v0) * shape(0.5, c);
    }

    /**
     * The curvature that puts a segment's halfway value at `middle` (shape(0.5, c) rises with c: 1/16 at -1,
     * 15/16 at 1). A flat segment has no such curvature: `current` stays.
     */
    static double curvatureFor(double v0, double v1, double middle, double current) {
        if (Math.abs(v1 - v0) < 1e-9) return clamp(current, -1.0, 1.0);
        double t = (middle - v0) / (v1 - v0), lo = -1.0, hi = 1.0;
        if (t <= shape(0.5, lo)) return lo;
        if (t >= shape(0.5, hi)) return hi;
        for (int i = 0; i < 40; i++) {
            double c = (lo + hi) / 2.0;
            if (shape(0.5, c) < t) lo = c;
            else hi = c;
        }
        return (lo + hi) / 2.0;
    }

    /**
     * The curve at x, as Bitwig's editor computes it: before the first and after the last point the curve stays
     * at their values; zero-width segments are skipped.
     */
    static double value(double[][] points, double x) {
        int n = points.length;
        if (n == 0) return 0.0;
        if (x < points[0][0]) return points[0][1];
        for (int j = 0; j + 1 < n; j++) {
            if (points[j][0] <= x && x < points[j + 1][0]) {
                double u = (x - points[j][0]) / (points[j + 1][0] - points[j][0]);
                return points[j][1] + (points[j + 1][1] - points[j][1]) * shape(u, points[j][2]);
            }
        }
        return points[n - 1][1];
    }

    /**
     * Where the points go (the user's rule, PLAN-morph.md 4.2): a point that does not move sideways (move 0) is a
     * wall; points moving into each other stop together where they meet, weighted 1 / |move| (a fast one catching
     * a slower one stays with it). Weighted pool-adjacent-violators over the places `raw`.
     */
    static double[] settle(double[] raw, double[] moves) {
        int n = raw.length, count = 0;
        double[] weight = new double[n], sum = new double[n], wallAt = new double[n];
        boolean[] wall = new boolean[n];
        int[] first = new int[n];
        for (int i = 0; i < n; i++) {
            if (moves[i] == 0.0) {
                weight[count] = 0.0;
                sum[count] = 0.0;
                wall[count] = true;
            } else {
                double w = 1.0 / Math.abs(moves[i]);
                weight[count] = w;
                sum[count] = w * raw[i];
                wall[count] = false;
            }
            wallAt[count] = raw[i];
            first[count] = i;
            count++;
            while (count > 1 && mean(count - 2, weight, sum, wall, wallAt) > mean(count - 1, weight, sum, wall, wallAt)) {
                int hi = count - 1, lo = count - 2;
                if (wall[hi] && !wall[lo]) {
                    wall[lo] = true;
                    wallAt[lo] = wallAt[hi];
                }
                weight[lo] += weight[hi];
                sum[lo] += sum[hi];
                count--;
            }
        }
        double[] out = new double[n];
        for (int b = 0; b < count; b++) {
            int end = b + 1 < count ? first[b + 1] : n;
            double m = mean(b, weight, sum, wall, wallAt);
            for (int i = first[b]; i < end; i++) out[i] = m;
        }
        return out;
    }

    private static double mean(int b, double[] weight, double[] sum, boolean[] wall, double[] wallAt) {
        return wall[b] ? wallAt[b] : sum[b] / weight[b];
    }

    /** The curve's points with every target applied at `amounts` (per slot, 0..1): where they play. */
    static double[][] morph(double[][] points, List<Target> targets, double[] amounts) {
        int n = points.length;
        double[] dx = new double[n], dy = new double[n], dc = new double[n];
        for (Target t : targets) {
            int k = t.number();
            if (k < 0 || k >= n) continue;
            double a = clamp(t.slot() >= 0 && t.slot() < amounts.length ? amounts[t.slot()] : 0.0, 0.0, 1.0);
            if (a <= 0.0) continue;
            double x = points[k][0], y = points[k][1], c = points[k][2];
            if (!t.shape()) {
                double tx = k == 0 ? x : clamp(x + t.dx(), 0.0, 1.0);
                dx[k] += a * (tx - x);
                dy[k] += a * (clamp(y + t.dy(), 0.0, 1.0) - y);
            } else {
                dc[k] += a * (clamp(c + t.dx(), -1.0, 1.0) - c);
            }
        }
        double[] raw = new double[n];
        for (int i = 0; i < n; i++) raw[i] = clamp(points[i][0] + dx[i], 0.0, 1.0);
        double[] xs = settle(raw, dx);
        double[][] out = new double[n][];
        for (int i = 0; i < n; i++) {
            out[i] = new double[] {xs[i], clamp(points[i][1] + dy[i], 0.0, 1.0), clamp(points[i][2] + dc[i], -1.0, 1.0)};
        }
        return out;
    }

    // ---------------------------------------------------------------- the planner: which part holds what

    /**
     * The stretches of the curve the targets change, in curve order: {first key, last key}. A stretch ends at
     * points no target moves (or at the curve's ends), so stretches are independent.
     */
    static List<int[]> stretches(int count, List<Target> targets) {
        boolean[] moved = new boolean[Math.max(count, 1) + 1], bent = new boolean[Math.max(count, 1) + 1];
        for (Target t : targets) {
            if (t.number() < 0 || t.number() >= count) continue;
            if (t.shape()) bent[t.number()] = true;
            else moved[t.number()] = true;
        }
        List<int[]> out = new ArrayList<>();
        int j = 0;
        while (j < count - 1) {
            boolean touched = bent[j] || moved[j] || moved[j + 1];
            if (!touched) {
                j++;
                continue;
            }
            int start = j;
            while (j + 1 < count - 1 && moved[j + 1]) j++;
            out.add(new int[] {start, j + 1});
            j++;
        }
        return out;
    }

    /** The engine parts the targets need (at most PARTS), or null when they do not fit. */
    static List<Part> plan(int count, List<Target> targets) {
        List<Part> parts = new ArrayList<>();
        for (int[] stretch : stretches(count, targets)) {
            int start = stretch[0], end = stretch[1];
            List<Target> mine = new ArrayList<>();
            for (Target t : targets) {
                if (!t.shape() && start <= t.number() && t.number() <= end) mine.add(t);
                else if (t.shape() && start <= t.number() && t.number() < end) mine.add(t);
            }
            int keys = end - start + 1;
            if (keys > KEYS || mine.size() > TARGETS) return null;
            Part part = parts.isEmpty() ? null : parts.get(parts.size() - 1);
            boolean shared = part != null && part.keys().get(part.keys().size() - 1) == start;
            if (part == null || part.keys().size() + keys - (shared ? 1 : 0) > KEYS
                    || part.targets().size() + mine.size() > TARGETS) {
                if (parts.size() == PARTS) return null;
                part = new Part(new ArrayList<>(), new ArrayList<>(), new ArrayList<>());
                parts.add(part);
                shared = false;
            }
            for (int k = shared ? start + 1 : start; k <= end; k++) {
                part.keys().add(k);
                part.links().add(0);
            }
            for (int k = start; k < end; k++) part.links().set(part.keys().indexOf(k), 1);
            part.targets().addAll(mine);
        }
        return parts;
    }

    /** A key point or a point target's place: round(phase * 4095) * 4096 + round(value * 4095) (half to even). */
    static double packPoint(double phase, double value) {
        return Math.rint(phase * 4095.0) * 4096.0 + Math.rint(value * 4095.0);
    }

    /** A curvature as 0..2046: round((c + 1) * 1023). */
    static double curvatureField(double c) {
        return Math.rint((c + 1.0) * 1023.0);
    }

    /** One engine part's inputs (KP0..8, KC0..4, TG0..7, TC0..2); a null part: no keys, no targets. */
    static double[] partInputs(double[][] points, Part part) {
        List<Integer> keys = part == null ? List.of() : part.keys();
        List<Integer> links = part == null ? List.of() : part.links();
        List<Target> targets = part == null ? List.of() : part.targets();
        double[] out = new double[INPUTS];
        double[] fields = new double[KEYS + 1];
        for (int i = 0; i < KEYS; i++) {
            if (i < keys.size()) {
                double[] p = points[keys.get(i)];
                out[i] = packPoint(p[0], p[1]);
                fields[i] = curvatureField(p[2]) * 2.0 + links.get(i);
            }
        }
        for (int j = 0; j < (KEYS + 1) / 2; j++) out[KEYS + j] = fields[2 * j] * 4096.0 + fields[2 * j + 1];
        int tg = KEYS + (KEYS + 1) / 2, tc = tg + TARGETS;
        double[] codes = new double[TARGETS];
        for (int t = 0; t < TARGETS; t++) {
            codes[t] = EMPTY_CODE;
            if (t >= targets.size()) continue;
            Target target = targets.get(t);
            int k = target.number();
            double x = points[k][0], y = points[k][1], c = points[k][2];
            int key = keys.indexOf(k);
            if (!target.shape()) {
                double tx = k == 0 ? x : clamp(x + target.dx(), 0.0, 1.0);
                out[tg + t] = packPoint(tx, clamp(y + target.dy(), 0.0, 1.0));
                codes[t] = target.slot() * 32 + key;
            } else {
                out[tg + t] = curvatureField(clamp(c + target.dx(), -1.0, 1.0));
                codes[t] = target.slot() * 32 + 16 + key;
            }
        }
        out[tc] = codes[0] + 128.0 * codes[1] + 16384.0 * codes[2];
        out[tc + 1] = codes[3] + 128.0 * codes[4] + 16384.0 * codes[5];
        out[tc + 2] = codes[6] + 128.0 * codes[7] + 16384.0 * keys.size();
        return out;
    }

    /** Every engine part's inputs (PARTS rows; parts with nothing: no keys, no targets), or null when they do not fit. */
    static double[][] engineInputs(double[][] points, List<Target> targets) {
        List<Part> parts = plan(points.length, targets);
        if (parts == null) return null;
        double[][] out = new double[PARTS][];
        for (int p = 0; p < PARTS; p++) out[p] = partInputs(points, p < parts.size() ? parts.get(p) : null);
        return out;
    }

    /**
     * For tests/test_morph.py: per input line "n x y c ... m slot kind number d0 d1 ... a0 a1 a2 a3" (kind 0 a
     * point, 1 a shape; d1 unused for a shape) two output lines: the morphed points (3 n numbers), then every
     * engine part's inputs (PARTS * INPUTS numbers) or "none".
     */
    public static void main(String[] args) throws java.io.IOException {
        java.io.BufferedReader in = new java.io.BufferedReader(new java.io.InputStreamReader(System.in));
        StringBuilder out = new StringBuilder();
        for (String line; (line = in.readLine()) != null; ) {
            line = line.trim();
            if (line.isEmpty()) continue;
            String[] f = line.split("\\s+");
            int at = 0, n = Integer.parseInt(f[at++]);
            double[][] points = new double[n][3];
            for (int i = 0; i < n; i++) {
                for (int k = 0; k < 3; k++) points[i][k] = Double.parseDouble(f[at++]);
            }
            int m = Integer.parseInt(f[at++]);
            List<Target> targets = new ArrayList<>();
            for (int t = 0; t < m; t++) {
                int slot = Integer.parseInt(f[at++]), kind = Integer.parseInt(f[at++]), number = Integer.parseInt(f[at++]);
                double d0 = Double.parseDouble(f[at++]), d1 = Double.parseDouble(f[at++]);
                targets.add(kind == 1 ? Target.bend(slot, number, d0) : Target.point(slot, number, d0, d1));
            }
            double[] amounts = new double[4];
            for (int s = 0; s < 4; s++) amounts[s] = Double.parseDouble(f[at++]);
            StringBuilder row = new StringBuilder();
            for (double[] p : morph(points, targets, amounts)) {
                for (double v : p) row.append(v).append(' ');
            }
            out.append(row.toString().trim()).append('\n');
            double[][] inputs = engineInputs(points, targets);
            if (inputs == null) {
                out.append("none\n");
                continue;
            }
            row = new StringBuilder();
            for (double[] part : inputs) {
                for (double v : part) row.append(v).append(' ');
            }
            out.append(row.toString().trim()).append('\n');
        }
        System.out.print(out);
    }
}
