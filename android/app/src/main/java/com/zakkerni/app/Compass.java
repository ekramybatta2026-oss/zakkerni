package com.zakkerni.app;

/**
 * The qibla compass, worked out from the raw sensors instead of the phone's ready-made direction (which some phones get wrong
 * without saying so). The gyroscope gives smooth turning, gravity and the magnetic field give north, and the measured field is
 * compared with the Earth's real field at this place: a magnet, a metal desk or an uncalibrated sensor shows as a difference.
 * Plain arithmetic only, no Android classes, so it can be tested on a computer (tools/CompassTest.java).
 */
final class Compass {
    static final int BAD = 0, FAIR = 1, GOOD = 2;
    private final double[] g = new double[3], m = new double[3];   // smoothed gravity and field, in the phone's own axes
    private boolean hasG, hasM, hasGame, seeded;
    private double game, lagS, lagC, offS, offC;   // direction by the gyroscope alone, and the slowly learned way from it to north
    private long lastM, lastG, start;
    private double field = 0, dip = 0;          // expected strength (µT) and dip (degrees) of the Earth's field here; 0: unknown
    private int status = 3;                     // the phone's own opinion of its magnetic sensor
    private boolean locked;                     // set by the sun: the magnetic sensor no longer has a say
    private double quality = 1;                 // 0 bad … 1 good, smoothed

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
        double[] r = northMatrix(g, m); if (r == null) return;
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
        hasGame = true; game = facing(r);
    }

    /** Degrees from magnetic north (from true north once it was set by the sun). */
    double heading() { double o = Math.toDegrees(Math.atan2(offS, offC)); return norm((hasGame ? game : 0) + o); }

    /** The person pointed the phone at something whose true direction is known (the sun). */
    void lock(double trueDeg) { if (!hasGame) return; double o = rad(trueDeg - game); offS = Math.sin(o); offC = Math.cos(o); locked = seeded = true; }
    void unlock() { locked = false; seeded = false; start = 0; }

    int quality() { return locked ? GOOD : status <= 0 || quality < .35 ? BAD : status == 1 || quality < .72 ? FAIR : GOOD; }

    /** How far the measured field is from the Earth's: strength and dip. */
    private double trust() {
        double n = len(m), gn = len(g);
        if (n < 1 || gn < 1) return 0;
        if (field <= 0) return n > 20 && n < 70 ? 1 : .2;
        double s = Math.abs(n - field) / field, d = Math.abs(Math.toDegrees(Math.asin(Math.max(-1, Math.min(1, -(m[0] * g[0] + m[1] * g[1] + m[2] * g[2]) / (n * gn))))) - dip);
        return Math.min(ramp(s, .12, .45), ramp(d, 7, 25));
    }
    double strength() { return len(m); }
    /** How far the phone is from lying flat, in degrees. */
    double lean() { double n = len(g); return n < 1 ? 0 : Math.toDegrees(Math.acos(Math.max(-1, Math.min(1, g[2] / n)))); }

    private static double ramp(double x, double ok, double bad) { return x <= ok ? 1 : x >= bad ? 0 : (bad - x) / (bad - ok); }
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
