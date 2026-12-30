package com.zakkerni.app;

/**
 * The qibla compass, worked out from the raw sensors instead of the phone's ready-made direction (which some phones get wrong
 * without saying so). The gyroscope gives smooth turning, gravity and the magnetic field give north, and the measured field is
 * compared with the Earth's real field at this place: a magnet, a metal desk or an uncalibrated sensor shows as a difference.
 * A phone carries small magnets of its own (speakers, cameras, a magnetic case). They turn with the phone while the Earth's field
 * does not, so turning the phone tells the two apart: their share is worked out and taken away, see learn().
 * Plain arithmetic only, no Android classes, so it can be tested on a computer (tools/CompassTest.java).
 */
final class Compass {
    static final int BAD = 0, FAIR = 1, GOOD = 2;
    private final double[] g = new double[3], m = new double[3];   // smoothed gravity and field, in the phone's own axes
    private boolean hasG, hasM, hasGame, seeded;
    private double game, lagS, lagC, offS, offC;   // direction by the gyroscope alone, and the slowly learned way from it to north
    private long lastM, lastG, start;
    private double field = 0, dip = 0;          // expected strength (µT) and dip (degrees) of the Earth's field here; 0: unknown
    private int status = 3;                     // the phone's own opinion of its magnetic sensor (kept for reference)
    private boolean locked;                     // set by the sun: the magnetic sensor no longer has a say
    private double quality = 1;                 // 0 bad … 1 good, smoothed
    // the phone's own magnets: sums over the directions it has been held in
    private double[] rot;                       // phone to world, by the gyroscope
    private double[] lastRot;
    private double sN; private final double[] sR = new double[9], sY = new double[3], sM = new double[3]; private double sMM;
    final double[] own = new double[3];         // their field, in the phone's axes (µT)
    private double learned = 0;                 // 0 … 1: how well the turns so far settle it for the level directions
    private double level = 0, rest = 1;         // the level part of the Earth's field found that way, and what is left unexplained
    private static double[] kept; private static long keptAt;   // the next visit starts from the last answer

    private boolean known;                      // started from a recent answer

    Compass() { if (kept != null && System.currentTimeMillis() - keptAt < 600_000L) { System.arraycopy(kept, 0, own, 0, 3); known = true; } }

    void expect(double microTesla, double dipDeg) { field = microTesla; dip = dipDeg; }
    void status(int s) { status = s; }
    boolean ready() { return locked ? hasGame : hasG && hasM && seeded; }
    boolean locked() { return locked; }

    private static void low(double[] a, float[] v, boolean has, double k) { for (int i = 0; i < 3; i++) a[i] = has ? a[i] + (v[i] - a[i]) * k : v[i]; }
    private static double k(long dt, double tau) { return 1 - Math.exp(-Math.max(0, Math.min(500, dt)) / tau); }

    void gravity(float[] v, long ms) { low(g, v, hasG, k(ms - lastG, 120)); hasG = true; lastG = ms; }

    void magnetic(float[] v, long ms) {
        long dt = hasM ? ms - lastM : 20;
        low(m, v, hasM, k(dt, 160)); lastM = ms; hasM = true;
        if (!hasG) return;
        learn(v, ms);
        double[] r = northMatrix(g, new double[]{m[0] - own[0], m[1] - own[1], m[2] - own[2]}); if (r == null) return;
        if (start == 0) start = ms;
        double q = trust(), dir = facing(r);
        quality += (q - quality) * k(dt, 700);
        if (locked) return;
        // the field is smoothed, so it runs a little behind while turning: it is compared with the gyroscope's direction of the same moment
        if (hasGame) { double b = lagS == 0 && lagC == 0 ? 1 : k(dt, 160); lagS += (Math.sin(rad(game)) - lagS) * b; lagC += (Math.cos(rad(game)) - lagC) * b; }
        double want = hasGame ? rad(dir) - Math.atan2(lagS, lagC) : rad(dir);
        // fast in the first two seconds, then slow and steady; a disturbed field pulls much less
        double tau = !hasGame ? 180 : ms - start < 2000 ? 250 : 1500 / Math.max(.12, q), a = seeded ? k(dt, tau) : 1;
        offS += (Math.sin(want) - offS) * a; offC += (Math.cos(want) - offC) * a; seeded = true;
    }

    /** The rotation vector without north (gyroscope and gravity only). */
    void game(float[] v) {
        double x = v[0], y = v[1], z = v[2], w = v.length > 3 ? v[3] : Math.sqrt(Math.max(0, 1 - x * x - y * y - z * z));
        double[] r = {1 - 2 * (y * y + z * z), 2 * (x * y - z * w), 2 * (x * z + y * w), 2 * (x * y + z * w), 1 - 2 * (x * x + z * z), 2 * (y * z - x * w), 2 * (x * z - y * w), 2 * (y * z + x * w), 1 - 2 * (x * x + y * y)};
        if (!hasGame) seeded = locked && seeded;
        hasGame = true; game = facing(r); rot = r;
    }

    /**
     * In the world's axes every reading is  Earth + R·own,  R being how the phone is held (known from the gyroscope). With readings from
     * several directions the least-squares answer gives both; "own" is held near its last value as long as the turns say little.
     */
    private void learn(float[] v, long ms) {
        double[] R = rot; if (R == null) return;
        if (lastRot != null) { double tr = 0; for (int i = 0; i < 9; i++) tr += R[i] * lastRot[i]; if (tr > 2.9945) return; }   // under about 4° since the last one
        lastRot = R.clone();
        double keep = .994; sN *= keep; sMM *= keep;
        for (int i = 0; i < 9; i++) sR[i] = sR[i] * keep + R[i];
        for (int i = 0; i < 3; i++) { sY[i] = sY[i] * keep + R[3 * i] * v[0] + R[3 * i + 1] * v[1] + R[3 * i + 2] * v[2]; sM[i] = sM[i] * keep + v[i]; sMM += v[i] * v[i]; }
        sN++;
        if (sN < 8) return;
        double[][] A = new double[3][4]; double lam = .04 * sN + 1;
        for (int i = 0; i < 3; i++) {
            for (int j = 0; j < 3; j++) { double x = 0; for (int k = 0; k < 3; k++) x += sR[3 * k + i] * sR[3 * k + j]; A[i][j] = (i == j ? sN + lam : 0) - x / sN; }
            double y = 0; for (int k = 0; k < 3; k++) y += sR[3 * k + i] * sY[k]; A[i][3] = sM[i] - y / sN + lam * own[i];
        }
        double[] info = {(A[0][0] - lam) / sN, (A[1][1] - lam) / sN, (A[2][2] - lam) / sN};
        double[] o = solve(A); if (o == null || len(o) > 400) return;
        double[] B = new double[3]; double e = sMM;
        for (int i = 0; i < 3; i++) B[i] = (sY[i] - sR[3 * i] * o[0] - sR[3 * i + 1] * o[1] - sR[3 * i + 2] * o[2]) / sN;
        // what the two together leave unexplained
        for (int i = 0; i < 3; i++) e += sN * (B[i] * B[i] + o[i] * o[i]) - 2 * B[i] * sY[i] - 2 * o[i] * sM[i] + 2 * B[i] * (sR[3 * i] * o[0] + sR[3 * i + 1] * o[1] + sR[3 * i + 2] * o[2]);
        rest = Math.sqrt(Math.max(0, e) / sN); level = Math.hypot(B[0], B[1]);
        double[] up = {R[6], R[7], R[8]};   // the axes that lie level now are the ones that matter
        double t = 0, w = 0; for (int i = 0; i < 3; i++) { double c = 1 - up[i] * up[i]; t += c * info[i]; w += c; }
        learned = ramp(t / w, .5, .12);   // from a third of a turn on
        double moved = Math.sqrt((o[0] - own[0]) * (o[0] - own[0]) + (o[1] - own[1]) * (o[1] - own[1]) + (o[2] - own[2]) * (o[2] - own[2]));
        System.arraycopy(o, 0, own, 0, 3);
        if (moved > 1.5 && !locked) start = ms;   // north has moved: follow it quickly
        if (learned > .8 && rest < 4) { kept = o; keptAt = System.currentTimeMillis(); }
    }

    private static double[] solve(double[][] a) {
        for (int i = 0; i < 3; i++) {
            int p = i; for (int j = i + 1; j < 3; j++) if (Math.abs(a[j][i]) > Math.abs(a[p][i])) p = j;
            double[] x = a[i]; a[i] = a[p]; a[p] = x; if (Math.abs(a[i][i]) < 1e-9) return null;
            for (int j = 0; j < 3; j++) if (j != i) { double f = a[j][i] / a[i][i]; for (int k = i; k < 4; k++) a[j][k] -= f * a[i][k]; }
        }
        return new double[]{a[0][3] / a[0][0], a[1][3] / a[1][1], a[2][3] / a[2][2]};
    }

    /** Degrees from magnetic north (from true north once it was set by the sun). */
    double heading() { double o = Math.toDegrees(Math.atan2(offS, offC)); return norm((hasGame ? game : 0) + o); }

    /** The person pointed the phone at something whose true direction is known (the sun). */
    void lock(double trueDeg) { if (!hasGame) return; double o = rad(trueDeg - game); offS = Math.sin(o); offC = Math.cos(o); locked = seeded = true; }
    static void forget() { kept = null; }
    double learned() { return hasGame ? learned : 1; }
    void unlock() { locked = false; seeded = false; start = 0; }

    /** The phone's own opinion of its sensor is not used: some phones report "unreliable" all the time. The field itself decides, and "good" is said only after a turn. */
    int quality() { return locked ? GOOD : quality < .2 ? BAD : quality < .6 || hasGame && learned < .5 && !known ? FAIR : GOOD; }

    /** How far the field, without the phone's own magnets, is from the Earth's: its strength and dip, or its level part once turning has settled it. */
    private double trust() {
        double[] f = {m[0] - own[0], m[1] - own[1], m[2] - own[2]};
        double n = len(f), gn = len(g);
        if (n < 1 || gn < 1) return 0;
        if (field <= 0) return n > 20 && n < 70 ? 1 : Math.max(.3, learned);
        double s = Math.abs(n - field) / field, d = Math.abs(Math.toDegrees(Math.asin(Math.max(-1, Math.min(1, -(f[0] * g[0] + f[1] * g[1] + f[2] * g[2]) / (n * gn))))) - dip);
        double now = Math.min(ramp(s, .2, .6), ramp(d, 11, 35)), h = field * Math.cos(rad(dip));
        double turned = learned * ramp(Math.abs(level - h) / h, .22, .6) * ramp(rest / h, .1, .35);
        return Math.max(now, turned);
    }
    double strength() { return len(m); }
    /** How far the phone is from lying flat, in degrees. */
    double lean() { double n = len(g); return n < 1 ? 0 : Math.toDegrees(Math.acos(Math.max(-1, Math.min(1, g[2] / n)))); }

    private static double ramp(double x, double ok, double bad) { return ok > bad ? 1 - ramp(x, bad, ok) : x <= ok ? 1 : x >= bad ? 0 : (bad - x) / (bad - ok); }
    private static double len(double[] a) { return Math.sqrt(a[0] * a[0] + a[1] * a[1] + a[2] * a[2]); }
    private static double rad(double d) { return Math.toRadians(d); }
    static double norm(double d) { return ((d % 360) + 360) % 360; }

    /** Where the phone points: its top edge when it lies flat, its back when it stands; the two agree in between. */
    static double facing(double[] r) { return norm(Math.toDegrees(Math.atan2(r[1] - r[2], r[4] - r[5]))); }

    /** Rows: east, north, up, in the phone's axes. */
    static double[] northMatrix(double[] g, double[] m) {
        double gn = len(g); if (gn < 1) return null;
        double[] u = {g[0] / gn, g[1] / gn, g[2] / gn}, e = {m[1] * u[2] - m[2] * u[1], m[2] * u[0] - m[0] * u[2], m[0] * u[1] - m[1] * u[0]};
        double en = len(e); if (en < 1) return null;
        for (int i = 0; i < 3; i++) e[i] /= en;
        double[] n = {u[1] * e[2] - u[2] * e[1], u[2] * e[0] - u[0] * e[2], u[0] * e[1] - u[1] * e[0]};
        return new double[]{e[0], e[1], e[2], n[0], n[1], n[2], u[0], u[1], u[2]};
    }
}
