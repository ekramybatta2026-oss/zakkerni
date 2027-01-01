package com.zakkerni.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

public class AdhanReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent intent) {
        String action = intent.getAction();
        if (WidgetRenderer.ACTION_TICK.equals(action)) {
            WidgetRenderer.updateAll(c);
            return;
        }
        if (IqamaReminder.ACTION.equals(action)) { IqamaReminder.onAlarm(c, intent); return; }
        if (ZikrReminder.ACTION.equals(action)) { final PendingResult zr = goAsync(); new Thread(() -> { try { ZikrReminder.onAlarm(c, intent); } finally { zr.finish(); } }).start(); return; }
        if (ZikrReminder.ACTION_LATER.equals(action)) { ZikrReminder.later(c, intent); return; }
        if (AdhanScheduler.ACTION_SILENCE.equals(action)) {
            final PendingResult sr = goAsync();
            new Thread(() -> { try { AdhanScheduler.checkSilence(c); AdhanScheduler.armSilence(c); } finally { sr.finish(); } }).start();
            return;
        }
        if (AdhanScheduler.ACTION_RESTORE.equals(action)) {
            final PendingResult rr = goAsync();   // an alarm set by an older version
            new Thread(() -> { try { AdhanScheduler.checkSilence(c); AdhanScheduler.armSilence(c); } finally { rr.finish(); } }).start();
            return;
        }
        if (action != null && !AdhanScheduler.ACTION_FIRE.equals(action)) AdhanLog.add(c, "حدث النظام: " + action.substring(action.lastIndexOf('.') + 1));
        if (AdhanScheduler.ACTION_FIRE.equals(action) && intent.getStringExtra("name") == null) AdhanLog.add(c, "منبّه بدون بيانات صلاة");
        if (AdhanScheduler.ACTION_FIRE.equals(action) && intent.getStringExtra("name") != null) {
            String name = intent.getStringExtra("name");
            boolean pre = intent.getBooleanExtra("pre", false);
            long late = System.currentTimeMillis() - intent.getLongExtra("at", System.currentTimeMillis());
            AdhanLog.add(c, "وصل " + (pre ? "تنبيه قبل " : "أذان ") + name + (late > 30_000 ? " متأخرًا " + (late / 60_000) + " دقيقة" : " في موعده")
                    + (intent.getBooleanExtra("adhan", true) ? "" : " (الأذان مطفأ)"));
            if (!pre && !intent.getBooleanExtra("test", false)) {
                long pt = intent.getLongExtra("pt", 0);
                AdhanScheduler.prefs(c).edit().putLong("fired_p", pt).apply();
                if (late > 2 * 60_000L && AdhanScheduler.watched(c, pt)) AdhanScheduler.missed(c, "adhan");
            }
            if (late > (pre ? 3 : 10) * 60_000L) AdhanLog.add(c, "تم تجاهله لأنه تأخّر كثيرًا");
            // the system delivered this alarm late (phone asleep under a battery manager): never play a stale adhan
            if (late > (pre ? 3 : 10) * 60_000L) {
                AdhanScheduler.silenceSoon(c);
                AdhanScheduler.updatePinned(c);
                AdhanScheduler.scheduleNext(c);
                return;
            }
            if (pre) {
                final PendingResult pr = goAsync();
                final String nm = name, tm = intent.getStringExtra("time");
                new Thread(() -> { try { AdhanScheduler.showPre(c, nm, tm); } finally { pr.finish(); } }).start();
            }
            if (!pre && intent.getBooleanExtra("adhan", true)) {
                Intent s = new Intent(c, AdhanService.class)
                        .putExtra("name", name)
                        .putExtra("time", intent.getStringExtra("time"))
                        .putExtra("file", intent.getStringExtra("file"));
                try {
                    if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(s);
                    else c.startService(s);
                } catch (Exception ignored) { }
            }
        }
        // after any event, boot, time change or update: refresh notification/widget, arm the next event
        AdhanScheduler.scheduleNext(c);
        AdhanScheduler.silenceSoon(c);
        ZikrReminder.arm(c);
        IqamaReminder.arm(c);
        KeepAliveService.sync(c);
        AdhanScheduler.updatePinned(c);
    }
}
