package com.zakkerni.app;

import android.content.ContentValues;
import android.content.Context;
import android.net.Uri;
import android.provider.MediaStore;
import android.content.Intent;
import android.provider.AlarmClock;
import android.provider.Settings;
import org.json.JSONArray;
import org.json.JSONObject;

/** Safety net for Fajr: also puts an alarm in the system clock app, which a battery manager does not kill together with this app. */
final class BackupAlarm {
    static volatile boolean fg;          // set by MainActivity: activities can only be started from the foreground
    static final int DELAY_MIN = 1;      // rings one minute after the adhan starts; it is dismissed when the adhan arrived on time
    static final String LABEL = "فجر - ذكّرني";

    private static volatile long opened;      // when a dismiss request brought the clock app's screen up (0 = nothing to hide)
    private static volatile boolean fromApp;  // our own app was on screen at that moment

    /** Some clock apps (vivo) open their alarm list when asked to dismiss an alarm. Cover it, so it is not what the user sees after the adhan. */
    static void hideClock(Context c) {
        long t = opened; opened = 0;
        if (t == 0 || System.currentTimeMillis() - t > 20 * 60_000L) return;
        try {
            Intent i = fromApp ? new Intent(c, MainActivity.class) : new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
            c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION));
        } catch (Exception ignored) { }
    }
    static void forgetClock() { opened = 0; }   // the user already went somewhere else

    private static boolean canStart(Context c) {
        return fg || (android.os.Build.VERSION.SDK_INT >= 23 && Settings.canDrawOverlays(c));
    }


    /** The adhan as an alarm sound in the media library, so the system clock app can ring it by itself (Android 10+). */
    private static Uri tone(Context c, String file) {
        try {
            if (android.os.Build.VERSION.SDK_INT < 29) return null;
            if (file == null || file.isEmpty() || file.contains("..")) file = "adhan-fajr.mp3";
            String name = "zakkerni-" + file;
            android.content.ContentResolver r = c.getContentResolver();
            Uri col = MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY);
            try (android.database.Cursor q = r.query(col, new String[]{MediaStore.Audio.Media._ID}, MediaStore.Audio.Media.DISPLAY_NAME + "=? AND " + MediaStore.Audio.Media.IS_ALARM + "=1", new String[]{name}, null)) {
                if (q != null && q.moveToFirst()) return android.content.ContentUris.withAppendedId(col, q.getLong(0));
            }
            ContentValues v = new ContentValues();
            v.put(MediaStore.Audio.Media.DISPLAY_NAME, name);
            v.put(MediaStore.Audio.Media.TITLE, "أذان الفجر — ذكّرني");
            v.put(MediaStore.Audio.Media.MIME_TYPE, "audio/mpeg");
            v.put(MediaStore.Audio.Media.IS_ALARM, 1);
            v.put(MediaStore.Audio.Media.RELATIVE_PATH, "Alarms/Zakkerni");
            v.put(MediaStore.Audio.Media.IS_PENDING, 1);
            Uri u = r.insert(col, v);
            if (u == null) return null;
            try (java.io.InputStream in = c.getAssets().open("www/" + file); java.io.OutputStream out = r.openOutputStream(u)) {
                byte[] b = new byte[16384]; int n; while ((n = in.read(b)) > 0) out.write(b, 0, n);
            }
            v.clear(); v.put(MediaStore.Audio.Media.IS_PENDING, 0); r.update(u, v, null, null);
            return u;
        } catch (Throwable e) { AdhanLog.add(c, "تعذّر تجهيز صوت الأذان للمنبّه الاحتياطي — " + e); return null; }
    }

    /** Called from scheduleNext: makes sure the next Fajr has its backup alarm. */
    static void ensure(Context c, JSONArray list) {
        try {
            if (AdhanScheduler.quranOnly(c)) return;
            if (!AdhanScheduler.prefs(c).getBoolean("bkfajr", true)) return;
            long now = System.currentTimeMillis(), best = Long.MAX_VALUE; JSONObject ev = null;
            for (int i = 0; i < list.length(); i++) {
                JSONObject o = list.optJSONObject(i);
                if (o == null || !o.optString("n").contains("فجر") || !o.optBoolean("a", true)) continue;
                long t = o.optLong("t");
                if (t > now && t < best && t - now < 36L * 3600_000L) { best = t; ev = o; }
            }
            if (ev == null) return;
            String done = AdhanScheduler.prefs(c).getString("bk_at2", "");
            if (String.valueOf(best).equals(done)) return;
            if (!canStart(c)) return;
            java.util.Calendar cal = java.util.Calendar.getInstance();
            cal.setTimeInMillis(best + DELAY_MIN * 60_000L);
            // one label per day: dismissing today's alarm must never match tomorrow's
            String label = LABEL + " " + cal.get(java.util.Calendar.DAY_OF_MONTH) + "/" + (cal.get(java.util.Calendar.MONTH) + 1);
            Intent i = new Intent(AlarmClock.ACTION_SET_ALARM)
                    .putExtra(AlarmClock.EXTRA_HOUR, cal.get(java.util.Calendar.HOUR_OF_DAY))
                    .putExtra(AlarmClock.EXTRA_MINUTES, cal.get(java.util.Calendar.MINUTE))
                    .putExtra(AlarmClock.EXTRA_MESSAGE, label)
                    .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            Uri t = tone(c, ev.optString("f", "adhan-fajr.mp3"));
            if (t != null) i.putExtra(AlarmClock.EXTRA_RINGTONE, t.toString());
            c.startActivity(i);
            AdhanScheduler.prefs(c).edit().putString("bk_at2", String.valueOf(best)).putString("bk_label", label).apply();
            AdhanLog.add(c, "منبّه احتياطي للفجر في ساعة النظام " + AdhanLog.hm(cal.getTimeInMillis()) + (t != null ? " (بصوت الأذان)" : " (بصوت المنبّه العادي)"));
        } catch (Exception e) { AdhanLog.add(c, "تعذّر ضبط المنبّه الاحتياطي"); }
    }

    /** The adhan played on time, so the backup is not needed: try to remove it (not every clock app supports this). */
    static void cancel(Context c) {
        try {
            if (!canStart(c)) return;
            Intent i = new Intent(AlarmClock.ACTION_DISMISS_ALARM)
                    .putExtra(AlarmClock.EXTRA_ALARM_SEARCH_MODE, AlarmClock.ALARM_SEARCH_MODE_LABEL)
                    .putExtra(AlarmClock.EXTRA_MESSAGE, AdhanScheduler.prefs(c).getString("bk_label", LABEL))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_USER_ACTION);
            fromApp = fg;
            c.startActivity(i);
            opened = System.currentTimeMillis();
            final Context app = c.getApplicationContext();   // no adhan screen came up over it: hide it right away
            new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(() -> { if (!AdhanActivity.showing) hideClock(app); }, 3500);
        } catch (Exception ignored) { }
    }
}
