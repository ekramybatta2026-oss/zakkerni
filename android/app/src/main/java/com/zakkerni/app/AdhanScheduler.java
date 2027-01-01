package com.zakkerni.app;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Build;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * Upcoming prayer times (sent by the web app), the alarm chain (pre-adhan reminder + adhan),
 * the always-on prayer-times notification, and silent mode after the adhan.
 * Entry: {"t": epochMillis, "n": "الظهر", "s": "١١:٣٩ ص", "a": true, "f": "adhan.mp3"}
 */
final class AdhanScheduler {
    static final String PREFS = "zakkerni_adhan";
    static final String KEY = "times";
    static final String KEY_PIN = "pinned";
    static final String KEY_CITY = "city";
    static final String KEY_VOL = "vol";        // 10..100 (% of alarm volume)
    static final String KEY_PRE = "pre";        // minutes before adhan, 0 = off
    static final String KEY_SILENT = "silent";  // minutes of silent mode after adhan, 0 = off
    static final String KEY_FULL = "full";
    static final String KEY_SILENT_DELAY = "silent_delay"; // minutes after the adhan before silent mode starts      // full-screen adhan when locked
    static final String KEY_PREV_RINGER = "prev_ringer";

    static final String CHANNEL = "adhan_v2";
    static final String CHANNEL_TIMES = "prayer_times";
    static final String CHANNEL_KEEP = "keepalive";
    static final String CHANNEL_PRE = "prayer_pre";
    static final String ACTION_FIRE = "com.zakkerni.app.ADHAN";
    static final String ACTION_RESTORE = "com.zakkerni.app.RESTORE_RINGER";
    static final String ACTION_SILENCE = "com.zakkerni.app.START_SILENCE";
    static final int PIN_ID = 78, PRE_ID = 79;

    private AdhanScheduler() { }

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE); }

    /** A sound the user picked from his phone, copied into the app's own folder. */
    static java.io.File userTone(Context c, String k) { return new java.io.File(c.getFilesDir(), "tone_" + k.replaceAll("[^a-zA-Z]", "") + ".snd"); }

    static boolean quranOnly(Context c) { return c.getPackageName().endsWith(".quran"); }
    static boolean playerOnly(Context c) { return c.getPackageName().endsWith(".player"); }
    /** The two small apps made from the same code: they have no adhan and no reminders. */
    static boolean noAdhan(Context c) { return quranOnly(c) || playerOnly(c); }

    /** Plays the adhan once in a minute, through the same road as a real one, so that the user sees it work on his phone. */
    static void test(Context c, String file) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am == null || noAdhan(c)) return;
        long at = System.currentTimeMillis() + 60_000L;
        Intent i = new Intent(c, AdhanReceiver.class).setAction(ACTION_FIRE).setData(android.net.Uri.parse("zakkerni://test"))
                .putExtra("name", "الصلاة").putExtra("time", WidgetRenderer.digits(c, AdhanLog.hm(at))).putExtra("adhan", true).putExtra("file", file).putExtra("pre", false).putExtra("test", true).putExtra("at", at).putExtra("pt", at);
        setClock(c, am, at, PendingIntent.getBroadcast(c, 1009, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
        AdhanLog.add(c, "أذان تجريبي بعد دقيقة");
    }

    static void save(Context c, String json, boolean pinned, String city) {
        prefs(c).edit().putString(KEY, json).putBoolean(KEY_PIN, pinned).putString(KEY_CITY, city).apply();
    }

    static void saveSettings(Context c, String json) {
        try {
            JSONObject o = new JSONObject(json);
            prefs(c).edit()
                    .putInt(KEY_VOL, o.optInt("vol", 75))
                    .putInt(KEY_PRE, o.optInt("pre", 5))
                    .putInt(KEY_SILENT, o.optInt("silent", 0))
                    .putInt(KEY_SILENT_DELAY, o.optInt("sdelay", 5))
                    .putString("silmap", o.optJSONObject("sil") != null ? o.optJSONObject("sil").toString() : "")
                    .putString("silmode", o.optString("silmode", "silent"))
                    .putString("pre_tone", o.optString("pretone", ""))
                    .putInt("pre_vol", o.optInt("prevol", 25))
                    .putBoolean("flipstop", o.optBoolean("flipstop", true))
                    .putBoolean("keepalive", o.optBoolean("keepalive", true))
                    .putString("sil_tone", o.optString("siltone", ""))
                    .putBoolean(KEY_FULL, o.optBoolean("full", true))
                    .putString("fullmode", o.optString("fullmode", o.optBoolean("full", true) ? "auto" : "banner"))
                    .putString(KEY_CITY, o.optString("city", prefs(c).getString(KEY_CITY, "")))
                    .putString("dig", o.optString("dig", "ar"))
                    .putString("lang", o.optString("lang", "ar"))
                    .putString("tz", o.optString("tz", ""))
                    .apply();
        } catch (Exception ignored) { }
    }

    static JSONArray list(Context c) {
        try { return new JSONArray(prefs(c).getString(KEY, "[]")); } catch (Exception e) { return new JSONArray(); }
    }

    /** First prayer strictly after now (+1.5 s), or null. */
    static JSONObject next(JSONArray a, long now) {
        JSONObject best = null;
        long bt = Long.MAX_VALUE;
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o == null) continue;
            long t = o.optLong("t");
            if (t > now + 1500 && t < bt) { bt = t; best = o; }
        }
        return best;
    }

    /** The five prayers of the day that `n` belongs to (from that day's Fajr). */
    static List<JSONObject> dayOf(JSONArray a, JSONObject n) {
        long nt = n.optLong("t"), fajr = Long.MIN_VALUE;
        for (int i = 0; i < a.length(); i++) {
            JSONObject x = a.optJSONObject(i);
            if (x != null && "الفجر".equals(x.optString("n")) && x.optLong("t") <= nt && x.optLong("t") > fajr) fajr = x.optLong("t");
        }
        if (fajr == Long.MIN_VALUE) fajr = nt;
        List<JSONObject> out = new ArrayList<>();
        for (int i = 0; i < a.length(); i++) {
            JSONObject x = a.optJSONObject(i);
            if (x == null) continue;
            long t = x.optLong("t");
            if (t >= fajr && t < fajr + 22L * 3600 * 1000) out.add(x);
        }
        return out;
    }

    /** Arms two independent alarms: the next prayer and the next pre-adhan reminder (a late reminder can no longer swallow the adhan). */
    static void scheduleNext(Context c) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am == null || noAdhan(c)) return;
        JSONArray a = list(c);
        long now = System.currentTimeMillis();
        int pre = prefs(c).getInt(KEY_PRE, 5);
        JSONObject evP = null, evR = null; long tP = Long.MAX_VALUE, tR = Long.MAX_VALUE;
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o == null) continue;
            long t = o.optLong("t");
            if (t > now + 1500 && t < tP) { tP = t; evP = o; }
            if (pre > 0 && o.optBoolean("a", true)) {
                long p = t - pre * 60_000L;
                if (p > now + 1500 && p < tR) { tR = p; evR = o; }
            }
        }
        try {   // alarm from older versions (one shared alarm without a data URI)
            PendingIntent old = PendingIntent.getBroadcast(c, 1001, new Intent(c, AdhanReceiver.class).setAction(ACTION_FIRE), PendingIntent.FLAG_NO_CREATE | PendingIntent.FLAG_IMMUTABLE);
            if (old != null) { am.cancel(old); old.cancel(); }
        } catch (Exception ignored) { }
        arm(c, am, 1001, evP, tP, false);
        arm(c, am, 1005, evR, tR, true);
    }

    private static void arm(Context c, AlarmManager am, int code, JSONObject ev, long when, boolean isPre) {
        Intent i = new Intent(c, AdhanReceiver.class).setAction(ACTION_FIRE).setData(android.net.Uri.parse("zakkerni://" + (isPre ? "pre" : "adhan")));
        if (ev != null) {
            i.putExtra("name", ev.optString("n"));
            i.putExtra("time", ev.optString("s"));
            i.putExtra("adhan", ev.optBoolean("a", true));
            i.putExtra("file", ev.optString("f", "adhan.mp3"));
            i.putExtra("pre", isPre);
            i.putExtra("at", when);
            i.putExtra("pt", ev.optLong("t"));
        }
        PendingIntent pi = PendingIntent.getBroadcast(c, code, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        if (ev == null) { am.cancel(pi); if (!isPre) AdhanLog.add(c, "لا توجد مواقيت محفوظة للجدولة"); return; }
        setClock(c, am, when, pi);
        String k = isPre ? "last_armed_p" : "last_armed";
        if (!String.valueOf(when).equals(prefs(c).getString(k, ""))) {
            prefs(c).edit().putString(k, String.valueOf(when)).apply();
            AdhanLog.add(c, "تم ضبط " + (isPre ? "تنبيه قبل " : "أذان ") + ev.optString("n") + " على " + AdhanLog.hm(when)
                    + (ev.optBoolean("a", true) ? "" : " (الأذان مطفأ لهذه الصلاة)"));
        }
    }

    static void setAlarm(AlarmManager am, long when, PendingIntent pi) {
        if (Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms()) am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, when, pi);
        else am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, when, pi);
    }

    /** Prayer alarms: alarm-clock alarms are the only kind OEM battery managers (vivo, Xiaomi...) never defer. */
    static void setClock(Context c, AlarmManager am, long when, PendingIntent pi) {
        if (Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms()) { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, when, pi); return; }
        try {
            PendingIntent show = PendingIntent.getActivity(c, 4, new Intent(c, MainActivity.class).putExtra("go", "adhan"), PendingIntent.FLAG_IMMUTABLE);
            am.setAlarmClock(new AlarmManager.AlarmClockInfo(when, show), pi);
        } catch (Exception e) {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, when, pi);
        }
    }

    /** "Prayer is near" notification. */
    static void showPre(Context c, String name, String time) {
        createChannels(c);
        int pre = prefs(c).getInt(KEY_PRE, 5);
        PendingIntent open = PendingIntent.getActivity(c, 3, new Intent(c, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(c, preChannel(c))
                : new Notification.Builder(c).setPriority(Notification.PRIORITY_HIGH).setDefaults(Notification.DEFAULT_ALL);
        b.setSmallIcon(R.drawable.ic_stat_zal).setColor(Color.parseColor("#F28A32"))
                .setContentTitle(L.t("اقترب موعد صلاة " + name))
                .setContentText(L.t(WidgetRenderer.digits(c, "باقي " + pre + " دقائق على الأذان — " + time)))
                .setContentIntent(open).setAutoCancel(true)
                .setTimeoutAfter(pre * 60_000L)
                .setCategory(Notification.CATEGORY_REMINDER);
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        try { if (nm != null) nm.notify(PRE_ID, b.build()); } catch (SecurityException ignored) { }
        String t = prefs(c).getString("pre_tone", "");
        if (t.equals("none")) return;
        if (t.startsWith("file:") && !new java.io.File(Uri.parse(t).getPath()).exists()) t = "";
        if (t.isEmpty()) t = android.provider.Settings.System.DEFAULT_NOTIFICATION_URI.toString();
        playShort(c, t, 8000, prefs(c).getInt("pre_vol", 25) / 100f);
    }

    /** Channel for the "prayer is near" reminder: default sound, no sound, or the user's tone (a channel keeps its sound, so one per tone). */
    static String preChannel(Context c) {
        final String id = CHANNEL_PRE + "_q"; // silent channel: the tone is played by showPre so its volume can be set
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null && nm.getNotificationChannel(id) == null) {
                NotificationChannel ch = new NotificationChannel(id, L.t("اقتراب موعد الصلاة"), NotificationManager.IMPORTANCE_HIGH);
                ch.setDescription(L.t("تنبيه قبل الأذان بدقائق"));
                ch.setSound(null, null);
                ch.enableVibration(true);
                nm.createNotificationChannel(ch);
            }
        }
        return id;
    }

    /** At a prayer time: arm silent mode to start after the chosen delay (default 5 minutes). */
    static int silenceFor(Context c, String name) {
        String k = name == null ? "" : name.contains("فجر") ? "fajr" : name.contains("ظهر") || name.contains("جمعة") ? "dhuhr"
                : name.contains("عصر") ? "asr" : name.contains("مغرب") ? "maghrib" : name.contains("عشاء") ? "isha" : "";
        if (k.isEmpty()) return 0;
        int def = k.equals("maghrib") ? 20 : 30;
        try { String m = prefs(c).getString("silmap", ""); if (!m.isEmpty()) return new JSONObject(m).optInt(k, def); } catch (Exception ignored) { }
        int old = prefs(c).getInt(KEY_SILENT, 0);
        return old > 1 ? old : def;
    }

    static void scheduleSilence(Context c, String name) { scheduleSilence(c, name, System.currentTimeMillis()); }

    /** Silence starts `delay` minutes after the prayer time `at` and lasts the prayer's minutes (even if the adhan alarm arrived late). */
    static void scheduleSilence(Context c, String name, long at) {
        if (prefs(c).getInt(KEY_SILENT, 0) <= 0) { AdhanLog.add(c, "الصامت مطفأ في الإعدادات"); return; }
        int mins = silenceFor(c, name);
        if (mins <= 0) { AdhanLog.add(c, "لا صامت لصلاة " + name); return; }
        int delay = prefs(c).getInt(KEY_SILENT_DELAY, 5);
        long start = at + delay * 60_000L, end = start + mins * 60_000L, now = System.currentTimeMillis();
        if (now >= end) { AdhanLog.add(c, "فاتت مدة الصامت لصلاة " + name); return; }
        prefs(c).edit().putInt("sil_now", (int) Math.max(1, Math.min(mins, (end - Math.max(now, start)) / 60_000L))).putLong("sil_end", end).apply();
        if (start <= now + 5_000) { applySilence(c); return; }
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        PendingIntent pi = PendingIntent.getBroadcast(c, 1004, new Intent(c, AdhanReceiver.class).setAction(ACTION_SILENCE),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        setClock(c, am, start, pi);   // alarm-clock alarms are not deferred by vivo while the phone sleeps (e.g. at Fajr)
        AdhanLog.add(c, "سيُفعَّل الصامت " + AdhanLog.hm(start) + " لمدة " + mins + " دقيقة");
    }

    /** Silent mode for the user-chosen minutes, then restore. Needs Do-Not-Disturb access. */
    static void applySilence(Context c) {
        int min = prefs(c).getInt("sil_now", 0);
        if (min <= 0) return;
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        AudioManager au = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
        if (nm == null || au == null) return;
        if (Build.VERSION.SDK_INT >= 23 && !nm.isNotificationPolicyAccessGranted()) { AdhanLog.add(c, "الصامت: لا يوجد إذن عدم الإزعاج"); return; }
        AdhanLog.add(c, ("vibrate".equals(prefs(c).getString("silmode", "silent")) ? "تفعيل الاهتزاز" : "تفعيل الصامت") + " لمدة " + min + " دقيقة");
        try {
            int current = au.getRingerMode();
            int target = "vibrate".equals(prefs(c).getString("silmode", "silent")) ? AudioManager.RINGER_MODE_VIBRATE : AudioManager.RINGER_MODE_SILENT;
            // already quiet (silent, or vibrate when vibrate is the target): leave the phone as the user set it
            if (current == target || current == AudioManager.RINGER_MODE_SILENT) { prefs(c).edit().putInt(KEY_PREV_RINGER, -1).apply(); return; }
            prefs(c).edit().putInt(KEY_PREV_RINGER, current).putInt("sil_target", target).apply();
            String st = prefs(c).getString("sil_tone", "");
            if (st.equals("none")) { /* no sound */ }
            else if (!st.isEmpty() && playShort(c, st, 3500)) { /* custom tone played */ }
            else { cue(c, false); try { Thread.sleep(1150); } catch (InterruptedException ignored) { } }
            au.setRingerMode(target);
        } catch (Exception ignored) { return; }
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        Intent r = new Intent(c, AdhanReceiver.class).setAction(ACTION_RESTORE);
        PendingIntent pi = PendingIntent.getBroadcast(c, 1002, r, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        setClock(c, am, System.currentTimeMillis() + min * 60_000L, pi);
    }

    /** Plays the user's tone for at most maxMs; true if it played. */
    static boolean playShort(Context c, String tone, int maxMs) { return playShort(c, tone, maxMs, 1f); }

    static boolean playShort(Context c, String tone, int maxMs, float vol) {
        android.media.MediaPlayer mp = null;
        try {
            mp = new android.media.MediaPlayer();
            mp.setAudioAttributes(new android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_NOTIFICATION)
                    .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION).build());
            if (tone.startsWith("asset:")) {
                try (android.content.res.AssetFileDescriptor fd = c.getAssets().openFd("www/" + tone.substring(6))) { mp.setDataSource(fd.getFileDescriptor(), fd.getStartOffset(), fd.getLength()); }
            } else mp.setDataSource(c, Uri.parse(tone));
            mp.setVolume(vol, vol); mp.prepare(); mp.start();
            Thread.sleep(Math.min(maxMs, Math.max(600, mp.getDuration())));
            return true;
        } catch (Exception e) { return false; }
        finally { try { if (mp != null) mp.release(); } catch (Exception ignored) { } }
    }

    /** Soft chime + short buzz when the phone goes silent (falling tone) or back to ringing (rising tone). */
    static void cue(Context c, boolean back) {
        try {
            final android.media.MediaPlayer mp = new android.media.MediaPlayer();
            mp.setAudioAttributes(new android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_NOTIFICATION)
                    .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION).build());
            try (android.content.res.AssetFileDescriptor fd = c.getResources().openRawResourceFd(back ? R.raw.cue_back : R.raw.cue_quiet)) { mp.setDataSource(fd.getFileDescriptor(), fd.getStartOffset(), fd.getLength()); }
            mp.setVolume(.7f, .7f); mp.prepare(); mp.start();
            new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(mp::release, 2500);
        } catch (Exception ignored) { }
        try {
            android.os.Vibrator v = (android.os.Vibrator) c.getSystemService(Context.VIBRATOR_SERVICE);
            long[] p = back ? new long[]{0, 60, 90, 60} : new long[]{0, 140};
            if (Build.VERSION.SDK_INT >= 26) v.vibrate(android.os.VibrationEffect.createWaveform(p, -1));
            else v.vibrate(p, -1);
        } catch (Exception ignored) { }
    }

    static void restoreRinger(Context c) {
        AudioManager au = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
        int prev = prefs(c).getInt(KEY_PREV_RINGER, -1);
        if (au == null || prev < 0) return;
        try {
            int target = prefs(c).getInt("sil_target", AudioManager.RINGER_MODE_SILENT);
            if (au.getRingerMode() == target) { au.setRingerMode(prev); cue(c, true); } // only undo our own change
            prefs(c).edit().putInt(KEY_PREV_RINGER, -1).apply();
            AdhanLog.add(c, "إعادة الرنين بعد الصامت");
        } catch (Exception ignored) { }
        prefs(c).edit().remove(KEY_PREV_RINGER).apply();
    }

    /** The always-on notification: next prayer, live countdown, and the day's times. */
    /** The pinned "next prayer" notification, or null when it is off or there is no next prayer. */
    static Notification pinnedNotification(Context c) {
        if (!prefs(c).getBoolean(KEY_PIN, false)) return null;
        createChannels(c);
        JSONArray a = list(c);
        JSONObject n = next(a, System.currentTimeMillis());
        if (n == null) return null;
        PendingIntent open = PendingIntent.getActivity(c, 2,
                new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(c, CHANNEL_TIMES)
                : new Notification.Builder(c).setPriority(Notification.PRIORITY_LOW);
        String title = "الصلاة القادمة: " + n.optString("n") + " " + n.optString("s");
        b.setSmallIcon(R.drawable.ic_stat_zal).setColor(Color.parseColor("#7137A8"))
                .setContentTitle(L.t(title))
                .setContentIntent(open).setOngoing(true).setShowWhen(false)
                .setOnlyAlertOnce(true).setVisibility(Notification.VISIBILITY_PUBLIC);
        if (Build.VERSION.SDK_INT >= 24) {
            android.widget.RemoteViews rv = new android.widget.RemoteViews(c.getPackageName(), R.layout.notif_pin);
            rv.setTextViewText(R.id.pin_title, L.t(title));
            rv.setChronometer(R.id.pin_cd, android.os.SystemClock.elapsedRealtime() + (n.optLong("t") - System.currentTimeMillis()), null, true);
            rv.setChronometerCountDown(R.id.pin_cd, true);
            b.setStyle(new Notification.DecoratedCustomViewStyle()).setCustomContentView(rv);
        } else {
            b.setShowWhen(true).setWhen(n.optLong("t")).setUsesChronometer(true);
        }
        return b.build();
    }

    /** Tiny, silent notification that the keep-alive service shows when the pinned one is off. */
    static Notification keepNotification(Context c) {
        createChannels(c);
        PendingIntent open = PendingIntent.getActivity(c, 2,
                new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(c, CHANNEL_KEEP)
                : new Notification.Builder(c).setPriority(Notification.PRIORITY_MIN);
        b.setSmallIcon(R.drawable.ic_stat_zal).setColor(Color.parseColor("#7137A8"))
                .setContentTitle(L.t("ذَكِّروني يعمل لضمان الأذان في موعده"))
                .setContentIntent(open).setOngoing(true).setShowWhen(false).setOnlyAlertOnce(true);
        return b.build();
    }

    static void updatePinned(Context c) {
        WidgetRenderer.updateAll(c);
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        Notification n = pinnedNotification(c);
        if (n == null && KeepAliveService.running) n = keepNotification(c);
        if (n == null) { nm.cancel(PIN_ID); return; }
        try { nm.notify(PIN_ID, n); } catch (SecurityException ignored) { }
    }

    static void createChannel(Context c) { createChannels(c); }

    static void createChannels(Context c) {
        if (noAdhan(c)) return;
        if (Build.VERSION.SDK_INT < 26) return;
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        if (nm.getNotificationChannel("adhan") != null) nm.deleteNotificationChannel("adhan"); // old channel
        if (nm.getNotificationChannel(CHANNEL) == null) {
            NotificationChannel ch = new NotificationChannel(CHANNEL, L.t("الأذان"), NotificationManager.IMPORTANCE_HIGH);
            ch.setDescription(L.t("رفع الأذان عند دخول وقت الصلاة"));
            ch.setSound(null, null); // the adhan is played by AdhanService
            ch.setBypassDnd(true);
            ch.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
            nm.createNotificationChannel(ch);
        }
        if (nm.getNotificationChannel(CHANNEL_PRE) == null) {
            NotificationChannel p = new NotificationChannel(CHANNEL_PRE, L.t("اقتراب موعد الصلاة"), NotificationManager.IMPORTANCE_HIGH);
            p.setDescription(L.t("تنبيه قبل الأذان بدقائق"));
            nm.createNotificationChannel(p);
        }
        if (nm.getNotificationChannel(CHANNEL_KEEP) == null) {
            NotificationChannel k = new NotificationChannel(CHANNEL_KEEP, L.t("ضمان الأذان"), NotificationManager.IMPORTANCE_MIN);
            k.setDescription(L.t("إشعار صغير يبقي التطبيق نشطًا حتى لا يتأخر الأذان"));
            k.setShowBadge(false); k.setSound(null, null);
            nm.createNotificationChannel(k);
        }
        if (nm.getNotificationChannel(CHANNEL_TIMES) == null) {
            NotificationChannel t = new NotificationChannel(CHANNEL_TIMES, L.t("مواقيت الصلاة"), NotificationManager.IMPORTANCE_LOW);
            t.setDescription(L.t("إشعار دائم بالصلاة القادمة ومواقيت اليوم"));
            t.setShowBadge(false);
            t.setSound(null, null);
            nm.createNotificationChannel(t);
        }
    }
}
