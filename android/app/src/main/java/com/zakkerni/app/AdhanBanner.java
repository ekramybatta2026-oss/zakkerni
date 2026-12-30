package com.zakkerni.app;

import android.animation.AnimatorSet;
import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** The adhan as a card that slides down from the top while the phone is in use. Tap: full screen · swipe up: hide the card (the adhan goes on). */
final class AdhanBanner {
    private static View shown;
    private static AnimatorSet beat;

    /** @return false when it cannot be shown (no overlay permission): the caller falls back to a normal heads-up notification. */
    static boolean show(Context ctx, String name, String time) {
        final Context c = ctx.getApplicationContext();
        if (Build.VERSION.SDK_INT < 26 || !Settings.canDrawOverlays(c)) return false;
        hide();
        try {
            final WindowManager wm = (WindowManager) c.getSystemService(Context.WINDOW_SERVICE);
            if (wm == null) return false;
            final LinearLayout card = new LinearLayout(c);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
            card.setGravity(Gravity.CENTER_HORIZONTAL);
            card.setPadding(dp(c, 16), dp(c, 16), dp(c, 16), dp(c, 16));
            // the card of the home page: purple while the phone is dark, orange by day, both with the Kufic pattern
            final boolean night = (c.getResources().getConfiguration().uiMode & android.content.res.Configuration.UI_MODE_NIGHT_MASK) == android.content.res.Configuration.UI_MODE_NIGHT_YES;
            final int r = dp(c, 26);
            GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TL_BR, night ? new int[]{0xFF7446B2, 0xFF4A2A78} : new int[]{0xFFEE8236, 0xFFD9641A});
            android.graphics.drawable.BitmapDrawable pat = new android.graphics.drawable.BitmapDrawable(c.getResources(), android.graphics.BitmapFactory.decodeResource(c.getResources(), R.drawable.wpat_kufi));
            pat.setTileModeXY(android.graphics.Shader.TileMode.REPEAT, android.graphics.Shader.TileMode.REPEAT);
            card.setBackground(new android.graphics.drawable.LayerDrawable(new android.graphics.drawable.Drawable[]{bg, pat}));
            card.setOutlineProvider(new android.view.ViewOutlineProvider() { @Override public void getOutline(View v, android.graphics.Outline o) { o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), r); } });
            card.setClipToOutline(true);
            card.setElevation(dp(c, 8));

            // first line: the whole sentence, always on one line: its letters shrink to the width of the card, so it is never cut
            TextView title = text(c, line(name), 20, true, Color.WHITE);
            title.setGravity(Gravity.CENTER);
            title.setSingleLine(true);
            title.setEllipsize(null);
            android.util.DisplayMetrics dm = c.getResources().getDisplayMetrics();
            float space = Math.min(dm.widthPixels, dm.heightPixels) - dp(c, 2 * (10 + 16 + 4)), need = title.getPaint().measureText(title.getText().toString());
            if (need > space) title.setTextSize(TypedValue.COMPLEX_UNIT_PX, title.getTextSize() * space / need * .98f);
            card.addView(title, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(c, 34)));

            // second line: one pill that stops the adhan, with the beating bell inside it
            LinearLayout pill = new LinearLayout(c);
            pill.setGravity(Gravity.CENTER);
            pill.setPadding(dp(c, 26), 0, dp(c, 21), 0);   // the bell has empty space inside its own drawing: this puts what the eye sees in the exact middle
            pill.setClipChildren(false);
            GradientDrawable pb = new GradientDrawable(); pb.setColor(night ? 0xFFF28A32 : 0xFF5A2690); pb.setCornerRadius(dp(c, 25));
            pill.setBackground(pb);
            pill.setElevation(dp(c, 3));
            pill.setContentDescription(L.t("إيقاف"));
            FrameLayout bellBox = new FrameLayout(c);
            View halo = new View(c);
            GradientDrawable hb = new GradientDrawable(); hb.setShape(GradientDrawable.OVAL); hb.setColor(Color.WHITE);
            halo.setBackground(hb);
            bellBox.addView(halo, new FrameLayout.LayoutParams(dp(c, 24), dp(c, 24), Gravity.CENTER));
            ImageView bell = new ImageView(c);
            bell.setImageResource(R.drawable.ic_bell);
            bell.setColorFilter(Color.WHITE);
            bellBox.addView(bell, new FrameLayout.LayoutParams(dp(c, 25), dp(c, 25), Gravity.CENTER));
            bellBox.setClipChildren(false);   // the ring behind the bell spreads past its box
            pill.addView(bellBox, new LinearLayout.LayoutParams(dp(c, 25), dp(c, 42)));
            TextView stop = text(c, "إيقاف", 19, true, Color.WHITE);
            stop.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            sl.setMarginStart(dp(c, 14));
            pill.addView(stop, sl);
            pill.setMinimumWidth(dp(c, 170));
            pill.setOnClickListener(v -> { c.stopService(new Intent(c, AdhanService.class)); hide(); });
            LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(c, 50));
            rl.topMargin = dp(c, 10);
            card.setClipChildren(false);
            card.addView(pill, rl);

            final FrameLayout wrap = new FrameLayout(c);
            wrap.setPadding(dp(c, 10), dp(c, 6), dp(c, 10), dp(c, 18));
            wrap.setClipToPadding(false);
            wrap.addView(card, new FrameLayout.LayoutParams(dm.widthPixels > dp(c, 540) ? dp(c, 500) : FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.CENTER_HORIZONTAL));   // on a tablet or a phone turned sideways: a card in the middle, not a strip across the screen

            final float[] y0 = {0};
            card.setOnTouchListener((v, e) -> {
                float dy = e.getRawY() - y0[0];
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN: y0[0] = e.getRawY(); return true;
                    case MotionEvent.ACTION_MOVE: card.setTranslationY(Math.min(0, dy)); return true;
                    case MotionEvent.ACTION_CANCEL: card.animate().translationY(0).setDuration(150).start(); return true;
                    case MotionEvent.ACTION_UP:
                        if (dy < -dp(c, 24)) { hide(); return true; }
                        card.animate().translationY(0).setDuration(150).start();
                        if (Math.abs(dy) < dp(c, 8)) {
                            hide();
                            try { c.startActivity(new Intent(c, AdhanActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_USER_ACTION)); } catch (Exception ignored) { }
                        }
                        return true;
                    default: return false;
                }
            });

            WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                    WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
                    PixelFormat.TRANSLUCENT);
            lp.gravity = Gravity.TOP;
            wm.addView(wrap, lp);
            shown = wrap;
            beat = heartbeat(bell, halo, stop);
            card.setTranslationY(-dp(c, 180));
            card.animate().translationY(0).setDuration(450).setInterpolator(new android.view.animation.DecelerateInterpolator(1.8f)).start();
            return true;
        } catch (Exception e) {
            AdhanLog.add(c, "تعذّر عرض الشريط العلوي: " + e.getClass().getSimpleName());
            return false;
        }
    }

    static void hide() {
        final View w = shown; shown = null;
        if (beat != null) { beat.cancel(); beat = null; }
        if (w == null) return;
        final Runnable rm = () -> { try { ((WindowManager) w.getContext().getSystemService(Context.WINDOW_SERVICE)).removeView(w); } catch (Exception ignored) { } };
        try { ((FrameLayout) w).getChildAt(0).animate().translationY(-dp(w.getContext(), 180)).setDuration(260).withEndAction(rm).start(); }
        catch (Exception e) { rm.run(); }
    }

    /** The sentence of the card and of the notification. */
    static String line(String name) { return "الصلاة".equals(name) ? "حان الآن موعد الصلاة" : "حان الآن موعد أذان " + name; }

    /** Two quick beats and a rest, with a small swing and a ring that spreads behind the bell. */
    private static AnimatorSet heartbeat(View bell, View halo, View word) {
        final long ms = 1200;
        ObjectAnimator[] a = {
                ObjectAnimator.ofFloat(bell, View.SCALE_X, 1f, 1.3f, 1f, 1.2f, 1f, 1f, 1f),
                ObjectAnimator.ofFloat(bell, View.SCALE_Y, 1f, 1.3f, 1f, 1.2f, 1f, 1f, 1f),
                ObjectAnimator.ofFloat(bell, View.ROTATION, 0f, -14f, 12f, -9f, 5f, 0f, 0f),
                ObjectAnimator.ofFloat(word, View.SCALE_X, 1f, 1.1f, 1f, 1.06f, 1f, 1f, 1f),
                ObjectAnimator.ofFloat(word, View.SCALE_Y, 1f, 1.1f, 1f, 1.06f, 1f, 1f, 1f),
                ObjectAnimator.ofFloat(halo, View.SCALE_X, .8f, 1.65f),
                ObjectAnimator.ofFloat(halo, View.SCALE_Y, .8f, 1.65f),
                ObjectAnimator.ofFloat(halo, View.ALPHA, .55f, 0f)};
        for (ObjectAnimator x : a) { x.setDuration(ms); x.setRepeatCount(ValueAnimator.INFINITE); }
        AnimatorSet set = new AnimatorSet();
        set.playTogether(a);
        set.start();
        return set;
    }

    private static TextView text(Context c, String s, int dip, boolean bold, int color) {
        TextView t = new TextView(c);
        t.setText(L.t(s)); t.setTextSize(TypedValue.COMPLEX_UNIT_DIP, dip); t.setTextColor(color); t.setMaxLines(1);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        try { t.setTypeface(c.getResources().getFont(bold ? R.font.cairo_bold : R.font.cairo_semibold)); }
        catch (Exception e) { t.setTypeface(bold ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT); }
        t.setIncludeFontPadding(false);
        return t;
    }

    private static int dp(Context c, int v) { return Math.round(v * c.getResources().getDisplayMetrics().density); }
}
