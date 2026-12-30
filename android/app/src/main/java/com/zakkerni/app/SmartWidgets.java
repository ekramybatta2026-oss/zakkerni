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
        return type == WidgetRenderer.T_SCLOCK ? clock(c, g) : type == WidgetRenderer.T_SPRAY ? prayer(c, g) : type == WidgetRenderer.T_SZIKR ? zikr(c, g) : player(c, g);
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
        time(v, g, main, hi);
        text(v, R.id.k_greg, greg(c, k == SMALL || k == ROW ? "EEEE d MMMM" : "EEEE d MMMM yyyy"), main, 0);
        text(v, R.id.k_hijri, WidgetRenderer.hijri(c), hi, 0);
        SharedPreferences w = Weather.prefs(c);
        boolean fresh = Weather.fresh(c);
        text(v, R.id.k_temp, fresh ? deg(c, w.getFloat("temp", 0)) : "--°", main, 0);
        v.setViewVisibility(R.id.k_wi, fresh ? View.VISIBLE : View.GONE);
        if (fresh) { v.setImageViewResource(R.id.k_wi, Weather.drawable(w.getInt("code", 0), w.getBoolean("day", true), true)); v.setInt(R.id.k_wi, "setColorFilter", main); }
        if (k == ROW) { v.setInt(R.id.s_line, "setColorFilter", main); v.setInt(R.id.s_line, "setImageAlpha", 64); }
        if (k != SMALL && k != ROW) {
            v.setInt(R.id.s_line, "setColorFilter", main);
            v.setInt(R.id.s_line, "setImageAlpha", 64);
            String city = AdhanScheduler.prefs(c).getString(AdhanScheduler.KEY_CITY, "");
            text(v, R.id.w_city, city, main, 0);
            v.setViewVisibility(R.id.w_city, city.isEmpty() ? View.GONE : View.VISIBLE);
            text(v, R.id.k_wdesc, fresh ? Weather.desc(w.getInt("code", 0)) : "يظهر الطقس عند الاتصال بالإنترنت", sub, 0);
            boolean mm = fresh && w.contains("max");
            int tile = WidgetRenderer.darkText(g) ? R.drawable.w_tile_d : R.drawable.w_tile_l;
            text(v, R.id.k_max, L.t("العظمى") + " " + (mm ? deg(c, w.getFloat("max", 0)) : "--°"), hi, 0);
            text(v, R.id.k_min, L.t("الصغرى") + " " + (mm ? deg(c, w.getFloat("min", 0)) : "--°"), main, 0);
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
        boolean wide = k == WIDE || k == BIG, list = wide || k == TALL;
        RemoteViews v = new RemoteViews(c.getPackageName(), k == SMALL ? R.layout.sw_pray_s : k == ROW ? R.layout.sw_pray_r : k == WIDE ? R.layout.sw_pray_w : k == BIG ? R.layout.sw_pray_x : R.layout.sw_pray_t);
        WidgetRenderer.applyBg(v, g);
        int main = main(g), sub = sub(g), hi = hi(g);
        go(c, v, R.id.widget_root, "adhan");
        SharedPreferences w = Weather.prefs(c);
        boolean fresh = Weather.fresh(c);
        String city = AdhanScheduler.prefs(c).getString(AdhanScheduler.KEY_CITY, "");
        if (k == ROW) { time(v, g, main, hi); v.setInt(R.id.s_line, "setColorFilter", main); v.setInt(R.id.s_line, "setImageAlpha", 64); go(c, v, R.id.k_time, "clock"); }
        else {
            text(v, R.id.w_city, city, main, 0);
            mark(v, R.id.w_city, R.drawable.wi_pin);
            v.setViewVisibility(R.id.w_city, g.city && !city.isEmpty() ? View.VISIBLE : View.GONE);
        }
        if (wide) {
            // the clock: the digits alone, and its word beside them
            String f = g.fmt == 2 ? "HH:mm" : "h:mm";
            v.setCharSequence(R.id.k_time, "setFormat12Hour", f); v.setCharSequence(R.id.k_time, "setFormat24Hour", f);
            v.setTextColor(R.id.k_time, main);
            text(v, R.id.k_ap, half(Calendar.getInstance().get(Calendar.HOUR_OF_DAY) < 12), main, 0);
            v.setViewVisibility(R.id.k_ap, g.fmt == 2 ? View.GONE : View.VISIBLE);
            go(c, v, R.id.s_clock, "clock");
            text(v, R.id.w_dates, L.t(greg(c, k == BIG ? "EEEE d MMMM yyyy" : "EEEE d MMMM")) + "  •  " + L.t(WidgetRenderer.hijri(c)).replaceAll("\\s*هـ$", ""), main, 0);
            go(c, v, R.id.w_dates, "calendar");
        } else if (k == TALL) {
            text(v, R.id.w_greg, greg(c, "EEEE d MMMM"), main, 0);
            text(v, R.id.w_hijri, WidgetRenderer.hijri(c), main, 0);
            go(c, v, R.id.s_dates, "calendar");
        }
        if (list) {
            text(v, R.id.w_temp, fresh ? deg(c, w.getFloat("temp", 0)) : "", main, 0);
            int wi = fresh ? Weather.drawable(w.getInt("code", 0), w.getBoolean("day", true), k == BIG) : 0;
            if (k == BIG) { v.setViewVisibility(R.id.w_wi, fresh ? View.VISIBLE : View.GONE); if (fresh) { v.setImageViewResource(R.id.w_wi, wi); v.setInt(R.id.w_wi, "setColorFilter", main); } }
            else mark(v, R.id.w_temp, wi);
            v.setViewVisibility(R.id.w_temp, fresh ? View.VISIBLE : View.GONE);
            go(c, v, R.id.s_place, "weather");
            if (k == BIG) {
                boolean mm = fresh && w.contains("max");
                text(v, R.id.w_hl, mm ? L.t("الصغرى") + " " + deg(c, w.getFloat("min", 0)) + " · " + L.t("العظمى") + " " + deg(c, w.getFloat("max", 0)) : "", hi, 0);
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
            text(v, R.id.w_next, "افتح ذَكِّروني", main, 0);
            if (k == SMALL) v.setViewVisibility(R.id.w_time, View.GONE);
            v.setViewVisibility(R.id.w_chrono, View.INVISIBLE);
            if (list) for (int id : C) v.setViewVisibility(id, View.GONE);
            return v;
        }
        long at = n.optLong("t");
        String nm = L.t(n.optString("n"));
        v.setTextViewText(R.id.w_next, L.en() ? (since ? "Since " + nm : nm + " in") : nm + (since ? " منذ" : " بعد"));
        v.setTextColor(R.id.w_next, main);
        if (k == SMALL) text(v, R.id.w_time, words(WidgetRenderer.fmtTime(c, at, fmt)), main, 0);
        // hours, minutes and seconds, counted by the system itself
        v.setChronometer(R.id.w_chrono, SystemClock.elapsedRealtime() + (at - now), (since || at - now < 3_600_000L ? String.format(Locale.getDefault(), "%d", 0) + ":" : "") + "%s", true);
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
            text(v, N[i], o.optString("n"), col, 0);
            text(v, T[i], t.replaceAll("\\s*[صم]$", ""), col, 0);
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
        text(v, R.id.z_name, "أذكار " + ZN[due], main, 0);
        text(v, R.id.z_cnt, cnt, k == ROW ? hi : main, 0);
        v.setImageViewResource(R.id.z_ic, full ? R.drawable.wi_check : ZI[due]);
        if (k != ROW) { text(v, R.id.z_when, full ? "تقبّل الله" : isNow ? "وقتها الآن" : "القادمة", full ? 0xFF7FDFC6 : hi, 0); }
        if (wide || k == ROW) {
            v.setInt(R.id.z_ic, "setBackgroundResource", full ? ZB[3] : ZB[due]);
            text(v, R.id.z_go, st[due][0] > 0 ? "أكمل" : "ابدأ", 0xFF2A1440, 0);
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
                text(v, nm[j], ZN[i], main, 0);
                v.setImageViewResource(ic[j], ok ? R.drawable.wi_check : ZI[i]);
                v.setInt(ic[j], "setColorFilter", ok ? 0xFF7FDFC6 : main);
                v.setInt(box[j], "setBackgroundResource", WidgetRenderer.darkText(g) ? R.drawable.w_tile_d : R.drawable.w_strip);
                go(c, v, box[j++], ZK[i]);
            }
        }
        return v;
    }

    /* ---------- player ---------- */
    private static RemoteViews player(Context c, WidgetRenderer.Cfg g) {
        int k = shape(g);
        if (k == SMALL) return WidgetRenderer.buildPlayer(c, g, WidgetRenderer.T_PLAYER_S);
        if (k == ROW) return WidgetRenderer.buildPlayer(c, g, WidgetRenderer.T_PLAYER);
        if (k == BIG) k = height(g) >= 215 ? TALL : WIDE;
        float s = k == WIDE ? scale(g, 310, 150, 1.25f) : scale(g, 155, 290, 1.5f);
        RemoteViews v = WidgetRenderer.buildPlayer(c, g, WidgetRenderer.T_PLAYER_L, k == WIDE ? R.layout.sw_play_w : R.layout.sw_play_t);
        PlayerService p = PlayerService.inst;
        android.graphics.Bitmap art = p != null && p.art != null ? p.art : WidgetRenderer.fallbackArt(c);
        int px = k == WIDE ? 160 : 420;
        if (art != null) v.setImageViewBitmap(R.id.p_art, WidgetRenderer.roundedCrop(art, px, px, px * .16f));
        v.setViewVisibility(R.id.p_art, View.VISIBLE);
        if (g.art) v.setInt(R.id.wscrim, "setImageAlpha", Math.round(2.55f * g.opacity * (p != null && p.art != null ? .46f : .62f)));
        int sub = g.art ? 0xDDF1E8F8 : sub(g);
        size(v, R.id.p_title, 15.5f * s); size(v, R.id.p_artist, 12.5f * s);
        long dur = p != null ? p.durationMs() : 0, pos = p != null ? p.positionMs() : 0;
        text(v, R.id.p_pos, WidgetRenderer.digits(c, ClockWidgets.clock(Math.max(0, pos))), sub, 11 * s);
        text(v, R.id.p_dur, WidgetRenderer.digits(c, ClockWidgets.clock(Math.max(0, dur))), sub, 11 * s);
        v.setInt(R.id.p_toggle, "setBackgroundResource", R.drawable.w_btn_on);
        v.setInt(R.id.p_toggle, "setColorFilter", 0xFFFFFFFF);
        return v;
    }

    /* ---------- helpers ---------- */
    /** The time with a small coloured am/pm mark, as one text that fits its box. */
    private static void time(RemoteViews v, WidgetRenderer.Cfg g, int main, int hi) {
        CharSequence f = "HH:mm";
        if (g.fmt != 2) {
            android.text.SpannableString x = new android.text.SpannableString("h:mm " + L.t(Calendar.getInstance().get(Calendar.HOUR_OF_DAY) < 12 ? "ص" : "م").replace("AM", "'AM'").replace("PM", "'PM'"));
            x.setSpan(new android.text.style.RelativeSizeSpan(.38f), 4, x.length(), 0);
            x.setSpan(new android.text.style.ForegroundColorSpan(hi), 4, x.length(), 0);
            f = x;
        }
        v.setCharSequence(R.id.k_time, "setFormat12Hour", f);
        v.setCharSequence(R.id.k_time, "setFormat24Hour", f);
        v.setTextColor(R.id.k_time, main);
    }

    private static String half(boolean am) { return am ? "صباحًا" : "مساءً"; }
    private static String words(String t) { return t.endsWith("ص") ? t.substring(0, t.length() - 1) + half(true) : t.endsWith("م") ? t.substring(0, t.length() - 1) + half(false) : t; }
    /** A small drawing before the text (on its right in Arabic). */
    private static void mark(RemoteViews v, int id, int res) { v.setTextViewCompoundDrawablesRelative(id, res, 0, 0, 0); }

    private static String greg(Context c, String f) { return WidgetRenderer.digits(c, new java.text.SimpleDateFormat(f, new Locale("ar")).format(new Date())); }

    private static String deg(Context c, float t) { return "\u2066" + WidgetRenderer.digits(c, Math.round(t) + "°") + "\u2069"; }   // kept left-to-right inside Arabic text

    private static void go(Context c, RemoteViews v, int id, String page) {
        int code = "clock".equals(page) ? 200 : "weather".equals(page) ? 201 : "calendar".equals(page) ? 202 : "morning".equals(page) ? 210 : "evening".equals(page) ? 211 : "sleep".equals(page) ? 212 : "after".equals(page) ? 213 : 203;
        v.setOnClickPendingIntent(id, ClockWidgets.open(c, page, code));
    }

    private static void size(RemoteViews v, int id, float dp) { v.setTextViewTextSize(id, TypedValue.COMPLEX_UNIT_DIP, dp); }

    private static void text(RemoteViews v, int id, String s, int col, float dp) {
        v.setTextViewText(id, L.t(s));
        v.setTextColor(id, col);
        if (dp > 0) size(v, id, dp);   // 0: the text fits its box by itself
    }
}
