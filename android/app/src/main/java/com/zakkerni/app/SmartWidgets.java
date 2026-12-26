package com.zakkerni.app;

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
    private static final int SMALL = 0, WIDE = 1, TALL = 2;

    private SmartWidgets() { }

    /** vivo reports the portrait height too large and the landscape one too small. */
    static int height(WidgetRenderer.Cfg g) { return g.hmin > 0 ? (g.hmin + g.hdp) / 2 : g.hdp; }

    private static int shape(WidgetRenderer.Cfg g) { int h = height(g); return h >= 300 || h >= 230 && g.wdp < 220 ? TALL : g.wdp >= 220 ? WIDE : SMALL; }

    /** Text scale: 1 at the size the layout was drawn for. */
    private static float scale(WidgetRenderer.Cfg g, float w, float h, float max) {
        float user = g.font == 0 ? .88f : g.font == 2 ? 1.12f : 1f;
        if (g.wdp <= 0 || g.hdp <= 0) return user;
        return Math.max(.74f, Math.min(max, Math.min(g.wdp / w, height(g) / h))) * user;
    }

    static RemoteViews build(Context c, WidgetRenderer.Cfg g, int type) {
        return type == WidgetRenderer.T_SCLOCK ? clock(c, g) : type == WidgetRenderer.T_SPRAY ? prayer(c, g) : player(c, g);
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
        RemoteViews v = new RemoteViews(c.getPackageName(), k == SMALL ? R.layout.sw_clock_s : k == WIDE ? R.layout.sw_clock_w : R.layout.sw_clock_t);
        WidgetRenderer.applyBg(v, g);
        int main = main(g), sub = sub(g), hi = hi(g);
        time(v, g, main, hi);
        text(v, R.id.k_greg, greg(c, k == SMALL ? "EEEE d MMMM" : "EEEE d MMMM yyyy"), main, 0);
        text(v, R.id.k_hijri, WidgetRenderer.hijri(c), hi, 0);
        SharedPreferences w = Weather.prefs(c);
        boolean fresh = Weather.fresh(c);
        text(v, R.id.k_temp, fresh ? Weather.icon(w.getInt("code", 0), w.getBoolean("day", true)) + " " + deg(c, w.getFloat("temp", 0)) : "--°", main, 0);
        if (k != SMALL) {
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
        float s = k == WIDE ? scale(g, 310, 150, 1.3f) : 0;   // the other two shapes fit their text by themselves
        RemoteViews v = new RemoteViews(c.getPackageName(), k == SMALL ? R.layout.sw_pray_s : k == WIDE ? R.layout.sw_pray_w : R.layout.sw_pray_t);
        WidgetRenderer.applyBg(v, g);
        int main = main(g), sub = sub(g), hi = hi(g);
        go(c, v, R.id.widget_root, "adhan");
        String city = AdhanScheduler.prefs(c).getString(AdhanScheduler.KEY_CITY, "");
        text(v, R.id.w_city, city, k == WIDE ? main : sub, (k == SMALL ? 11.5f : 12.5f) * s);
        v.setViewVisibility(R.id.w_city, g.city && !city.isEmpty() ? View.VISIBLE : View.GONE);
        if (k != SMALL) {
            if (k == WIDE) timeRow(v, g, 27 * s, main, hi); else time(v, g, main, hi);
            text(v, R.id.w_greg, greg(c, "EEEE d MMMM yyyy"), main, 12 * s);
            text(v, R.id.w_hijri, WidgetRenderer.hijri(c), hi, 11.5f * s);
            go(c, v, k == WIDE ? R.id.s_clock : R.id.k_time, "clock"); go(c, v, R.id.s_dates, "calendar");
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
        text(v, R.id.w_label, since ? (k == SMALL ? "حان أذان" : "أذان") : k == SMALL ? "الصلاة القادمة" : "القادمة:", sub, (k == WIDE ? 12.5f : 11.5f) * s);
        if (n == null) {
            text(v, R.id.w_next, "افتح ذَكِّرني", main, 15 * s);
            v.setViewVisibility(R.id.w_time, View.GONE); v.setViewVisibility(R.id.w_chrono, View.GONE);
            if (k != SMALL) for (int id : C) v.setViewVisibility(id, View.GONE);
            return v;
        }
        long at = n.optLong("t");
        text(v, R.id.w_next, n.optString("n"), main, (k == SMALL ? 23 : k == WIDE ? 18 : 17) * s);
        if (k != TALL) text(v, R.id.w_time, WidgetRenderer.fmtTime(c, at, fmt), main, (k == SMALL ? 16 : 15) * s);
        // hours, minutes and seconds, counted by the system itself
        v.setChronometer(R.id.w_chrono, SystemClock.elapsedRealtime() + (at - now), L.t(since ? "منذ" : "باقي") + " " + (since || at - now < 3_600_000L ? String.format(Locale.getDefault(), "%d", 0) + ":" : "") + "%s", true);
        v.setChronometerCountDown(R.id.w_chrono, !since);
        v.setTextColor(R.id.w_chrono, hi);
        if (s > 0) size(v, R.id.w_chrono, 16 * s);
        v.setViewVisibility(R.id.w_chrono, View.VISIBLE);
        if (k == SMALL) return v;
        List<JSONObject> day = AdhanScheduler.dayOf(a, n);
        for (int i = 0; i < 5; i++) {
            v.setViewVisibility(C[i], i < day.size() ? View.VISIBLE : View.GONE);
            if (i >= day.size()) continue;
            JSONObject o = day.get(i);
            boolean on = o.optLong("t") == at;
            int col = on ? 0xFF2A1440 : main;
            v.setInt(C[i], "setBackgroundResource", on ? R.drawable.w_pill_auto : 0);
            String t = WidgetRenderer.fmtTime(c, o.optLong("t"), fmt);
            text(v, N[i], o.optString("n"), col, (k == WIDE ? 12 : 13.5f) * s);
            text(v, T[i], k == WIDE ? t.replaceAll("\\s*[صم]$", "") : t, col, (k == WIDE ? 14 : 13.5f) * s);
        }
        return v;
    }

    /* ---------- player ---------- */
    private static RemoteViews player(Context c, WidgetRenderer.Cfg g) {
        int k = shape(g);
        if (k == SMALL) return WidgetRenderer.buildPlayer(c, g, WidgetRenderer.T_PLAYER_S);
        float s = k == WIDE ? scale(g, 310, 150, 1.25f) : scale(g, 155, 290, 1.5f);
        RemoteViews v = WidgetRenderer.buildPlayer(c, g, WidgetRenderer.T_PLAYER_L, k == WIDE ? R.layout.sw_play_w : R.layout.sw_play_t);
        PlayerService p = PlayerService.inst;
        android.graphics.Bitmap art = p != null && p.art != null ? p.art : WidgetRenderer.fallbackArt(c);
        int px = k == WIDE ? 160 : 420;
        if (art != null) v.setImageViewBitmap(R.id.p_art, WidgetRenderer.roundedCrop(art, px, px, px * .16f));
        v.setViewVisibility(R.id.p_art, View.VISIBLE);
        if (g.art) v.setInt(R.id.wscrim, "setImageAlpha", Math.round(2.55f * g.opacity * .62f));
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

    private static void timeRow(RemoteViews v, WidgetRenderer.Cfg g, float dp, int main, int hi) {
        String f = g.fmt == 2 ? "HH:mm" : "h:mm";
        v.setCharSequence(R.id.k_time, "setFormat12Hour", f);
        v.setCharSequence(R.id.k_time, "setFormat24Hour", f);
        v.setTextColor(R.id.k_time, main);
        size(v, R.id.k_time, dp);
        text(v, R.id.k_ampm, Calendar.getInstance().get(Calendar.HOUR_OF_DAY) < 12 ? "ص" : "م", hi, dp * .36f);
        v.setViewVisibility(R.id.k_ampm, g.fmt == 2 ? View.GONE : View.VISIBLE);
    }

    private static String greg(Context c, String f) { return WidgetRenderer.digits(c, new java.text.SimpleDateFormat(f, new Locale("ar")).format(new Date())); }

    private static String deg(Context c, float t) { return WidgetRenderer.digits(c, Math.round(t) + "°"); }

    private static void go(Context c, RemoteViews v, int id, String page) {
        int code = "clock".equals(page) ? 200 : "weather".equals(page) ? 201 : "calendar".equals(page) ? 202 : 203;
        v.setOnClickPendingIntent(id, ClockWidgets.open(c, page, code));
    }

    private static void size(RemoteViews v, int id, float dp) { v.setTextViewTextSize(id, TypedValue.COMPLEX_UNIT_DIP, dp); }

    private static void text(RemoteViews v, int id, String s, int col, float dp) {
        v.setTextViewText(id, L.t(s));
        v.setTextColor(id, col);
        if (dp > 0) size(v, id, dp);   // 0: the text fits its box by itself
    }
}
