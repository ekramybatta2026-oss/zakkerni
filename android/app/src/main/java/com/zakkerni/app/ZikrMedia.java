package com.zakkerni.app;

import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Color;
import android.media.MediaMetadata;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.os.Build;

/** A media card (lock screen / pull-down media player) for the azkar recordings played inside the web page. */
final class ZikrMedia {
    private static final int NID = 91;
    private static final String ACT = "com.zakkerni.app.ZIKR_MEDIA";
    private static MediaSession ms;
    private static boolean reg;

    private static void cmd(String c) {
        MainActivity a = MainActivity.current;
        if (a == null || a.webView() == null) return;
        a.runOnUiThread(() -> a.webView().evaluateJavascript("window.onZikrMedia && window.onZikrMedia('" + c + "')", null));
    }

    static void update(Context c, boolean playing, String title) {
        Context app = c.getApplicationContext();
        if (ms == null) {
            ms = new MediaSession(app, "zakkerni-zikr");
            ms.setCallback(new MediaSession.Callback() {
                @Override public void onPlay() { cmd("play"); }
                @Override public void onPause() { cmd("pause"); }
                @Override public void onStop() { cmd("stop"); }
            });
        }
        if (!reg) {
            reg = true;
            IntentFilter f = new IntentFilter(ACT);
            BroadcastReceiver r = new BroadcastReceiver() {
                @Override public void onReceive(Context x, Intent i) { cmd(i.getStringExtra("c")); }
            };
            if (Build.VERSION.SDK_INT >= 33) app.registerReceiver(r, f, Context.RECEIVER_NOT_EXPORTED);
            else app.registerReceiver(r, f);
        }
        ms.setMetadata(new MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE, title).putString(MediaMetadata.METADATA_KEY_ARTIST, "ذَكِّروني").build());
        ms.setPlaybackState(new PlaybackState.Builder()
                .setActions(PlaybackState.ACTION_PLAY | PlaybackState.ACTION_PAUSE | PlaybackState.ACTION_PLAY_PAUSE | PlaybackState.ACTION_STOP)
                .setState(playing ? PlaybackState.STATE_PLAYING : PlaybackState.STATE_PAUSED, PlaybackState.PLAYBACK_POSITION_UNKNOWN, 1f).build());
        ms.setActive(true);
        PlayerService.createChannel(app);
        PendingIntent open = PendingIntent.getActivity(app, 70, new Intent(app, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        PendingIntent tg = PendingIntent.getBroadcast(app, 71, new Intent(ACT).setPackage(app.getPackageName()).putExtra("c", playing ? "pause" : "play"), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        PendingIntent st = PendingIntent.getBroadcast(app, 72, new Intent(ACT).setPackage(app.getPackageName()).putExtra("c", "stop"), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(app, PlayerService.CH) : new Notification.Builder(app);
        b.setSmallIcon(R.drawable.ic_stat_zal).setColor(Color.parseColor("#7137A8")).setContentTitle(L.t(title)).setContentText(L.t("ذَكِّروني"))
                .setContentIntent(open).setDeleteIntent(st).setOngoing(playing).setShowWhen(false).setOnlyAlertOnce(true)
                .setVisibility(Notification.VISIBILITY_PUBLIC).setCategory(Notification.CATEGORY_TRANSPORT)
                .addAction(new Notification.Action.Builder(android.graphics.drawable.Icon.createWithResource(app, playing ? R.drawable.ic_p_pause : R.drawable.ic_p_play), L.t(playing ? "إيقاف مؤقت" : "تشغيل"), tg).build())
                .setStyle(new Notification.MediaStyle().setMediaSession(ms.getSessionToken()).setShowActionsInCompactView(0))
                .setLargeIcon(WidgetRenderer.fallbackArt(app));
        if (NotifCard.use()) {
            b.setActions(); b.setLargeIcon((android.graphics.Bitmap) null);
            NotifCard.apply(app, b, L.t(title), L.t("ذَكِّروني"), playing, null, tg, null);
        }
        try { ((NotificationManager) app.getSystemService(Context.NOTIFICATION_SERVICE)).notify(NID, b.build()); } catch (Exception ignored) { }
    }

    static void clear(Context c) {
        try { if (ms != null) { ms.setActive(false); ms.release(); ms = null; } } catch (Exception ignored) { }
        try { ((NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE)).cancel(NID); } catch (Exception ignored) { }
    }
}
