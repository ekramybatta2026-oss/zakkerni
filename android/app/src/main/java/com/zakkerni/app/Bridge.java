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

    /** Adhkar reminders, see ZikrReminder */
    @JavascriptInterface
    public void setReminders(String json) { ZikrReminder.save(ctx, json); }

    @JavascriptInterface
    public void setIqama(String json) { IqamaReminder.save(ctx, json); }

    @JavascriptInterface
    public void testReminder(String k) { if (k != null && k.matches("morning|evening|sleep")) ZikrReminder.show(ctx, k); }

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

    /** vivo's own permission page (background pop-ups, lock-screen display); falls back to app details. */
    @JavascriptInterface
    public void openVendorPermissions() {
        String pkg = ctx.getPackageName();
        Intent[] tries = {
                new Intent().setClassName("com.vivo.permissionmanager", "com.vivo.permissionmanager.activity.SoftPermissionDetailActivity").putExtra("packagename", pkg),
                new Intent("permission.intent.action.softPermissionDetail").putExtra("packagename", pkg),
                new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + pkg))};
        for (Intent i : tries) {
            try { i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); ctx.startActivity(i); return; } catch (Exception ignored) { }
        }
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
        return (ctx.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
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

    /** SHA-1 of the certificate this app is signed with: Google asks for it to tie a key to the app. */
    @JavascriptInterface
    public String appSha1() { return sha1(":"); }

    private String sha1(String sep) {
        try {
            android.content.pm.PackageManager pm = ctx.getPackageManager();
            android.content.pm.Signature s = Build.VERSION.SDK_INT >= 28
                    ? pm.getPackageInfo(ctx.getPackageName(), android.content.pm.PackageManager.GET_SIGNING_CERTIFICATES).signingInfo.getApkContentsSigners()[0]
                    : pm.getPackageInfo(ctx.getPackageName(), android.content.pm.PackageManager.GET_SIGNATURES).signatures[0];
            StringBuilder b = new StringBuilder();
            for (byte x : java.security.MessageDigest.getInstance("SHA-1").digest(s.toByteArray())) { if (b.length() > 0) b.append(sep); b.append(String.format(java.util.Locale.ROOT, "%02X", x)); }
            return b.toString();
        } catch (Exception e) { return ""; }
    }

    /** Mosques from Google (Places API, Nearby Search) with the user's own key. circles: [[lat,lng,metres],…], 20 mosques at most in each.
     *  Answers window.onGoogle(run, {l:[[id,name,lat,lng],…]}) or {e:status, m:message}. Nothing is stored: Google does not allow it. */
    @JavascriptInterface
    public void googleMosques(String key, String circles, String run) {
        final String tag = run == null ? "0" : run.replaceAll("[^0-9]", "");
        new Thread(() -> {
            org.json.JSONObject out = new org.json.JSONObject();
            try {
                org.json.JSONArray l = new org.json.JSONArray(), c = new org.json.JSONArray(circles);
                for (int i = 0; i < Math.min(5, c.length()); i++) {
                    org.json.JSONArray p = c.getJSONArray(i);
                    org.json.JSONObject body = new org.json.JSONObject().put("includedTypes", new org.json.JSONArray().put("mosque")).put("maxResultCount", 20).put("rankPreference", "DISTANCE").put("languageCode", L.en() ? "en" : "ar")
                            .put("locationRestriction", new org.json.JSONObject().put("circle", new org.json.JSONObject().put("radius", p.getDouble(2)).put("center", new org.json.JSONObject().put("latitude", p.getDouble(0)).put("longitude", p.getDouble(1)))));
                    java.net.HttpURLConnection h = (java.net.HttpURLConnection) new java.net.URL("https://places.googleapis.com/v1/places:searchNearby").openConnection();
                    h.setConnectTimeout(12000); h.setReadTimeout(12000); h.setRequestMethod("POST"); h.setDoOutput(true);
                    h.setRequestProperty("Content-Type", "application/json");
                    h.setRequestProperty("X-Goog-Api-Key", key.trim());
                    h.setRequestProperty("X-Goog-FieldMask", "places.id,places.displayName,places.location");
                    h.setRequestProperty("X-Android-Package", ctx.getPackageName());
                    h.setRequestProperty("X-Android-Cert", sha1(""));
                    try (java.io.OutputStream o = h.getOutputStream()) { o.write(body.toString().getBytes("UTF-8")); }
                    int code = h.getResponseCode();
                    java.io.InputStream in = code < 400 ? h.getInputStream() : h.getErrorStream();
                    java.io.ByteArrayOutputStream b = new java.io.ByteArrayOutputStream(); byte[] buf = new byte[8192];
                    if (in != null) { for (int n; (n = in.read(buf)) > 0; ) b.write(buf, 0, n); in.close(); }
                    h.disconnect();
                    org.json.JSONObject r = new org.json.JSONObject(b.size() == 0 ? "{}" : b.toString("UTF-8"));
                    if (code >= 400) { org.json.JSONObject e = r.optJSONObject("error"); out.put("e", code).put("m", e == null ? "" : e.optString("message")); break; }
                    org.json.JSONArray a = r.optJSONArray("places");
                    for (int k = 0; a != null && k < a.length(); k++) {
                        org.json.JSONObject x = a.getJSONObject(k), n = x.optJSONObject("displayName"), g = x.getJSONObject("location");
                        l.put(new org.json.JSONArray().put(x.optString("id")).put(n == null ? "" : n.optString("text")).put(g.getDouble("latitude")).put(g.getDouble("longitude")));
                    }
                }
                out.put("l", l);
            } catch (Exception e) { try { out.put("e", 0).put("m", ""); } catch (Exception ignored) { } }
            final String js = "window.onGoogle && window.onGoogle(" + tag + "," + out + ")";
            final MainActivity m = MainActivity.current;
            if (m != null) m.runOnUiThread(() -> { if (m.webView() != null) m.webView().evaluateJavascript(js, null); });
        }).start();
    }

    /** Street of each point [[lat,lng],…]; answers window.onStreets(index, name) one by one. */
    @JavascriptInterface
    public void streetNames(String json, String run) {
        final String tag = run == null ? "0" : run.replaceAll("[^0-9]", "");
        new Thread(() -> {
            try {
                if (!android.location.Geocoder.isPresent()) return;
                android.location.Geocoder g = new android.location.Geocoder(ctx, new java.util.Locale(L.en() ? "en" : "ar"));
                org.json.JSONArray p = new org.json.JSONArray(json);
                for (int i = 0; i < Math.min(25, p.length()); i++) {
                    String n = "";
                    java.util.List<android.location.Address> l = g.getFromLocation(p.getJSONArray(i).getDouble(0), p.getJSONArray(i).getDouble(1), 5);
                    if (l != null) for (android.location.Address x : l) {
                        String t = x.getThoroughfare();
                        if (t == null || t.isEmpty()) continue;
                        if (n.isEmpty()) n = t;
                        if (L.en() || t.matches(".*[\\u0621-\\u064a].*")) { n = t; break; }
                    }
                    if (n.isEmpty()) continue;
                    final String js = "window.onStreet && window.onStreet(" + tag + "," + i + "," + org.json.JSONObject.quote(n) + ")";
                    final MainActivity m = MainActivity.current;
                    if (m == null) return;
                    m.runOnUiThread(() -> { if (m.webView() != null) m.webView().evaluateJavascript(js, null); });
                }
            } catch (Exception ignored) { }
        }).start();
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

    /** Share all added pictures at once (each page separate), with a caption listing the pages. */
    @JavascriptInterface
    public boolean shareFlush(String text) {
        if (multi.isEmpty()) return false;
        try {
            Intent s = new Intent(Intent.ACTION_SEND_MULTIPLE).setType("image/png")
                    .putParcelableArrayListExtra(Intent.EXTRA_STREAM, new java.util.ArrayList<>(multi))
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            if (text != null && !text.isEmpty()) s.putExtra(Intent.EXTRA_TEXT, text);
            android.content.ClipData cd = android.content.ClipData.newRawUri("", multi.get(0));
            for (int i = 1; i < multi.size(); i++) cd.addItem(new android.content.ClipData.Item(multi.get(i)));
            s.setClipData(cd);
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
                "duration >= 3000", null, "title COLLATE NOCASE")) {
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
