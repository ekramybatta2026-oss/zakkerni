package com.zakkerni.app;

import android.app.Notification;
import android.app.ActivityManager;
import android.app.ApplicationExitInfo;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;

/** Keeps the app alive (foreground service) so aggressive battery managers do not drop or delay the prayer alarms; re-arms them every 10 minutes. */
public class KeepAliveService extends Service {
    static volatile boolean running;
    private final Handler h = new Handler(Looper.getMainLooper());
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            try { AdhanScheduler.scheduleNext(KeepAliveService.this); AdhanScheduler.updatePinned(KeepAliveService.this); } catch (Exception ignored) { }
            AdhanScheduler.silenceSoon(KeepAliveService.this);
            h.postDelayed(this, pause());
        }
    };

    /** Ten minutes, or less when a silence has to start or end before that: the service then does it itself if the alarm was held back. */
    private long pause() {
        long e = 0;
        try { e = AdhanScheduler.nextSilenceEdge(this); } catch (Exception ignored) { }
        return e == 0 ? 10 * 60_000L : Math.max(2_000, Math.min(10 * 60_000L, e - System.currentTimeMillis() + 2_000));
    }

    /** Logs why the previous process of the app died (system kill, user force-stop, battery manager ...), once per death. */
    static void logLastExit(Context c) {
        if (Build.VERSION.SDK_INT < 30) return;
        try {
            ActivityManager am = (ActivityManager) c.getSystemService(Context.ACTIVITY_SERVICE);
            java.util.List<ApplicationExitInfo> l = am.getHistoricalProcessExitReasons(c.getPackageName(), 0, 3);
            long seen = AdhanScheduler.prefs(c).getLong("exit_seen", 0);
            long max = seen;
            for (int k = l.size() - 1; k >= 0; k--) {
                ApplicationExitInfo e = l.get(k);
                if (e.getTimestamp() <= seen) continue;
                max = Math.max(max, e.getTimestamp());
                String r;
                switch (e.getReason()) {
                    case ApplicationExitInfo.REASON_USER_REQUESTED: r = "إيقاف إجباري من المستخدم/النظام"; break;
                    case ApplicationExitInfo.REASON_USER_STOPPED: r = "إيقاف المستخدم للتطبيق"; break;
                    case ApplicationExitInfo.REASON_LOW_MEMORY: r = "قتل لنقص الذاكرة"; break;
                    case ApplicationExitInfo.REASON_FREEZER: r = "تجميد من النظام"; break;
                    case ApplicationExitInfo.REASON_OTHER: r = "قتل من النظام (مدير البطارية غالبًا)"; break;
                    case ApplicationExitInfo.REASON_SIGNALED: r = "إشارة قتل"; break;
                    case ApplicationExitInfo.REASON_CRASH: case ApplicationExitInfo.REASON_CRASH_NATIVE: r = "انهيار"; break;
                    case ApplicationExitInfo.REASON_DEPENDENCY_DIED: r = "سقوط تبعية"; break;
                    case ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE: r = "استهلاك مفرط"; break;
                    default: r = "سبب " + e.getReason();
                }
                String t = new java.text.SimpleDateFormat("dd/MM HH:mm:ss", java.util.Locale.US).format(new java.util.Date(e.getTimestamp()));
                AdhanLog.add(c, "آخر إغلاق للتطبيق: " + t + " — " + r + (e.getDescription() != null ? " (" + e.getDescription() + ")" : ""));
            }
            if (max > seen) AdhanScheduler.prefs(c).edit().putLong("exit_seen", max).apply();
        } catch (Exception ignored) { }
    }

    static void sync(Context c) {
        if (AdhanScheduler.noAdhan(c)) return;
        boolean on = AdhanScheduler.prefs(c).getBoolean("keepalive", true);
        Intent i = new Intent(c, KeepAliveService.class);
        try {
            if (on) { if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i); else c.startService(i); }
            else if (running) c.stopService(i);
        } catch (Exception e) { AdhanLog.add(c, "تعذّر تشغيل خدمة الثبات"); }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        Notification n = AdhanScheduler.pinnedNotification(this);
        if (n == null) n = AdhanScheduler.keepNotification(this);
        try {
            if (Build.VERSION.SDK_INT >= 34) startForeground(AdhanScheduler.PIN_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
            else startForeground(AdhanScheduler.PIN_ID, n);
        } catch (Exception e) { AdhanLog.add(this, "تعذّر تشغيل خدمة الثبات"); stopSelf(); return START_NOT_STICKY; }
        if (!running) { running = true; AdhanLog.add(this, "خدمة الثبات تعمل"); logLastExit(this); }
        h.removeCallbacks(tick);
        h.postDelayed(tick, pause());
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        running = false;
        h.removeCallbacks(tick);
        stopForeground(true);
        AdhanScheduler.updatePinned(this);
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent i) { return null; }
}
