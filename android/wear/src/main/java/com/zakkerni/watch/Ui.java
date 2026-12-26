package com.zakkerni.watch;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

final class Ui {
    static final int CARD = 0xFF33234A, PURPLE = 0xFF7137A8, ORANGE = 0xFFF28A32, OR_T = 0xFFFFA552, LAV = 0xFFC9B6E4;
    private static Typeface font;
    /** Sizes are for a 240-wide screen and follow the watch's real width. */
    static int d(Context c, float v) { return Math.round(v * c.getResources().getDisplayMetrics().widthPixels / 240f); }
    static TextView text(Context c, String s, float size, int color) {
        if (font == null) font = Typeface.createFromAsset(c.getAssets(), "cairo_bold.ttf");
        TextView t = new TextView(c); t.setText(s); t.setTypeface(font); t.setTextColor(color); t.setTextSize(TypedValue.COMPLEX_UNIT_PX, d(c, size));
        t.setIncludeFontPadding(false); t.setGravity(Gravity.CENTER); t.setMaxLines(2); return t;
    }
    static void bg(View v, int color, float r) {
        GradientDrawable g = new GradientDrawable(); g.setColor(color); g.setCornerRadius(d(v.getContext(), r));
        v.setBackground(new RippleDrawable(android.content.res.ColorStateList.valueOf(0x55FFFFFF), g, null));
    }
    static LinearLayout.LayoutParams lp(Context c, float w, float h, float top) {
        LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(w < 0 ? LinearLayout.LayoutParams.WRAP_CONTENT : d(c, w), h < 0 ? LinearLayout.LayoutParams.WRAP_CONTENT : d(c, h));
        l.topMargin = d(c, top); return l;
    }
}
