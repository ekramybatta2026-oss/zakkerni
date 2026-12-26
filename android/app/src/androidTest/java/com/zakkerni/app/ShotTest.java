package com.zakkerni.app;
import android.app.*; import android.content.*; import android.graphics.*; import android.view.*; import android.widget.*;
import androidx.test.platform.app.InstrumentationRegistry;
import org.json.*; import org.junit.Test;
import java.io.*; import java.util.*;
public class ShotTest {
    final Instrumentation in = InstrumentationRegistry.getInstrumentation();
    final Context c = in.getTargetContext();
    void save(Bitmap b, String n) throws Exception { File d = c.getExternalFilesDir(null); try (OutputStream o = new FileOutputStream(new File(d, n + ".png"))) { b.compress(Bitmap.CompressFormat.PNG, 100, o); } }
    @Test public void shots() throws Exception {
        L.init(c);
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Riyadh"));
        JSONArray a = new JSONArray(); String[] n = {"الفجر", "الظهر", "العصر", "المغرب", "العشاء"}; long now = System.currentTimeMillis();
        long base = now - 11 * 3600_000L;
        long[] off = {0, 400, 575, 700, 790};
        for (int d = 0; d < 3; d++) for (int i = 0; i < 5; i++) a.put(new JSONObject().put("n", n[i]).put("t", base + d * 86400_000L + off[i] * 60000L));
        AdhanScheduler.prefs(c).edit().putString(AdhanScheduler.KEY, a.toString()).putString("city", "الرياض").putString("dig", "en").putString("tz", "Asia/Riyadh").commit();
        Weather.prefs(c).edit().putFloat("temp", 19).putInt("code", 2).putBoolean("day", true).putFloat("max", 23).putFloat("min", 10).putLong("ts", now).commit();
        Intent i = new Intent(c, AdhanActivity.class).putExtra("preview", true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        final Activity act = in.startActivitySync(i);
        Thread.sleep(2500);
        save(in.getUiAutomation().takeScreenshot(), "adhan_screen");
        int[][] sizes = {{160, 165}, {140, 130}, {340, 165}, {300, 140}, {160, 340}, {340, 340}, {340, 250}};
        final float den = c.getResources().getDisplayMetrics().density;
        for (int t = 13; t <= 15; t++) for (int[] z : sizes) for (int st : (z == sizes[0] || z == sizes[2]) ? new int[]{9, 4} : new int[]{9}) {
            final WidgetRenderer.Cfg g = new WidgetRenderer.Cfg(); g.style = st; g.wdp = z[0]; g.hdp = z[1]; if (st == 4) g.art = false;
            final int ty = t; final View[] vv = new View[1]; final Throwable[] er = new Throwable[1];
            final int w = Math.round(z[0] * den), h = Math.round(z[1] * den);
            in.runOnMainSync(() -> { try {
                FrameLayout f = new FrameLayout(act); vv[0] = WidgetRenderer.build(c, ty, g).apply(act.getApplicationContext(), f);
                f.setBackgroundColor(0xFF8899AA); f.addView(vv[0]); ((ViewGroup) act.findViewById(android.R.id.content)).addView(f, new FrameLayout.LayoutParams(w, h)); vv[0] = f;
            } catch (Throwable e) { er[0] = e; } });
            if (er[0] != null) throw new RuntimeException(er[0]);
            Thread.sleep(350);
            final Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            in.runOnMainSync(() -> { vv[0].draw(new Canvas(b)); ((ViewGroup) vv[0].getParent()).removeView(vv[0]); });
            save(b, "w" + t + "_" + z[0] + "x" + z[1] + "_" + st);
        }
        in.runOnMainSync(() -> { act.finish(); AdhanBanner.show(c, "المغرب", "5:12 م"); });
        Thread.sleep(1700);
        save(in.getUiAutomation().takeScreenshot(), "banner");
    }
}
