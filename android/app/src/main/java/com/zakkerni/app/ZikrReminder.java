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
import android.net.Uri;
import android.os.Build;

import org.json.JSONArray;
import org.json.JSONObject;

/**
 * "Time for the morning / evening / sleep adhkar". The web app sends the next 30 days as {"list":[{"t":ms,"k":"morning"}],"done":["morning"]}
 * (a section finished today is left out of the list), one alarm is armed at a time, like the adhan.
 */
final class ZikrReminder {
    static final String ACTION = "com.zakkerni.app.AZKAR", ACTION_LATER = "com.zakkerni.app.AZKAR_LATER";
    private static final String CHANNEL = "azkar_v1", KEY = "azkar_times";
    private static final int ID = 83, ID_OTHER = 85;   // the adhkar; the rest (Kahf, Duha, last third, suhoor), so neither replaces the other

    static void save(Context c, String json) {
        AdhanScheduler.prefs(c).edit().putString(KEY, json).apply();
        try { AdhanScheduler.prefs(c).edit().putString("rem_tone", new JSONObject(json).optString("tone", "")).apply(); } catch (Exception ignored) { }
        try {   // read in the app: its notification has nothing left to say
            JSONArray d = new JSONObject(json).optJSONArray("done");
            String up = AdhanScheduler.prefs(c).getString("azkar_shown", "");
            for (int i = 0; d != null && i < d.length(); i++) if (d.optString(i).equals(up)) clear(c);
        } catch (Exception ignored) { }
        arm(c);
    }

    static void clear(Context c) {
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null) nm.cancel(ID);
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am != null) am.cancel(fire(c, 1007, "", 0));
        AdhanScheduler.prefs(c).edit().remove("azkar_shown").remove("azkar_later").remove("azkar_later_k").apply();
    }

    private static PendingIntent fire(Context c, int code, String k, long at) {
        Intent i = new Intent(c, AdhanReceiver.class).setAction(ACTION).setData(Uri.parse("zakkerni://azkar/" + code)).putExtra("k", k).putExtra("at", at);
        return PendingIntent.getBroadcast(c, code, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    /** Arms the next reminder (and again one that was put off, e.g. after a restart). */
    static void arm(Context c) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am == null || AdhanScheduler.quranOnly(c)) return;
        SharedPreferences p = AdhanScheduler.prefs(c);
        long now = System.currentTimeMillis(), best = Long.MAX_VALUE; String k = "";
        try {
            JSONArray a = new JSONObject(p.getString(KEY, "{}")).optJSONArray("list");
            for (int i = 0; a != null && i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                long t = o.getLong("t");
                if (t > now + 1500 && t < best) { best = t; k = o.getString("k"); }
            }
        } catch (Exception ignored) { }
        if (k.isEmpty()) am.cancel(fire(c, 1006, "", 0));
        else AdhanScheduler.setClock(c, am, best, fire(c, 1006, k, best));
        long l = p.getLong("azkar_later", 0);
        if (l > now + 1500) AdhanScheduler.setClock(c, am, l, fire(c, 1007, p.getString("azkar_later_k", ""), l));
    }

    static void onAlarm(Context c, Intent i) {
        String k = i.getStringExtra("k");
        long late = System.currentTimeMillis() - i.getLongExtra("at", System.currentTimeMillis());
        if (i.getLongExtra("at", 0) == AdhanScheduler.prefs(c).getLong("azkar_later", -1))   // another reminder must not drop one that was put off
            AdhanScheduler.prefs(c).edit().remove("azkar_later").remove("azkar_later_k").apply();
        if (k != null && !k.isEmpty()) {
            AdhanLog.add(c, "وصل تذكير " + (isZikr(k) ? "أذكار " + word(k) : title(k)) + (late > 60_000 ? " متأخرًا " + (late / 60_000) + " دقيقة" : " في موعده"));
            if (late < ("suhoor".equals(k) ? 15 : "third".equals(k) ? 60 : "kahf".equals(k) ? 240 : "zakat".equals(k) ? 720 : 90) * 60_000L) { show(c, k); arm(c); sound(c); return; }   // still worth saying an hour late, unlike an adhan
        }
        arm(c);
    }

    static void later(Context c, Intent i) {
        String k = i.getStringExtra("k");
        if (k == null || isZikr(k)) clear(c);
        if (k == null || k.isEmpty()) return;
        if (!isZikr(k)) { NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE); if (nm != null) nm.cancel(ID_OTHER); }
        AdhanScheduler.prefs(c).edit().putLong("azkar_later", System.currentTimeMillis() + 3_600_000L).putString("azkar_later_k", k).apply();
        arm(c);
    }

    private static boolean isZikr(String k) { return "morning".equals(k) || "evening".equals(k) || "sleep".equals(k); }

    private static String title(String k) {
        return "zakat".equals(k) ? "موعد زكاتك" : "suhoor".equals(k) ? "وقت السحور" : "kahf".equals(k) ? "سورة الكهف" : "duha".equals(k) ? "وقت الضحى" : "third".equals(k) ? "الثلث الأخير من الليل" : "وقت أذكار " + word(k);
    }

    private static String text(String k) {
        return "zakat".equals(k) ? "اكتمل الحول اليوم، اضغط لتحسب زكاتك" : "suhoor".equals(k) ? "اقترب أذان الفجر" : "kahf".equals(k) ? "اليوم الجمعة، اضغط لتبدأ القراءة" : "duha".equals(k) ? "دخل وقت صلاة الضحى" : "third".equals(k) ? "وقت القيام والدعاء والاستغفار" : "اضغط لتبدأ القراءة";
    }

    private static String word(String k) { return "morning".equals(k) ? "الصباح" : "evening".equals(k) ? "المساء" : "النوم"; }

    /** "" is the phone's own sound, by the channel; otherwise the channel is silent and the chosen tone is played here (not on the main thread). */
    private static String tone(Context c) {
        String t = AdhanScheduler.prefs(c).getString("rem_tone", "");
        return t.startsWith("file:") && !new java.io.File(Uri.parse(t).getPath()).exists() ? "" : t;
    }
    static void sound(Context c) {
        String t = tone(c);
        if (!t.isEmpty() && !t.equals("none")) AdhanScheduler.playShort(c, t, 8000);
    }

    static void show(Context c, String k) {
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        final boolean own = !tone(c).isEmpty();
        final String channel = own ? CHANNEL + "_q" : CHANNEL;
        if (Build.VERSION.SDK_INT >= 26 && nm.getNotificationChannel(channel) == null) {
            NotificationChannel ch = new NotificationChannel(channel, L.t(own ? "تذكير الأذكار بنغمتك" : "تذكير الأذكار"), NotificationManager.IMPORTANCE_HIGH);
            if (own) ch.setSound(null, null);
            ch.setDescription(L.t("أذكار الصباح والمساء والنوم في وقتها"));
            ch.enableVibration(true);
            nm.createNotificationChannel(ch);
        }
        boolean zikr = isZikr(k), read = zikr || "kahf".equals(k);   // read: something to open and read, so it can be put off
        int n = "morning".equals(k) ? 1 : "evening".equals(k) ? 2 : "suhoor".equals(k) ? 4 : "kahf".equals(k) ? 5 : "duha".equals(k) ? 6 : "third".equals(k) ? 7 : "zakat".equals(k) ? 8 : 3;
        PendingIntent open = PendingIntent.getActivity(c, 60 + n, new Intent(c, MainActivity.class).setData(Uri.parse("zakkerni://open/" + k)).putExtra("go", "suhoor".equals(k) ? "ramadan" : read || "zakat".equals(k) ? k : "adhan")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        PendingIntent later = PendingIntent.getBroadcast(c, 70 + n, new Intent(c, AdhanReceiver.class).setAction(ACTION_LATER).setData(Uri.parse("zakkerni://later/" + k)).putExtra("k", k),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(c, channel)
                : new Notification.Builder(c).setPriority(Notification.PRIORITY_HIGH).setDefaults(own ? Notification.DEFAULT_VIBRATE : Notification.DEFAULT_ALL);
        b.setSmallIcon(R.drawable.ic_stat_zal).setColor(Color.parseColor("#7137A8"))
                .setContentTitle(L.t(title(k)))
                .setContentText(L.t(text(k)))
                .setContentIntent(open).setAutoCancel(true)
                .setTimeoutAfter("zakat".equals(k) ? 24 * 3_600_000L : !read ? 3_600_000L : 4 * 3_600_000L)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setCategory(Notification.CATEGORY_REMINDER);
        if (read) b.addAction(new Notification.Action.Builder(null, L.t("ابدأ"), open).build())
                .addAction(new Notification.Action.Builder(null, L.t("بعد ساعة"), later).build());
        if (zikr) AdhanScheduler.prefs(c).edit().putString("azkar_shown", k).apply();
        try { nm.notify(zikr ? ID : ID_OTHER, b.build()); } catch (SecurityException ignored) { }
    }
}
