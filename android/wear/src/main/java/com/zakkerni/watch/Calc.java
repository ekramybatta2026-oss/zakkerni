package com.zakkerni.watch;

import java.util.HashMap;
import java.util.Map;

/** Prayer time calculation: a line-by-line port of PrayerCalc in web/index.html. */
final class Calc {
    /** fajr angle, isha angle (0 = fixed minutes), isha minutes, then minutes added to sunrise, dhuhr, asr, maghrib. */
    static final String[] KEYS = {"umm", "egypt", "mwl", "karachi", "isna", "gulf", "kuwait", "qatar", "dubai", "turkey", "morocco", "algeria", "tunisia", "jordan", "france", "singapore"};
    static final double[][] M = {{18.5, 0, 90}, {19.5, 17.5, 0}, {18, 17, 0}, {18, 18, 0}, {15, 15, 0}, {19.5, 0, 90}, {18, 17.5, 0}, {18, 0, 90},
            {18.2, 18.2, 0, -3, 3, 3, 3}, {18, 17, 0, -7, 5, 4, 7}, {19, 17, 0}, {18, 17, 0}, {18, 18, 0}, {18, 18, 0, 0, 0, 0, 5}, {12, 12, 0}, {20, 18, 0}};
    static final String[] AR = {"أم القرى", "الهيئة المصرية", "رابطة العالم الإسلامي", "كراتشي", "أمريكا الشمالية", "الخليج", "الكويت", "قطر", "الإمارات", "تركيا", "المغرب", "الجزائر", "تونس", "الأردن", "فرنسا", "سنغافورة وماليزيا"};
    static final String[] EN = {"Umm Al-Qura", "Egyptian Authority", "Muslim World League", "Karachi", "North America", "Gulf", "Kuwait", "Qatar", "UAE", "Turkey", "Morocco", "Algeria", "Tunisia", "Jordan", "France", "Singapore, Malaysia"};
    private static final Map<String, Integer> COUNTRY = new HashMap<>();
    static {
        String[] c = {"SA YE", "EG SD SS LY SY LB PS IL IQ", "", "PK IN BD AF LK NP", "US CA MX", "BH OM", "KW", "QA", "AE", "TR", "MA EH", "DZ", "TN", "JO", "FR", "SG MY ID BN"};
        for (int i = 0; i < c.length; i++) for (String s : c[i].split(" ")) if (!s.isEmpty()) COUNTRY.put(s, i);
    }
    static int forCountry(String cc) { Integer i = COUNTRY.get(cc); return i == null ? 2 : i; }

    private static double sin(double d) { return Math.sin(Math.toRadians(d)); }
    private static double cos(double d) { return Math.cos(Math.toRadians(d)); }
    private static double fix(double a, double b) { a = a - b * Math.floor(a / b); return a < 0 ? a + b : a; }

    private static double julian(int y, int m, int d) {
        if (m <= 2) { y -= 1; m += 12; }
        double a = Math.floor(y / 100.0), b = 2 - a + Math.floor(a / 4);
        return Math.floor(365.25 * (y + 4716)) + Math.floor(30.6001 * (m + 1)) + d + b - 1524.5;
    }
    /** {declination, equation of time} */
    private static double[] sun(double jd) {
        double D = jd - 2451545.0, g = fix(357.529 + 0.98560028 * D, 360), q = fix(280.459 + 0.98564736 * D, 360);
        double L = fix(q + 1.915 * sin(g) + 0.020 * sin(2 * g), 360), e = 23.439 - 0.00000036 * D;
        double ra = Math.toDegrees(Math.atan2(cos(e) * sin(L), cos(L))) / 15;
        return new double[]{Math.toDegrees(Math.asin(sin(e) * sin(L))), q / 15 - fix(ra, 24)};
    }
    private static double mid(double j, double t) { return fix(12 - sun(j + t)[1], 24); }
    private static double angle(double j, double lat, double ang, double t, boolean before) {
        double dec = sun(j + t)[0];
        double T = Math.toDegrees(Math.acos((-sin(ang) - sin(dec) * sin(lat)) / (cos(dec) * cos(lat)))) / 15;
        return mid(j, t) + (before ? -T : T);
    }

    /** UTC hours of fajr, sunrise, dhuhr, asr, maghrib, isha for a local date. */
    static double[] compute(int y, int mo, int d, double lat, double lng, int method, int asrFactor, boolean ramadan) {
        if (Math.abs(lat) > 65) lat = 65 * Math.signum(lat);
        double[] m = M[method];
        double j = julian(y, mo, d) - lng / 360;
        double[] t = {5, 6, 12, 13, 18, 18};
        for (int i = 0; i < 2; i++) {
            double[] p = new double[6];
            for (int k = 0; k < 6; k++) p[k] = t[k] / 24;
            double dec = sun(j + p[3])[0];
            double asr = -Math.toDegrees(Math.atan(1 / (asrFactor + Math.tan(Math.toRadians(Math.abs(lat - dec))))));
            t = new double[]{angle(j, lat, m[0], p[0], true), angle(j, lat, 0.833, p[1], true), mid(j, p[2]), angle(j, lat, asr, p[3], false),
                    angle(j, lat, 0.833, p[4], false), m[1] > 0 ? angle(j, lat, m[1], p[5], false) : 18};
        }
        double night = fix(t[1] - t[4], 24), capF = m[0] / 60 * night, capI = m[1] / 60 * night;
        boolean high = Math.abs(lat) > 48;
        if (Double.isNaN(t[0]) || (high && fix(t[1] - t[0], 24) > capF)) t[0] = t[1] - capF;
        if (m[1] > 0) {
            if (Double.isNaN(t[5]) || (high && fix(t[5] - t[4], 24) > capI)) t[5] = t[4] + capI;
            if (t[5] < t[4]) t[5] += 24;
        }
        if (m.length > 3) for (int k = 0; k < 4; k++) t[k + 1] += m[k + 3] / 60;
        double off = -lng / 15;
        for (int k = 0; k < 6; k++) t[k] += off;
        if (m[1] == 0) t[5] = t[4] + (m[2] + (ramadan && method == 0 ? 30 : 0)) / 60;
        return t;
    }
}
