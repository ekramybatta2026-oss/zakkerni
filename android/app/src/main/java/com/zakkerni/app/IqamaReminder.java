package com.zakkerni.app;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;

import org.json.JSONArray;
import org.json.JSONObject;

/** "The iqama is near": the web app sends [{"at":when to say it,"t":the iqama,"n":"العصر"}] for the next 30 days; one alarm is armed at a time. */
final class IqamaReminder {
    static final String ACTION = "com.zakkerni.app.IQAMA";
    private static final String CHANNEL = "iqama_v1", KEY = "iqama_times";
    private static final int ID = 84;

    static void save(Context c, String json) { AdhanScheduler.prefs(c).edit().putString(KEY, json).apply(); arm(c); }

    static void arm(Context c) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am == null || AdhanScheduler.quranOnly(c)) return;
        JSONObject ev = null; long now = System.currentTimeMillis(), best = Long.MAX_VALUE;
        try {
            JSONArray a = new JSONArray(AdhanScheduler.prefs(c).getString(KEY, "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                long w = o.getLong("at");
                if (w > now + 1500 && w < best) { best = w; ev = o; }
            }
        } catch (Exception ignored) { }
        Intent i = new Intent(c, AdhanReceiver.class).setAction(ACTION).setData(Uri.parse("zakkerni://iqama"));
        if (ev != null) i.putExtra("t", ev.optLong("t")).putExtra("n", ev.optString("n"));
        PendingIntent pi = PendingIntent.getBroadcast(c, 1008, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        if (ev == null) am.cancel(pi); else AdhanScheduler.setClock(c, am, best, pi);
    }

    static void onAlarm(Context c, Intent i) {
        long left = i.getLongExtra("t", 0) - System.currentTimeMillis();
        String n = i.getStringExtra("n");
        AdhanLog.add(c, "وصل تنبيه إقامة " + n + (left > 0 ? "" : " بعد وقتها"));
        if (n != null && left > 20_000) show(c, n, left);
        arm(c);
    }

    private static void show(Context c, String name, long left) {
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        if (Build.VERSION.SDK_INT >= 26 && nm.getNotificationChannel(CHANNEL) == null) {
            NotificationChannel ch = new NotificationChannel(CHANNEL, L.t("تنبيه الإقامة"), NotificationManager.IMPORTANCE_HIGH);
            ch.enableVibration(true);
            nm.createNotificationChannel(ch);
        }
        PendingIntent open = PendingIntent.getActivity(c, 65, new Intent(c, MainActivity.class).setData(Uri.parse("zakkerni://open/adhan")).putExtra("go", "adhan")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(c, CHANNEL)
                : new Notification.Builder(c).setPriority(Notification.PRIORITY_HIGH).setDefaults(Notification.DEFAULT_ALL);
        long min = Math.max(1, Math.round(left / 60_000.0));
        b.setSmallIcon(R.drawable.ic_stat_zal).setColor(Color.parseColor("#F28A32"))
                .setContentTitle(L.t("اقتربت إقامة صلاة " + name))
                .setContentText(L.t(WidgetRenderer.digits(c, "باقي " + min + " دقائق")))
                .setContentIntent(open).setAutoCancel(true)
                .setShowWhen(true).setWhen(System.currentTimeMillis() + left).setUsesChronometer(true)
                .setTimeoutAfter(left + 30_000)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setCategory(Notification.CATEGORY_REMINDER);
        if (Build.VERSION.SDK_INT >= 24) b.setChronometerCountDown(true);
        try { nm.notify(ID, b.build()); } catch (SecurityException ignored) { }
    }
}
