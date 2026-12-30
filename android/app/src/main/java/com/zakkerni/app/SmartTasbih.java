package com.zakkerni.app;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.Build;
import android.os.VibrationEffect;
import android.os.Vibrator;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Calendar;

/** The beads on the home screen. The count is one with the app's: the page writes it here on every change and reads it back when it opens. */
public class SmartTasbih extends PrayerWidget {
    private static final String KEY = "tsb_state", TAP = "com.zakkerni.app.TASBIH";
    private static final String[] FIRST = {"سبحان الله", "الحمد لله", "الله أكبر", "لا إله إلا الله", "أستغفر الله"};

    @Override int type() { return WidgetRenderer.T_STASB; }

    @Override public void onReceive(Context c, Intent i) {
        if (!TAP.equals(i.getAction())) { super.onReceive(c, i); return; }
        try { press(c, i.getStringExtra("do")); } catch (Exception ignored) { }
    }

    private static String today() { Calendar d = Calendar.getInstance(); return d.get(Calendar.YEAR) + "-" + (d.get(Calendar.MONTH) + 1) + "-" + d.get(Calendar.DAY_OF_MONTH); }

    /** {"L":[the phrases], "k":which one, "to":33, "n":in this round, "r":rounds, "day":today, "d":the day it belongs to, "v":1 to vibrate} */
    static synchronized JSONObject load(Context c) {
        JSONObject o;
        try { o = new JSONObject(AdhanScheduler.prefs(c).getString(KEY, "{}")); } catch (Exception e) { o = new JSONObject(); }
        try {
            JSONArray l = o.optJSONArray("L");
            if (l == null || l.length() == 0) o.put("L", l = new JSONArray(FIRST));
            if (!o.has("to")) o.put("to", 33);
            if (!o.has("v")) o.put("v", 1);
            if (o.optInt("k") < 0 || o.optInt("k") >= l.length()) o.put("k", 0);
            if (!today().equals(o.optString("d"))) o.put("d", today()).put("n", 0).put("r", 0).put("day", 0);
        } catch (Exception ignored) { }
        return o;
    }

    static synchronized void store(Context c, String json) { AdhanScheduler.prefs(c).edit().putString(KEY, json).apply(); redraw(c); }

    private static synchronized void press(Context c, String what) throws Exception {
        JSONObject o = load(c);
        int n = o.optInt("n"), to = o.optInt("to");
        boolean full = false;
        if ("next".equals(what)) o.put("k", (o.optInt("k") + 1) % o.getJSONArray("L").length()).put("n", 0).put("r", 0);
        else if ("zero".equals(what)) o.put("n", 0).put("r", 0);
        else {   // the same counting as in the app: the next round starts with the tap after a full one
            if (to > 0 && n >= to) n = 0;
            n++; full = to > 0 && n == to;
            o.put("n", n).put("day", o.optInt("day") + 1);
            if (full) o.put("r", o.optInt("r") + 1);
        }
        store(c, o.toString());
        if (o.optInt("v") == 1) {
            Vibrator v = (Vibrator) c.getSystemService(Context.VIBRATOR_SERVICE);
            if (v != null && Build.VERSION.SDK_INT >= 26) v.vibrate(VibrationEffect.createOneShot(full ? 70 : 18, VibrationEffect.DEFAULT_AMPLITUDE));
        }
        MainActivity a = MainActivity.current;
        if (a != null) a.runOnUiThread(() -> a.js("window.tsbPull && tsbPull()"));
    }

    static void redraw(Context c) {
        try {
            AppWidgetManager m = AppWidgetManager.getInstance(c);
            for (int id : m.getAppWidgetIds(new ComponentName(c, SmartTasbih.class))) m.updateAppWidget(id, WidgetRenderer.build(c, WidgetRenderer.T_STASB, WidgetRenderer.Cfg.load(c, id)));
        } catch (Exception ignored) { }
    }

    static PendingIntent tap(Context c, String what, int code) {
        return PendingIntent.getBroadcast(c, 520 + code, new Intent(c, SmartTasbih.class).setAction(TAP).putExtra("do", what).addFlags(Intent.FLAG_RECEIVER_FOREGROUND), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    /** The ring with the count in it, as one picture, so it fits any size. */
    static Bitmap ring(Context c, String big, String small, float part, int main, int hi, int sub, boolean plain) {
        int z = 330; float t = plain ? 30 : 22;
        Bitmap b = Bitmap.createBitmap(z, z, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        RectF r = new RectF(t / 2 + 1, t / 2 + 1, z - t / 2 - 1, z - t / 2 - 1);
        p.setColor(main & 0x12FFFFFF); cv.drawOval(r, p);
        p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(t); p.setColor(main & 0x38FFFFFF); cv.drawOval(r, p);
        if (part > 0) { p.setColor(hi); p.setStrokeCap(Paint.Cap.ROUND); cv.drawArc(r, -90, -360 * Math.min(1, part), false, p); }
        p.setStyle(Paint.Style.FILL); p.setTextAlign(Paint.Align.CENTER); p.setTypeface(WText.face(c, true)); p.setColor(main);
        float sz = plain ? 150 : 128; p.setTextSize(sz);
        while (sz > 40 && p.measureText(big) > z * .66f) p.setTextSize(sz -= 6);
        android.graphics.Rect q = new android.graphics.Rect(); p.getTextBounds(big, 0, big.length(), q);
        float y = z * (plain || small.isEmpty() ? .5f : .45f) - q.exactCenterY();
        cv.drawText(big, z / 2f, y, p);
        if (!plain && !small.isEmpty()) { p.setTypeface(WText.face(c, false)); p.setTextSize(42); p.setColor(sub); cv.drawText(small, z / 2f, z * .775f, p); }
        return b;
    }
}
