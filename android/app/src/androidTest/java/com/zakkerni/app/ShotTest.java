package com.zakkerni.app;
import android.app.*; import android.content.*; import android.graphics.*; import android.view.*; import android.widget.*;
import androidx.test.platform.app.InstrumentationRegistry; import org.json.*; import org.junit.Test; import java.io.*; import java.util.*;
public class ShotTest {
    final Instrumentation in = InstrumentationRegistry.getInstrumentation(); final Context c = in.getTargetContext();
    void save(Bitmap b, String n) throws Exception { try (OutputStream o = new FileOutputStream(new File(c.getExternalFilesDir(null), n + ".png"))) { b.compress(Bitmap.CompressFormat.PNG, 100, o); } }
    void times(long shift) throws Exception { JSONArray a = new JSONArray(); String[] n = {"الفجر", "الظهر", "العصر", "المغرب", "العشاء"}; long base = System.currentTimeMillis() - shift; long[] off = {0, 400, 575, 700, 790};
        for (int d = -1; d < 3; d++) for (int i = 0; i < 5; i++) a.put(new JSONObject().put("n", n[i]).put("t", base + d * 86400_000L + off[i] * 60000L));
        AdhanScheduler.prefs(c).edit().putString(AdhanScheduler.KEY, a.toString()).putString("city", "الرياض").putString("dig", "en").putString("tz", "Asia/Riyadh").commit(); }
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
        PrintWriter log = new PrintWriter(new File(c.getExternalFilesDir(null), "geo.txt"));
        try { android.location.Geocoder g = new android.location.Geocoder(c, new Locale("ar")); log.println("present " + android.location.Geocoder.isPresent());
            for (String q : new String[]{"مسجد", "جامع", "mosque"}) { try { List<android.location.Address> l = g.getFromLocationName(q, 20, 24.61, 46.55, 24.65, 46.59); log.println(q + " " + l.size()); for (android.location.Address a : l) log.println("  " + a.getFeatureName() + " | " + a.getLatitude() + "," + a.getLongitude() + " | " + a.getAddressLine(0)); } catch (Exception e) { log.println(q + " " + e); } }
            for (double[] d : new double[][]{{24.6399609, 46.5554822}, {24.6466449, 46.5634639}, {24.6320253, 46.5493038}}) { try { for (android.location.Address a : g.getFromLocation(d[0], d[1], 5)) log.println("rev " + a.getFeatureName() + " | " + a.getThoroughfare() + " | " + a.getSubLocality() + " | " + a.getAddressLine(0)); } catch (Exception e) { log.println("rev " + e); } }
        } catch (Throwable e) { log.println(e); } log.close();
        final android.webkit.WebView[] wv = new android.webkit.WebView[1];
        in.runOnMainSync(() -> { android.webkit.WebView w = new android.webkit.WebView(act); w.getSettings().setJavaScriptEnabled(true); w.getSettings().setDomStorageEnabled(true); wv[0] = w; act.setContentView(w);
            w.loadDataWithBaseURL("https://appassets.androidplatform.net/", "<body style='margin:0'><iframe style='border:0;width:100vw;height:95vh' src='https://maps.google.com/maps?q=" + android.net.Uri.encode("مسجد") + "&sll=24.629,46.571&ll=24.629,46.571&z=15&hl=ar&output=embed'></iframe>", "text/html", "utf-8", null); });
        Thread.sleep(14000); save(in.getUiAutomation().takeScreenshot(), "embed");
        in.runOnMainSync(act::finish);
    }
}
