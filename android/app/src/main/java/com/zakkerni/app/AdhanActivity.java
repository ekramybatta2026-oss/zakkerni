package com.zakkerni.app;

import android.animation.AnimatorSet;
import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.KeyguardManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Full-screen adhan screen shown over the lock screen. */
public class AdhanActivity extends Activity {
    private final BroadcastReceiver done = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) { finish(); }
    };

    @SuppressWarnings("deprecation")
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true);
            setTurnScreenOn(true);
        } else {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON);
        }
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setLayoutDirection(android.view.View.LAYOUT_DIRECTION_RTL);
        int pad = dp(28);
        root.setPadding(pad, pad, pad, pad);
        boolean preview = getIntent() != null && getIntent().getBooleanExtra("preview", false);
        this.preview = preview;
        String theme = AdhanScheduler.prefs(this).getString("adhan_bg", "night");
        boolean light = "orange".equals(theme);
        applyBackground(root, theme);

        int or = Color.parseColor(light ? "#4A1C78" : "#F28A32"), orL = Color.parseColor(light ? "#4A1C78" : "#FFB066");
        int[] tone = tone(theme);   // {the panel under the text, its glow}: the colour of the background itself
        TextView small = text("حان الآن موعد أذان", 19, false, orL);
        small.setPadding(0, 0, 0, dp(6));
        root.addView(small);
        String name = AdhanService.curName.isEmpty() || preview ? (preview ? "المغرب" : "الصلاة") : AdhanService.curName;
        root.addView(text(name, 52, true, or));

        String tm = preview ? WidgetRenderer.fmtTime(this, System.currentTimeMillis(), 1) : AdhanService.curTime;
        // one circle: the clock large in the middle, the city above it, the weather below
        android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
        float k = Math.max(.7f, Math.min(1f, dm.heightPixels / dm.density / 760f));
        int size = Math.min(dp(Math.round(256 * k)), dm.widthPixels - dp(84)), glow = dp(Math.round(42 * k)), box = size + glow * 2;
        android.widget.FrameLayout disc = new android.widget.FrameLayout(this);
        disc.setBackground(new Disc(glow, tone[0], tone[1]));
        TextView time = text(tm, 38, true, orL);
        time.setMaxLines(1);
        android.text.SpannableString ts = new android.text.SpannableString(time.getText());
        int e = ts.length(); while (e > 0 && !Character.isDigit(ts.charAt(e - 1))) e--;
        if (e > 0 && e < ts.length()) ts.setSpan(new android.text.style.RelativeSizeSpan(.46f), e, ts.length(), 0);   // am or pm stays small beside the digits
        time.setText(ts);
        time.setTextSize(TypedValue.COMPLEX_UNIT_PX, size * .34f);
        float w0 = android.text.Layout.getDesiredWidth(ts, time.getPaint()), room = size * .84f;
        if (w0 > room) time.setTextSize(TypedValue.COMPLEX_UNIT_PX, size * .34f * room / w0);
        disc.addView(time, mid(0));
        String city = AdhanScheduler.prefs(this).getString(AdhanScheduler.KEY_CITY, "");
        if (!city.isEmpty()) {
            TextView c = text(city, 18, true, orL);
            c.setTextSize(TypedValue.COMPLEX_UNIT_PX, size * .092f);
            c.setMaxLines(1);
            c.setEllipsize(android.text.TextUtils.TruncateAt.END);
            c.setMaxWidth(Math.round(size * .62f));
            c.setGravity(Gravity.CENTER_VERTICAL);
            android.graphics.drawable.Drawable pin = getDrawable(R.drawable.ic_pin_m);
            if (pin != null) { pin = pin.mutate(); pin.setTint(orL); c.setCompoundDrawablesRelativeWithIntrinsicBounds(pin, null, null, null); c.setCompoundDrawablePadding(dp(4)); }
            disc.addView(c, mid(-Math.round(size * .29f)));
            String wx = Weather.text(this);
            if (!wx.isEmpty()) {
                TextView w = text(wx, 21, true, orL);
                w.setTextSize(TypedValue.COMPLEX_UNIT_PX, size * .105f);
                disc.addView(w, mid(Math.round(size * .29f)));
            }
        }
        root.addView(disc, new LinearLayout.LayoutParams(box, box));

        Button stop = new Button(this);
        stop.setText(L.t("إيقاف الأذان"));
        stop.setAllCaps(false);
        stop.setTextSize(TypedValue.COMPLEX_UNIT_SP, 21);
        stop.setTypeface(font(true));
        stop.setTextColor(orL);
        stop.setBackground(frame(dp(30), tone[0], 0));   // same panel as the time, no border
        stop.setStateListAnimator(null);
        // while the adhan plays the button beats, and a copy of its shape spreads and fades behind it
        android.widget.FrameLayout stopBox = new android.widget.FrameLayout(this);
        stopBox.setClipChildren(false);
        root.setClipChildren(false);
        android.view.View ring = new android.view.View(this);
        ring.setBackground(frame(dp(30), 0xFF000000 | tone[1], 0));
        ring.setAlpha(0f);
        stopBox.addView(ring, new android.widget.FrameLayout.LayoutParams(dp(240), dp(60), Gravity.CENTER));
        stopBox.addView(stop, new android.widget.FrameLayout.LayoutParams(dp(240), dp(60), Gravity.CENTER));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(300), dp(84));
        lp.topMargin = dp(Math.round(14 * k));
        root.addView(stopBox, lp);
        if (AdhanService.running || preview) beat = heartbeat(stop, ring);
        stop.setOnClickListener(v -> stopAdhan());

        TextView hint = text(preview ? "معاينة — اضغط للإغلاق" : "أو اضغط زر رفع/خفض الصوت", 14, false, Color.parseColor(light ? "#5A2690" : "#B4A6C6"));
        hint.setPadding(0, dp(8), 0, 0);
        root.addView(hint);

        setContentView(root);

        IntentFilter f = new IntentFilter(AdhanService.ACTION_DONE);
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(done, f, Context.RECEIVER_NOT_EXPORTED);
        else registerReceiver(done, f);
        if (!AdhanService.running && !preview) finish();
    }

    private boolean preview = false;
    private AnimatorSet beat;

    private static AnimatorSet heartbeat(android.view.View v, android.view.View ring) {
        android.util.Property<android.view.View, Float> X = android.view.View.SCALE_X, Y = android.view.View.SCALE_Y;
        ObjectAnimator[] a = {
                ObjectAnimator.ofFloat(v, X, 1f, 1.075f, 1f, 1.045f, 1f, 1f, 1f), ObjectAnimator.ofFloat(v, Y, 1f, 1.075f, 1f, 1.045f, 1f, 1f, 1f),
                ObjectAnimator.ofFloat(ring, X, 1f, 1.2f), ObjectAnimator.ofFloat(ring, Y, 1f, 1.38f),
                ObjectAnimator.ofFloat(ring, android.view.View.ALPHA, .42f, 0f)};
        for (ObjectAnimator x : a) { x.setDuration(1300); x.setRepeatCount(ValueAnimator.INFINITE); }
        AnimatorSet set = new AnimatorSet();
        set.playTogether(a);
        set.start();
        return set;
    }

    /** Centred in the circle, moved down (or up) by dy. */
    private static android.widget.FrameLayout.LayoutParams mid(int dy) {
        android.widget.FrameLayout.LayoutParams l = new android.widget.FrameLayout.LayoutParams(-2, -2, Gravity.CENTER);
        if (dy > 0) l.topMargin = dy * 2; else l.bottomMargin = -dy * 2;
        return l;
    }

    /** {panel, glow} that belong to the background: a deeper shade of it, and a lighter one around the edge. */
    private int[] tone(String theme) {
        switch (theme) {
            case "orange": return new int[]{0x66FFE2BA, 0xFFE9CC};
            case "purple": return new int[]{0xFF3A1660, 0xB88BEA};
            case "green": return new int[]{0xFF0C2C22, 0x63C09B};
            case "custom":
                try {   // the average colour of his own picture
                    android.graphics.BitmapFactory.Options o = new android.graphics.BitmapFactory.Options(); o.inSampleSize = 8;
                    android.graphics.Bitmap b = android.graphics.BitmapFactory.decodeFile(new java.io.File(getFilesDir(), "adhan_bg.jpg").getAbsolutePath(), o);
                    long r = 0, g = 0, l = 0, n = 0;
                    for (int y = 0; y < b.getHeight(); y += 4) for (int x = 0; x < b.getWidth(); x += 4) { int c = b.getPixel(x, y); r += Color.red(c); g += Color.green(c); l += Color.blue(c); n++; }
                    float[] h = new float[3]; Color.RGBToHSV((int) (r / n), (int) (g / n), (int) (l / n), h);
                    float s = h[1] < .06f ? h[1] : Math.max(.35f, Math.min(.7f, h[1] * 1.4f));
                    return new int[]{Color.HSVToColor(new float[]{h[0], s, .24f}), Color.HSVToColor(new float[]{h[0], s * .7f, .85f}) & 0xFFFFFF};
                } catch (Exception e) { return new int[]{0xFF241C30, 0x9C86BD}; }
            default: return new int[]{0xFF32274A, 0x9A7FCB};
        }
    }

    /** A filled circle with a glow that fades to nothing at the edge of the view. */
    static class Disc extends android.graphics.drawable.Drawable {
        private final int glow, fill, rgb;
        private final android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        Disc(int glow, int fill, int rgb) { this.glow = glow; this.fill = fill; this.rgb = rgb; }
        private int a(int alpha) { return (alpha << 24) | rgb; }
        @Override public void draw(android.graphics.Canvas c) {
            android.graphics.Rect b = getBounds();
            float cx = b.exactCenterX(), cy = b.exactCenterY(), out = Math.min(b.width(), b.height()) / 2f, in = out - glow, q = in / out, d = 1 - q;
            p.setShader(new android.graphics.RadialGradient(cx, cy, out, new int[]{a(0), a(0), a(120), a(62), a(20), a(0)},
                    new float[]{0f, q - .004f, q, q + d * .35f, q + d * .7f, 1f}, android.graphics.Shader.TileMode.CLAMP));
            c.drawCircle(cx, cy, out, p);
            p.setShader(null);
            p.setColor(fill);   // the panel under the text
            c.drawCircle(cx, cy, in, p);
        }
        @Override public void setAlpha(int x) { }
        @Override public void setColorFilter(android.graphics.ColorFilter f) { }
        @Override public int getOpacity() { return android.graphics.PixelFormat.TRANSLUCENT; }
    }

    /** Background presets for the adhan screen, or the user's own picture. */
    private void applyBackground(LinearLayout root, String theme) {
        android.graphics.drawable.Drawable base; int top, bottom; int patRes = R.drawable.adhan_pat_dark; int patAlpha = 255;
        switch (theme) {
            case "orange": top = Color.parseColor("#EA7A2B"); bottom = Color.parseColor("#D9641A"); patRes = R.drawable.adhan_pat; patAlpha = 255; break;
            case "purple": top = Color.parseColor("#7137A8"); bottom = Color.parseColor("#3A1660"); patAlpha = 255; break;
            case "green": top = Color.parseColor("#1F3B33"); bottom = Color.parseColor("#0F221C"); break;
            default: top = Color.parseColor("#2A2236"); bottom = Color.parseColor("#160F1F");
        }
        base = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{top, bottom});
        android.graphics.drawable.Drawable layer2 = null;
        if ("custom".equals(theme)) {
            try {
                java.io.File f = new java.io.File(getFilesDir(), "adhan_bg.jpg");
                android.graphics.Bitmap bm = android.graphics.BitmapFactory.decodeFile(f.getAbsolutePath());
                if (bm != null) {
                    ImageView iv = new ImageView(this);
                    android.graphics.drawable.BitmapDrawable bd = new android.graphics.drawable.BitmapDrawable(getResources(), bm);
                    base = new CenterCrop(bd, AdhanScheduler.prefs(this).getFloat("adhan_bg_z", 1f), AdhanScheduler.prefs(this).getFloat("adhan_bg_x", .5f), AdhanScheduler.prefs(this).getFloat("adhan_bg_y", .5f));
                    layer2 = new android.graphics.drawable.ColorDrawable(Color.parseColor("#80000000"));
                }
            } catch (Exception ignored) { }
        }
        if (layer2 == null && !"custom".equals(theme)) {
            android.graphics.drawable.BitmapDrawable pat = new android.graphics.drawable.BitmapDrawable(getResources(),
                    android.graphics.Bitmap.createScaledBitmap(android.graphics.BitmapFactory.decodeResource(getResources(), patRes), dp(343), dp(258), true));
            pat.setTileModeXY(android.graphics.Shader.TileMode.REPEAT, android.graphics.Shader.TileMode.REPEAT);
            pat.setAlpha(patAlpha);
            layer2 = pat;
        }
        root.setBackground(layer2 == null ? base : new android.graphics.drawable.LayerDrawable(new android.graphics.drawable.Drawable[]{base, layer2}));
        getWindow().setStatusBarColor("custom".equals(theme) ? Color.BLACK : top);
        getWindow().setNavigationBarColor("custom".equals(theme) ? Color.BLACK : bottom);
    }

    /** Draws a bitmap scaled to cover the whole screen without stretching. */
    static class CenterCrop extends android.graphics.drawable.Drawable {
        private final android.graphics.drawable.BitmapDrawable d;
        private final float z, cx, cy;
        CenterCrop(android.graphics.drawable.BitmapDrawable d, float z, float cx, float cy) { this.d = d; this.z = Math.max(1f, z); this.cx = cx; this.cy = cy; }
        @Override public void draw(android.graphics.Canvas c) {
            android.graphics.Rect b = getBounds(); android.graphics.Bitmap bm = d.getBitmap();
            float s = Math.max(b.width() / (float) bm.getWidth(), b.height() / (float) bm.getHeight()) * z;
            float w = bm.getWidth() * s, h = bm.getHeight() * s;
            float x = b.width() / 2f - cx * w, y = b.height() / 2f - cy * h;
            x = Math.max(b.width() - w, Math.min(0, x)); y = Math.max(b.height() - h, Math.min(0, y));
            c.drawBitmap(bm, null, new android.graphics.RectF(b.left + x, b.top + y, b.left + x + w, b.top + y + h), new android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG));
        }
        @Override public void setAlpha(int a) { }
        @Override public void setColorFilter(android.graphics.ColorFilter f) { }
        @Override public int getOpacity() { return android.graphics.PixelFormat.OPAQUE; }
    }

    private void stopAdhan() {
        if (!preview) stopService(new Intent(this, AdhanService.class));
        finish();
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) { stopAdhan(); return true; }
        return super.onKeyDown(keyCode, event);
    }

    @Override
    protected void onDestroy() {
        if (beat != null) beat.cancel();
        try { unregisterReceiver(done); } catch (Exception ignored) { }
        super.onDestroy();
    }

    private TextView text(String s, int sp, boolean bold, int color) {
        TextView t = new TextView(this);
        t.setText(L.t(s));
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        t.setGravity(Gravity.CENTER);
        t.setTypeface(font(bold));
        t.setIncludeFontPadding(false);
        t.setLineSpacing(0, 1.1f);
        return t;
    }

    private Typeface font(boolean bold) {
        try { if (Build.VERSION.SDK_INT >= 26) return getResources().getFont(bold ? R.font.cairo_bold : R.font.cairo_semibold); }
        catch (Exception ignored) { }
        return bold ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT;
    }

    private GradientDrawable frame(int radius, int fill, int stroke) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill); if (stroke != 0) g.setStroke(dp(2), stroke); g.setCornerRadius(radius);
        return g;
    }

    private GradientDrawable frame(int radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(Color.parseColor("#1FF28A32"));
        g.setStroke(dp(2), Color.parseColor("#B3F28A32"));
        g.setCornerRadius(radius);
        return g;
    }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }
}
