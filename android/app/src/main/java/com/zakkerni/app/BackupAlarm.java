package com.zakkerni.app;

import android.content.Context;
import android.content.Intent;
import android.provider.AlarmClock;
import android.provider.Settings;
import org.json.JSONArray;
import org.json.JSONObject;

/** Safety net for Fajr: also puts an alarm in the system clock app, which a battery manager does not kill together with this app. */
final class BackupAlarm {
    static volatile boolean fg;          // set by MainActivity: activities can only be started from the foreground
    static final int DELAY_MIN = 6;      // rings after the adhan has finished
    static final String LABEL = "فجر - ذكّرني";

    private static boolean canStart(Context c) {
        return fg || (android.os.Build.VERSION.SDK_INT >= 23 && Settings.canDrawOverlays(c));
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
            String done = AdhanScheduler.prefs(c).getString("bk_at", "");
            if (String.valueOf(best).equals(done)) return;
            if (!canStart(c)) return;
            java.util.Calendar cal = java.util.Calendar.getInstance();
            cal.setTimeInMillis(best + DELAY_MIN * 60_000L);
            Intent i = new Intent(AlarmClock.ACTION_SET_ALARM)
                    .putExtra(AlarmClock.EXTRA_HOUR, cal.get(java.util.Calendar.HOUR_OF_DAY))
                    .putExtra(AlarmClock.EXTRA_MINUTES, cal.get(java.util.Calendar.MINUTE))
                    .putExtra(AlarmClock.EXTRA_MESSAGE, LABEL)
                    .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            c.startActivity(i);
            AdhanScheduler.prefs(c).edit().putString("bk_at", String.valueOf(best)).apply();
            AdhanLog.add(c, "منبّه احتياطي للفجر في ساعة النظام " + AdhanLog.hm(cal.getTimeInMillis()));
        } catch (Exception e) { AdhanLog.add(c, "تعذّر ضبط المنبّه الاحتياطي"); }
    }

    /** The adhan played on time, so the backup is not needed: try to remove it (not every clock app supports this). */
    static void cancel(Context c) {
        try {
            if (!canStart(c)) return;
            Intent i = new Intent(AlarmClock.ACTION_DISMISS_ALARM)
                    .putExtra(AlarmClock.EXTRA_ALARM_SEARCH_MODE, AlarmClock.ALARM_SEARCH_MODE_LABEL)
                    .putExtra(AlarmClock.EXTRA_MESSAGE, LABEL)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            c.startActivity(i);
        } catch (Exception ignored) { }
    }
}
