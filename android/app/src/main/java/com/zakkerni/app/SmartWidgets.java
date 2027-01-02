package com.zakkerni.app;

import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.SystemClock;
import android.util.TypedValue;
import android.view.View;
import android.widget.RemoteViews;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Three widgets that show more as they grow: clock + weather, prayer times, player. Small (2x2), wide (4x2) and tall (2x4, 4x4). */
final class SmartWidgets {
    private static final int SMALL = 0, WIDE = 1, TALL = 2, ROW = 3, BIG = 4;   // ROW: one cell high · BIG: wide and three cells or more

    private SmartWidgets() { }

    /** vivo reports the portrait height too large and the landscape one too small. */
    static int height(WidgetRenderer.Cfg g) { return g.hmin > 0 ? (g.hmin + g.hdp) / 2 : g.hdp; }

    private static int shape(WidgetRenderer.Cfg g) {
        int h = height(g);
        if (h > 0 && h < 110) return ROW;
        if (g.wdp >= 220) return h >= 195 ? BIG : WIDE;
        return h >= 215 ? TALL : SMALL;
    }

    /** Text scale: 1 at the size the layout was drawn for. */
    private static float scale(WidgetRenderer.Cfg g, float w, float h, float max) {
        float user = g.font == 0 ? .88f : g.font == 2 ? 1.12f : 1f;
        if (g.wdp <= 0 || g.hdp <= 0) return user;
        return Math.max(.74f, Math.min(max, Math.min(g.wdp / w, height(g) / h))) * user;
    }

    static RemoteViews build(Context c, WidgetRenderer.Cfg g, int type) {
        return type == WidgetRenderer.T_SCLOCK ? clock(c, g) : type == WidgetRenderer.T_SPRAY ? prayer(c, g) : type == WidgetRenderer.T_SZIKR ? zikr(c, g) : type == WidgetRenderer.T_STASB ? beads(c, g) : player(c, g);
    }

    /* ---------- colours ---------- */
    private static int main(WidgetRenderer.Cfg g) { return WidgetRenderer.darkText(g) ? 0xFF2A1F36 : 0xFFFFFFFF; }
    private static int sub(WidgetRenderer.Cfg g) { return WidgetRenderer.darkText(g) ? 0xFF6B5E7B : 0xEEFFF0E2; }
    private static int hi(WidgetRenderer.Cfg g) {
        boolean d = WidgetRenderer.darkText(g);
        return WidgetRenderer.orangeBg(g.style) ? (d ? 0xFF7137A8 : 0xFF4A1C78) : d ? 0xFFC2580C : 0xFFFFB066;
    }

    /* ---------- clock + weather + date ---------- */
    private static RemoteViews clock(Context c, WidgetRenderer.Cfg g) {
        int k = shape(g);
        RemoteViews v = new RemoteViews(c.getPackageName(), k == SMALL ? R.layout.sw_clock_s : k == ROW ? R.layout.sw_clock_r : k == TALL ? R.layout.sw_clock_t : k == BIG && height(g) >= 300 ? R.layout.sw_clock_t : R.layout.sw_clock_w);
        WidgetRenderer.applyBg(v, g);
        int main = main(g), sub = sub(g), hi = hi(g);
        time(c, v, g, main, hi);
        text(c, v, R.id.k_greg, greg(c, k == SMALL || k == ROW ? "EEEE d MMMM" : "EEEE d MMMM yyyy"), main, 0);
        text(c, v, R.id.k_hijri, WidgetRenderer.hijri(c), hi, 0);
        SharedPreferences w = Weather.prefs(c);
        boolean fresh = Weather.fresh(c);
        text(c, v, R.id.k_temp, fresh ? deg(c, w.getFloat("temp", 0)) : "--°", main, 0);
        v.setViewVisibility(R.id.k_wi, fresh ? View.VISIBLE : View.GONE);
        if (fresh) { v.setImageViewResource(R.id.k_wi, Weather.drawable(w.getInt("code", 0), w.getBoolean("day", true), true)); v.setInt(R.id.k_wi, "setColorFilter", main); }
        if (k == ROW) { v.setInt(R.id.s_line, "setColorFilter", main); v.setInt(R.id.s_line, "setImageAlpha", 64); }
        if (k != SMALL && k != ROW) {
            v.setInt(R.id.s_line, "setColorFilter", main);
            v.setInt(R.id.s_line, "setImageAlpha", 64);
            String city = AdhanScheduler.prefs(c).getString(AdhanScheduler.KEY_CITY, "");
            text(c, v, R.id.w_city, city, main, 0);
            v.setViewVisibility(R.id.w_city, city.isEmpty() ? View.GONE : View.VISIBLE);
            text(c, v, R.id.k_wdesc, fresh ? Weather.desc(w.getInt("code", 0)) : "يظهر الطقس عند الاتصال بالإنترنت", sub, 0);
            boolean mm = fresh && w.contains("max");
            int tile = WidgetRenderer.darkText(g) ? R.drawable.w_tile_d : R.drawable.w_tile_l;
            text(c, v, R.id.k_max, L.t("العظمى") + " " + (mm ? deg(c, w.getFloat("max", 0)) : "--°"), hi, 0);
            text(c, v, R.id.k_min, L.t("الصغرى") + " " + (mm ? deg(c, w.getFloat("min", 0)) : "--°"), main, 0);
            v.setInt(R.id.k_max, "setBackgroundResource", tile); v.setInt(R.id.k_min, "setBackgroundResource", tile);
            go(c, v, R.id.k_wx, "weather");
        } else go(c, v, R.id.k_temp, "weather");
        go(c, v, R.id.widget_root, "clock"); go(c, v, R.id.k_time, "clock"); go(c, v, R.id.s_dates, "calendar");
        return v;
    }

    /* ---------- prayer times ---------- */
    private static final int[] N = {R.id.n0, R.id.n1, R.id.n2, R.id.n3, R.id.n4}, T = {R.id.t0, R.id.t1, R.id.t2, R.id.t3, R.id.t4}, C = {R.id.c0, R.id.c1, R.id.c2, R.id.c3, R.id.c4};

    private static RemoteViews prayer(Context c, WidgetRenderer.Cfg g) {
        int k = shape(g), fmt = g.fmt == 2 ? 2 : 1;
        if (k == WIDE && height(g) > 0 && height(g) < 122) k = ROW;   // too low for the five times
        boolean wide = k == WIDE || k == BIG, list = wide || k == TALL;
        RemoteViews v = new RemoteViews(c.getPackageName(), k == SMALL ? R.layout.sw_pray_s : k == ROW ? R.layout.sw_pray_r : k == WIDE ? R.layout.sw_pray_w : k == BIG ? R.layout.sw_pray_x : R.layout.sw_pray_t);
        WidgetRenderer.applyBg(v, g);
        int main = main(g), sub = sub(g), hi = hi(g);
        go(c, v, R.id.widget_root, "adhan");
        SharedPreferences w = Weather.prefs(c);
        boolean fresh = Weather.fresh(c);
        String city = AdhanScheduler.prefs(c).getString(AdhanScheduler.KEY_CITY, "");
        if (k == ROW) { time(c, v, g, main, hi); word(c, v, g, main, hi); v.setViewVisibility(R.id.k_ap, View.VISIBLE); v.setInt(R.id.s_line, "setColorFilter", main); v.setInt(R.id.s_line, "setImageAlpha", 64); go(c, v, R.id.k_time, "clock"); }
        else {
            WText.set(c, v, R.id.w_city, L.t(city), main, 0, 0, R.drawable.wi_pin);
            v.setViewVisibility(R.id.w_city, g.city && !city.isEmpty() ? View.VISIBLE : View.GONE);
        }
        if (wide) {
            // the clock: the digits alone, and its word beside them
            String f = g.fmt == 2 ? "HH:mm" : "h:mm";
            v.setCharSequence(R.id.k_time, "setFormat12Hour", f); v.setCharSequence(R.id.k_time, "setFormat24Hour", f);
            v.setTextColor(R.id.k_time, main);
            word(c, v, g, main, hi);
            go(c, v, R.id.s_clock, "clock");
            text(c, v, R.id.w_dates, L.t(greg(c, k == BIG ? "EEEE d MMMM yyyy" : "EEEE d MMMM")) + "  •  " + L.t(WidgetRenderer.hijri(c)).replaceAll("\\s*هـ$", ""), main, 0);
            go(c, v, R.id.w_dates, "calendar");
        } else if (k == TALL) {
            text(c, v, R.id.w_greg, greg(c, "EEEE d MMMM"), main, 0);
            text(c, v, R.id.w_hijri, WidgetRenderer.hijri(c), main, 0);
            go(c, v, R.id.s_dates, "calendar");
        }
        if (list) {
            int wi = fresh ? Weather.drawable(w.getInt("code", 0), w.getBoolean("day", true), k == BIG) : 0;
            if (k == BIG) { v.setViewVisibility(R.id.w_wi, fresh ? View.VISIBLE : View.GONE); if (fresh) { v.setImageViewResource(R.id.w_wi, wi); v.setInt(R.id.w_wi, "setColorFilter", main); } }
            WText.set(c, v, R.id.w_temp, fresh ? deg(c, w.getFloat("temp", 0)) : "", main, 0, 0, k == BIG ? 0 : wi);
            v.setViewVisibility(R.id.w_temp, fresh ? View.VISIBLE : View.GONE);
            go(c, v, R.id.s_place, "weather");
            if (k == BIG) {
                boolean mm = fresh && w.contains("max");
                text(c, v, R.id.w_hl, mm ? L.t("الصغرى") + " " + deg(c, w.getFloat("min", 0)) + " · " + L.t("العظمى") + " " + deg(c, w.getFloat("max", 0)) : "", hi, 0);
                v.setViewVisibility(R.id.w_hl, mm ? View.VISIBLE : View.GONE);
            }
            v.setInt(R.id.s_strip, "setBackgroundResource", WidgetRenderer.darkText(g) ? R.drawable.w_tile_d : R.drawable.w_strip);
        }
        // sunrise is not a prayer
        JSONArray all = AdhanScheduler.list(c), a = new JSONArray();
        for (int i = 0; i < all.length(); i++) { JSONObject o = all.optJSONObject(i); if (o != null && !o.optString("n").contains("الشروق")) a.put(o); }
        long now = System.currentTimeMillis();
        JSONObject n = AdhanScheduler.next(a, now);
        // for half an hour after an adhan: that prayer and how long ago it was
        boolean since = false;
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i); long t = o.optLong("t");
            if (t <= now + 1500 && now - t < WidgetRenderer.SINCE_MS) { n = o; since = true; }
        }
        if (n == null) {
            text(c, v, R.id.w_next, "افتح ذَكِّروني", main, 0);
            if (k == SMALL) v.setViewVisibility(R.id.w_time, View.GONE);
            v.setViewVisibility(R.id.w_chrono, View.INVISIBLE);
            if (list) for (int id : C) v.setViewVisibility(id, View.GONE);
            return v;
        }
        long at = n.optLong("t");
        String nm = L.t(n.optString("n"));
        text(c, v, R.id.w_next, L.en() ? (since ? "Since " + nm : nm + " in") : nm + (since ? " منذ" : " بعد"), main, 0);
        if (k == SMALL) text(c, v, R.id.w_time, words(WidgetRenderer.fmtTime(c, at, fmt)), main, 0);
        // hours, minutes and seconds, counted by the system itself; after an adhan the minutes and seconds alone
        v.setChronometer(R.id.w_chrono, SystemClock.elapsedRealtime() + (at - now), (!since && at - now < 3_600_000L ? String.format(Locale.getDefault(), "%d", 0) + ":" : "") + "%s", true);
        v.setChronometerCountDown(R.id.w_chrono, !since);
        v.setTextColor(R.id.w_chrono, hi);
        v.setViewVisibility(R.id.w_chrono, View.VISIBLE);
        if (!list) return v;
        List<JSONObject> day = AdhanScheduler.dayOf(a, n);
        for (int i = 0; i < 5; i++) {
            v.setViewVisibility(C[i], i < day.size() ? View.VISIBLE : View.GONE);
            if (i >= day.size()) continue;
            JSONObject o = day.get(i);
            boolean on = o.optLong("t") == at;
            int col = on ? 0xFF2A1440 : o.optLong("t") < now ? (main & 0x8CFFFFFF) : main;   // a prayer that is over steps back
            v.setInt(C[i], "setBackgroundResource", on ? R.drawable.w_pill_o : 0);
            String t = WidgetRenderer.fmtTime(c, o.optLong("t"), fmt);
            text(c, v, N[i], o.optString("n"), col, 0);
            text(c, v, T[i], t.replaceAll("\\s*[صم]$", ""), col, 0);
        }
        return v;
    }

    /* ---------- adhkar ---------- */
    private static final String ZIKR = "zikr_state";
    /** From the page: {"until":end of the day, "au":next prayer, "s":{"morning":[done,total,percent],…}, "w":[[from,section,1 when it is due],…]} */
    static void saveZikr(Context c, String json) {
        AdhanScheduler.prefs(c).edit().putString(ZIKR, json).apply();
        try {
            AppWidgetManager m = AppWidgetManager.getInstance(c);
            for (int id : m.getAppWidgetIds(new ComponentName(c, SmartZikr.class))) m.updateAppWidget(id, WidgetRenderer.build(c, WidgetRenderer.T_SZIKR, WidgetRenderer.Cfg.load(c, id)));
        } catch (Exception ignored) { }
    }

    private static final String[] ZK = {"morning", "evening", "sleep", "after"}, ZN = {"الصباح", "المساء", "النوم", "بعد الصلاة"};
    private static final int[] ZI = {R.drawable.wi_morning, R.drawable.wi_evening, R.drawable.wi_sleep, R.drawable.wi_after}, ZB = {R.drawable.w_ic_morning, R.drawable.w_ic_evening, R.drawable.w_ic_sleep, R.drawable.w_ic_after};

    private static RemoteViews zikr(Context c, WidgetRenderer.Cfg g) {
        int k = shape(g);
        boolean wide = k == WIDE || k == BIG;
        RemoteViews v = new RemoteViews(c.getPackageName(), wide ? R.layout.sw_zikr_w : k == ROW ? R.layout.sw_zikr_r : R.layout.sw_zikr_s);
        WidgetRenderer.applyBg(v, g);
        int main = main(g), hi = hi(g), due = 0;
        boolean isNow = false;
        long now = System.currentTimeMillis();
        int[][] st = new int[4][3];
        try {
            JSONObject o = new JSONObject(AdhanScheduler.prefs(c).getString(ZIKR, "{}")), s = o.optJSONObject("s");
            JSONArray w = o.optJSONArray("w");
            for (int i = 0; w != null && i < w.length() && w.getJSONArray(i).getLong(0) <= now; i++) {
                due = java.util.Arrays.asList(ZK).indexOf(w.getJSONArray(i).getString(1)); isNow = w.getJSONArray(i).getInt(2) == 1;
            }
            due = Math.max(0, due);
            for (int i = 0; s != null && i < 4; i++) {
                JSONArray x = s.optJSONArray(ZK[i]); if (x == null) continue;
                for (int j = 0; j < 3; j++) st[i][j] = x.getInt(j);
                if (now >= o.optLong(i == 3 ? "au" : "until", Long.MAX_VALUE)) st[i][0] = st[i][2] = 0;   // a new day, or a new prayer for the ones after it
            }
        } catch (Exception ignored) { }
        boolean full = st[due][1] > 0 && st[due][0] >= st[due][1];
        String cnt = st[due][1] == 0 ? L.t("افتح ذَكِّروني") : WidgetRenderer.digits(c, st[due][0] + " ") + L.t("من") + WidgetRenderer.digits(c, " " + st[due][1]);
        go(c, v, R.id.widget_root, ZK[due]);
        text(c, v, R.id.z_name, "أذكار " + ZN[due], main, 0);
        text(c, v, R.id.z_cnt, cnt, k == ROW ? hi : main, 0);
        v.setImageViewResource(R.id.z_ic, full ? R.drawable.wi_check : ZI[due]);
        if (k != ROW) { text(c, v, R.id.z_when, full ? "تقبّل الله" : isNow ? "وقتها الآن" : "القادمة", full ? 0xFF7FDFC6 : hi, 0); }
        if (wide || k == ROW) {
            v.setInt(R.id.z_ic, "setBackgroundResource", full ? ZB[3] : ZB[due]);
            text(c, v, R.id.z_go, st[due][0] > 0 ? "أكمل" : "ابدأ", 0xFF2A1440, 0);
            v.setViewVisibility(R.id.z_go, full ? View.GONE : View.VISIBLE);
        } else {
            v.setInt(R.id.z_ic, "setColorFilter", full ? 0xFF7FDFC6 : main);
            v.setProgressBar(R.id.z_ring, 100, st[due][2], false);
            v.setViewVisibility(R.id.z_ring, full ? View.GONE : View.VISIBLE);
            v.setViewVisibility(R.id.z_ring_ok, full ? View.VISIBLE : View.GONE);
        }
        if (wide) {
            v.setProgressBar(R.id.z_bar, 100, st[due][2], false);
            int[] box = {R.id.z_c0, R.id.z_c1, R.id.z_c2}, ic = {R.id.z_i0, R.id.z_i1, R.id.z_i2}, nm = {R.id.z_n0, R.id.z_n1, R.id.z_n2};
            for (int i = 0, j = 0; i < 4; i++) {
                if (i == due) continue;
                boolean ok = st[i][1] > 0 && st[i][0] >= st[i][1];
                text(c, v, nm[j], ZN[i], main, 0);
                v.setImageViewResource(ic[j], ok ? R.drawable.wi_check : ZI[i]);
                v.setInt(ic[j], "setColorFilter", ok ? 0xFF7FDFC6 : main);
                v.setInt(box[j], "setBackgroundResource", WidgetRenderer.darkText(g) ? R.drawable.w_tile_d : R.drawable.w_strip);
                go(c, v, box[j++], ZK[i]);
            }
        }
        return v;
    }

    /* ---------- the beads ---------- */
    private static RemoteViews beads(Context c, WidgetRenderer.Cfg g) {
        int k = shape(g);
        boolean wide = k == WIDE || k == BIG, row = k == ROW;
        RemoteViews v = new RemoteViews(c.getPackageName(), wide ? R.layout.sw_tasb_w : row ? R.layout.sw_tasb_r : R.layout.sw_tasb_s);
        WidgetRenderer.applyBg(v, g);
        int main = main(g), sub = sub(g), hi = hi(g);
        JSONObject o = SmartTasbih.load(c);
        int n = o.optInt("n"), to = o.optInt("to"), r = o.optInt("r"), day = o.optInt("day");
        String z = o.optJSONArray("L").optString(o.optInt("k")).replaceAll("[\\u064B-\\u0652\\u0670]", "");   // a small label is easier to read without the marks
        boolean slim = row && g.wdp > 0 && g.wdp < 230;   // no room for the button
        // the dhikr is always whole: smaller letters, then a second line
        float room = g.wdp <= 0 ? (wide ? 150 : 120) : Math.max(60, wide ? g.wdp * .5f : row ? g.wdp - (slim ? 100 : 155) : g.wdp - 32);
        WText.name(c, v, R.id.b_zikr, z, main, Math.abs(WText.size(v.getLayoutId(), R.id.b_zikr)), room, wide ? 3 : 2, wide ? Math.max(34, height(g) * .36f) : 32, true);
        text(c, v, R.id.b_day, WidgetRenderer.digits(c, L.t("اليوم") + " " + day + (wide && r > 0 ? "  •  " + L.t("دورات") + " " + r : "")), wide || row ? hi : sub, 0);
        v.setImageViewBitmap(R.id.b_ring, SmartTasbih.ring(c, WidgetRenderer.digits(c, String.valueOf(n)), to > 0 ? L.t("من") + " " + WidgetRenderer.digits(c, String.valueOf(to)) : "", to > 0 ? n / (float) to : 0, main, hi, sub, row));
        v.setContentDescription(R.id.b_ring, L.t("سبّح"));
        v.setOnClickPendingIntent(R.id.widget_root, SmartTasbih.tap(c, "tap", 0));
        go(c, v, R.id.b_zikr, "tasbih");
        if (wide || row) { v.setInt(R.id.b_nexti, "setColorFilter", main); v.setOnClickPendingIntent(R.id.b_next, SmartTasbih.tap(c, "next", 1)); v.setInt(R.id.b_next, "setBackgroundResource", WidgetRenderer.darkText(g) ? R.drawable.w_tile_d : R.drawable.w_strip); }
        if (row) v.setViewVisibility(R.id.b_next, slim ? View.GONE : View.VISIBLE);
        if (wide) {
            text(c, v, R.id.b_nextt, "التالي", main, 0); text(c, v, R.id.b_zerot, "صفّر", main, 0);
            v.setInt(R.id.b_zeroi, "setColorFilter", main); v.setOnClickPendingIntent(R.id.b_zero, SmartTasbih.tap(c, "zero", 2));
            v.setInt(R.id.b_zero, "setBackgroundResource", WidgetRenderer.darkText(g) ? R.drawable.w_tile_d : R.drawable.w_strip);
        }
        return v;
    }

    /* ---------- player ---------- */
    private static RemoteViews player(Context c, WidgetRenderer.Cfg g) {
        int k = shape(g);
        if (k == WIDE && height(g) > 0 && height(g) < 124) k = ROW;   // too low for the full set of buttons
        if (k == SMALL && g.wdp >= 165 && height(g) > 0 && height(g) < 124) k = ROW;
        if (k == ROW) return WidgetRenderer.buildPlayer(c, g, WidgetRenderer.T_PLAYER);
        if (k == BIG) k = height(g) >= 215 ? TALL : WIDE;
        // three columns: the picture beside the names, the bar under both; two columns: the picture over the names, and three buttons
        boolean mid = k == SMALL && g.wdp >= 165 || k == WIDE && g.wdp > 0 && g.wdp < 255, tiny = k == SMALL && !mid;
        if (mid) k = WIDE;
        boolean flat = k == TALL && g.wdp >= 262 && height(g) < 330;   // all the buttons on one row: they sit lower and leave their room to the picture
        float s = tiny ? 1 : mid ? scale(g, 200, 150, 1.25f) : k == WIDE ? scale(g, 310, 150, 1.25f) : scale(g, 155, 290, 1.5f);
        RemoteViews v = WidgetRenderer.buildPlayer(c, g, WidgetRenderer.T_PLAYER_L, tiny ? R.layout.sw_play_q : mid ? R.layout.sw_play_m : k == WIDE ? R.layout.sw_play_w : flat ? R.layout.sw_play_b : R.layout.sw_play_t, s);
        PlayerService p = PlayerService.inst;
        int sub = sub(g);
        {
            v.setImageViewBitmap(R.id.p_art, disc(c, p != null ? p.art : null));
            boolean on = p != null && p.isPlaying();   // the waves round the picture move while it plays
            v.setViewVisibility(R.id.p_wave, on ? View.VISIBLE : View.GONE);
            v.setViewVisibility(R.id.p_wave0, on ? View.GONE : View.VISIBLE);
            android.content.SharedPreferences sp = c.getSharedPreferences(PlayerService.PREFS, Context.MODE_PRIVATE);
            String nm = p != null ? p.title : sp.getString("title", ""), ar = p != null ? p.artist : sp.getString("artist", "");
            if (k == WIDE || tiny) {   // room for two lines
                boolean none = nm == null || nm.isEmpty();
                float user = g.font == 0 ? .88f : g.font == 2 ? 1.12f : 1f;
                WText.two(c, v, R.id.p_title, L.t(none ? c.getString(R.string.app_name) : nm), main(g), L.t(none ? "اضغط لاختيار الملفات" : ar == null ? "" : ar), sub, (tiny ? 16 : mid ? 19 : 21) * user * Math.max(1, Math.min(1.3f, height(g) / 168f)), g.wdp <= 0 ? tiny ? 110 : 190 : tiny ? Math.max(80, g.wdp - 36) : Math.max(84, g.wdp - (mid ? 112 : 128)));
                v.setViewVisibility(R.id.p_artist, View.GONE);
            } else if (g.wdp >= 170 && nm != null && !nm.isEmpty()) {
                WText.pair(c, v, R.id.p_title, L.t(nm), main(g), L.t(ar == null ? "" : ar), sub, 17 * Math.min(1.25f, s), g.wdp - 36);
                v.setViewVisibility(R.id.p_artist, View.GONE);
            }
        }
        long dur = p != null ? p.durationMs() : 0, pos = p != null ? p.positionMs() : 0;
        text(c, v, R.id.p_pos, WidgetRenderer.digits(c, ClockWidgets.clock(Math.max(0, pos))), sub, k == WIDE ? 12.5f * Math.max(.95f, s) : 11 * s);
        text(c, v, R.id.p_dur, WidgetRenderer.digits(c, ClockWidgets.clock(Math.max(0, dur))), sub, k == WIDE ? 12.5f * Math.max(.95f, s) : 11 * s);
        buttons(c, v, g, k == WIDE, flat, tiny);
        return v;
    }

    /** The glass buttons. Their size comes from the widget's: as large as its width and height allow, with the gaps left equal by the layout. */
    private static void buttons(Context c, RemoteViews v, WidgetRenderer.Cfg g, boolean wide, boolean flat, boolean tiny) {
        PlayerService p = PlayerService.inst;
        android.content.SharedPreferences sp = c.getSharedPreferences(PlayerService.PREFS, Context.MODE_PRIVATE);
        boolean sh = p != null ? p.shuffle : sp.getBoolean("shuffle", false), timer = p != null && (p.sleepAt > 0 || p.sleepEnd), on = p != null && p.isPlaying();
        int rep = p != null ? p.repeat : sp.getInt("repeat", 0), hi = hi(g), off = WidgetRenderer.darkText(g) ? main(g) : 0xFFF6F0E3;
        glass(c, v, R.id.p_shuf, R.drawable.ic_p_shuffle, sh ? hi : off, false);
        glass(c, v, R.id.p_prev, R.drawable.ic_p_prev, off, false);
        glass(c, v, R.id.p_toggle, on ? R.drawable.ic_p_pause : R.drawable.ic_p_play, 0xFFFFFFFF, true);
        glass(c, v, R.id.p_next, R.drawable.ic_p_next, off, false);
        glass(c, v, R.id.p_rep, rep == 2 ? R.drawable.ic_p_repeat_one : R.drawable.ic_p_repeat, rep > 0 ? hi : off, false);
        glass(c, v, R.id.p_timer, R.drawable.ic_p_timer, timer ? hi : off, false);
        float w = (g.wdp > 0 ? g.wdp : wide || flat ? 300 : 150) - 33, h = height(g) > 0 ? height(g) : wide ? 150 : 230, f;
        if (tiny) f = Math.max(.6f, Math.min(1.5f, Math.min((w - 6) / 134f, h * .27f / 50f)));
        else if (wide || flat) {
            // at full size: three of 38, two of 42 and one of 50, and at least 5 between them
            boolean t = true, s = true;
            f = (w - 30) / 248f;
            if (f < .7f) { t = false; f = (w - 25) / 210f; }
            if (f < .7f) { s = false; f = (w - 20) / 172f; }
            f = Math.max(.6f, Math.min(1.5f, Math.min(f, h * (wide ? .315f : .225f) / 50f)));
            v.setViewVisibility(R.id.p_timer, t ? View.VISIBLE : View.GONE); v.setViewVisibility(R.id.p_g2, t ? View.VISIBLE : View.GONE);
            v.setViewVisibility(R.id.p_shuf, s ? View.VISIBLE : View.GONE); v.setViewVisibility(R.id.p_g1, s ? View.VISIBLE : View.GONE);
        } else f = Math.max(.6f, Math.min(1.5f, Math.min(((w + 33) * 1.12f - 33) / 3.25f * 1.25f / 50f - .04f, h * .205f / 50f)));
        if (android.os.Build.VERSION.SDK_INT < 31) return;   // older phones keep the sizes of the layout
        int[] id = {R.id.p_shuf, R.id.p_prev, R.id.p_toggle, R.id.p_next, R.id.p_rep, R.id.p_timer}; float[] z = {38, 42, 50, 42, 38, 38};
        for (int i = 0; i < id.length; i++) {
            v.setViewLayoutHeight(id[i], z[i] * f, android.util.TypedValue.COMPLEX_UNIT_DIP);
            if (wide || flat || tiny) v.setViewLayoutWidth(id[i], z[i] * f, android.util.TypedValue.COMPLEX_UNIT_DIP);   // in two rows the columns share the width
        }
    }

    private static final java.util.Map<Long, android.graphics.Bitmap> GLASS = new java.util.HashMap<>();
    /** A circle of glass with its sign, as one picture, so that it grows and shrinks as a whole. */
    private static synchronized void glass(Context c, RemoteViews v, int id, int icon, int tint, boolean big) {
        long key = ((long) icon << 32) ^ (tint & 0xFFFFFFFFL) ^ (big ? 1L << 62 : 0);
        android.graphics.Bitmap b = GLASS.get(key);
        if (b == null) {
            int n = 180; float r = n / 2f - 2;
            b = android.graphics.Bitmap.createBitmap(n, n, android.graphics.Bitmap.Config.ARGB_8888);
            android.graphics.Canvas k = new android.graphics.Canvas(b);
            android.graphics.Paint q = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
            android.graphics.Shader.TileMode cl = android.graphics.Shader.TileMode.CLAMP;
            q.setShader(new android.graphics.LinearGradient(0, 0, 0, n, big ? new int[]{0xF5D98F52, 0xF5C4763A, 0xF5A85A24} : new int[]{0x42FFFFFF, 0x1FFFFFFF, 0x2EFFFFFF}, null, cl));
            k.drawCircle(n / 2f, n / 2f, r, q);
            q.setShader(new android.graphics.LinearGradient(0, n * .04f, 0, n * .46f, 0x4DFFFFFF, 0x05FFFFFF, cl));
            k.drawOval(n * .14f, n * .035f, n * .86f, n * .46f, q);
            q.setShader(null); q.setStyle(android.graphics.Paint.Style.STROKE); q.setStrokeWidth(3.4f); q.setColor(big ? 0x99FFE3C8 : 0x59FFFFFF);
            k.drawCircle(n / 2f, n / 2f, r, q);
            android.graphics.drawable.Drawable d = c.getDrawable(icon);
            if (d != null) { d = d.mutate(); d.setTint(tint); int e = Math.round(n * (big ? .22f : .235f)); d.setBounds(e, e, n - e, n - e); d.draw(k); }
            if (GLASS.size() > 30) GLASS.clear();
            GLASS.put(key, b);
        }
        v.setInt(id, "setColorFilter", 0);   // the colours are in the picture
        v.setImageViewBitmap(id, b);
    }

    private static android.graphics.Bitmap discPic; private static Object discOf;
    /** The track's picture as a plain circle in the middle of a clear square: the waves (pw_rings) have the same square to themselves. */
    private static synchronized android.graphics.Bitmap disc(Context c, android.graphics.Bitmap art) {
        if (discPic != null && discOf == art) return discPic;
        int n = 560, d = Math.round(n * .74f), o = (n - d) / 2;
        android.graphics.Bitmap in = art;
        if (in == null) {   // no picture: the app's icon, spread over the whole circle
            in = android.graphics.Bitmap.createBitmap(d, d, android.graphics.Bitmap.Config.ARGB_8888);
            android.graphics.Canvas k = new android.graphics.Canvas(in);
            android.graphics.drawable.Drawable ic = c.getDrawable(c.getApplicationInfo().icon);
            if (android.os.Build.VERSION.SDK_INT >= 26 && ic instanceof android.graphics.drawable.AdaptiveIconDrawable) {
                android.graphics.drawable.AdaptiveIconDrawable a = (android.graphics.drawable.AdaptiveIconDrawable) ic; int e = d / 5;
                for (android.graphics.drawable.Drawable x : new android.graphics.drawable.Drawable[]{a.getBackground(), a.getForeground()}) if (x != null) { x.setBounds(-e, -e, d + e, d + e); x.draw(k); }
            } else if (ic != null) { ic.setBounds(0, 0, d, d); ic.draw(k); }
        }
        android.graphics.Bitmap out = android.graphics.Bitmap.createBitmap(n, n, android.graphics.Bitmap.Config.ARGB_8888);
        new android.graphics.Canvas(out).drawBitmap(WidgetRenderer.roundedCrop(in, d, d, d / 2f), o, o, null);
        discPic = out; discOf = art;
        return out;
    }

    /* ---------- helpers ---------- */
    /** The digits alone, and the small coloured am / pm mark beside them. */
    private static void time(Context c, RemoteViews v, WidgetRenderer.Cfg g, int main, int hi) {
        String f = g.fmt == 2 ? "HH:mm" : "h:mm";
        v.setCharSequence(R.id.k_time, "setFormat12Hour", f);
        v.setCharSequence(R.id.k_time, "setFormat24Hour", f);
        v.setTextColor(R.id.k_time, main);
        text(c, v, R.id.k_ap, Calendar.getInstance().get(Calendar.HOUR_OF_DAY) < 12 ? "ص" : "م", hi, 0);
        v.setViewVisibility(R.id.k_ap, g.fmt == 2 ? View.GONE : View.VISIBLE);
    }

    static boolean whiteWord = true;   // the word over the clock is white (his choice)
    private static void word(Context c, RemoteViews v, WidgetRenderer.Cfg g, int main, int hi) {
        text(c, v, R.id.k_ap, g.fmt == 2 ? "الساعة" : half(Calendar.getInstance().get(Calendar.HOUR_OF_DAY) < 12), whiteWord ? main : hi, 0);
    }

    private static String half(boolean am) { return am ? "صباحًا" : "مساءً"; }
    private static String words(String t) { return t.endsWith("ص") ? t.substring(0, t.length() - 1) + half(true) : t.endsWith("م") ? t.substring(0, t.length() - 1) + half(false) : t; }
    private static String greg(Context c, String f) { return WidgetRenderer.digits(c, new java.text.SimpleDateFormat(f, new Locale("ar")).format(new Date())); }

    private static String deg(Context c, float t) { return "\u2066" + WidgetRenderer.digits(c, Math.round(t) + "°") + "\u2069"; }   // kept left-to-right inside Arabic text

    private static void go(Context c, RemoteViews v, int id, String page) {
        int code = "clock".equals(page) ? 200 : "weather".equals(page) ? 201 : "calendar".equals(page) ? 202 : "morning".equals(page) ? 210 : "evening".equals(page) ? 211 : "sleep".equals(page) ? 212 : "after".equals(page) ? 213 : "tasbih".equals(page) ? 214 : 203;
        v.setOnClickPendingIntent(id, ClockWidgets.open(c, page, code));
    }

    private static void size(RemoteViews v, int id, float dp) { v.setTextViewTextSize(id, TypedValue.COMPLEX_UNIT_DIP, dp); }

    private static void text(Context c, RemoteViews v, int id, String s, int col, float dp) {
        if (WText.set(c, v, id, L.t(s), col, dp, 0, 0)) return;   // Arabic labels are drawn in the app's font
        v.setTextViewText(id, L.t(s));
        v.setTextColor(id, col);
        if (dp > 0) size(v, id, dp);   // 0: the text fits its box by itself
    }
}
