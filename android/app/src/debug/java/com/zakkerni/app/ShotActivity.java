package com.zakkerni.app;
import android.app.Activity; import android.graphics.*; import android.os.*; import android.view.*; import android.widget.*;
import org.json.*; import java.util.*;
/** Test only: draws every widget at several sizes into one picture. */
public class ShotActivity extends Activity {
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        try {
            boolean ago = getIntent().getBooleanExtra("ago", false);
            long now = System.currentTimeMillis(); JSONArray a = new JSONArray();
            String[] n = {"الفجر", "الظهر", "العصر", "المغرب", "العشاء"};
            Calendar d0 = Calendar.getInstance(); d0.set(Calendar.HOUR_OF_DAY, 0); d0.set(Calendar.MINUTE, 0); d0.set(Calendar.SECOND, 0);
            long base = ago ? now - 12 * 60000L : now + (4 * 60 + 25) * 60000L + 46000; long[] off = {-(6 * 60 + 43), 0, 179, 319, 409};
            for (int d = 0; d < 2; d++) for (int i = 0; i < 5; i++) a.put(new JSONObject().put("t", base + (off[i] + d * 1440L) * 60000).put("n", n[i]).put("s", ""));
            AdhanScheduler.prefs(this).edit().putString("list", a.toString()).putString(AdhanScheduler.KEY_CITY, "الرياض").putString("dig", getIntent().hasExtra("ar") ? "ar" : "en").putString("lang", getIntent().hasExtra("eng") ? "en" : "ar").commit();
            for (String k : new String[]{"times", "adhans", "list", "adhan_times"}) AdhanScheduler.prefs(this).edit().putString(k, a.toString()).commit();
            Weather.prefs(this).edit().putFloat("temp", 15).putInt("code", 3).putFloat("max", 21).putFloat("min", 9).putBoolean("day", true).putLong("ts", now).commit();
            AdhanScheduler.prefs(this).edit().putString("zikr_state", "{\"until\":" + (now + 9e6) + ",\"au\":" + (now + 9e6) + ",\"s\":{\"morning\":" + (ago ? "[25,25,100]" : "[9,25,36]") + ",\"evening\":[0,23,0],\"sleep\":[10,10,100],\"after\":[0,14,0]},\"w\":[[1,\"morning\",1]]}").commit();
        } catch (Exception e) { throw new RuntimeException(e); }
        FrameLayout f = new FrameLayout(this); f.setSystemUiVisibility(View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_FULLSCREEN); f.setBackgroundColor(0xFF5B6470); setContentView(f);
        int T0 = WidgetRenderer.T_SPRAY, Z = WidgetRenderer.T_SZIKR, C = WidgetRenderer.T_SCLOCK, P = WidgetRenderer.T_SPLAY;
        int[][] w = getIntent().hasExtra("p2") ? new int[][]{{C, 168, 266, 0, 0}, {C, 168, 380, 178, 0}, {C, 168, 230, 356, 0}, {C, 356, 290, 534, 0}, {C, 356, 190, 356, 300}, {C, 168, 190, 0, 400}, {P, 168, 290, 720, 300}, {P, 356, 190, 178, 500}, {P, 168, 190, 0, 600}, {T0, 168, 266, 540, 500}, {T0, 356, 240, 178, 700}} : new int[][]{{T0, 356, 190, 0, 0}, {Z, 356, 190, 366, 0}, {T0, 168, 190, 0, 200}, {Z, 168, 190, 178, 200}, {C, 168, 190, 356, 200}, {P, 168, 190, 534, 200}, {T0, 168, 380, 0, 400}, {T0, 356, 90, 178, 400}, {Z, 356, 90, 178, 500}, {C, 356, 90, 178, 600}, {T0, 140, 150, 545, 500}, {Z, 140, 150, 545, 660}, {P, 356, 90, 178, 700}, {T0, 300, 150, 0, 790}, {Z, 300, 150, 310, 800}};
        float d = getResources().getDisplayMetrics().density;
        for (int[] x : w) {
            WidgetRenderer.Cfg g = new WidgetRenderer.Cfg(); g.style = WidgetRenderer.AUTO; g.wdp = x[1]; g.hdp = x[2]; g.hmin = x[2]; g.fmt = 0;
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(Math.round(x[1] * d), Math.round(x[2] * d), Gravity.LEFT | Gravity.TOP); lp.leftMargin = Math.round((x[3] + 6) * d); lp.topMargin = Math.round((x[4] + 30) * d);
            try { f.addView(WidgetRenderer.build(this, x[0], g).apply(getApplicationContext(), f), lp); }
            catch (Throwable e) { TextView t = new TextView(this); t.setText(String.valueOf(e) + " / " + e.getCause()); t.setTextColor(0xFFFFFF00); f.addView(t, lp); android.util.Log.e("SHOT", "type " + x[0], e); }
        }
        // the whole sheet is drawn to a file, whatever the size of the screen
        final int side = Math.round(990 * d);
        f.postDelayed(() -> { try {
            for (int k = 0; k < 3; k++) { f.measure(View.MeasureSpec.makeMeasureSpec(side, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(side, View.MeasureSpec.EXACTLY)); f.layout(0, 0, side, side); }
            Bitmap o = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888); f.draw(new Canvas(o));
            try (java.io.FileOutputStream s = new java.io.FileOutputStream(new java.io.File(getExternalFilesDir(null), getIntent().hasExtra("p2") ? "w2.png" : "w1.png"))) { o.compress(Bitmap.CompressFormat.PNG, 100, s); }
            android.util.Log.i("SHOT", "saved " + side);
        } catch (Throwable e) { android.util.Log.e("SHOT", "draw", e); } }, 3000);
    }
}
