package com.zakkerni.watch;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import org.json.JSONArray;

/** Home, settings, city list and tasbih (extra "p"); each opens on top of the last one, so a swipe goes back. */
public class PageActivity extends Activity {
    private final Handler h = new Handler(android.os.Looper.getMainLooper());
    private String page; private LinearLayout col; private ScrollView sv; private LocationListener ll; private TextView gps;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        page = getIntent().getStringExtra("p"); if (page == null) page = "home";
        if (page.equals("home") && Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
    }
    @Override protected void onResume() { super.onResume(); draw(0); }
    @Override protected void onPause() { super.onPause(); h.removeCallbacksAndMessages(null); stopGps(); }

    private void draw(int scroll) {
        h.removeCallbacksAndMessages(null);
        if (page.equals("tasbih")) { tasbih(); return; }
        sv = new ScrollView(this); sv.setBackgroundColor(0xFF000000); sv.setFocusableInTouchMode(true); sv.setVerticalScrollBarEnabled(true);
        col = new LinearLayout(this); col.setOrientation(LinearLayout.VERTICAL); col.setGravity(Gravity.CENTER_HORIZONTAL); sv.addView(col);
        switch (page) { case "settings": settings(); break; case "cities": cities(); break; default: home(); }
        col.setPadding(0, 0, 0, Ui.d(this, 60));
        setContentView(sv); sv.requestFocus();   // the crown / bezel scrolls the focused view
        if (scroll > 0) sv.post(() -> sv.scrollTo(0, scroll));
        Core.arm(this);
    }

    private void home() {
        final long[] a = Core.around(this, System.currentTimeMillis());
        int H = getResources().getDisplayMetrics().heightPixels;
        FrameLayout top = new FrameLayout(this);
        final boolean round = getResources().getConfiguration().isScreenRound();
        View ring = new View(this) {
            final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            @Override protected void onDraw(Canvas c) {
                float w = Ui.d(getContext(), 6), m = w; p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(w); p.setStrokeCap(Paint.Cap.ROUND);
                p.setColor(Ui.CARD); c.drawArc(m, m, getWidth() - m, getHeight() - m, 0, 360, false, p);
                float f = a[2] > a[0] ? (System.currentTimeMillis() - a[0]) / (float) (a[2] - a[0]) : 0;
                p.setColor(Ui.ORANGE); c.drawArc(m, m, getWidth() - m, getHeight() - m, -90, 360 * Math.min(1, f), false, p);
            }
        };
        if (round) top.addView(ring);
        LinearLayout v = new LinearLayout(this); v.setOrientation(LinearLayout.VERTICAL); v.setGravity(Gravity.CENTER);
        v.addView(Ui.text(this, Core.place(this).label, 14, 0xFFFFFFFF));
        v.addView(Ui.text(this, Core.name(this, (int) a[3]), 34, Ui.OR_T));
        v.addView(Ui.text(this, Core.clock(a[2]), 24, 0xFFFFFFFF));
        final TextView cd = Ui.text(this, "", 20, 0xFFFFFFFF); Ui.bg(cd, Ui.PURPLE, 18); v.addView(cd, Ui.lp(this, 130, 36, 8));
        top.addView(v, new FrameLayout.LayoutParams(-1, -1));
        col.addView(top, new LinearLayout.LayoutParams(-1, H));
        final Runnable[] tick = new Runnable[1];
        tick[0] = () -> {
            long s = (a[2] - System.currentTimeMillis() + 999) / 1000;
            if (s <= 0) { draw(0); return; }
            cd.setText(String.format(java.util.Locale.US, "%02d:%02d:%02d", s / 3600, s / 60 % 60, s % 60)); ring.invalidate(); h.postDelayed(tick[0], 1000);
        };
        tick[0].run();
        long[] d = Core.day(this, 0);
        for (int k = 0; k < 6; k++) {
            boolean on = k == a[3] && d[k] == a[2]; int c = on ? 0xFF2A1440 : 0xFFFFFFFF;
            pair(Core.name(this, k), Core.clock(d[k]), on ? Ui.ORANGE : Ui.CARD, c, null, 4);
        }
        pair(Core.t(this, "التسبيح", "Tasbih"), "", Ui.CARD, 0xFFFFFFFF, x -> open("tasbih"), 12);
        pair(Core.t(this, "الإعدادات", "Settings"), "", Ui.CARD, 0xFFFFFFFF, x -> open("settings"), 4);
    }

    private void open(String p) { startActivity(new Intent(this, PageActivity.class).putExtra("p", p)); }

    /** A row: name at the reading side, value at the other. */
    private TextView pair(String name, String val, int bg, int color, View.OnClickListener fn, float top) {
        FrameLayout f = new FrameLayout(this); f.setPadding(Ui.d(this, 14), 0, Ui.d(this, 14), 0); Ui.bg(f, bg, 14);
        boolean ar = Core.ar(this);
        TextView n = Ui.text(this, name, 15, color), v = Ui.text(this, val, 15, color);
        f.addView(n, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER_VERTICAL | (ar ? Gravity.RIGHT : Gravity.LEFT)));
        f.addView(v, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER_VERTICAL | (ar ? Gravity.LEFT : Gravity.RIGHT)));
        if (fn != null) f.setOnClickListener(fn);
        col.addView(f, Ui.lp(this, 200, 38, top)); return n;
    }
    private void two(String name, String sub, View.OnClickListener fn) {
        LinearLayout l = new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL); l.setGravity(Gravity.CENTER); Ui.bg(l, Ui.CARD, 14);
        l.addView(Ui.text(this, name, 15, 0xFFFFFFFF)); l.addView(Ui.text(this, sub, 12, Ui.LAV)); l.setOnClickListener(fn); col.addView(l, Ui.lp(this, 200, 50, 4));
    }
    private void sw(String name, String key, boolean def) {
        boolean on = Core.p(this).getBoolean(key, def);
        pair(name, on ? "●" : "○", Ui.CARD, on ? Ui.OR_T : 0xFFFFFFFF, x -> set(e -> e.putBoolean(key, !on)), 4);
    }
    private interface Ed { void go(SharedPreferences.Editor e); }
    private void set(Ed f) { SharedPreferences.Editor e = Core.p(this).edit(); f.go(e); e.apply(); draw(sv == null ? 0 : sv.getScrollY()); }

    private void title(String s) { col.addView(Ui.text(this, s, 17, 0xFFFFFFFF), Ui.lp(this, -1, -1, 24)); }

    private void settings() {
        title(Core.t(this, "الإعدادات", "Settings"));
        two(Core.t(this, "المدينة", "City"), Core.place(this).label, x -> open("cities"));
        gps = pair(Core.t(this, "تحديد موقعي", "Use my location"), "", Ui.CARD, 0xFFFFFFFF, x -> locate(), 4);
        int m = Core.p(this).getInt("method", -1); String[] N = Core.ar(this) ? Calc.AR : Calc.EN;
        two(Core.t(this, "طريقة الحساب", "Method"), (m < 0 ? Core.t(this, "تلقائي: ", "Automatic: ") : "") + N[Core.method(this)], x -> set(e -> e.putInt("method", m + 1 >= Calc.KEYS.length ? -1 : m + 1)));
        int asr = Core.p(this).getInt("asr", 1);
        pair(Core.t(this, "العصر الحنفي", "Hanafi Asr"), asr == 2 ? "●" : "○", Ui.CARD, asr == 2 ? Ui.OR_T : 0xFFFFFFFF, x -> set(e -> e.putInt("asr", asr == 2 ? 1 : 2)), 4);
        sw(Core.t(this, "تنبيه الأذان", "Adhan alert"), "alert", true);
        sw(Core.t(this, "صوت الأذان", "Adhan sound"), "sound", false);
        pair(Core.t(this, "تجربة التنبيه", "Test alert"), "", Ui.CARD, 0xFFFFFFFF, x -> startActivity(new Intent(this, AlertActivity.class).putExtra("k", 2).putExtra("at", System.currentTimeMillis())), 4);
        pair(Core.t(this, "English", "العربية"), "", Ui.CARD, 0xFFFFFFFF, x -> { String l = Core.ar(this) ? "en" : "ar"; set(e -> e.putString("lang", l)); }, 4);
    }

    private void cities() {
        title(Core.t(this, "المدينة", "City"));
        JSONArray L = Core.cities(this); String cur = Core.p(this).getString("city", "riyadh");
        for (int i = 0; i < L.length(); i++) {
            JSONArray c = L.optJSONArray(i); String id = c.optString(0);
            TextView t = Ui.text(this, c.optString(Core.ar(this) ? 1 : 2), 15, 0xFFFFFFFF); Ui.bg(t, id.equals(cur) ? Ui.PURPLE : Ui.CARD, 14);
            t.setOnClickListener(x -> { Core.p(this).edit().putString("city", id).apply(); Core.arm(this); finish(); });
            col.addView(t, Ui.lp(this, 180, 36, 4));
        }
    }

    private void tasbih() {
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        LinearLayout v = new LinearLayout(this); v.setOrientation(LinearLayout.VERTICAL); v.setGravity(Gravity.CENTER); v.setBackgroundColor(0xFF000000);
        final int[] n = {Core.p(this).getInt("tasbih", 0)}; final Vibrator vib = getSystemService(Vibrator.class);
        final TextView t = Ui.text(this, String.valueOf(n[0]), 54, Ui.OR_T); Ui.bg(t, Ui.CARD, 45);
        t.setOnClickListener(x -> { n[0]++; t.setText(String.valueOf(n[0])); Core.p(this).edit().putInt("tasbih", n[0]).apply(); if (vib != null) vib.vibrate(VibrationEffect.createOneShot(n[0] % 33 == 0 ? 500 : 35, VibrationEffect.DEFAULT_AMPLITUDE)); });
        v.addView(t, Ui.lp(this, 170, 125, 0));
        TextView r = Ui.text(this, Core.t(this, "تصفير", "Reset"), 14, 0xFFFFFFFF); Ui.bg(r, Ui.PURPLE, 16); r.setOnClickListener(x -> { n[0] = 0; t.setText("0"); Core.p(this).edit().putInt("tasbih", 0).apply(); });
        v.addView(r, Ui.lp(this, 80, 32, 8)); setContentView(v);
    }

    private void locate() {
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED && checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION}, 2); return;
        }
        if (ll != null) return;
        final LocationManager lm = getSystemService(LocationManager.class); if (lm == null) return;
        gps.setText(Core.t(this, "جارٍ التحديد…", "Locating…"));
        ll = new LocationListener() {
            @Override public void onLocationChanged(Location l) { stopGps(); set(e -> e.putString("city", "gps").putFloat("lat", (float) l.getLatitude()).putFloat("lng", (float) l.getLongitude())); }
            @Override public void onStatusChanged(String p, int s, Bundle b) { }
            @Override public void onProviderEnabled(String p) { }
            @Override public void onProviderDisabled(String p) { }
        };
        boolean any = false;
        for (String p : lm.getProviders(true)) { if (p.equals("passive")) continue; try { lm.requestLocationUpdates(p, 0, 0, ll); any = true; } catch (Exception ignored) { } }
        Runnable fail = () -> { stopGps(); if (gps != null) gps.setText(Core.t(this, "تعذّر التحديد", "Not found")); };
        if (any) h.postDelayed(fail, 90_000); else fail.run();
    }
    private void stopGps() { if (ll != null) { try { getSystemService(LocationManager.class).removeUpdates(ll); } catch (Exception ignored) { } ll = null; } }
    /** onResume redraws after the permission dialog; start looking once it has. */
    @Override public void onRequestPermissionsResult(int r, String[] p, int[] g) { if (r == 2) for (int x : g) if (x == PackageManager.PERMISSION_GRANTED) { new Handler(android.os.Looper.getMainLooper()).postDelayed(this::locate, 400); break; } }
}
