package com.zakkerni.app;
import android.app.*; import android.content.*; import android.graphics.*; import android.view.*; import android.widget.*;
import androidx.test.platform.app.InstrumentationRegistry; import org.json.*; import org.junit.Test; import java.io.*; import java.util.*;
public class ShotTest {
    final Instrumentation in = InstrumentationRegistry.getInstrumentation(); final Context c = in.getTargetContext();
    void save(Bitmap b, String n) throws Exception { try (OutputStream o = new FileOutputStream(new File(c.getExternalFilesDir(null), n + ".png"))) { b.compress(Bitmap.CompressFormat.PNG, 100, o); } }
    void times(long shift) throws Exception { JSONArray a = new JSONArray(); String[] n = {"الفجر", "الظهر", "العصر", "المغرب", "العشاء"}; long base = System.currentTimeMillis() - shift; long[] off = {0, 400, 575, 700, 790};
        for (int d = -1; d < 3; d++) for (int i = 0; i < 5; i++) a.put(new JSONObject().put("n", n[i]).put("t", base + d * 86400_000L + off[i] * 60000L));
        AdhanScheduler.prefs(c).edit().putString(AdhanScheduler.KEY, a.toString()).putString("city", "الرياض").putString("dig", "en").putString("tz", "Asia/Riyadh").commit(); }
    String js(MainActivity a, String x) throws Exception { java.util.concurrent.CompletableFuture<String> f = new java.util.concurrent.CompletableFuture<>(); in.runOnMainSync(() -> a.webView().evaluateJavascript(x, f::complete)); return f.get(20, java.util.concurrent.TimeUnit.SECONDS); }
    @Test public void shots() throws Exception {
        L.init(c); TimeZone.setDefault(TimeZone.getTimeZone("Asia/Riyadh")); long now = System.currentTimeMillis();
        Weather.prefs(c).edit().putFloat("temp", 18).putInt("code", 3).putBoolean("day", true).putFloat("max", 23).putFloat("min", 10).putLong("ts", now).commit();
        final Activity act = in.startActivitySync(new Intent(c, AdhanActivity.class).putExtra("preview", true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        Thread.sleep(1500); final float den = c.getResources().getDisplayMetrics().density;
        int[][] sizes = {{291, 146, 340, 181}, {291, 215, 340, 271}, {291, 70, 340, 91}, {330, 330, 340, 360}, {300, 140, 300, 140}, {300, 75, 300, 75}, {138, 146, 167, 181}, {140, 330, 167, 360}};
        for (int since = 0; since < 2; since++) { times(since == 1 ? 802 * 60000L : 100 * 60000L);
            for (int t = 13 + since; t <= (since == 1 ? 14 : 15); t++) for (int q = 0; q < sizes.length; q++) for (int st : q == 0 ? new int[]{9, 4} : new int[]{9}) {
                final int[] z = sizes[q]; final WidgetRenderer.Cfg g = new WidgetRenderer.Cfg(); g.style = st; g.wdp = z[0]; g.hdp = z[1];
                final int ty = t; final View[] vv = new View[1]; final Throwable[] er = new Throwable[1]; final int w = Math.round(z[2] * den), h = Math.round(z[3] * den);
                in.runOnMainSync(() -> { try { FrameLayout f = new FrameLayout(act); f.addView(WidgetRenderer.build(c, ty, g).apply(act.getApplicationContext(), f)); f.setBackgroundColor(0xFF8899AA); ((ViewGroup) act.findViewById(android.R.id.content)).addView(f, new FrameLayout.LayoutParams(w, h)); vv[0] = f; } catch (Throwable e) { er[0] = e; } });
                if (er[0] != null) throw new RuntimeException(er[0]);
                Thread.sleep(1400); final Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                in.runOnMainSync(() -> { vv[0].draw(new Canvas(b)); ((ViewGroup) vv[0].getParent()).removeView(vv[0]); });
                save(b, "w" + (t + since * 2) + "_" + q + "_" + st);
            } }
        PrintWriter log = new PrintWriter(new File(c.getExternalFilesDir(null), "loc.txt"));
        final MainActivity a = (MainActivity) in.startActivitySync(new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        Thread.sleep(9000); js(a, "zGo('mosques')"); Thread.sleep(16000); save(in.getUiAutomation().takeScreenshot(), "p_map");
        js(a, "document.querySelector('[data-mt=list]').click()"); Thread.sleep(16000); save(in.getUiAutomation().takeScreenshot(), "p_list");
        log.println(js(a, "[...document.querySelectorAll('.minfo b')].map(b=>b.textContent).join(' | ')"));
        js(a, "document.querySelector('.mgo').click()"); Thread.sleep(8000); save(in.getUiAutomation().takeScreenshot(), "p_nav");
        android.os.ParcelFileDescriptor d = in.getUiAutomation().executeShellCommand("dumpsys activity activities"); BufferedReader r = new BufferedReader(new InputStreamReader(new android.os.ParcelFileDescriptor.AutoCloseInputStream(d))); String l; while ((l = r.readLine()) != null) if (l.contains("ResumedActivity") || l.contains("dat=google.navigation")) log.println(l.trim());
        log.close();
        in.runOnMainSync(act::finish);
    }
}
