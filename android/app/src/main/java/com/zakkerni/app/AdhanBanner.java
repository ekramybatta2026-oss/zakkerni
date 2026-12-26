package com.zakkerni.app;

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

    /** @return false when it cannot be shown (no overlay permission): the caller falls back to a normal heads-up notification. */
    static boolean show(Context ctx, String name, String time) {
        final Context c = ctx.getApplicationContext();
        if (Build.VERSION.SDK_INT < 26 || !Settings.canDrawOverlays(c)) return false;
        hide();
        try {
            final WindowManager wm = (WindowManager) c.getSystemService(Context.WINDOW_SERVICE);
            if (wm == null) return false;
            final LinearLayout card = new LinearLayout(c);
            card.setGravity(Gravity.CENTER_VERTICAL);
            card.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
            card.setPadding(dp(c, 14), dp(c, 12), dp(c, 12), dp(c, 12));
            GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{Color.parseColor("#7137A8"), Color.parseColor("#4A1C78")});
            bg.setCornerRadius(dp(c, 24));
            card.setBackground(bg);
            card.setElevation(dp(c, 8));

            ImageView ic = new ImageView(c);
            ic.setImageResource(R.drawable.ic_stat_zal);
            ic.setColorFilter(Color.parseColor("#FFB066"));
            card.addView(ic, new LinearLayout.LayoutParams(dp(c, 30), dp(c, 30)));

            LinearLayout col = new LinearLayout(c);
            col.setOrientation(LinearLayout.VERTICAL);
            col.addView(text(c, "حان الآن موعد أذان " + name, 16, true, Color.WHITE));
            if (time != null && !time.isEmpty()) col.addView(text(c, time, 13, false, Color.parseColor("#FFB066")));
            LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            cl.setMarginStart(dp(c, 12)); cl.setMarginEnd(dp(c, 8));
            card.addView(col, cl);

            TextView stop = text(c, "إيقاف", 15, true, Color.WHITE);
            stop.setGravity(Gravity.CENTER);
            stop.setPadding(dp(c, 18), dp(c, 9), dp(c, 18), dp(c, 9));
            GradientDrawable sb = new GradientDrawable(); sb.setColor(Color.parseColor("#F28A32")); sb.setCornerRadius(dp(c, 18));
            stop.setBackground(sb);
            stop.setOnClickListener(v -> { c.stopService(new Intent(c, AdhanService.class)); hide(); });
            card.addView(stop);

            final FrameLayout wrap = new FrameLayout(c);
            wrap.setPadding(dp(c, 10), dp(c, 6), dp(c, 10), dp(c, 18));
            wrap.setClipToPadding(false);
            wrap.addView(card, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT));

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
            card.setTranslationY(-dp(c, 140));
            card.animate().translationY(0).setDuration(450).setInterpolator(new android.view.animation.DecelerateInterpolator(1.8f)).start();
            return true;
        } catch (Exception e) {
            AdhanLog.add(c, "تعذّر عرض الشريط العلوي: " + e.getClass().getSimpleName());
            return false;
        }
    }

    static void hide() {
        final View w = shown; shown = null;
        if (w == null) return;
        final Runnable rm = () -> { try { ((WindowManager) w.getContext().getSystemService(Context.WINDOW_SERVICE)).removeView(w); } catch (Exception ignored) { } };
        try { ((FrameLayout) w).getChildAt(0).animate().translationY(-dp(w.getContext(), 140)).setDuration(260).withEndAction(rm).start(); }
        catch (Exception e) { rm.run(); }
    }

    private static TextView text(Context c, String s, int sp, boolean bold, int color) {
        TextView t = new TextView(c);
        t.setText(L.t(s)); t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp); t.setTextColor(color); t.setMaxLines(1);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        try { t.setTypeface(c.getResources().getFont(bold ? R.font.cairo_bold : R.font.cairo_semibold)); }
        catch (Exception e) { t.setTypeface(bold ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT); }
        t.setIncludeFontPadding(false);
        return t;
    }

    private static int dp(Context c, int v) { return Math.round(v * c.getResources().getDisplayMetrics().density); }
}
