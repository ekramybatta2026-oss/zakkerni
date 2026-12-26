package com.zakkerni.watch;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public class AlarmReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        if ("fire".equals(i.getAction()) && System.currentTimeMillis() - i.getLongExtra("at", 0) < 15 * 60_000L) alert(c, i.getIntExtra("k", 2), i.getLongExtra("at", 0));
        Core.arm(c);
    }

    static void alert(Context c, int k, long at) {
        NotificationManager nm = c.getSystemService(NotificationManager.class); if (nm == null) return;
        NotificationChannel ch = new NotificationChannel("adhan", Core.t(c, "الأذان", "Adhan"), NotificationManager.IMPORTANCE_HIGH);
        ch.enableVibration(true); ch.setVibrationPattern(new long[]{0, 700, 400, 700, 400, 700, 400, 700}); ch.setSound(null, null);
        nm.createNotificationChannel(ch);
        PendingIntent full = PendingIntent.getActivity(c, 3, new Intent(c, AlertActivity.class).putExtra("k", k).putExtra("at", at).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification n = new Notification.Builder(c, "adhan").setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentTitle(Core.t(c, "حان الآن أذان ", "Time for ") + Core.name(c, k)).setContentText(Core.clock(at))
                .setCategory(Notification.CATEGORY_ALARM).setVisibility(Notification.VISIBILITY_PUBLIC).setAutoCancel(true)
                .setTimeoutAfter(10 * 60_000L).setContentIntent(full).setFullScreenIntent(full, true).build();
        try { nm.notify(7, n); } catch (SecurityException ignored) { }
    }
}
