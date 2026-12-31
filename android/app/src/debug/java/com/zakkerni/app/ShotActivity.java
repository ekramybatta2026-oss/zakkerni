package com.zakkerni.app;
import android.app.Activity; import android.graphics.*; import android.os.*; import android.view.*; import android.widget.*;
import org.json.*; import java.util.*;
/** Test only: draws every widget at several sizes into one picture. */
public class ShotActivity extends Activity {
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b); if (!getIntent().hasExtra("ban")) { android.util.DisplayMetrics dm = getApplicationContext().getResources().getDisplayMetrics(); dm.density = 1.5f; dm.densityDpi = 240; dm.scaledDensity = 1.5f; }
        if (getIntent().hasExtra("call")) {
            long id = -1;
            try (android.database.Cursor c = getContentResolver().query(android.provider.MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, new String[]{"_id"}, null, null, null)) { while (c != null && c.moveToNext()) id = c.getLong(0); }
            android.util.Log.i("SHOT", "file " + id);
            startService(new android.content.Intent(this, PlayerService.class).setAction(PlayerService.A_QUEUE).putExtra("ids", new long[]{id}).putExtra("start", 0));
            final long fid = id;
            new Thread(() -> {
                java.io.File cf = new java.io.File(getExternalFilesDir(null), "cov.jpg");
                android.util.Log.i("SHOT", "cover before " + (PlayerService.loadArt(this, fid, 0, 400) != null) + " saved " + TrackOps.saveCover(this, fid, android.net.Uri.fromFile(cf)));
                android.graphics.Bitmap bb = PlayerService.loadArt(this, fid, 0, 400); android.util.Log.i("SHOT", "cover after " + (bb == null ? "null" : bb.getWidth() + "x" + bb.getHeight() + " centre " + Integer.toHexString(bb.getPixel(bb.getWidth() / 2, bb.getHeight() / 2))));
                new android.os.Handler(getMainLooper()).post(() -> { PlayerService q = PlayerService.inst; if (q != null) { q.renamed(fid); android.util.Log.i("SHOT", "player picture " + (q.art != null)); } });
                AdhanScheduler.prefs(this).edit().putString("rem_tone", android.net.Uri.fromFile(cf).toString().replace("cov.jpg", "tone.mp3")).commit();
                long z = System.currentTimeMillis(); ZikrReminder.show(this, "morning"); ZikrReminder.sound(this); android.util.Log.i("SHOT", "own tone played for ms " + (System.currentTimeMillis() - z));
                for (android.app.NotificationChannel ch : ((android.app.NotificationManager) getSystemService(NOTIFICATION_SERVICE)).getNotificationChannels()) if (ch.getId().startsWith("azkar")) android.util.Log.i("SHOT", "channel " + ch.getId() + " sound " + ch.getSound());
            }).start();
            final android.os.Handler hh = new android.os.Handler(); final android.media.AudioManager am = (android.media.AudioManager) getSystemService(AUDIO_SERVICE);
            hh.post(new Runnable() { public void run() { PlayerService q = PlayerService.inst; android.util.Log.i("SHOT", "mode " + am.getMode() + " playing " + (q != null && q.isPlaying()) + " at " + (q == null ? -1 : q.positionMs())); hh.postDelayed(this, 1000); } });
            return;
        }
        if (getIntent().hasExtra("abg")) {
            String[] q = getIntent().getStringExtra("abg").split(","); boolean en = q.length > 2;
            AdhanScheduler.prefs(this).edit().putString("adhan_bg", q[0]).putString("lang", en ? "en" : "ar").putString("dig", en ? "en" : q[1]).putString(AdhanScheduler.KEY_CITY, en ? "Khamis Mushait, Asir Province" : "الرياض").commit();
            getSharedPreferences(Weather.PREFS, 0).edit().putLong("ts", System.currentTimeMillis()).putFloat("temp", 16).putInt("code", 3).putBoolean("day", true).commit();
            if (q[0].equals("custom")) { android.graphics.Bitmap bm = android.graphics.Bitmap.createBitmap(640, 1280, android.graphics.Bitmap.Config.ARGB_8888); new android.graphics.Canvas(bm).drawColor(0xFF4A90B8); try (java.io.FileOutputStream o = new java.io.FileOutputStream(new java.io.File(getFilesDir(), "adhan_bg.jpg"))) { bm.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, o); } catch (Exception e) { } }
            startActivity(new android.content.Intent(this, AdhanActivity.class).putExtra("preview", true)); finish(); return;
        }
        if (getIntent().hasExtra("shr")) {
            Bridge br = new Bridge(this); br.shareReset(); br.shareAddFile("data:image/png;base64,iVBORw0KGgo=", "Quran-545.jpg"); br.shareAddFile("data:image/png;base64,iVBORw0KGgo=", "Quran-546.jpg");
            for (String q : new String[]{"orig/Quran-545.jpg", "a.png"}) { android.net.Uri u = androidx.core.content.FileProvider.getUriForFile(this, getPackageName() + ".files", new java.io.File(getCacheDir(), "share/" + q)); android.util.Log.i("SHOT", u + " " + getContentResolver().getType(u)); }
            android.util.Log.i("SHOT", "apps " + br.shareApps());
            final String[] to = {"wa", "waf", "tg"}; for (int i = 0; i < 3; i++) { final String t = to[i]; new android.os.Handler().postDelayed(() -> android.util.Log.i("SHOT", t + " sent " + br.shareFilesTo(t, "test")), 1000 + i * 3000); } return;
        }
        if (getIntent().hasExtra("ban")) { AdhanScheduler.prefs(this).edit().putString("lang", getIntent().hasExtra("eng") ? "en" : "ar").commit(); android.util.Log.i("SHOT", "banner " + AdhanBanner.show(this, getIntent().hasExtra("eng") ? "المغرب" : "العشاء", "6:45")); finish(); return; }
        if (getIntent().hasExtra("host")) {   // the way a real home screen does it: a bound widget, updated through the system
            getSharedPreferences(PlayerService.PREFS, 0).edit().putString("title", "سورة البقرة كاملة 2026").putString("artist", "اكرامي فاروق").commit();
            android.appwidget.AppWidgetHost h = new android.appwidget.AppWidgetHost(getApplicationContext(), 77); android.appwidget.AppWidgetManager m = android.appwidget.AppWidgetManager.getInstance(this);
            FrameLayout f = new FrameLayout(this); f.setBackgroundColor(0xFF5B6470); setContentView(f); float d = getResources().getDisplayMetrics().density; h.startListening();
            Class<?>[] cs = {SmartPlayer.class, SmartPrayer.class, PlayerWidget.class}; int y = 40;
            for (Class<?> k : cs) for (int mw : new int[]{250, 300}) {
                int id = h.allocateAppWidgetId(); boolean ok = m.bindAppWidgetIdIfAllowed(id, new android.content.ComponentName(this, k)); android.util.Log.i("SHOT", k.getSimpleName() + " bound " + ok); if (!ok) continue;
                Bundle o = new Bundle(); int hh = k == SmartPrayer.class ? 170 : 78; o.putInt("appWidgetMinWidth", mw); o.putInt("appWidgetMaxWidth", 356); o.putInt("appWidgetMinHeight", hh); o.putInt("appWidgetMaxHeight", hh + 20); m.updateAppWidgetOptions(id, o);
                View v = h.createView(getApplicationContext(), id, m.getAppWidgetInfo(id)); v.setPadding(0, 0, 0, 0);
                FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(Math.round(356 * d), Math.round(hh * d), Gravity.LEFT | Gravity.TOP); lp.topMargin = Math.round(y * d); f.addView(v, lp); y += hh + 8;
            }
            new Handler().postDelayed(() -> { WidgetRenderer.updateAll(this); android.util.Log.i("SHOT", "updateAll done"); }, 1500);
            return;
        }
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
            java.util.Calendar cc = java.util.Calendar.getInstance(); AdhanScheduler.prefs(this).edit().putString("tsb_state", new JSONObject().put("L", new JSONArray(new String[]{getIntent().hasExtra("p2") ? "لا إله إلا الله وحده لا شريك له له الملك وله الحمد وهو على كل شيء قدير" : "سُبْحَانَ اللَّهِ وَبِحَمْدِهِ"})).put("k", 0).put("to", 33).put("n", 21).put("r", 2).put("day", 87).put("v", 0).put("d", cc.get(1) + "-" + (cc.get(2) + 1) + "-" + cc.get(5)).toString()).commit(); getSharedPreferences(PlayerService.PREFS, 0).edit().putString("title", getIntent().hasExtra("p2") ? "سورة البقرة كاملة بصوت القارئ إكرامي فاروق تسجيل 2026" : "سورة البقرة كاملة 2026").putString("artist", "إكرامي فاروق").commit(); AdhanScheduler.prefs(this).edit().putString("zikr_state", "{\"until\":" + (now + 9e6) + ",\"au\":" + (now + 9e6) + ",\"s\":{\"morning\":" + (ago ? "[25,25,100]" : "[9,25,36]") + ",\"evening\":[0,23,0],\"sleep\":[10,10,100],\"after\":[0,14,0]},\"w\":[[1,\"morning\",1]]}").commit();
        } catch (Exception e) { throw new RuntimeException(e); }
        FrameLayout f = new FrameLayout(this); f.setSystemUiVisibility(View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_FULLSCREEN); f.setBackgroundColor(0xFF5B6470); setContentView(f);
        int T0 = WidgetRenderer.T_SPRAY, Z = WidgetRenderer.T_SZIKR, C = WidgetRenderer.T_SCLOCK, P = WidgetRenderer.T_SPLAY, B = WidgetRenderer.T_STASB;
        int[][] w = getIntent().hasExtra("p2") ? new int[][]{{T0,560,200,0,0},{P,560,200,570,0},{T0,400,300,0,210},{P,400,300,410,210},{B,300,300,820,210},{Z,560,200,0,520},{C,560,200,570,520},{T0,700,330,0,730},{B,400,200,710,730},{P,560,110,710,940},{P,356,150,0,1070},{B,356,150,370,1070},{Z,356,150,740,1070}}
            : new int[][]{{T0,280,130,0,0},{P,280,130,290,0},{B,280,130,580,0},{Z,280,130,0,140},{C,280,130,290,140},{T0,270,70,580,140},{P,270,70,580,220},{B,270,80,880,0},{T0,240,110,880,140},{P,172,180,1050,300},{B,172,180,1050,490},{T0,130,130,0,300},{P,130,130,140,300},{B,130,130,280,300},{Z,130,130,420,300},{C,130,130,560,300},{T0,330,180,0,440},{P,330,180,340,440},{B,330,180,680,440},{Z,330,180,0,630},{C,330,180,340,630},{T0,330,240,680,630}};
                float d = 1.5f; android.util.DisplayMetrics dm = getResources().getDisplayMetrics(); dm.density = d; dm.densityDpi = 240; dm.scaledDensity = d;
        for (int[] x : w) {
            WidgetRenderer.Cfg g = new WidgetRenderer.Cfg(); g.style = WidgetRenderer.AUTO; g.wdp = x[1]; g.hdp = x[2]; g.hmin = x[2]; g.fmt = 0;
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(Math.round(x[1] * d), Math.round(x[2] * d), Gravity.LEFT | Gravity.TOP); lp.leftMargin = Math.round((x[3] + 6) * d); lp.topMargin = Math.round((x[4] + 30) * d);
            try { f.addView(WidgetRenderer.build(this, x[0], g).apply(getApplicationContext(), f), lp); }
            catch (Throwable e) { TextView t = new TextView(this); t.setText(String.valueOf(e) + " / " + e.getCause()); t.setTextColor(0xFFFFFF00); f.addView(t, lp); android.util.Log.e("SHOT", "type " + x[0], e); }
        }
        // the whole sheet is drawn to a file, whatever the size of the screen
        final int side = Math.round(1300 * d);
        f.postDelayed(() -> { try {
            for (int k = 0; k < 3; k++) { f.measure(View.MeasureSpec.makeMeasureSpec(side, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(side, View.MeasureSpec.EXACTLY)); f.layout(0, 0, side, side); }
            Bitmap o = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888); f.draw(new Canvas(o));
            try (java.io.FileOutputStream s = new java.io.FileOutputStream(new java.io.File(getExternalFilesDir(null), getIntent().hasExtra("p2") ? "w2.png" : "w1.png"))) { o.compress(Bitmap.CompressFormat.PNG, 100, s); }
            android.util.Log.i("SHOT", "saved " + side);
        } catch (Throwable e) { android.util.Log.e("SHOT", "draw", e); } }, 3000);
    }
}
