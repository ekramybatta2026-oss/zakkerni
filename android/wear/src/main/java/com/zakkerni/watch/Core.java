package com.zakkerni.watch;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.Calendar;
import java.util.Locale;
import java.util.TimeZone;
import org.json.JSONArray;

/** Settings, place, today's times and the next alarm. */
final class Core {
    static final String[] AR = {"الفجر", "الشروق", "الظهر", "العصر", "المغرب", "العشاء"}, EN = {"Fajr", "Sunrise", "Dhuhr", "Asr", "Maghrib", "Isha"};
    private static JSONArray cities;

    static SharedPreferences p(Context c) { return c.getSharedPreferences("zakkerni", Context.MODE_PRIVATE); }
    static boolean ar(Context c) { return "ar".equals(p(c).getString("lang", "en".equals(Locale.getDefault().getLanguage()) ? "en" : "ar")); }
    static String t(Context c, String a, String e) { return ar(c) ? a : e; }
    static String name(Context c, int k) { return ar(c) ? AR[k] : EN[k]; }

    /** [id, arabic, english, lat, lng, country] */
    static synchronized JSONArray cities(Context c) {
        if (cities == null) {
            try (InputStream in = c.getAssets().open("cities.json")) {
                ByteArrayOutputStream o = new ByteArrayOutputStream(); byte[] b = new byte[4096]; int n;
                while ((n = in.read(b)) > 0) o.write(b, 0, n);
                cities = new JSONArray(o.toString("UTF-8"));
            } catch (Exception e) { cities = new JSONArray(); }
        }
        return cities;
    }

    static final class Place { String label = ""; double lat = 24.7136, lng = 46.6753; String cc = "SA"; }

    private static double dist(double a, double b, double c, double d) {
        double r = Math.PI / 180, x = Math.pow(Math.sin((c - a) * r / 2), 2) + Math.cos(a * r) * Math.cos(c * r) * Math.pow(Math.sin((d - b) * r / 2), 2);
        return 12742 * Math.asin(Math.sqrt(x));
    }

    /** Inside a listed city its official centre is used, like the phone app. */
    static Place place(Context c) {
        Place r = new Place(); JSONArray L = cities(c); String id = p(c).getString("city", "riyadh"); JSONArray hit = null;
        if ("gps".equals(id)) {
            r.lat = p(c).getFloat("lat", 24.7136f); r.lng = p(c).getFloat("lng", 46.6753f);
            double best = 1e9;
            for (int i = 0; i < L.length(); i++) { JSONArray x = L.optJSONArray(i); double d = dist(r.lat, r.lng, x.optDouble(3), x.optDouble(4)); if (d < best) { best = d; hit = x; } }
            if (hit != null) r.cc = best < 1200 ? hit.optString(5) : "";
            if (best >= 40) { r.label = t(c, "موقعي الحالي", "My location"); return r; }
        } else {
            for (int i = 0; i < L.length(); i++) if (id.equals(L.optJSONArray(i).optString(0))) hit = L.optJSONArray(i);
        }
        if (hit != null) { r.label = hit.optString(ar(c) ? 1 : 2); r.lat = hit.optDouble(3); r.lng = hit.optDouble(4); r.cc = hit.optString(5); }
        return r;
    }

    static int method(Context c) { int m = p(c).getInt("method", -1); return m >= 0 ? m : Calc.forCountry(place(c).cc); }

    static long[] day(Context c, int add) {
        Calendar d = Calendar.getInstance(); d.add(Calendar.DAY_OF_MONTH, add);
        int y = d.get(Calendar.YEAR), m = d.get(Calendar.MONTH) + 1, dd = d.get(Calendar.DAY_OF_MONTH);
        boolean ram = false;
        try {
            android.icu.util.IslamicCalendar h = new android.icu.util.IslamicCalendar(d.getTime());
            h.setCalculationType(android.icu.util.IslamicCalendar.CalculationType.ISLAMIC_UMALQURA); h.setTime(d.getTime());
            ram = h.get(android.icu.util.Calendar.MONTH) == 8;
        } catch (Throwable ignored) { }
        Place pl = place(c);
        double[] t = Calc.compute(y, m, dd, pl.lat, pl.lng, method(c), p(c).getInt("asr", 1), ram);
        Calendar u = Calendar.getInstance(TimeZone.getTimeZone("UTC")); u.clear(); u.set(y, m - 1, dd);
        long[] r = new long[6];
        for (int i = 0; i < 6; i++) r[i] = u.getTimeInMillis() + Math.round(t[i] * 60) * 60000L;
        return r;
    }

    /** {previous time, previous index, next time, next index}; sunrise is not a prayer. */
    static long[] around(Context c, long now) {
        long pt = 0, pk = 0;
        for (int q = -1; q < 3; q++) {
            long[] d = day(c, q);
            for (int k = 0; k < 6; k++) { if (k == 1) continue; if (d[k] > now) return new long[]{pt, pk, d[k], k}; pt = d[k]; pk = k; }
        }
        return new long[]{pt, pk, now + 3600_000L, 0};
    }

    static String clock(long t) {
        Calendar c = Calendar.getInstance(); c.setTimeInMillis(t); int h = c.get(Calendar.HOUR_OF_DAY) % 12;
        return String.format(Locale.US, "%d:%02d", h == 0 ? 12 : h, c.get(Calendar.MINUTE));
    }

    static void arm(Context c) {
        AlarmManager am = c.getSystemService(AlarmManager.class); if (am == null) return;
        long[] n = around(c, System.currentTimeMillis() + 2000);
        PendingIntent pi = PendingIntent.getBroadcast(c, 1, new Intent(c, AlarmReceiver.class).setAction("fire").putExtra("k", (int) n[3]).putExtra("at", n[2]), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        if (!p(c).getBoolean("alert", true)) { am.cancel(pi); return; }
        PendingIntent show = PendingIntent.getActivity(c, 2, new Intent(c, PageActivity.class), PendingIntent.FLAG_IMMUTABLE);
        try { am.setAlarmClock(new AlarmManager.AlarmClockInfo(n[2], show), pi); }
        catch (SecurityException e) { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, n[2], pi); }
    }
}
