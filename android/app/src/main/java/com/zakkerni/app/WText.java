package com.zakkerni.app;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.text.TextPaint;
import android.text.TextUtils;
import android.widget.RemoteViews;

/**
 * The Arabic labels of the widgets. A home screen does not load fonts that belong to an app, so each label is drawn here in the app's
 * own font (Cairo, with the phone's own digits) and given to the widget as a picture, which then shrinks to fit its place.
 */
final class WText {
    private WText() { }
    private static Typeface heavy, plain;

    /** The size (dp) a label is drawn at in its layout: above 0 for the heavy weight, below 0 for the plain one, 0: not such a label. */
    static float size(int layout, int id) {
        if (layout == R.layout.sw_tasb_s) { if (id == R.id.b_zikr) return 18.0f; if (id == R.id.b_day) return -15.0f; return 0; }
        if (layout == R.layout.sw_tasb_w) { if (id == R.id.b_zikr) return 23.0f; if (id == R.id.b_day) return -16.0f; if (id == R.id.b_nextt || id == R.id.b_zerot) return 14.5f; return 0; }
        if (layout == R.layout.sw_tasb_r) { if (id == R.id.b_zikr) return 20.0f; if (id == R.id.b_day) return -15.0f; return 0; }
        if (layout == R.layout.sw_clock_r) { if (id == R.id.k_temp) return 26.0f; if (id == R.id.k_greg) return -18.0f; if (id == R.id.k_hijri) return -17.0f; if (id == R.id.k_ap) return 19.2f; return 0; }
        if (layout == R.layout.sw_clock_s) { if (id == R.id.k_temp) return 27.0f; if (id == R.id.k_greg) return -18.0f; if (id == R.id.k_hijri) return -17.0f; if (id == R.id.k_ap) return 22.2f; return 0; }
        if (layout == R.layout.sw_clock_t) { if (id == R.id.k_greg) return -20.0f; if (id == R.id.k_hijri) return -19.0f; if (id == R.id.k_temp) return 42.0f; if (id == R.id.k_max) return -15.0f; if (id == R.id.k_min) return -15.0f; if (id == R.id.w_city) return -20.0f; if (id == R.id.k_wdesc) return -17.0f; if (id == R.id.k_ap) return 24.0f; return 0; }
        if (layout == R.layout.sw_clock_w) { if (id == R.id.k_greg) return -18.0f; if (id == R.id.k_hijri) return -17.0f; if (id == R.id.k_temp) return 38.0f; if (id == R.id.k_max) return -15.0f; if (id == R.id.k_min) return -15.0f; if (id == R.id.w_city) return -19.0f; if (id == R.id.k_wdesc) return -16.0f; if (id == R.id.k_ap) return 23.4f; return 0; }
        if (layout == R.layout.sw_play_t || layout == R.layout.sw_play_b) { if (id == R.id.p_title) return 15.5f; if (id == R.id.p_artist) return -12.5f; if (id == R.id.p_sleep) return -11.0f; return 0; }
        if (layout == R.layout.sw_play_w || layout == R.layout.sw_play_m || layout == R.layout.sw_play_q) { if (id == R.id.p_title) return 15.5f; if (id == R.id.p_artist) return -12.5f; if (id == R.id.p_sleep) return -11.0f; return 0; }
        if (layout == R.layout.sw_pray_r) { if (id == R.id.w_next) return 20.0f; if (id == R.id.k_ap) return 20.0f; return 0; }
        if (layout == R.layout.sw_pray_s) { if (id == R.id.w_next) return 20.0f; if (id == R.id.w_time) return -22.0f; if (id == R.id.w_city) return -14.0f; return 0; }
        if (layout == R.layout.sw_pray_t) { if (id == R.id.w_next) return 22.0f; if (id == R.id.w_greg) return -17.0f; if (id == R.id.w_hijri) return -16.0f; if (id == R.id.n0) return -18.0f; if (id == R.id.n1) return -18.0f; if (id == R.id.n2) return -18.0f; if (id == R.id.n3) return -18.0f; if (id == R.id.n4) return -18.0f; if (id == R.id.w_city) return -14.0f; if (id == R.id.w_temp) return 14.0f; return 0; }
        if (layout == R.layout.sw_pray_w) { if (id == R.id.w_dates) return -12.0f; if (id == R.id.w_city) return -12.0f; if (id == R.id.w_temp) return 12.0f; if (id == R.id.w_next) return 16.0f; if (id == R.id.k_ap) return 16.0f; if (id == R.id.n0) return -13.0f; if (id == R.id.n1) return -13.0f; if (id == R.id.n2) return -13.0f; if (id == R.id.n3) return -13.0f; if (id == R.id.n4) return -13.0f; return 0; }
        if (layout == R.layout.sw_pray_x) { if (id == R.id.w_dates) return -20.0f; if (id == R.id.w_city) return -20.0f; if (id == R.id.w_temp) return 26.0f; if (id == R.id.w_hl) return -16.0f; if (id == R.id.w_next) return 24.0f; if (id == R.id.k_ap) return 24.0f; if (id == R.id.n0) return -20.0f; if (id == R.id.n1) return -20.0f; if (id == R.id.n2) return -20.0f; if (id == R.id.n3) return -20.0f; if (id == R.id.n4) return -20.0f; return 0; }
        if (layout == R.layout.sw_zikr_r) { if (id == R.id.z_name) return 19.0f; if (id == R.id.z_cnt) return -14.0f; if (id == R.id.z_go) return 14.0f; return 0; }
        if (layout == R.layout.sw_zikr_s) { if (id == R.id.z_when) return -14.0f; if (id == R.id.z_name) return 21.0f; if (id == R.id.z_cnt) return -14.0f; return 0; }
        if (layout == R.layout.sw_zikr_w) { if (id == R.id.z_when) return -14.0f; if (id == R.id.z_name) return 21.0f; if (id == R.id.z_cnt) return -13.0f; if (id == R.id.z_go) return 15.0f; if (id == R.id.z_n0) return -13.0f; if (id == R.id.z_n1) return -13.0f; if (id == R.id.z_n2) return -13.0f; return 0; }
        if (layout == R.layout.widget_player) { if (id == R.id.p_title) return 15.0f; if (id == R.id.p_artist) return -12.0f; if (id == R.id.p_sleep) return -11.0f; return 0; }
        if (layout == R.layout.widget_player_s) { if (id == R.id.p_title) return 13.0f; if (id == R.id.p_artist) return -10.5f; if (id == R.id.p_sleep) return -10.0f; return 0; }
        if (layout == R.layout.widget_player_l) { if (id == R.id.p_title) return 17.0f; if (id == R.id.p_artist) return -12.5f; if (id == R.id.p_sleep) return -11.0f; return 0; }
        return 0;
    }

    static Typeface face(Context c, boolean h) {
        if (Build.VERSION.SDK_INT < 26) return Typeface.DEFAULT_BOLD;
        try {
            if (heavy == null) { heavy = c.getResources().getFont(R.font.cairo_w); plain = c.getResources().getFont(R.font.cairo_ws); }
            return h ? heavy : plain;
        } catch (Exception e) { return Typeface.DEFAULT_BOLD; }
    }

    /** True when the label was drawn. widthDp above 0: longer text ends in dots. icon: a small drawing before the text (on its right), or 0. */
    static boolean set(Context c, RemoteViews v, int id, String s, int col, float dp, float widthDp, int icon) {
        float z = size(v.getLayoutId(), id);
        if (z == 0) return false;
        Bitmap b = draw(c, s, col, dp > 0 ? dp : Math.abs(z), z > 0, widthDp, icon);
        v.setImageViewBitmap(id, b);
        v.setContentDescription(id, s);
        return true;
    }

    /** A name that is always shown whole, however long: on one line, or on two or three, whichever leaves its letters the largest in roomDp by highDp. */
    static void name(Context c, RemoteViews v, int id, String s, int col, float dp, float roomDp, int maxLines, float highDp) { name(c, v, id, s, col, dp, roomDp, maxLines, highDp, false); }

    /** mid: the lines are centred, for a widget whose contents stand in the middle. */
    static void name(Context c, RemoteViews v, int id, String s, int col, float dp, float roomDp, int maxLines, float highDp, boolean mid) {
        s = s.trim();
        float den = c.getResources().getDisplayMetrics().density;
        TextPaint p = new TextPaint(TextPaint.ANTI_ALIAS_FLAG | TextPaint.SUBPIXEL_TEXT_FLAG);
        p.setTypeface(face(c, size(v.getLayoutId(), id) > 0)); p.setTextSize(dp * den); p.setColor(col);
        String[] best = {s};
        float k = Math.min(1, highDp / (dp * 1.48f)), eff = Math.min(k, roomDp * den / Math.max(1, p.measureText(s)));
        float[] by = {1, .8f, .62f};   // more lines start from smaller letters, so that they fit the height
        for (int n = 2; n <= maxLines && eff < .9f; n++) {
            String[] l = split(s, p, n); if (l == null) break;
            by[n - 1] = Math.min(by[n - 1], highDp / (dp * (1.48f + 1.36f * (n - 1))));
            float e = Math.min(by[n - 1], roomDp * den / Math.max(1, widest(l, p)));
            if (e > eff * 1.08f) { eff = e; best = l; k = by[n - 1]; }
        }
        k = Math.min(k, Math.max(eff, roomDp * 1.7f * den / Math.max(1, widest(best, p))));   // the room is only estimated: a little larger, and the layout shrinks it to its place
        float px = dp * den * k; p.setTextSize(px); p.setTextAlign(mid ? android.graphics.Paint.Align.CENTER : android.graphics.Paint.Align.RIGHT);
        int side = Math.round(px * .06f) + 1, w = (int) Math.ceil(widest(best, p)) + 2 * side, step = Math.round(px * 1.36f), ht = Math.round(px * 1.48f) + step * (best.length - 1);
        Bitmap b = Bitmap.createBitmap(Math.max(1, w), Math.max(1, ht), Bitmap.Config.ARGB_8888);
        b.setDensity(c.getResources().getDisplayMetrics().densityDpi);
        Canvas cv = new Canvas(b); cv.setDensity(Bitmap.DENSITY_NONE);
        for (int i = 0; i < best.length; i++) cv.drawText(best[i], mid ? w / 2f : w - side, px * 1.02f + i * step, p);
        v.setImageViewBitmap(id, b);
        v.setContentDescription(id, s);
    }

    /** The track and its artist on one line, the name heavier, as large as the room allows; a name that is far too long ends in dots. */
    static void pair(Context c, RemoteViews v, int id, String a, int colA, String b, int colB, float dp, float roomDp) {
        a = a.trim(); b = b == null ? "" : b.trim();
        float den = c.getResources().getDisplayMetrics().density, px = dp * den, room = roomDp * den;
        TextPaint p = new TextPaint(TextPaint.ANTI_ALIAS_FLAG | TextPaint.SUBPIXEL_TEXT_FLAG), q = new TextPaint(p);
        p.setTypeface(face(c, true)); p.setColor(colA); p.setTextSize(px); q.setTypeface(face(c, false)); q.setColor(colB); q.setTextSize(px * .88f);
        String dot = b.isEmpty() ? "" : "  \u2022  ";
        float all = p.measureText(a) + q.measureText(dot) + q.measureText(b), k = Math.max(.66f, Math.min(1, room / all));
        px *= k; p.setTextSize(px); q.setTextSize(px * .88f);
        if (q.measureText(b) > room * .45f) b = TextUtils.ellipsize(b, q, room * .45f, TextUtils.TruncateAt.END).toString();
        float wd = q.measureText(dot), wb = q.measureText(b);
        if (p.measureText(a) > room - wd - wb) a = TextUtils.ellipsize(a, p, room - wd - wb, TextUtils.TruncateAt.END).toString();
        float wa = p.measureText(a), y = px * 1.02f; int side = Math.round(px * .06f) + 1;
        Bitmap o = Bitmap.createBitmap(Math.max(1, (int) Math.ceil(wa + wd + wb) + 2 * side), Math.max(1, Math.round(px * 1.48f)), Bitmap.Config.ARGB_8888);
        o.setDensity(c.getResources().getDisplayMetrics().densityDpi);
        Canvas cv = new Canvas(o); cv.setDensity(Bitmap.DENSITY_NONE);
        if (L.en()) { cv.drawText(a, side, y, p); cv.drawText(dot, side + wa, y, q); cv.drawText(b, side + wa + wd, y, q); }
        else { cv.drawText(b, side, y, q); cv.drawText(dot, side + wb, y, q); cv.drawText(a, side + wb + wd, y, p); }
        v.setImageViewBitmap(id, o);
        v.setContentDescription(id, b.isEmpty() ? a : a + " \u2014 " + b);
    }

    /** The track over its artist, both centred, as one picture: the layout makes it smaller as a whole where the room is less than asked for. */
    static void two(Context c, RemoteViews v, int id, String a, int colA, String b, int colB, float dp, float roomDp) {
        a = a.trim(); b = b == null ? "" : b.trim();
        float den = c.getResources().getDisplayMetrics().density, px = dp * den, max = roomDp * den * 1.5f;   // launchers often report less width than they give
        TextPaint p = new TextPaint(TextPaint.ANTI_ALIAS_FLAG | TextPaint.SUBPIXEL_TEXT_FLAG), q = new TextPaint(p);
        p.setTypeface(face(c, true)); p.setColor(colA); p.setTextSize(px); q.setTypeface(face(c, false)); q.setColor(colB); q.setTextSize(px * .82f);
        float k = Math.max(.72f, Math.min(1, max / Math.max(1, p.measureText(a)))); px *= k; p.setTextSize(px); q.setTextSize(px * .82f);
        a = TextUtils.ellipsize(a, p, max, TextUtils.TruncateAt.END).toString(); b = TextUtils.ellipsize(b, q, max, TextUtils.TruncateAt.END).toString();
        int side = Math.round(px * .06f) + 1, w = (int) Math.ceil(Math.max(p.measureText(a), q.measureText(b))) + 2 * side, h = Math.round(px * (b.isEmpty() ? 1.48f : 2.72f));
        p.setTextAlign(android.graphics.Paint.Align.CENTER); q.setTextAlign(android.graphics.Paint.Align.CENTER);
        Bitmap o = Bitmap.createBitmap(Math.max(1, w), Math.max(1, h), Bitmap.Config.ARGB_8888);
        o.setDensity(c.getResources().getDisplayMetrics().densityDpi);
        Canvas cv = new Canvas(o); cv.setDensity(Bitmap.DENSITY_NONE);
        cv.drawText(a, w / 2f, px * 1.02f, p);
        if (!b.isEmpty()) cv.drawText(b, w / 2f, px * 2.3f, q);
        v.setImageViewBitmap(id, o);
        v.setContentDescription(id, b.isEmpty() ? a : a + " \u2014 " + b);
    }

    private static float widest(String[] l, TextPaint p) { float m = 0; for (String x : l) m = Math.max(m, p.measureText(x)); return m; }

    /** The text in n lines of about the same width, broken after a space, a dash or a low line; null when it has no such places. */
    private static String[] split(String s, TextPaint p, int n) {
        java.util.ArrayList<Integer> at = new java.util.ArrayList<>();
        for (int i = 1; i < s.length() - 1 && at.size() < 40; i++) { char ch = s.charAt(i); if (ch == ' ' || ch == '_' || ch == '-') at.add(i + 1); }
        String[] best = null; float bw = Float.MAX_VALUE;
        for (int i = 0; i < at.size(); i++) for (int j = n == 3 ? i + 1 : i; j < (n == 3 ? at.size() : i + 1); j++) {
            String[] l = n == 3 ? new String[]{s.substring(0, at.get(i)).trim(), s.substring(at.get(i), at.get(j)).trim(), s.substring(at.get(j)).trim()} : new String[]{s.substring(0, at.get(i)).trim(), s.substring(at.get(i)).trim()};
            float w = widest(l, p); if (w < bw) { bw = w; best = l; }
        }
        return best;
    }

    static Bitmap draw(Context c, String s, int col, float dp, boolean h, float widthDp, int icon) {
        float den = c.getResources().getDisplayMetrics().density, px = dp * den;
        TextPaint p = new TextPaint(TextPaint.ANTI_ALIAS_FLAG | TextPaint.SUBPIXEL_TEXT_FLAG);
        p.setTypeface(face(c, h)); p.setTextSize(px); p.setColor(col);
        if (widthDp > 0) s = TextUtils.ellipsize(s, p, widthDp * den, TextUtils.TruncateAt.END).toString();
        int ic = icon != 0 ? Math.round(px * 1.12f) : 0, gap = icon != 0 ? Math.round(3 * den) : 0, side = Math.round(px * .06f) + 1;   // letters that reach past their own width
        int w = Math.max(1, (int) Math.ceil(p.measureText(s)) + 2 * side + ic + gap), ht = Math.max(1, Math.round(px * 1.48f));
        Bitmap b = Bitmap.createBitmap(w, ht, Bitmap.Config.ARGB_8888);
        b.setDensity(c.getResources().getDisplayMetrics().densityDpi);
        Canvas cv = new Canvas(b); cv.setDensity(Bitmap.DENSITY_NONE);
        cv.drawText(s, side, px * 1.02f, p);
        if (icon != 0) { Drawable d = c.getDrawable(icon); if (d != null) { d = d.mutate(); d.setTint(col); int y = (ht - ic) / 2; d.setBounds(w - ic, y, w, y + ic); d.draw(cv); } }
        return b;
    }
}
