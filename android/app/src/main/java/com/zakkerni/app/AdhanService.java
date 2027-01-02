package com.zakkerni.app;

import android.app.Notification;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.content.res.AssetFileDescriptor;
import android.graphics.Color;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.media.VolumeProvider;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.os.Build;
import android.os.IBinder;
import android.os.PowerManager;

/**
 * Plays the adhan. Locked phone → full-screen AdhanActivity (screen turns on);
 * phone in use → heads-up banner. Volume keys or the stop button end it.
 * Afterwards: optional silent mode for the chosen minutes.
 */
public class AdhanService extends Service {
    static final String ACTION_STOP = "com.zakkerni.app.STOP_ADHAN";
    static final String ACTION_DONE = "com.zakkerni.app.ADHAN_DONE";
    private static final int NOTIF_ID = 77;

    static volatile boolean running = false;
    static String curName = "", curTime = "";

    private MediaPlayer player;
    private MediaSession session;
    private PowerManager.WakeLock screenLock;
    private int savedAlarmVol = -1;
    private boolean finished = false;

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_STOP.equals(intent.getAction())) {
            stopSelf();
            return START_NOT_STICKY;
        }
        String name = intent != null ? intent.getStringExtra("name") : null;
        String time = intent != null ? intent.getStringExtra("time") : null;
        String file = intent != null ? intent.getStringExtra("file") : null;
        if (name == null) name = "الصلاة";
        if (time == null) time = "";
        if (file == null || file.contains("..")) file = "adhan.mp3";
        curName = name; curTime = time; running = true;

        AdhanScheduler.createChannels(this);
        // auto: full screen when locked / screen off, top banner while the phone is in use · always: full screen both ways · banner: never full screen
        // decided here and not by the system: vivo opens every full-screen intent, even on an unlocked phone
        String mode = AdhanScheduler.prefs(this).getString("fullmode", AdhanScheduler.prefs(this).getBoolean(AdhanScheduler.KEY_FULL, true) ? "auto" : "banner");
        boolean inUse = inUse();
        boolean full = "always".equals(mode) || ("auto".equals(mode) && !inUse);
        boolean bar = inUse && !full && AdhanBanner.show(this, name, time);   // our own banner; without the overlay permission the system's heads-up is used

        Intent fs = new Intent(this, AdhanActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_USER_ACTION);
        PendingIntent fullPi = PendingIntent.getActivity(this, 4, fs, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        PendingIntent stop = PendingIntent.getService(this, 1,
                new Intent(this, AdhanService.class).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE);

        Notification.Builder b = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(this, AdhanScheduler.CHANNEL)
                : new Notification.Builder(this).setPriority(Notification.PRIORITY_MAX);
        b.setSmallIcon(R.drawable.ic_stat_zal)
                .setColor(Color.parseColor("#7137A8"))
                .setContentTitle(L.t(AdhanBanner.line(name)))
                .setContentText(L.t((time.isEmpty() ? "" : time + " — ") + "اضغط إيقاف أو زر الصوت لإسكات الأذان"))
                .setContentIntent(fullPi)
                .setOngoing(true)
                .setCategory(Notification.CATEGORY_ALARM)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .addAction(new Notification.Action.Builder(null, L.t("إيقاف الأذان"), stop).build());
        if (full) b.setFullScreenIntent(fullPi, true);
        if (bar && Build.VERSION.SDK_INT >= 26) b.setGroup("adhan").setGroupAlertBehavior(Notification.GROUP_ALERT_SUMMARY);   // stays in the shade, no second banner
        Notification n = b.build();
        try {
            boolean ov = Build.VERSION.SDK_INT < 23 || android.provider.Settings.canDrawOverlays(this);
            AdhanLog.add(this, "عرض الأذان: " + mode + (inUse ? " — الجوال مفتوح" : " — الجوال مقفول") + (full ? " — شاشة كاملة" : bar ? " — شريط علوي" : " — إشعار") + " — فوق التطبيقات: " + (ov ? "مسموح" : "غير مسموح"));
        } catch (Exception ignored) { }
        if ("always".equals(mode)) {
            try {
                android.app.KeyguardManager km = (android.app.KeyguardManager) getSystemService(KEYGUARD_SERVICE);
                if (km == null || !km.isKeyguardLocked()) startActivity(fs);   // phone in use: open the full screen too
            } catch (Exception ignored) { }
        }

        if (Build.VERSION.SDK_INT >= 29) startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
        else startForeground(NOTIF_ID, n);

        wakeScreen();
        startVolumeKeyStop();
        startFlipStop();
        play(file);
        return START_NOT_STICKY;
    }

    /** Screen on and unlocked: somebody is using the phone. */
    private boolean inUse() {
        try {
            android.app.KeyguardManager km = (android.app.KeyguardManager) getSystemService(KEYGUARD_SERVICE);
            PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
            return pm != null && pm.isInteractive() && (km == null || !km.isKeyguardLocked());
        } catch (Exception e) { return false; }
    }

    /** Turn the screen on for the adhan. */
    @SuppressWarnings("deprecation")
    private void wakeScreen() {
        try {
            PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
            if (pm == null) return;
            screenLock = pm.newWakeLock(PowerManager.SCREEN_BRIGHT_WAKE_LOCK | PowerManager.ACQUIRE_CAUSES_WAKEUP
                    | PowerManager.ON_AFTER_RELEASE, "zakkerni:adhan");
            screenLock.acquire(15_000);
        } catch (Exception ignored) { }
    }

    private android.hardware.SensorManager sensors;
    private android.hardware.SensorEventListener flipL;

    /** Turning the phone face-down stops the adhan (setting "flipstop", default on). */
    private void startFlipStop() {
        if (!AdhanScheduler.prefs(this).getBoolean("flipstop", true)) return;
        try {
            sensors = (android.hardware.SensorManager) getSystemService(Context.SENSOR_SERVICE);
            android.hardware.Sensor acc = sensors == null ? null : sensors.getDefaultSensor(android.hardware.Sensor.TYPE_ACCELEROMETER);
            if (acc == null) return;
            final long t0 = System.currentTimeMillis();
            final long[] since = {0};
            flipL = new android.hardware.SensorEventListener() {
                @Override public void onSensorChanged(android.hardware.SensorEvent e) {
                    long now = System.currentTimeMillis();
                    if (now - t0 < 1500) return;
                    if (e.values[2] < -7f) { if (since[0] == 0) since[0] = now; else if (now - since[0] > 400) { AdhanLog.add(AdhanService.this, "أُوقف الأذان بقلب الجوال"); stopSelf(); } }
                    else since[0] = 0;
                }
                @Override public void onAccuracyChanged(android.hardware.Sensor s, int a) { }
            };
            sensors.registerListener(flipL, acc, android.hardware.SensorManager.SENSOR_DELAY_NORMAL);
        } catch (Exception ignored) { }
    }

    /** Volume up / down stops the adhan (screen on or off, phone locked or not). */
    private void startVolumeKeyStop() {
        try {
            session = new MediaSession(this, "zakkerni-adhan");
            session.setPlaybackToRemote(new VolumeProvider(VolumeProvider.VOLUME_CONTROL_RELATIVE, 100, 50) {
                @Override public void onAdjustVolume(int direction) { if (direction != 0) stopSelf(); }
            });
            session.setCallback(new MediaSession.Callback() {
                @Override public void onPause() { stopSelf(); }
                @Override public void onStop() { stopSelf(); }
            });
            session.setPlaybackState(new PlaybackState.Builder()
                    .setActions(PlaybackState.ACTION_PAUSE | PlaybackState.ACTION_STOP)
                    .setState(PlaybackState.STATE_PLAYING, 0, 1f).build());
            session.setActive(true);
        } catch (Exception ignored) { }
    }

    private android.media.AudioFocusRequest focus;
    private final AudioManager.OnAudioFocusChangeListener focusL = change -> { };   // the adhan goes on to its end, whoever asks for the sound
    private final android.os.Handler quietH = new android.os.Handler(android.os.Looper.getMainLooper());
    private static final String KEY_MUTED = "adhan_muted_music";

    /** Any other sound or video pauses until the adhan ends, then goes on by itself: the system asks the other apps to pause and tells them when they may
        continue. What is still heard after that (an app that does not listen) has its volume muted until the end. A call is left alone. */
    @SuppressWarnings("deprecation")
    private void quietOthers() {
        AudioManager au = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
        if (au == null) return;
        boolean was = au.isMusicActive();
        if (au.getMode() == AudioManager.MODE_NORMAL) {
            try {
                if (Build.VERSION.SDK_INT >= 26) {
                    focus = new android.media.AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)
                            .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                            .setOnAudioFocusChangeListener(focusL, quietH).build();
                    au.requestAudioFocus(focus);
                } else au.requestAudioFocus(focusL, AudioManager.STREAM_ALARM, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE);
                if (was) AdhanLog.add(this, "طُلب إيقاف الصوت الشغّال حتى ينتهي الأذان");
            } catch (Exception ignored) { }
        }
        quietH.postDelayed(new Runnable() {
            @Override public void run() {
                if (finished) return;
                try {
                    if (au.getMode() == AudioManager.MODE_NORMAL && au.isMusicActive() && !au.isStreamMute(AudioManager.STREAM_MUSIC)) {
                        AdhanScheduler.prefs(AdhanService.this).edit().putBoolean(KEY_MUTED, true).commit();
                        au.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_MUTE, 0);
                        AdhanLog.add(AdhanService.this, "تطبيق لم يتوقف، فكُتم صوته حتى ينتهي الأذان");
                    }
                } catch (Exception ignored) { }
                quietH.postDelayed(this, 1000);
            }
        }, 1500);
    }

    /** Gives the sound back. Also called when the app opens, in case the phone closed the adhan before it could do so. */
    static void unmute(Context c) {
        try {
            if (!AdhanScheduler.prefs(c).getBoolean(KEY_MUTED, false)) return;
            AudioManager au = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
            au.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_UNMUTE, 0);
            AdhanScheduler.prefs(c).edit().putBoolean(KEY_MUTED, false).apply();
        } catch (Exception ignored) { }
    }

    @SuppressWarnings("deprecation")
    private void letOthers() {
        quietH.removeCallbacksAndMessages(null);
        unmute(this);
        AudioManager au = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
        if (au == null) return;
        try { if (Build.VERSION.SDK_INT >= 26) { if (focus != null) au.abandonAudioFocusRequest(focus); } else au.abandonAudioFocus(focusL); } catch (Exception ignored) { }
        focus = null;
    }

    /** "user:myAdhan" = the user's own file, otherwise one of the app's. A missing one is replaced by the app's adhan. */
    private void source(String file) throws Exception {
        if (file.startsWith("user:")) {
            java.io.File f = AdhanScheduler.userTone(this, file.substring(5));
            if (f.length() > 0) { try (java.io.FileInputStream in = new java.io.FileInputStream(f)) { player.setDataSource(in.getFD()); } return; }
            file = file.endsWith("Fajr") ? "adhan-fajr.mp3" : "adhan.mp3";
        }
        if (file.endsWith("-takbir.mp3")) file = "adhan-takbir.mp3";
        AssetFileDescriptor afd;
        try { afd = getAssets().openFd("www/" + file); }
        catch (Exception missing) { afd = getAssets().openFd("www/adhan.mp3"); }
        player.setDataSource(afd.getFileDescriptor(), afd.getStartOffset(), afd.getLength());
        afd.close();
    }

    private void play(String file) {
        release();
        try {
            AudioManager au = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
            int pct = AdhanScheduler.prefs(this).getInt(AdhanScheduler.KEY_VOL, 75);
            if (au != null) {
                savedAlarmVol = au.getStreamVolume(AudioManager.STREAM_ALARM);
                int max = au.getStreamMaxVolume(AudioManager.STREAM_ALARM);
                try { au.setStreamVolume(AudioManager.STREAM_ALARM, Math.max(1, Math.round(max * pct / 100f)), 0); } catch (Exception ignored) { }
            }
            player = new MediaPlayer();
            player.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build());
            source(file);
            player.setWakeMode(this, PowerManager.PARTIAL_WAKE_LOCK);
            player.setOnCompletionListener(mp -> stopSelf());
            try { player.prepare(); }
            catch (Exception bad) {   // the user's file cannot be played: the adhan is still heard, in the app's voice
                if (!file.startsWith("user:")) throw bad;
                AdhanLog.add(this, "تعذّر تشغيل ملف المستخدم، واستُخدم أذان التطبيق");
                player.reset();
                player.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build());
                player.setWakeMode(this, PowerManager.PARTIAL_WAKE_LOCK);
                source(file.endsWith("Fajr") ? "adhan-fajr.mp3" : "adhan.mp3");
                player.prepare();
            }
            letOthers(); quietOthers();
            player.start();
            AdhanLog.add(this, "بدأ تشغيل الأذان (" + file + ")");
        } catch (Exception e) {
            AdhanLog.add(this, "فشل تشغيل الأذان: " + e.getClass().getSimpleName() + " " + e.getMessage());
            stopSelf();
        }
    }

    private void release() {
        if (player != null) {
            try { player.stop(); } catch (Exception ignored) { }
            player.release();
            player = null;
        }
    }

    @Override
    public void onDestroy() {
        if (!finished) {
            finished = true;
            release();
            if (sensors != null && flipL != null) { try { sensors.unregisterListener(flipL); } catch (Exception ignored) { } }
            if (session != null) { try { session.setActive(false); session.release(); } catch (Exception ignored) { } }
            if (screenLock != null && screenLock.isHeld()) { try { screenLock.release(); } catch (Exception ignored) { } }
            AudioManager au = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
            if (au != null && savedAlarmVol >= 0) { try { au.setStreamVolume(AudioManager.STREAM_ALARM, savedAlarmVol, 0); } catch (Exception ignored) { } }
            letOthers();
            running = false;
            AdhanBanner.hide();
            sendBroadcast(new Intent(ACTION_DONE).setPackage(getPackageName()));
        }
        if (Build.VERSION.SDK_INT >= 24) stopForeground(STOP_FOREGROUND_REMOVE);
        else stopForeground(true);
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) { return null; }
}
