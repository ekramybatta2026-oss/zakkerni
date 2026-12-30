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
        if (layout == R.layout.sw_play_t) { if (id == R.id.p_title) return 15.5f; if (id == R.id.p_artist) return -12.5f; if (id == R.id.p_sleep) return -11.0f; return 0; }
        if (layout == R.layout.sw_play_w) { if (id == R.id.p_title) return 15.5f; if (id == R.id.p_artist) return -12.5f; if (id == R.id.p_sleep) return -11.0f; return 0; }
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
