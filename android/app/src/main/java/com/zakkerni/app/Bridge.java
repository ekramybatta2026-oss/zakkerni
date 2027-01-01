package com.zakkerni.app;

import android.app.AlarmManager;
import android.app.NotificationManager;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.res.Configuration;
import android.os.PowerManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.provider.Settings;
import android.webkit.JavascriptInterface;

/** Methods the web app can call as window.AndroidBridge.* */
public class Bridge {
    private final Context ctx;

    Bridge(Context ctx) { this.ctx = ctx.getApplicationContext(); }

    @JavascriptInterface
    public void vibrate(int ms) {
        Vibrator v = (Vibrator) ctx.getSystemService(Context.VIBRATOR_SERVICE);
        if (v == null) return;
        if (Build.VERSION.SDK_INT >= 26) v.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE));
        else v.vibrate(ms);
    }

    /** json: [{"t": epochMillis, "n": "الظهر", "s": "١١:٣٩ ص", "a": true, "f": "adhan.mp3"}, ...] */
    private static android.media.MediaPlayer tonePlayer;
    private static final android.os.Handler toneH = new android.os.Handler(android.os.Looper.getMainLooper());

    /** System alarm / ringtone / notification sounds: [{u,t,k}] */
    @JavascriptInterface
    public String tones() {
        org.json.JSONArray out = new org.json.JSONArray();
        int[] types = {android.media.RingtoneManager.TYPE_ALARM, android.media.RingtoneManager.TYPE_RINGTONE, android.media.RingtoneManager.TYPE_NOTIFICATION};
        String[] kinds = {"alarm", "ring", "notif"};
        java.util.HashSet<String> seen = new java.util.HashSet<>();
        for (int k = 0; k < types.length; k++) {
            try {
                android.media.RingtoneManager rm = new android.media.RingtoneManager(ctx);
                rm.setType(types[k]);
                android.database.Cursor cu = rm.getCursor();
                while (cu.moveToNext()) {
                    String u = cu.getString(android.media.RingtoneManager.URI_COLUMN_INDEX) + "/" + cu.getString(android.media.RingtoneManager.ID_COLUMN_INDEX);
                    if (!seen.add(u)) continue;
                    out.put(new org.json.JSONObject().put("u", u).put("t", cu.getString(android.media.RingtoneManager.TITLE_COLUMN_INDEX)).put("k", kinds[k]));
                }
            } catch (Exception ignored) { }
        }
        return out.toString();
    }

    @JavascriptInterface
    public void previewTone(String u) {
        toneH.post(() -> {
            stopToneNow();
            try {
                tonePlayer = RingService.player(ctx, u, false);
                if (tonePlayer != null) { tonePlayer.start(); toneH.postDelayed(Bridge::stopToneNow, 7000); }
            } catch (Exception ignored) { }
        });
    }

    @JavascriptInterface
    public void stopTone() { toneH.post(Bridge::stopToneNow); }

    private static void stopToneNow() {
        toneH.removeCallbacksAndMessages(null);
        if (tonePlayer != null) { try { tonePlayer.stop(); } catch (Exception ignored) { } tonePlayer.release(); tonePlayer = null; }
    }

    @JavascriptInterface
    public void setTimerTone(String u, String name) { ClockStore.p(ctx).edit().putString("t_tone", u).putString("t_tone_n", name).apply(); }

    @JavascriptInterface
    public String clockState() { return ClockStore.state(ctx); }

    @JavascriptInterface
    public void setAlarms(String json) { ClockStore.setAlarms(ctx, json); }

    @JavascriptInterface
    public void timerCmd(String cmd, double arg) { ClockStore.timerCmd(ctx, cmd, (long) arg); }

    @JavascriptInterface
    public void swCmd(String cmd) { ClockStore.swCmd(ctx, cmd); }

    @JavascriptInterface
    public void setLocation(double lat, double lng) {
        Weather.setLocation(ctx, lat, lng);
    }

    @JavascriptInterface
    public void scheduleAdhans(String json, boolean pinned, String city) {
        AdhanScheduler.save(ctx, json, pinned, city == null ? "" : city);
        AdhanScheduler.updatePinned(ctx);
        AdhanScheduler.scheduleNext(ctx);
    }

    @JavascriptInterface
    public String adhanLog() {
        StringBuilder b = new StringBuilder();
        try {
            AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
            AlarmManager.AlarmClockInfo n = am != null ? am.getNextAlarmClock() : null;
            b.append("المنبّه القادم في النظام: ").append(n != null ? AdhanLog.hm(n.getTriggerTime()) : "لا يوجد").append('\n');
            b.append("منبّهات دقيقة: ").append(canExact() ? "مسموح" : "غير مسموح").append('\n');
            b.append("ملء الشاشة: ").append(canFullScreen() ? "مسموح" : "غير مسموح").append(" — فوق التطبيقات: ").append(canOverlay() ? "مسموح" : "غير مسموح").append('\n');
            b.append("استثناء البطارية: ").append(isIgnoringBattery() ? "نعم" : "لا").append('\n');
            android.app.NotificationManager nm = (android.app.NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) b.append("الإشعارات: ").append(nm.areNotificationsEnabled() ? "مفعّلة" : "مقفولة").append('\n');
            android.media.AudioManager au = (android.media.AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE);
            if (au != null) b.append("صوت المنبّه: ").append(au.getStreamVolume(android.media.AudioManager.STREAM_ALARM)).append('/').append(au.getStreamMaxVolume(android.media.AudioManager.STREAM_ALARM))
                    .append(" — الرنين: ").append(au.getRingerMode() == 0 ? "صامت" : au.getRingerMode() == 1 ? "اهتزاز" : "عادي").append('\n');
        } catch (Exception ignored) { }
        return b.append("──────────\n").append(AdhanLog.get(ctx)).toString();
    }

    @JavascriptInterface
    public boolean canExact() {
        if (Build.VERSION.SDK_INT < 31) return true;
        AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
        return am != null && am.canScheduleExactAlarms();
    }

    @JavascriptInterface
    public void openExactAlarmSettings() {
        if (Build.VERSION.SDK_INT < 31) return;
        Intent i = new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:" + ctx.getPackageName()));
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try { ctx.startActivity(i); } catch (Exception ignored) { }
    }

    @JavascriptInterface
    public void stopAdhan() {
        ctx.stopService(new Intent(ctx, AdhanService.class));
    }

    @JavascriptInterface
    public boolean isNative() { return true; }

    /** The beads: one count for the app and the widget, see SmartTasbih */
    @JavascriptInterface
    public void setTasbih(String json) { SmartTasbih.store(ctx, json); }

    @JavascriptInterface
    public String getTasbih() { return SmartTasbih.load(ctx).toString(); }

    /** What the adhkar widget shows, see SmartWidgets.zikr */
    @JavascriptInterface
    public void setZikr(String json) { SmartWidgets.saveZikr(ctx, json); }

    /** Adhkar reminders, see ZikrReminder */
    @JavascriptInterface
    public void setReminders(String json) { ZikrReminder.save(ctx, json); }

    @JavascriptInterface
    public void setIqama(String json) { IqamaReminder.save(ctx, json); }

    @JavascriptInterface
    public void testReminder(String k) { if (k != null && k.matches("morning|evening|sleep")) new Thread(() -> { ZikrReminder.show(ctx, k); ZikrReminder.sound(ctx); }).start(); }

    /** Backup file, see BackupFile. k: save | auto | open */
    @JavascriptInterface
    public void backup(String k, String json) {
        MainActivity a = MainActivity.current;
        if (a == null) return;
        a.runOnUiThread(() -> { if ("save".equals(k)) BackupFile.save(a, json); else if ("auto".equals(k)) BackupFile.auto(a, json); else BackupFile.open(a); });
    }

    @JavascriptInterface
    public String trackNames() { return TrackOps.names(ctx); }

    @JavascriptInterface
    public void setTrackName(String id, String n) { try { TrackOps.setName(ctx, Long.parseLong(id), n); } catch (Exception ignored) { } }

    /** {"vol":80,"pre":5,"silent":0,"full":true,"city":"الرياض"} */
    @JavascriptInterface
    public void setAdhanSettings(String json) {
        AdhanScheduler.saveSettings(ctx, json);
        KeepAliveService.sync(ctx);
        AdhanScheduler.updatePinned(ctx);
        AdhanScheduler.scheduleNext(ctx);
    }

    @JavascriptInterface
    public boolean canFullScreen() {
        if (Build.VERSION.SDK_INT < 34) return true;
        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        return nm != null && nm.canUseFullScreenIntent();
    }

    @JavascriptInterface
    public void openFullScreenSettings() {
        if (Build.VERSION.SDK_INT < 34) return;
        open(new Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:" + ctx.getPackageName())));
    }

    /** "Display over other apps": lets the alarm / adhan screen open over the lock screen from the background. */
    @JavascriptInterface
    public boolean canOverlay() { return Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(ctx); }

    @JavascriptInterface
    public void openOverlaySettings() {
        open(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + ctx.getPackageName())));
    }

    @JavascriptInterface
    public boolean hasDnd() {
        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        return nm != null && nm.isNotificationPolicyAccessGranted();
    }

    @JavascriptInterface
    public void openDndSettings() { open(new Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)); }

    @JavascriptInterface
    public boolean isIgnoringBattery() {
        PowerManager pm = (PowerManager) ctx.getSystemService(Context.POWER_SERVICE);
        return pm != null && pm.isIgnoringBatteryOptimizations(ctx.getPackageName());
    }

    @JavascriptInterface
    public void openBatterySettings() { open(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)); }

    @JavascriptInterface
    public boolean isSystemDark() {
        MainActivity a = MainActivity.current;   // the screen's own configuration: the application's can be out of date
        return a != null ? a.sysNight : (ctx.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
    }

    @JavascriptInterface
    public void splashDone() { MainActivity a = MainActivity.current; if (a != null) a.runOnUiThread(a::splashDone); }

    /** How far magnetic north is from true north at a place (degrees, east positive): the compass gives the first, the qibla is counted from the second. */
    @JavascriptInterface
    public float declination(double lat, double lng) { return new android.hardware.GeomagneticField((float) lat, (float) lng, 0, System.currentTimeMillis()).getDeclination(); }

    @JavascriptInterface
    public void setDarkBars(boolean dark) {
        MainActivity a = MainActivity.current;
        if (a != null) a.runOnUiThread(() -> a.applyBars(dark));
    }

    /** Share a PNG rendered by the page (data: URL) through the system share sheet. */
    @JavascriptInterface
    public void preciseLocation() { MainActivity a = MainActivity.current; if (a != null) a.runOnUiThread(a::preciseLocate); }

    /** Straight into the Google Maps app (no browser in between): route to a point, or a search around one. */
    @JavascriptInterface
    public boolean openMaps(String uri, String web) {
        if (uri == null || !(uri.startsWith("google.navigation:") || uri.startsWith("geo:"))) return false;
        Context a = MainActivity.current != null ? MainActivity.current : ctx;
        try { a.startActivity(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(uri)).setPackage("com.google.android.apps.maps").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return true; } catch (Exception ignored) { }
        try { if (web != null && web.startsWith("https://www.google.com/maps/")) { a.startActivity(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(web)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return true; } } catch (Exception ignored) { }
        return false;
    }

    @JavascriptInterface
    public void requestLocation() { MainActivity a = MainActivity.current; if (a != null) a.runOnUiThread(a::nativeLocate); }

    @JavascriptInterface
    public void openLocationSettings() {
        Context a = MainActivity.current != null ? MainActivity.current : ctx;
        try { a.startActivity(new Intent(android.provider.Settings.ACTION_LOCATION_SOURCE_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); } catch (Exception ignored) { }
    }

    @JavascriptInterface
    public void keepScreenOn(boolean on) {
        MainActivity a = MainActivity.current;
        if (a != null) a.runOnUiThread(() -> {
            a.fastScreen(!on);
            if (on) a.getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            else a.getWindow().clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        });
    }

    @JavascriptInterface
    public String getAdhanBg() { return AdhanScheduler.prefs(ctx).getString("adhan_bg", "night"); }

    @JavascriptInterface
    public void setAdhanBg(String v) { AdhanScheduler.prefs(ctx).edit().putString("adhan_bg", v).apply(); }

    @JavascriptInterface
    public boolean isQuranApp() { return AdhanScheduler.quranOnly(ctx); }

    @JavascriptInterface
    public boolean isPlayerApp() { return AdhanScheduler.playerOnly(ctx); }

    @JavascriptInterface
    public void testAdhan(String file) {
        if (file != null && file.matches("adhan[a-z-]*\\.mp3|user:my(Adhan|Fajr)")) AdhanScheduler.test(ctx, file);
    }

    /** One minute of silence now; the answer goes to window.onSilTest */
    @JavascriptInterface
    public void testSilence() {
        new Thread(() -> {
            final String r = AdhanScheduler.testSilence(ctx);
            MainActivity a = MainActivity.current;
            if (a != null) a.runOnUiThread(() -> a.js("window.onSilTest && onSilTest('" + r + "')"));
        }).start();
    }

    /** "adhan 1798830000000" or "silence ...": the last time the phone held the app back; "" = never */
    @JavascriptInterface
    public String missed() {
        long t = AdhanScheduler.prefs(ctx).getLong("miss_at", 0);
        return t == 0 ? "" : AdhanScheduler.prefs(ctx).getString("miss_k", "adhan") + " " + t;
    }

    @JavascriptInterface
    public boolean canNotify() {
        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        return nm == null || nm.areNotificationsEnabled();
    }

    @JavascriptInterface
    public void openNotifySettings() {
        if (Build.VERSION.SDK_INT >= 26) open(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.getPackageName()));
        else open(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + ctx.getPackageName())));
    }

    /** The family of the phone's system, by who made it: the pages of one family are in the same place. "" = nothing special. */
    @JavascriptInterface
    public String vendor() { return vendorOf(Build.MANUFACTURER + " " + Build.BRAND); }

    static String vendorOf(String maker) {
        String m = maker.toLowerCase(java.util.Locale.ROOT);
        String[][] all = {{"samsung", "samsung"}, {"xiaomi", "xiaomi", "redmi", "poco", "blackshark"}, {"oppo", "oppo", "realme", "oneplus"}, {"vivo", "vivo", "iqoo"},
                {"huawei", "huawei", "honor"}, {"tecno", "tecno", "infinix", "itel", "transsion"}, {"asus", "asus"}};
        for (String[] f : all) for (int i = 1; i < f.length; i++) if (m.contains(f[i])) return f[0];
        return "";
    }

    /** Opens a maker's own page: k = auto (start by itself) | battery | popup. These pages have no public names, they move between versions, so each known place is tried and the app's own page comes last. */
    @JavascriptInterface
    public void openVendor(String k) {
        String p = ctx.getPackageName(), v = vendor();
        java.util.List<Intent> t = new java.util.ArrayList<>();
        if ("auto".equals(k)) switch (v) {
            case "xiaomi": page(t, "com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity"); break;
            case "oppo":
                page(t, "com.oneplus.security", "com.oneplus.security.chainlaunch.view.ChainLaunchAppListActivity");
                page(t, "com.coloros.safecenter", "com.coloros.safecenter.startupapp.StartupAppListActivity");
                page(t, "com.coloros.safecenter", "com.coloros.safecenter.permission.startup.StartupAppListActivity");
                page(t, "com.oplus.safecenter", "com.oplus.safecenter.startupapp.StartupAppListActivity");
                page(t, "com.oppo.safe", "com.oppo.safe.permission.startup.StartupAppListActivity"); break;
            case "vivo":
                page(t, "com.vivo.permissionmanager", "com.vivo.permissionmanager.activity.BgStartUpManagerActivity");
                page(t, "com.iqoo.secure", "com.iqoo.secure.ui.phoneoptimize.BgStartUpManager");
                page(t, "com.iqoo.secure", "com.iqoo.secure.ui.phoneoptimize.AddWhiteListActivity"); break;
            case "huawei":
                for (String h : new String[]{"com.huawei.systemmanager", "com.hihonor.systemmanager"}) {
                    page(t, h, "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity");
                    page(t, h, "com.huawei.systemmanager.appcontrol.activity.StartupAppControlActivity");
                    page(t, h, "com.huawei.systemmanager.optimize.process.ProtectActivity");
                } break;
            case "tecno":
                page(t, "com.transsion.phonemaster", "com.cyin.himgr.autostart.AutoStartActivity");
                page(t, "com.transsion.phonemanager", "com.itel.autobootmanager.activity.AutoBootMgrActivity"); break;
            case "asus":
                page(t, "com.asus.mobilemanager", "com.asus.mobilemanager.autostart.AutoStartActivity");
                page(t, "com.asus.mobilemanager", "com.asus.mobilemanager.powersaver.PowerSaverSettings"); break;
        }
        else if ("popup".equals(k)) {
            if (v.equals("xiaomi")) t.add(new Intent("miui.intent.action.APP_PERM_EDITOR").setPackage("com.miui.securitycenter").putExtra("extra_pkgname", p));
            if (v.equals("vivo")) {
                page(t, "com.vivo.permissionmanager", "com.vivo.permissionmanager.activity.SoftPermissionDetailActivity");
                t.add(new Intent("permission.intent.action.softPermissionDetail").putExtra("packagename", p));
            }
        } else {
            if (v.equals("xiaomi")) page(t, "com.miui.powerkeeper", "com.miui.powerkeeper.ui.HiddenAppsConfigActivity");
            if (v.equals("samsung")) {
                page(t, "com.samsung.android.lool", "com.samsung.android.sm.battery.ui.BatteryActivity");
                page(t, "com.samsung.android.lool", "com.samsung.android.sm.ui.battery.BatteryActivity");
            }
            t.add(new Intent("android.settings.VIEW_ADVANCED_POWER_USAGE_DETAIL", Uri.parse("package:" + p)));
        }
        t.add(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + p)));
        for (Intent i : t) {
            try { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return; } catch (Exception ignored) { }
        }
    }

    private void page(java.util.List<Intent> t, String pkg, String cls) {
        t.add(new Intent().setClassName(pkg, cls).putExtra("packagename", ctx.getPackageName()).putExtra("package_name", ctx.getPackageName()).putExtra("package_label", ctx.getString(R.string.app_name)));
    }

    @JavascriptInterface
    public String getAdhanBgData() {
        try {
            java.io.File f = new java.io.File(ctx.getFilesDir(), "adhan_bg.jpg");
            byte[] b = java.nio.file.Files.readAllBytes(f.toPath());
            return "data:image/jpeg;base64," + android.util.Base64.encodeToString(b, android.util.Base64.NO_WRAP);
        } catch (Exception e) { return ""; }
    }

    @JavascriptInterface
    public String getAdhanBgAdjust() {
        android.content.SharedPreferences p = AdhanScheduler.prefs(ctx);
        return "{\"z\":" + p.getFloat("adhan_bg_z", 1f) + ",\"x\":" + p.getFloat("adhan_bg_x", .5f) + ",\"y\":" + p.getFloat("adhan_bg_y", .5f) + "}";
    }

    @JavascriptInterface
    public void setAdhanBgAdjust(double z, double x, double y) {
        AdhanScheduler.prefs(ctx).edit().putFloat("adhan_bg_z", (float) z).putFloat("adhan_bg_x", (float) x).putFloat("adhan_bg_y", (float) y).apply();
    }

    @JavascriptInterface
    public void previewToneVol(String u, int pct) {
        toneH.post(() -> {
            stopToneNow();
            try {
                String uri = (u == null || u.isEmpty() || u.equals("default")) ? android.provider.Settings.System.DEFAULT_NOTIFICATION_URI.toString() : u;
                tonePlayer = RingService.player(ctx, uri, false);
                if (tonePlayer != null) { float v = Math.max(0.05f, Math.min(1f, pct / 100f)); tonePlayer.setVolume(v, v); tonePlayer.start(); toneH.postDelayed(Bridge::stopToneNow, 6000); }
            } catch (Exception ignored) { }
        });
    }

    @JavascriptInterface
    public boolean hasTone(String k) { return k != null && AdhanScheduler.userTone(ctx, k).length() > 0; }

    @JavascriptInterface
    public void pickTone(String key) { MainActivity a = MainActivity.current; if (a != null) a.runOnUiThread(() -> a.pickTone(key)); }

    @JavascriptInterface
    public void pickAdhanBg() { MainActivity a = MainActivity.current; if (a != null) a.runOnUiThread(a::pickAdhanBg); }

    @JavascriptInterface
    public void previewAdhanScreen() {
        Context a = MainActivity.current != null ? MainActivity.current : ctx;
        a.startActivity(new Intent(a, AdhanActivity.class).putExtra("preview", true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    }

    /** Exact pixels of the app as it is on screen (for sharing a mushaf page as the reader sees it). */
    private android.graphics.Bitmap grab() {
        MainActivity a = MainActivity.current;
        if (a == null) { AdhanLog.add(ctx, "مشاركة: التطبيق غير ظاهر"); return null; }
        final android.graphics.Bitmap[] out = { null };
        final java.util.concurrent.CountDownLatch done = new java.util.concurrent.CountDownLatch(1);
        a.runOnUiThread(() -> {
            android.view.View v = a.webView();
            int w = v.getWidth(), h = v.getHeight();
            try {
                android.graphics.Bitmap b = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888);
                if (Build.VERSION.SDK_INT >= 26) {
                    int[] loc = new int[2]; v.getLocationInWindow(loc);
                    android.view.PixelCopy.request(a.getWindow(), new android.graphics.Rect(loc[0], loc[1], loc[0] + w, loc[1] + h), b, r -> {
                        if (r == android.view.PixelCopy.SUCCESS) out[0] = b;
                        else { AdhanLog.add(ctx, "مشاركة: PixelCopy=" + r); try { v.draw(new android.graphics.Canvas(b)); out[0] = b; } catch (Exception ignored) { } }
                        done.countDown();
                    }, new android.os.Handler(android.os.Looper.getMainLooper()));
                } else { v.draw(new android.graphics.Canvas(b)); out[0] = b; done.countDown(); }
            } catch (Exception e) { AdhanLog.add(ctx, "مشاركة: " + e.getClass().getSimpleName()); done.countDown(); }
        });
        try { done.await(4, java.util.concurrent.TimeUnit.SECONDS); } catch (InterruptedException ignored) { }
        return out[0];
    }

    private final java.util.List<android.graphics.Bitmap> snaps = new java.util.ArrayList<>();

    @JavascriptInterface
    public void snapBegin() { snaps.clear(); }

    @JavascriptInterface
    public boolean snapAdd() { android.graphics.Bitmap b = grab(); if (b == null) return false; snaps.add(b); return true; }

    /** Share the captured pages as one lossless PNG (two pages side by side, first on the right). */
    @JavascriptInterface
    public boolean snapShare() {
        if (snaps.isEmpty()) return false;
        try {
            android.graphics.Bitmap out;
            if (snaps.size() == 1) out = snaps.get(0);
            else {
                android.graphics.Bitmap r = snaps.get(0), l = snaps.get(1);
                int g = 18, W = r.getWidth() + l.getWidth() + g, H = Math.max(r.getHeight(), l.getHeight());
                out = android.graphics.Bitmap.createBitmap(W, H, android.graphics.Bitmap.Config.ARGB_8888);
                android.graphics.Canvas c = new android.graphics.Canvas(out);
                c.drawColor(android.graphics.Color.parseColor("#E9DFCC"));
                c.drawBitmap(l, 0, 0, null); c.drawBitmap(r, l.getWidth() + g, 0, null);
            }
            java.io.File dir = new java.io.File(ctx.getCacheDir(), "share"); dir.mkdirs();
            java.io.File[] old = dir.listFiles(); if (old != null) for (java.io.File o : old) o.delete();
            java.io.File f = new java.io.File(dir, "zakkerni-" + System.currentTimeMillis() + ".png");
            try (java.io.FileOutputStream os = new java.io.FileOutputStream(f)) { out.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, os); }
            snaps.clear();
            Uri u = androidx.core.content.FileProvider.getUriForFile(ctx, ctx.getPackageName() + ".files", f);
            Intent s = new Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, u).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            s.setClipData(android.content.ClipData.newRawUri("", u));
            Context a = MainActivity.current != null ? MainActivity.current : ctx;
            a.startActivity(Intent.createChooser(s, "مشاركة").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            return true;
        } catch (Exception e) { AdhanLog.add(ctx, "مشاركة: " + e.getClass().getSimpleName()); return false; }
    }

    @JavascriptInterface
    public String captureScreen() {
        android.graphics.Bitmap b = grab();
        if (b == null) return "";
        java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
        b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, bos);
        return "data:image/png;base64," + android.util.Base64.encodeToString(bos.toByteArray(), android.util.Base64.NO_WRAP);
    }

    private final java.util.ArrayList<Uri> multi = new java.util.ArrayList<>();

    @JavascriptInterface
    public void shareReset() {
        multi.clear();
        java.io.File[] was = new java.io.File(ctx.getCacheDir(), "share/orig").listFiles(); if (was != null) for (java.io.File o : was) o.delete();
        java.io.File dir = new java.io.File(ctx.getCacheDir(), "share"); dir.mkdirs();
        java.io.File[] old = dir.listFiles(); if (old != null) for (java.io.File o : old) o.delete();
    }

    @JavascriptInterface
    public boolean shareAddImage(String dataUrl) {
        try {
            byte[] bytes = android.util.Base64.decode(dataUrl.substring(dataUrl.indexOf(',') + 1), android.util.Base64.DEFAULT);
            java.io.File dir = new java.io.File(ctx.getCacheDir(), "share"); dir.mkdirs();
            java.io.File f = new java.io.File(dir, "zakkerni-" + (multi.size() + 1) + "-" + System.currentTimeMillis() + ".png");
            try (java.io.FileOutputStream os = new java.io.FileOutputStream(f)) { os.write(bytes); }
            multi.add(androidx.core.content.FileProvider.getUriForFile(ctx, ctx.getPackageName() + ".files", f));
            return true;
        } catch (Exception e) { return false; }
    }

    /** A full-size picture. Ended with shareFilesTo. */
    @JavascriptInterface
    public boolean shareAddFile(String dataUrl, String name) {
        try {
            byte[] bytes = android.util.Base64.decode(dataUrl.substring(dataUrl.indexOf(',') + 1), android.util.Base64.DEFAULT);
            java.io.File dir = new java.io.File(ctx.getCacheDir(), "share/orig"); dir.mkdirs();
            java.io.File f = new java.io.File(dir, name.replaceAll("[^A-Za-z0-9._-]", "_"));
            try (java.io.FileOutputStream os = new java.io.FileOutputStream(f)) { os.write(bytes); }
            multi.add(androidx.core.content.FileProvider.getUriForFile(ctx, ctx.getPackageName() + ".files", f));
            return true;
        } catch (Exception e) { return false; }
    }

    private static final String[] TELEGRAM = {"org.telegram.messenger", "org.telegram.messenger.web", "org.telegram.messenger.beta", "org.telegram.plus", "org.thunderdog.challegram"};

    private boolean has(String p) { try { ctx.getPackageManager().getPackageInfo(p, 0); return true; } catch (Exception e) { return false; } }
    private String telegram() { for (String p : TELEGRAM) if (has(p)) return p; return ""; }

    /** Which chat apps are here, for the sheet that follows «full size»: wa, wb (business), tg. */
    @JavascriptInterface
    public String shareApps() { return (has("com.whatsapp") ? "wa " : "") + (has("com.whatsapp.w4b") ? "wb " : "") + (telegram().isEmpty() ? "" : "tg"); }

    /** Sends the added files to one app, each the way it understands them.
     *  wa, wb: pictures. waf, wbf: the same pictures offered as documents. tg: pictures, so they arrive as an album. tgf: files (never shrunk). "": the system's list, as pictures.
     *  No caption for WhatsApp: beside a mixed type it keeps the words and drops the pictures. */
    @JavascriptInterface
    public boolean shareFilesTo(String to, String text) {
        if (multi.isEmpty()) return false;
        boolean tg = to.equals("tgf"), doc = to.endsWith("f"); String pkg = to.startsWith("tg") ? telegram() : to.startsWith("wa") ? "com.whatsapp" : to.startsWith("wb") ? "com.whatsapp.w4b" : "";
        if (pkg.isEmpty()) return flush("", "image/jpeg");
        java.util.ArrayList<android.net.Uri> l = new java.util.ArrayList<>();
        for (android.net.Uri u : multi) l.add(tg ? u.buildUpon().appendQueryParameter("raw", "1").build() : u);
        try {
            Intent s = new Intent(Intent.ACTION_SEND_MULTIPLE).setPackage(pkg).setType(tg ? "*/*" : doc ? "application/octet-stream" : "image/jpeg")
                    .putParcelableArrayListExtra(Intent.EXTRA_STREAM, l).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
            if (tg && text != null && !text.isEmpty()) s.putExtra(Intent.EXTRA_TEXT, text);
            android.content.ClipData cd = android.content.ClipData.newRawUri("", l.get(0));
            for (int i = 1; i < l.size(); i++) cd.addItem(new android.content.ClipData.Item(l.get(i)));
            s.setClipData(cd);
            (MainActivity.current != null ? MainActivity.current : ctx).startActivity(s);
            return true;
        } catch (Exception e) { AdhanLog.add(ctx, "مشاركة: " + e.getClass().getSimpleName()); return flush("", "image/jpeg"); }
    }

    /** Share all added pictures at once (each page separate), with a caption listing the pages. */
    @JavascriptInterface
    public boolean shareFlush(String text) { return flush(text, "image/png"); }

    private boolean flush(String text, String type) {
        if (multi.isEmpty()) return false;
        try {
            Intent s = new Intent(Intent.ACTION_SEND_MULTIPLE).setType(type)
                    .putParcelableArrayListExtra(Intent.EXTRA_STREAM, new java.util.ArrayList<>(multi))
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            if (text != null && !text.isEmpty()) s.putExtra(Intent.EXTRA_TEXT, text);
            android.content.ClipData cd = android.content.ClipData.newRawUri("", multi.get(0));
            for (int i = 1; i < multi.size(); i++) cd.addItem(new android.content.ClipData.Item(multi.get(i)));
            s.setClipData(cd);
            Context a = MainActivity.current != null ? MainActivity.current : ctx;
            Intent ch = Intent.createChooser(s, "مشاركة").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            a.startActivity(ch);
            return true;
        } catch (Exception e) { AdhanLog.add(ctx, "مشاركة: " + e.getClass().getSimpleName()); return false; }
    }

    /** Share a file made by the page (data: URL), such as a PDF of mushaf pages. */
    @JavascriptInterface
    public boolean shareFile(String dataUrl, String name, String mime, String text) {
        try {
            byte[] bytes = android.util.Base64.decode(dataUrl.substring(dataUrl.indexOf(',') + 1), android.util.Base64.DEFAULT);
            java.io.File dir = new java.io.File(ctx.getCacheDir(), "share"); dir.mkdirs();
            java.io.File[] old = dir.listFiles(); if (old != null) for (java.io.File o : old) o.delete();
            java.io.File f = new java.io.File(dir, name.replaceAll("[^A-Za-z0-9._-]", "_"));
            try (java.io.FileOutputStream os = new java.io.FileOutputStream(f)) { os.write(bytes); }
            Uri u = androidx.core.content.FileProvider.getUriForFile(ctx, ctx.getPackageName() + ".files", f);
            Intent s = new Intent(Intent.ACTION_SEND).setType(mime).putExtra(Intent.EXTRA_STREAM, u).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            if (text != null && !text.isEmpty()) s.putExtra(Intent.EXTRA_TEXT, text);
            s.setClipData(android.content.ClipData.newRawUri("", u));
            Context a = MainActivity.current != null ? MainActivity.current : ctx;
            a.startActivity(Intent.createChooser(s, "مشاركة").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            return true;
        } catch (Exception e) { AdhanLog.add(ctx, "مشاركة: " + e.getClass().getSimpleName()); return false; }
    }

    @JavascriptInterface
    public boolean shareImage(String dataUrl, String text) {
        try {
            String b64 = dataUrl.substring(dataUrl.indexOf(',') + 1);
            byte[] bytes = android.util.Base64.decode(b64, android.util.Base64.DEFAULT);
            java.io.File dir = new java.io.File(ctx.getCacheDir(), "share");
            dir.mkdirs();
            java.io.File[] old = dir.listFiles();
            if (old != null) for (java.io.File o : old) o.delete();
            boolean jpg = dataUrl.startsWith("data:image/jpeg");
            java.io.File f = new java.io.File(dir, "zakkerni-" + System.currentTimeMillis() + (jpg ? ".jpg" : ".png"));
            try (java.io.FileOutputStream os = new java.io.FileOutputStream(f)) { os.write(bytes); }
            Uri u = androidx.core.content.FileProvider.getUriForFile(ctx, ctx.getPackageName() + ".files", f);
            Intent s = new Intent(Intent.ACTION_SEND).setType(jpg ? "image/jpeg" : "image/png").putExtra(Intent.EXTRA_STREAM, u)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            if (text != null && !text.isEmpty()) s.putExtra(Intent.EXTRA_TEXT, text);
            s.setClipData(android.content.ClipData.newRawUri("", u));
            Intent ch = Intent.createChooser(s, "مشاركة").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            Context a = MainActivity.current != null ? MainActivity.current : ctx;
            a.startActivity(ch);
            return true;
        } catch (Exception e) { return false; }
    }

    /** The movement into and out of the mushaf, see MainActivity.zoomStart. x: the side it comes from, 1 left, -1 right; y is not used. */
    @JavascriptInterface
    public void zoomStart(boolean in, float x, float y) { MainActivity a = MainActivity.current; if (a != null) a.runOnUiThread(() -> a.zoomStart(in, x, y)); }
    @JavascriptInterface
    public void zoomGo() { MainActivity a = MainActivity.current; if (a != null) a.runOnUiThread(a::zoomGo); }
    @JavascriptInterface
    public void zoomClear() { MainActivity a = MainActivity.current; if (a != null) a.runOnUiThread(a::zoomClear); }

    @JavascriptInterface
    public void setImmersive(boolean on, String color) {
        MainActivity a = MainActivity.current;
        if (a != null) a.runOnUiThread(() -> a.setImmersive(on, color));
    }

    /** Ask the launcher to add a widget: 0 small, 1 wide, 2 large, 3 list. */
    @JavascriptInterface
    public boolean pinWidget(int type) {
        if (Build.VERSION.SDK_INT < 26) return false;
        AppWidgetManager m = AppWidgetManager.getInstance(ctx);
        if (!m.isRequestPinAppWidgetSupported()) return false;
        try { return m.requestPinAppWidget(new ComponentName(ctx, WidgetRenderer.PROVIDERS[Math.max(0, Math.min(WidgetRenderer.PROVIDERS.length - 1, type))]), null, null); }
        catch (Exception e) { return false; }
    }

    @JavascriptInterface
    public void startCompass() { MainActivity a = MainActivity.current; if (a != null) a.runOnUiThread(a::startCompass); }

    /** Where the phone is, so the Earth's field there can be compared with the measured one. */
    @JavascriptInterface
    public void compassHere(double lat, double lng) { MainActivity a = MainActivity.current; if (a != null) a.runOnUiThread(() -> a.expectField(lat, lng)); }
    /** The phone points at the sun, whose true direction is `deg`; a negative number goes back to the magnetic sensor. */
    @JavascriptInterface
    public void compassLock(double deg) { MainActivity a = MainActivity.current; if (a != null) a.runOnUiThread(() -> a.compassLock(deg)); }

    @JavascriptInterface
    public void stopCompass() { MainActivity a = MainActivity.current; if (a != null) a.runOnUiThread(a::stopCompass); }

    /** media card for the azkar recording that plays in the page: state = play|pause|stop */
    @JavascriptInterface
    public void zikrMedia(String state, String title) {
        if ("stop".equals(state)) ZikrMedia.clear(ctx); else ZikrMedia.update(ctx, "play".equals(state), title == null ? "ذكر" : title);
    }

    /* ---------- audio player ---------- */
    @JavascriptInterface
    public boolean hasAudioPermission() {
        String p = Build.VERSION.SDK_INT >= 33 ? android.Manifest.permission.READ_MEDIA_AUDIO : android.Manifest.permission.READ_EXTERNAL_STORAGE;
        return ctx.checkSelfPermission(p) == android.content.pm.PackageManager.PERMISSION_GRANTED;
    }

    @JavascriptInterface
    public void requestAudioPermission() { MainActivity a = MainActivity.current; if (a != null) a.runOnUiThread(a::requestAudio); }

    /** All audio files on the phone: [{i:id,t:title,a:artist,al:album,d:durationMs,f:folder}] */
    @JavascriptInterface
    public String getLibrary() {
        org.json.JSONArray out = new org.json.JSONArray();
        String[] proj = Build.VERSION.SDK_INT >= 29
                ? new String[]{"_id", "title", "artist", "album", "duration", "relative_path"}
                : new String[]{"_id", "title", "artist", "album", "duration", "_data"};
        try (android.database.Cursor c = ctx.getContentResolver().query(android.provider.MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, proj,
                "duration IS NULL OR duration <= 0 OR duration >= 3000", null, "title COLLATE NOCASE")) {   // a file that has just arrived has no length yet
            while (c != null && c.moveToNext()) {
                org.json.JSONObject o = new org.json.JSONObject();
                o.put("i", c.getLong(0)); o.put("t", TrackOps.name(ctx, c.getLong(0), c.getString(1))); o.put("a", c.getString(2)); o.put("al", c.getString(3)); o.put("d", c.getLong(4));
                String f = c.getString(5);
                if (f != null && Build.VERSION.SDK_INT < 29) { int s = f.lastIndexOf('/'); f = s > 0 ? f.substring(0, s) : f; int t = f.lastIndexOf('/'); f = t >= 0 ? f.substring(t + 1) : f; }
                else if (f != null) { f = f.replaceAll("/+$", ""); int t = f.lastIndexOf('/'); f = t >= 0 ? f.substring(t + 1) : f; }
                o.put("f", f == null ? "" : f);
                out.put(o);
            }
        } catch (Exception ignored) { }
        return out.toString();
    }

    /** Files copied or downloaded a moment ago may not be in the phone's own list yet: ask it to look, then tell the page. */
    @JavascriptInterface
    public void scanLibrary() {
        final Context c = ctx.getApplicationContext();
        new Thread(() -> {
            java.util.List<String> dirs = new java.util.ArrayList<>();
            java.io.File root = android.os.Environment.getExternalStorageDirectory();
            for (String d : new String[]{"Download", "Downloads", "Music", "Documents", "Recordings", "Audiobooks", "Podcasts", "Ringtones", "Bluetooth", "Sounds", "Record", "Telegram", "Movies", "DCIM", "Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Audio", "Android/media/org.telegram.messenger/Telegram"}) {
                java.io.File x = new java.io.File(root, d); if (x.isDirectory()) dirs.add(x.getAbsolutePath());
            }
            final java.util.concurrent.atomic.AtomicInteger left = new java.util.concurrent.atomic.AtomicInteger(dirs.size());
            final Runnable tell = () -> { MainActivity a = MainActivity.current; if (a != null) a.runOnUiThread(() -> a.js("window.onLibrary && window.onLibrary()")); };
            if (dirs.isEmpty()) { tell.run(); return; }
            try { android.media.MediaScannerConnection.scanFile(c, dirs.toArray(new String[0]), null, (p, u) -> { if (left.decrementAndGet() == 0) tell.run(); }); } catch (Exception ignored) { }
            new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(tell, 5000);   // some phones never answer for a folder
        }).start();
    }

    /** The player's widgets: in the colours of the phone's wallpaper, or in the app's own. */
    @JavascriptInterface
    public boolean getWidgetPhone() { return PhoneColour.on(ctx); }
    @JavascriptInterface
    public void setWidgetPhone(boolean on) { PhoneColour.set(ctx, on); }

    /** One transparency for every widget, those on the screen and those added later. */
    @JavascriptInterface
    public void setWidgetOpacity(int o) { WidgetRenderer.setOpacity(ctx, Math.max(0, Math.min(100, o))); }
    @JavascriptInterface
    public int getWidgetOpacity() { return ctx.getSharedPreferences(WidgetRenderer.WPREFS, Context.MODE_PRIVATE).getInt("opacity", 100); }

    @JavascriptInterface
    public void playerQueue(String idsCsv, int start) {
        String[] parts = idsCsv.split(",");
        long[] ids = new long[parts.length];
        try { for (int k = 0; k < parts.length; k++) ids[k] = Long.parseLong(parts[k].trim()); } catch (Exception e) { return; }
        send(new Intent(ctx, PlayerService.class).setAction(PlayerService.A_QUEUE).putExtra("ids", ids).putExtra("start", start));
    }

    /** long-press menu of a file; k: rename | delete | restore | share | next. Answers through window.onTrackOp(k, id, status) */
    @JavascriptInterface
    public void trackOp(String k, String id, String arg) {
        MainActivity a = MainActivity.current;
        final long i;
        try { i = Long.parseLong(id); } catch (Exception e) { return; }
        if (a == null) return;
        a.runOnUiThread(() -> {
            if ("share".equals(k)) TrackOps.share(a, i);
            else if ("next".equals(k)) { if (PlayerService.inst != null) PlayerService.inst.playNext(i); }
            else TrackOps.start(a, k, i, arg);
        });
    }

    /* the picture of an audio file: the user's own if one was chosen, otherwise the one inside the file */
    @JavascriptInterface
    public void pickCover(String id) { MainActivity a = MainActivity.current; try { final long i = Long.parseLong(id); if (a != null) a.runOnUiThread(() -> a.pickCover(i)); } catch (Exception ignored) { } }

    @JavascriptInterface
    public void dropCover(String id) { try { long i = Long.parseLong(id); TrackOps.cover(ctx, i).delete(); MainActivity a = MainActivity.current; if (a != null) a.runOnUiThread(() -> a.coverChanged(i)); } catch (Exception ignored) { } }

    /** {"own":true when chosen by the user, "img":base64 jpeg or ""} */
    @JavascriptInterface
    public String trackCover(String id) {
        try {
            long i = Long.parseLong(id);
            android.graphics.Bitmap b = PlayerService.loadArt(ctx, i, 0, 400);
            String s = "";
            if (b != null) {
                float k = Math.min(1f, 400f / Math.max(b.getWidth(), b.getHeight()));
                if (k < 1f) b = android.graphics.Bitmap.createScaledBitmap(b, Math.round(b.getWidth() * k), Math.round(b.getHeight() * k), true);
                java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream(); b.compress(android.graphics.Bitmap.CompressFormat.JPEG, 84, o);
                s = android.util.Base64.encodeToString(o.toByteArray(), android.util.Base64.NO_WRAP);
            }
            return new org.json.JSONObject().put("own", TrackOps.cover(ctx, i).exists()).put("img", s).toString();
        } catch (Exception e) { return "{}"; }
    }

    @JavascriptInterface
    public String trackInfo(String id) { try { return TrackOps.info(ctx, Long.parseLong(id)); } catch (Exception e) { return "{}"; } }

    /** cmd: toggle|play|pause|next|prev|stop|seek|shuffle|repeat|speed|sleep|eq|jump */
    @JavascriptInterface
    public void playerCmd(String cmd, String arg) {
        Intent i = new Intent(ctx, PlayerService.class);
        switch (cmd) {
            case "toggle": i.setAction(PlayerService.A_TOGGLE); break;
            case "play": i.setAction(PlayerService.A_PLAY); break;
            case "pause": i.setAction(PlayerService.A_PAUSE); break;
            case "next": i.setAction(PlayerService.A_NEXT); break;
            case "prev": i.setAction(PlayerService.A_PREV); break;
            case "stop": i.setAction(PlayerService.A_STOP); break;
            case "seek": i.setAction(PlayerService.A_SEEK).putExtra("ms", (long) num(arg)); break;
            case "jump": i.setAction(PlayerService.A_JUMP).putExtra("pos", (int) num(arg)); break;
            case "shuffle": i.setAction(PlayerService.A_SHUFFLE).putExtra("on", "1".equals(arg)); break;
            case "repeat": i.setAction(PlayerService.A_REPEAT).putExtra("mode", (int) num(arg)); break;
            case "speed": i.setAction(PlayerService.A_SPEED).putExtra("v", (float) num(arg)); break;
            case "sleep": i.setAction(PlayerService.A_SLEEP).putExtra("min", "end".equals(arg) ? 0 : (int) num(arg)).putExtra("end", "end".equals(arg)); break;
            case "eq": i.setAction(PlayerService.A_EQ).putExtra("preset", (int) num(arg)); break;
            default: return;
        }
        if (PlayerService.inst == null && ("stop".equals(cmd) || "pause".equals(cmd))) return;
        send(i);
    }

    @JavascriptInterface
    public String playerState() { PlayerService p = PlayerService.inst; return p != null ? p.stateJson() : "{}"; }

    @JavascriptInterface
    public String eqPresets() { return PlayerService.eqPresets(ctx); }

    private double num(String s) { try { return Double.parseDouble(s); } catch (Exception e) { return 0; } }

    private void send(Intent i) {
        String a = i.getAction();   // playback commands start it as a foreground service at once, so the media card is posted immediately
        if (Build.VERSION.SDK_INT >= 26 && a != null && (a.equals(PlayerService.A_QUEUE) || a.equals(PlayerService.A_PLAY) || a.equals(PlayerService.A_TOGGLE) || a.equals(PlayerService.A_JUMP))) {
            try { ctx.startForegroundService(i.putExtra("fg", true)); return; } catch (Exception ignored) { }
        }
        try { ctx.startService(i); } catch (Exception e) { try { if (Build.VERSION.SDK_INT >= 26) ctx.startForegroundService(i.putExtra("fg", true)); } catch (Exception ignored) { } } }

    private void open(Intent i) {
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try { ctx.startActivity(i); } catch (Exception e) {
            try { ctx.startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + ctx.getPackageName())).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); } catch (Exception ignored) { }
        }
    }
}
