package com.zakkerni.app;

import android.app.WallpaperColors;
import android.app.WallpaperManager;
import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Color;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.RemoteViews;

/** The player app's widgets take the main colour of the phone's wallpaper: a mid tone by day, a deep one by night, always dark enough for white letters. */
final class PhoneColour {
    private PhoneColour() { }

    static boolean on(Context c) { return AdhanScheduler.playerOnly(c) && c.getSharedPreferences(WidgetRenderer.WPREFS, Context.MODE_PRIVATE).getBoolean("phone", true); }

    static void set(Context c, boolean on) {
        c.getSharedPreferences(WidgetRenderer.WPREFS, Context.MODE_PRIVATE).edit().putBoolean("phone", on).apply();
        PlayerWidget.update(c);
    }

    /** While the app is alive the widgets follow a new wallpaper at once; otherwise at their next refresh. */
    static void watch(Context c) {
        if (Build.VERSION.SDK_INT < 27 || !AdhanScheduler.playerOnly(c)) return;
        try { WallpaperManager.getInstance(c).addOnColorsChangedListener((k, which) -> { if ((which & WallpaperManager.FLAG_SYSTEM) != 0) PlayerWidget.update(c); }, new Handler(Looper.getMainLooper())); } catch (Throwable ignored) { }
    }

    private static int base(Context c) {   // 0: the phone does not tell
        if (Build.VERSION.SDK_INT < 27) return 0;
        try {
            WallpaperColors w = WallpaperManager.getInstance(c).getWallpaperColors(WallpaperManager.FLAG_SYSTEM);
            if (w == null) return 0;
            int p = w.getPrimaryColor().toArgb();
            for (Color x : new Color[]{w.getSecondaryColor(), w.getTertiaryColor()}) if (chroma(p) < .13f && x != null && chroma(x.toArgb()) > chroma(p)) p = x.toArgb();   // a grey or black main colour says little
            return p | 0xFF000000;
        } catch (Throwable e) { return 0; }
    }

    private static float chroma(int x) { int r = Color.red(x), g = Color.green(x), b = Color.blue(x); return (Math.max(r, Math.max(g, b)) - Math.min(r, Math.min(g, b))) / 255f; }

    static int tone(int x, boolean night) {
        float[] h = new float[3]; Color.colorToHSV(x, h);
        h[1] = chroma(x) < .06f ? Math.min(h[1], .12f) : Math.max(.42f, Math.min(.72f, h[1]));
        h[2] = night ? .25f : .52f;
        while (!night && h[2] > .2f && 1.05 / (Color.luminance(Color.HSVToColor(h)) + .05) < 6.2) h[2] -= .02f;   // white letters stay easy to read
        return Color.HSVToColor(h);
    }

    private static final int[] FLAT = {R.drawable.wbg_flat_0, R.drawable.wbg_flat_1, R.drawable.wbg_flat_2}, OVER = {R.drawable.wbg_over_0, R.drawable.wbg_over_1, R.drawable.wbg_over_2};

    static void apply(Context c, RemoteViews v, WidgetRenderer.Cfg g) {
        int x = g.style == WidgetRenderer.AUTO && on(c) ? base(c) : 0;
        if (x == 0) { v.setInt(R.id.wbg, "setColorFilter", 0); return; }
        int r = Math.max(0, Math.min(2, g.radius)), day = tone(x, false), night = tone(x, true);
        v.setInt(R.id.wbg, "setBackgroundResource", 0);
        v.setFloat(R.id.wbg, "setAlpha", g.opacity / 100f);
        v.setInt(R.id.wbg, "setImageAlpha", 255);
        v.setImageViewResource(R.id.wbg, FLAT[r]);
        if (Build.VERSION.SDK_INT >= 31) v.setColorInt(R.id.wbg, "setColorFilter", day, night);   // turns with the phone's day and night by itself
        else v.setInt(R.id.wbg, "setColorFilter", (c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES ? night : day);
        v.setImageViewResource(R.id.wscrim, android.R.color.transparent);
        v.setInt(R.id.wscrim, "setBackgroundResource", OVER[r]);
        v.setFloat(R.id.wscrim, "setAlpha", g.opacity / 100f);
        v.setViewVisibility(R.id.wscrim, View.VISIBLE);
    }
}
