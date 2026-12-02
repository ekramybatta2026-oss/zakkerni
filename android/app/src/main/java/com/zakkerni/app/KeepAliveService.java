package com.zakkerni.app;

import android.app.Notification;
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
            h.postDelayed(this, 10 * 60_000L);
        }
    };

    static void sync(Context c) {
        if (AdhanScheduler.quranOnly(c)) return;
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
        if (!running) { running = true; AdhanLog.add(this, "خدمة الثبات تعمل"); }
        h.removeCallbacks(tick);
        h.postDelayed(tick, 10 * 60_000L);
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
