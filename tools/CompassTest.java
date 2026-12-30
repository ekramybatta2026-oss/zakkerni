package com.zakkerni.app;
import java.util.Random;
/** javac -d /tmp/ct android/app/src/main/java/com/zakkerni/app/Compass.java tools/CompassTest.java && java -cp /tmp/ct com.zakkerni.app.CompassTest */
public class CompassTest {
    static final double F = 41.5, DIP = 40.5;   // Riyadh, roughly
    /** world→phone for a phone facing `h` (from magnetic north), its top raised by `p` degrees, rolled by `ro`. */
    static double[][] pose(double h, double p, double ro) {
        double a = Math.toRadians(h), b = Math.toRadians(p), c = Math.toRadians(ro);
        double[] top = {Math.sin(a) * Math.cos(b), Math.cos(a) * Math.cos(b), Math.sin(b)}, right0 = {Math.cos(a), -Math.sin(a), 0}, up0 = cross(right0, top);
        double[] right = new double[3], up = new double[3];
        for (int i = 0; i < 3; i++) { right[i] = right0[i] * Math.cos(c) - up0[i] * Math.sin(c); up[i] = right0[i] * Math.sin(c) + up0[i] * Math.cos(c); }
        return new double[][]{right, top, up};
    }
    static double[] cross(double[] a, double[] b) { return new double[]{a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]}; }
    static float[] to(double[][] R, double[] w, double noise, Random r, double[] add) { float[] o = new float[3]; for (int i = 0; i < 3; i++) o[i] = (float) (R[i][0] * w[0] + R[i][1] * w[1] + R[i][2] * w[2] + (add == null ? 0 : add[i]) + r.nextGaussian() * noise); return o; }
    static float[] quat(double[][] R) { // rows of R are the phone axes in the world: the matrix phone→world has them as columns
        double m00 = R[0][0], m11 = R[1][1], m22 = R[2][2], w = Math.sqrt(Math.max(0, 1 + m00 + m11 + m22)) / 2;
        double x = Math.copySign(Math.sqrt(Math.max(0, 1 + m00 - m11 - m22)) / 2, R[1][2] - R[2][1]), y = Math.copySign(Math.sqrt(Math.max(0, 1 - m00 + m11 - m22)) / 2, R[2][0] - R[0][2]), z = Math.copySign(Math.sqrt(Math.max(0, 1 - m00 - m11 + m22)) / 2, R[0][1] - R[1][0]);
        return new float[]{(float) x, (float) y, (float) z, (float) w};
    }
    static double err(double a, double b) { return Math.abs(((a - b + 540) % 360) - 180); }
    static double[] run(double h0, double turn, double pitch, double roll, double[] magnet, boolean gyro, double secs) {
        Compass.forget(); Compass c = new Compass(); c.expect(F, DIP); Random r = new Random(5); double d = Math.toRadians(DIP), worst = 0, h = h0; double[] fw = {0, F * Math.cos(d), -F * Math.sin(d)};
        long t = 1000;
        for (; t < 1000 + secs * 1000; t += 20) {
            h = h0 + turn * Math.max(0, (t - 3000) / 1000.0); double[][] R = pose(h, pitch, roll), G = pose(h - 137, pitch, roll);   // the gyroscope starts from an unknown direction
            c.gravity(to(R, new double[]{0, 0, 9.81}, .06, r, null), t); if (gyro) c.game(quat(G)); c.magnetic(to(R, fw, .7, r, magnet), t);
            if (t > 3000) worst = Math.max(worst, err(c.heading(), h));
        }
        return new double[]{worst, c.quality(), err(c.heading(), h)};
    }
    /** A magnet that moves with the phone; the person turns once, then holds still at 244. */
    static double[] turned(double[] magnet, int mode) {
        Compass.forget(); Compass c = new Compass(); c.expect(F, DIP); Random r = new Random(9); double d = Math.toRadians(DIP); double[] fw = {0, F * Math.cos(d), -F * Math.sin(d)};
        double worst = 0, e0 = 0, q0 = 0;
        for (long t = 1000; t < 17000; t += 20) {
            double s = (t - 1000) / 1000.0, u = s < 4 ? 0 : s < 10 ? (s - 4) / 6 : 1, h = mode == 2 ? 244 + 180 * Math.sin(Math.PI * u) * 1.0 : 244 + 360 * u, p = mode == 0 ? 0 : 25 + 12 * Math.sin(s * 1.7), ro = mode == 0 ? 0 : 9 * Math.sin(s * 1.1);
            double[][] R = pose(h, p, ro), G = pose(h - 137 + s * .08, p, ro);   // the gyroscope drifts a little
            c.gravity(to(R, new double[]{0, 0, 9.81}, .06, r, null), t); c.game(quat(G)); c.magnetic(to(R, fw, .7, r, magnet), t);
            double want = Compass.facing(new double[]{R[0][0], R[1][0], R[2][0], R[0][1], R[1][1], R[2][1], R[0][2], R[1][2], R[2][2]});
            if (s > 3.9 && s < 3.93) { e0 = err(c.heading(), want); q0 = c.quality(); }
            if (s > 12) worst = Math.max(worst, err(c.heading(), want));
        }
        return new double[]{worst, c.quality(), e0, q0};
    }
    static int bad = 0;
    static void check(String n, double[] r, double max, int q) { boolean ok = r[0] <= max && (q < 0 || r[1] == q); if (!ok) bad++; System.out.printf("%-46s worst %.1f° quality %.0f %s%n", n, r[0], r[1], ok ? "ok" : "WRONG"); }
    public static void main(String[] x) {
        for (int h = 0; h < 360; h += 45) check("flat, facing " + h, run(h, 0, 0, 0, null, true, 8), 1.5, Compass.FAIR);
        for (int p : new int[]{20, 45, 70, 88}) check("facing 244, top raised " + p, run(244, 0, p, 0, null, true, 8), 2.5, Compass.FAIR);
        check("raised 40, rolled 10", run(120, 0, 40, 10, null, true, 8), 12, Compass.FAIR);
        check("turning 60°/s", run(10, 60, 15, 0, null, true, 12), 3, Compass.GOOD);
        check("turning 60°/s, no gyroscope", run(10, 60, 15, 0, null, false, 12), 25, -1);
        double[] a = run(244, 0, 10, 0, new double[]{30, 10, 25}, true, 10); check("strong magnet beside the phone", new double[]{0, a[1]}, 1, Compass.BAD); System.out.printf("   (it would have been off by %.0f°)%n", a[0]);
        a = run(244, 0, 10, 0, new double[]{12, 0, 8}, true, 10); System.out.printf("weak magnet: off %.0f°, quality %.0f%n", a[0], a[1]); if (a[1] == Compass.GOOD && a[0] > 12) bad++;
        System.out.println("-- magnets in the phone or its case, before and after a turn");
        for (double[] mag : new double[][]{{12, 0, 8}, {15, -10, 8}, {30, 10, 25}, {-45, 60, -30}, {120, -80, 60}}) for (int mode = 0; mode < 3; mode++) {
            double[] z = turned(mag, mode); boolean ok = z[0] <= (mode == 2 ? 6 : 4) && z[1] == Compass.GOOD; if (!ok) bad++;
            System.out.printf("  %-18s %-26s before: off %3.0f° quality %.0f   after: worst %.1f° quality %.0f %s%n", java.util.Arrays.toString(mag), new String[]{"a full turn, flat", "a turn, tilted by hand", "half a turn and back"}[mode], z[2], z[3], z[0], z[1], ok ? "ok" : "WRONG");
        }
        double[] q0 = run(77, 0, 12, 3, null, true, 60); check("one minute at rest", q0, 3, Compass.FAIR);
        Compass.forget(); Compass c = new Compass(); c.game(quat(pose(33, 0, 0))); c.lock(150); c.game(quat(pose(33 + 94, 0, 0))); boolean ok = err(c.heading(), 244) < .2 && c.quality() == Compass.GOOD && c.ready(); if (!ok) bad++; System.out.println("set by the sun, then turned: " + c.heading() + (ok ? " ok" : " WRONG"));
        System.out.println(bad == 0 ? "ALL OK" : bad + " WRONG"); System.exit(bad);
    }
}
