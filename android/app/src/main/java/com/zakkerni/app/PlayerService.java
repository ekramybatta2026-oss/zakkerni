package com.zakkerni.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.ContentUris;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.MediaMetadata;
import android.media.MediaPlayer;
import android.media.audiofx.Equalizer;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.provider.MediaStore;
import android.util.Base64;
import android.util.Size;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Background music/audio player for the phone's own audio files. */
public class PlayerService extends Service implements MediaPlayer.OnPreparedListener, MediaPlayer.OnCompletionListener, MediaPlayer.OnErrorListener {
    static final String A_QUEUE = "z.player.QUEUE", A_TOGGLE = "z.player.TOGGLE", A_PLAY = "z.player.PLAY", A_PAUSE = "z.player.PAUSE",
            A_NEXT = "z.player.NEXT", A_PREV = "z.player.PREV", A_STOP = "z.player.STOP", A_SEEK = "z.player.SEEK",
            A_SHUFFLE = "z.player.SHUFFLE", A_REPEAT = "z.player.REPEAT", A_SPEED = "z.player.SPEED", A_SLEEP = "z.player.SLEEP",
            A_EQ = "z.player.EQ", A_JUMP = "z.player.JUMP", A_SHUFFLE_T = "z.player.SHUFFLE_T", A_REPEAT_C = "z.player.REPEAT_C", A_SLEEP_C = "z.player.SLEEP_C";
    static final String PREFS = "zakkerni_player", CH = "player_v3";
    static final int NID = 90;

    static PlayerService inst;

    private MediaPlayer mp;
    private MediaSession ms;
    private Equalizer eq;
    private AudioManager am;
    private AudioFocusRequest focusReq;
    private final Handler h = new Handler(Looper.getMainLooper());

    private long[] queue = new long[0];
    private List<Integer> order = new ArrayList<>();
    private int idx = 0, eqPreset = -1;
    int repeat = 0;
    boolean shuffle = false;
    private boolean prepared = false, wantPlay = false, foreground = false;
    private float speed = 1f;
    private long pendingSeek = 0;
    private boolean held = false;   // stopped by a phone call: goes on after it
    private int quiet = 0;
    long sleepAt = 0;
    boolean sleepEnd = false;
    String title = "", artist = "";
    private long curId = -1, duration = 0;
    Bitmap art;
    private String artB64 = "";

    /* ---------- lifecycle ---------- */
    @Override
    public void onCreate() {
        super.onCreate();
        inst = this;
        am = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
        mp = new MediaPlayer();
        mp.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build());
        mp.setWakeMode(this, PowerManager.PARTIAL_WAKE_LOCK);
        mp.setOnPreparedListener(this);
        mp.setOnCompletionListener(this);
        mp.setOnErrorListener(this);
        ms = new MediaSession(this, "zakkerni-player");
        ms.setCallback(new MediaSession.Callback() {
            @Override public void onPlay() { play(); }
            @Override public void onPause() { pause(); }
            @Override public void onSkipToNext() { next(false); }
            @Override public void onSkipToPrevious() { prev(); }
            @Override public void onSeekTo(long pos) { seek(pos); }
            @Override public void onStop() { stopAll(); }
        });
        try { ms.setSessionActivity(PendingIntent.getActivity(this, 69, new Intent(this, MainActivity.class).putExtra("go", "player").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE)); } catch (Exception ignored) { }
        ms.setActive(true);
        restore();
        h.post(ticker);
    }

    @Override
    public int onStartCommand(Intent i, int flags, int startId) {
        String a = i != null ? i.getAction() : null;
        if (i != null && i.getBooleanExtra("fg", false)) goForeground(); // started from widget/notification
        if (a == null) a = "";
        switch (a) {
            case A_QUEUE: setQueue(i.getLongArrayExtra("ids"), i.getIntExtra("start", 0)); break;
            case A_JUMP: jumpTo(i.getIntExtra("pos", 0)); break;
            case A_TOGGLE: if (mp.isPlaying()) pause(); else play(); break;
            case A_PLAY: play(); break;
            case A_PAUSE: pause(); break;
            case A_NEXT: next(false); break;
            case A_PREV: prev(); break;
            case A_SEEK: seek(i.getLongExtra("ms", 0)); break;
            case A_SHUFFLE: setShuffle(i.getBooleanExtra("on", false)); break;
            case A_REPEAT: repeat = i.getIntExtra("mode", 0); changed(false); break;
            case A_SPEED: setSpeed(i.getFloatExtra("v", 1f)); break;
            case A_SLEEP: setSleep(i.getIntExtra("min", 0), i.getBooleanExtra("end", false)); break;
            case A_EQ: setEq(i.getIntExtra("preset", -1)); break;
            case A_SHUFFLE_T: setShuffle(!shuffle); toast(shuffle ? "تشغيل عشوائي" : "التشغيل بالترتيب"); break;
            case A_REPEAT_C: repeat = (repeat + 1) % 3; toast(new String[]{"بدون تكرار", "تكرار القائمة", "تكرار المقطع الحالي"}[repeat]); changed(false); break;
            case A_SLEEP_C: {
                if (queue.length == 0) { toast("شغّل ملفًا أولًا"); break; }
                int[] steps = {30, 60, 0};   // tap: 30 minutes, again: an hour, again: off
                int curMin = sleepAt > 0 ? (int) ((sleepAt - System.currentTimeMillis() + 59_999) / 60_000) : 0;
                int nextMin = sleepAt > 0 ? 0 : 30;
                for (int k = 0; k < steps.length; k++) if (sleepAt > 0 && curMin <= steps[k]) { nextMin = steps[(k + 1) % steps.length]; break; }
                setSleep(nextMin, false);
                toast(nextMin > 0 ? WidgetRenderer.digits(this, "مؤقت النوم: " + nextMin + " دقيقة") : "تم إلغاء مؤقت النوم");
                break;
            }
            case A_STOP: stopAll(); return START_NOT_STICKY;
        }
        if (queue.length == 0 && foreground && !mp.isPlaying()) { stopFg(true); stopSelf(); }
        return START_NOT_STICKY;
    }

    @Override
    public void onDestroy() {
        save();
        h.removeCallbacksAndMessages(null);
        try { if (eq != null) eq.release(); } catch (Exception ignored) { }
        try { mp.release(); } catch (Exception ignored) { }
        try { ms.release(); } catch (Exception ignored) { }
        abandonFocus();
        inst = null;
        pushState();
        PlayerWidget.update(this);
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent intent) { return null; }

    /* ---------- queue ---------- */
    private void setQueue(long[] ids, int start) {
        if (ids == null || ids.length == 0) return;
        queue = ids;
        buildOrder(Math.max(0, Math.min(start, ids.length - 1)));
        pendingSeek = 0;
        load(true);
    }

    private void buildOrder(int startTrack) {
        order = new ArrayList<>();
        for (int k = 0; k < queue.length; k++) order.add(k);
        if (shuffle) {
            order.remove(Integer.valueOf(startTrack));
            Collections.shuffle(order);
            order.add(0, startTrack);
            idx = 0;
        } else idx = startTrack;
    }

    private void setShuffle(boolean on) {
        int cur = order.isEmpty() ? 0 : order.get(Math.min(idx, order.size() - 1));
        shuffle = on;
        if (queue.length > 0) buildOrder(cur);
        changed(false);
    }

    private void jumpTo(int queuePos) {
        if (queue.length == 0) return;
        buildOrder(Math.max(0, Math.min(queuePos, queue.length - 1)));
        pendingSeek = 0;
        load(true);
    }

    /** Puts a file right after the one that is playing. */
    void playNext(long id) {
        if (queue.length == 0) { setQueue(new long[]{id}, 0); return; }
        queue = java.util.Arrays.copyOf(queue, queue.length + 1);
        queue[queue.length - 1] = id;
        order.add(Math.min(idx + 1, order.size()), queue.length - 1);
        changed(false);
    }

    /** The file was deleted: take it out of the queue; if it was the current one, go on to the next. */
    void drop(long id) {
        if (queue.length == 0) return;
        boolean cur = id == curId, was = isPlaying();
        List<Integer> keep = new ArrayList<>();
        int at = 0;
        for (int k = 0; k < order.size(); k++) {
            if (queue[order.get(k)] == id) continue;
            if (k < idx) at++;
            keep.add(order.get(k));
        }
        if (keep.size() == order.size()) return;
        if (keep.isEmpty()) { curId = -1; title = ""; artist = ""; stopAll(); changed(false); return; }
        order = keep;
        idx = Math.min(at, order.size() - 1);
        if (cur) { pendingSeek = 0; load(was); } else changed(false);
    }

    void renamed(long id) { if (id == curId) { readMeta(id); changed(true); } }

    /* ---------- playback ---------- */
    private void load(boolean play) {
        if (queue.length == 0 || order.isEmpty()) return;
        idx = Math.max(0, Math.min(idx, order.size() - 1));
        curId = queue[order.get(idx)];
        prepared = false;
        wantPlay = play;
        readMeta(curId);
        try {
            mp.reset();
            mp.setDataSource(this, ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, curId));
            mp.prepareAsync();
        } catch (Exception e) { h.postDelayed(() -> next(true), 300); }
        changed(true);
    }

    @Override
    public void onPrepared(MediaPlayer p) {
        prepared = true;
        duration = p.getDuration();
        applyEq();
        if (pendingSeek > 0 && pendingSeek < duration) p.seekTo((int) pendingSeek);
        pendingSeek = 0;
        if (wantPlay) play(); else changed(false);
    }

    @Override
    public void onCompletion(MediaPlayer p) {
        if (sleepEnd) { sleepEnd = false; sleepAt = 0; pause(); p.seekTo(0); return; }
        if (repeat == 2) { p.seekTo(0); p.start(); return; }
        next(true);
    }

    @Override
    public boolean onError(MediaPlayer p, int what, int extra) {
        h.postDelayed(() -> next(true), 500);
        return true;
    }

    void play() {
        if (queue.length == 0) { held = false; return; }
        if (!prepared) { held = false; wantPlay = true; if (curId < 0) load(true); return; }
        if (!requestFocus()) { AdhanLog.add(this, "المشغّل: لم يُمنح تركيز الصوت"); return; }
        try {
            if (Build.VERSION.SDK_INT >= 23 && Math.abs(speed - 1f) > 0.01f) mp.setPlaybackParams(mp.getPlaybackParams().setSpeed(speed));
            mp.setVolume(1f, 1f);
            mp.start();
        } catch (Exception ignored) { }
        held = false;
        goForeground();
        try { ms.setActive(true); } catch (Exception ignored) { }
        changed(false);
    }

    void pause() {
        try { if (mp.isPlaying()) mp.pause(); } catch (Exception ignored) { }
        wantPlay = false; held = false;
        stopFg(false);
        changed(false);
        save();
    }

    void next(boolean auto) {
        if (queue.length == 0) return;
        if (idx + 1 < order.size()) idx++;
        else if (repeat == 1 || !auto) { if (shuffle) buildOrder(order.get(0)); idx = 0; }
        else { pause(); try { mp.seekTo(0); } catch (Exception ignored) { } return; }
        pendingSeek = 0;
        load(true);
    }

    void prev() {
        if (queue.length == 0) return;
        if (prepared && mp.getCurrentPosition() > 3000) { seek(0); return; }
        idx = idx > 0 ? idx - 1 : (repeat == 1 ? order.size() - 1 : 0);
        pendingSeek = 0;
        load(true);
    }

    void seek(long ms) {
        if (prepared) { try { mp.seekTo((int) ms); } catch (Exception ignored) { } }
        else pendingSeek = ms;
        changed(false);
    }

    private void setSpeed(float v) {
        speed = Math.max(0.5f, Math.min(2f, v));
        if (prepared && Build.VERSION.SDK_INT >= 23) {
            boolean was = mp.isPlaying();
            try { mp.setPlaybackParams(mp.getPlaybackParams().setSpeed(speed)); } catch (Exception ignored) { }
            if (!was) try { mp.pause(); } catch (Exception ignored) { }
        }
        changed(false);
    }

    /* ---------- sleep timer (fades out over the last 15 s) ---------- */
    private void setSleep(int min, boolean endOfTrack) {
        sleepEnd = endOfTrack;
        sleepAt = min > 0 ? System.currentTimeMillis() + min * 60_000L : 0;
        try { mp.setVolume(1f, 1f); } catch (Exception ignored) { }
        changed(false);
    }

    private int tick5 = 0;
    private final Runnable ticker = new Runnable() {
        @Override public void run() {
            if (sleepAt > 0) {
                long left = sleepAt - System.currentTimeMillis();
                if (left <= 0) {
                    sleepAt = 0;
                    pause();
                    try { mp.setVolume(1f, 1f); } catch (Exception ignored) { }
                } else if (left < 15_000 && mp.isPlaying()) {
                    float v = left / 15_000f;
                    try { mp.setVolume(v, v); } catch (Exception ignored) { }
                }
            }
            if (mp != null && mp.isPlaying()) { pushState(); updateSessionState(); if (++tick5 % 5 == 0) PlayerWidget.update(PlayerService.this); }
            h.postDelayed(this, 1000);
        }
    };

    /* ---------- equalizer ---------- */
    private void setEq(int preset) {
        eqPreset = preset;
        applyEq();
        save();
        changed(false);
    }

    private void applyEq() {
        try {
            if (eqPreset < 0) { if (eq != null) eq.setEnabled(false); return; }
            if (eq == null) eq = new Equalizer(0, mp.getAudioSessionId());
            if (eqPreset < eq.getNumberOfPresets()) { eq.usePreset((short) eqPreset); eq.setEnabled(true); }
        } catch (Exception ignored) { }
    }

    static String eqPresets(Context c) {
        StringBuilder b = new StringBuilder("[");
        Equalizer e = null;
        MediaPlayer tmp = null;
        try {
            int session = inst != null ? inst.mp.getAudioSessionId() : (tmp = new MediaPlayer()).getAudioSessionId();
            e = new Equalizer(0, session);
            for (short i = 0; i < e.getNumberOfPresets(); i++) {
                if (i > 0) b.append(',');
                b.append(JSONObject.quote(e.getPresetName(i)));
            }
        } catch (Exception ignored) { }
        finally { if (e != null && inst == null) e.release(); if (tmp != null) tmp.release(); }
        return b.append(']').toString();
    }

    /* ---------- audio focus ---------- */
    private final AudioManager.OnAudioFocusChangeListener focusL = change -> {
        if (change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT || (change == AudioManager.AUDIOFOCUS_LOSS && inCall())) hold();
        else if (change == AudioManager.AUDIOFOCUS_LOSS) pause();
        else if (change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK) { try { mp.setVolume(0.3f, 0.3f); } catch (Exception ignored) { } }
        else if (change == AudioManager.AUDIOFOCUS_GAIN) { if (held) play(); else try { mp.setVolume(1f, 1f); } catch (Exception ignored) { } }
    };

    /* ---------- a phone call (or anything else that takes the sound for a while) ----------
       The file waits where it was and goes on by itself afterwards. The service stays in the foreground meanwhile, or the phone could stop it
       during a long call and would not let it start again from the background. */

    private boolean inCall() { return am != null && am.getMode() != AudioManager.MODE_NORMAL; }

    private void hold() {
        boolean was = held || isPlaying() || wantPlay;
        if (!was) { pause(); return; }
        try { if (mp.isPlaying()) mp.pause(); } catch (Exception ignored) { }
        wantPlay = false; held = true; quiet = 0;
        changed(false);
        save();
        h.removeCallbacks(callEnd);
        if (inCall()) h.postDelayed(callEnd, 1000);
    }

    /** Some phones do not give the sound back after a call: once the call has been over for two seconds, ask for it. */
    private final Runnable callEnd = new Runnable() {
        @Override public void run() {
            if (!held) return;
            quiet = inCall() ? 0 : quiet + 1;
            if (quiet >= 2) play();
            if (held) h.postDelayed(this, 1000);
        }
    };

    private boolean requestFocus() {
        if (am == null) return true;
        if (Build.VERSION.SDK_INT >= 26) {
            focusReq = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                    .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build())
                    .setOnAudioFocusChangeListener(focusL).build();
            return am.requestAudioFocus(focusReq) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED;
        }
        return am.requestAudioFocus(focusL, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED;
    }

    private void abandonFocus() {
        if (am == null) return;
        if (Build.VERSION.SDK_INT >= 26 && focusReq != null) am.abandonAudioFocusRequest(focusReq);
        else am.abandonAudioFocus(focusL);
    }

    private void stopAll() {
        pause();
        sleepAt = 0;
        wantPlay = false;
        queue = new long[0];
        try { ms.setActive(false); } catch (Exception ignored) { }
        stopFg(true);
        try { ((NotificationManager) getSystemService(NOTIFICATION_SERVICE)).cancel(NID); } catch (Exception ignored) { }  // pause() re-posts it as a plain notification, so remove it explicitly
        stopSelf();
    }

    @Override
    public void onTaskRemoved(Intent rootIntent) {   // app swiped away from recents: nothing playing means no leftover card
        if (!isPlaying() && !held) stopAll();
        super.onTaskRemoved(rootIntent);
    }

    /* ---------- metadata ---------- */
    private void readMeta(long id) {
        title = ""; artist = ""; art = null; artB64 = "";
        try (Cursor c = getContentResolver().query(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                new String[]{MediaStore.Audio.Media.TITLE, MediaStore.Audio.Media.ARTIST, MediaStore.Audio.Media.DURATION, MediaStore.Audio.Media.ALBUM_ID},
                MediaStore.Audio.Media._ID + "=?", new String[]{String.valueOf(id)}, null)) {
            if (c != null && c.moveToFirst()) {
                title = TrackOps.name(this, id, c.getString(0));
                artist = c.getString(1);
                duration = c.getLong(2);
                if (artist == null || artist.startsWith("<")) artist = "";
                art = loadArt(this, id, c.getLong(3), 600);
            }
        } catch (Exception ignored) { }
        if (art != null) {
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            Bitmap small = Bitmap.createScaledBitmap(art, 160, 160, true);
            small.compress(Bitmap.CompressFormat.JPEG, 80, o);
            artB64 = Base64.encodeToString(o.toByteArray(), Base64.NO_WRAP);
        }
    }

    static Bitmap loadArt(Context c, long id, long albumId, int px) {
        try {
            java.io.File own = TrackOps.cover(c, id);
            if (own.exists()) { Bitmap b = BitmapFactory.decodeFile(own.getPath()); if (b != null) return b; }
            if (Build.VERSION.SDK_INT >= 29) {
                Uri t = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id);
                try { return c.getContentResolver().loadThumbnail(t, new Size(px, px), null); }
                catch (Exception e) {   // the system has no thumbnail: read the picture written inside the file
                    android.media.MediaMetadataRetriever r = new android.media.MediaMetadataRetriever();
                    try {
                        r.setDataSource(c, t);
                        byte[] b = r.getEmbeddedPicture();
                        if (b == null) return null;
                        BitmapFactory.Options o = new BitmapFactory.Options();
                        o.inJustDecodeBounds = true; BitmapFactory.decodeByteArray(b, 0, b.length, o);
                        o.inSampleSize = Math.max(1, Math.min(o.outWidth, o.outHeight) / px); o.inJustDecodeBounds = false;
                        return BitmapFactory.decodeByteArray(b, 0, b.length, o);
                    } finally { r.release(); }
                }
            }
            Uri u = ContentUris.withAppendedId(Uri.parse("content://media/external/audio/albumart"), albumId);
            return BitmapFactory.decodeStream(c.getContentResolver().openInputStream(u));
        } catch (Exception e) { return null; }
    }

    /* ---------- state out (app, widget, notification, lock screen) ---------- */
    private void changed(boolean trackChanged) {
        if (trackChanged) {
            MediaMetadata.Builder m = new MediaMetadata.Builder()
                    .putString(MediaMetadata.METADATA_KEY_TITLE, title)
                    .putString(MediaMetadata.METADATA_KEY_ARTIST, artist)
                    .putLong(MediaMetadata.METADATA_KEY_DURATION, duration);
            android.graphics.Bitmap la = art != null ? art : WidgetRenderer.fallbackArt(this);
            if (la != null) m.putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, la);
            ms.setMetadata(m.build());
        }
        updateSessionState();
        if (foreground || mp.isPlaying()) postNotification();
        pushState();
        PlayerWidget.update(this);
        save();
    }

    private void updateSessionState() {
        long pos = 0;
        try { pos = prepared ? mp.getCurrentPosition() : pendingSeek; } catch (Exception ignored) { }
        ms.setPlaybackState(new PlaybackState.Builder()
                .setActions(PlaybackState.ACTION_PLAY | PlaybackState.ACTION_PAUSE | PlaybackState.ACTION_PLAY_PAUSE
                        | PlaybackState.ACTION_SKIP_TO_NEXT | PlaybackState.ACTION_SKIP_TO_PREVIOUS | PlaybackState.ACTION_SEEK_TO | PlaybackState.ACTION_STOP)
                .setState(isPlaying() ? PlaybackState.STATE_PLAYING : PlaybackState.STATE_PAUSED, pos, isPlaying() ? speed : 0f).build());
    }

    long durationMs() { return duration; }
    long positionMs() { try { return prepared ? mp.getCurrentPosition() : pendingSeek; } catch (Exception e) { return 0; } }
    private void toast(String t) { h.post(() -> android.widget.Toast.makeText(this, L.t(t), android.widget.Toast.LENGTH_SHORT).show()); }

    boolean isPlaying() { try { return mp != null && mp.isPlaying(); } catch (Exception e) { return false; } }

    String stateJson() {
        try {
            JSONObject o = new JSONObject();
            o.put("id", curId); o.put("title", title); o.put("artist", artist);
            o.put("pos", prepared ? mp.getCurrentPosition() : pendingSeek); o.put("dur", duration);
            o.put("playing", isPlaying()); o.put("shuffle", shuffle); o.put("repeat", repeat); o.put("speed", speed);
            o.put("sleepAt", sleepAt); o.put("sleepEnd", sleepEnd); o.put("eq", eqPreset);
            o.put("index", idx); o.put("count", order.size()); o.put("art", artB64);
            return o.toString();
        } catch (Exception e) { return "{}"; }
    }

    private String lastPushedArt = null;
    private void pushState() {
        MainActivity a = MainActivity.current;
        if (a == null) return;
        String js = stateJson();
        if (artB64.equals(lastPushedArt)) js = js.replace("\"art\":\"" + artB64 + "\"", "\"art\":\"=\""); // send art only when it changes
        else lastPushedArt = artB64;
        final String s = js;
        a.runOnUiThread(() -> a.pushPlayer(s));
    }

    /* ---------- notification ---------- */
    private Notification buildNotification() {
        createChannel(this);
        PendingIntent open = PendingIntent.getActivity(this, 60, new Intent(this, MainActivity.class).putExtra("go", "player")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, CH) : new Notification.Builder(this);
        b.setSmallIcon(R.drawable.ic_stat_zal)
                .setColor(getColor(R.color.purple))
                .setContentTitle(L.t(title.isEmpty() ? getString(R.string.app_name) : title))
                .setContentText(L.t(artist))
                .setContentIntent(open)
                .setDeleteIntent(action(A_STOP, 66))
                .setOngoing(isPlaying())
                .setShowWhen(false)
                .setOnlyAlertOnce(true)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .addAction(new Notification.Action.Builder(android.graphics.drawable.Icon.createWithResource(this, R.drawable.ic_p_prev), L.t("السابق"), action(A_PREV, 61)).build())
                .addAction(new Notification.Action.Builder(android.graphics.drawable.Icon.createWithResource(this, isPlaying() ? R.drawable.ic_p_pause : R.drawable.ic_p_play), L.t(isPlaying() ? "إيقاف مؤقت" : "تشغيل"), action(A_TOGGLE, 62)).build())
                .addAction(new Notification.Action.Builder(android.graphics.drawable.Icon.createWithResource(this, R.drawable.ic_p_next), L.t("التالي"), action(A_NEXT, 63)).build());
        b.setCategory(Notification.CATEGORY_TRANSPORT);
        if (AdhanScheduler.playerOnly(this)) {
            // the player app: the plain media card tied to the session, on every make. It is what the phone builds its own player from on the lock
            // screen and in the shade; the drawn card below carries no session, so the phone took it for an ordinary notification
            b.setLargeIcon(art != null ? art : WidgetRenderer.fallbackArt(this));
            if (NotifCard.use()) {   // vivo draws the card itself, to one side: our own contents in it, centred
                String t = L.t(title.isEmpty() ? getString(R.string.app_name) : title), a = L.t(artist == null ? "" : artist);
                b.setActions(act(shuffle ? R.drawable.ic_p_shuffle : R.drawable.ic_p_shuffle_off, "تشغيل عشوائي", A_SHUFFLE_T, 64), act(R.drawable.ic_p_prev, "السابق", A_PREV, 61),
                        act(isPlaying() ? R.drawable.ic_p_pause : R.drawable.ic_p_play, isPlaying() ? "إيقاف مؤقت" : "تشغيل", A_TOGGLE, 62), act(R.drawable.ic_p_next, "التالي", A_NEXT, 63),
                        act(repeat == 2 ? R.drawable.ic_p_repeat_one : repeat == 1 ? R.drawable.ic_p_repeat : R.drawable.ic_p_repeat_off, "التكرار", A_REPEAT_C, 65));
                if (!title.isEmpty()) b.setContentTitle(getString(R.string.app_name)).setContentText(a.isEmpty() ? t : t + " \u2022 " + a);   // the phone writes this one at the side: the names are in the middle already
                NotifCard.media(this, b, ms.getSessionToken(), t, a, isPlaying(), action(A_PREV, 61), action(A_TOGGLE, 62), action(A_NEXT, 63));
            } else b.setStyle(new Notification.MediaStyle().setMediaSession(ms.getSessionToken()).setShowActionsInCompactView(0, 1, 2));
            return b.build();
        }
        if (NotifCard.use()) {
            b.setActions();
            NotifCard.apply(this, b, L.t(title.isEmpty() ? getString(R.string.app_name) : title), L.t(artist == null ? "" : artist), isPlaying(), action(A_PREV, 61), action(A_TOGGLE, 62), action(A_NEXT, 63));
            return b.build();
        }
        // plain MediaStyle: this is what the lock screen / quick-settings media player is built from
        // centred title/artist inside the card; the media session (lock screen / quick-settings player) is kept
        b.setStyle(new Notification.DecoratedMediaCustomViewStyle().setMediaSession(ms.getSessionToken()).setShowActionsInCompactView(0, 1, 2));
        b.setCustomContentView(notifView(64));
        b.setLargeIcon(art != null ? art : WidgetRenderer.fallbackArt(this));
        return b.build();
    }

    private Notification.Action act(int icon, String label, String a, int code) { return new Notification.Action.Builder(android.graphics.drawable.Icon.createWithResource(this, icon), L.t(label), action(a, code)).build(); }

    private android.widget.RemoteViews notifView(int hdp) {
        android.widget.RemoteViews v = new android.widget.RemoteViews(getPackageName(), R.layout.notif_player);
        v.setInt(R.id.n_root, "setMinimumHeight", 0);
        if (Build.VERSION.SDK_INT >= 31) v.setViewLayoutHeight(R.id.n_root, hdp, android.util.TypedValue.COMPLEX_UNIT_DIP);
        android.graphics.Bitmap src = art != null ? art : WidgetRenderer.fallbackArt(this);
        if (src != null) {
            int w = 640, h = Math.round(640f * hdp / 340f);
            android.graphics.Bitmap bg = WidgetRenderer.roundedCrop(src, w, h, 0);
            new android.graphics.Canvas(bg).drawColor(0x8C0E1626, android.graphics.PorterDuff.Mode.SRC_ATOP);
            v.setImageViewBitmap(R.id.n_bg, bg);
        }
        v.setTextViewText(R.id.n_title, L.t(title.isEmpty() ? getString(R.string.app_name) : title));
        v.setTextViewText(R.id.n_artist, L.t(artist == null ? "" : artist));
        return v;
    }

    PendingIntent action(String a, int code) {
        Intent i = new Intent(this, PlayerService.class).setAction(a).putExtra("fg", true);
        return Build.VERSION.SDK_INT >= 26
                ? PendingIntent.getForegroundService(this, code, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE)
                : PendingIntent.getService(this, code, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private void postNotification() {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        try { if (nm != null) nm.notify(NID, buildNotification()); }
        catch (Throwable e) { AdhanLog.add(this, "المشغّل: فشل نشر الإشعار — " + e); }
        diag(nm);
    }

    private boolean diagDone = false;
    private void diag(NotificationManager nm) {   // once per service run: why would the media card be missing?
        if (diagDone || nm == null) return;
        diagDone = true;
        try {
            String ch = "?";
            if (Build.VERSION.SDK_INT >= 26) { NotificationChannel c = nm.getNotificationChannel(CH); ch = c == null ? "غير موجودة" : "أهمية " + c.getImportance(); }
            AdhanLog.add(this, "المشغّل: الإشعارات " + (nm.areNotificationsEnabled() ? "مفعّلة" : "مغلقة للتطبيق") + " — القناة: " + ch + " — الجلسة " + (ms != null && ms.isActive() ? "نشطة" : "غير نشطة") + " — أندرويد " + Build.VERSION.SDK_INT);
        } catch (Throwable e) { AdhanLog.add(this, "المشغّل: تشخيص فشل — " + e); }
    }

    private void goForeground() {
        Notification n = buildNotification();
        try {
            if (Build.VERSION.SDK_INT >= 29) startForeground(NID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
            else startForeground(NID, n);
            foreground = true;
        } catch (Throwable e) { AdhanLog.add(this, "المشغّل: فشل التشغيل كخدمة أمامية — " + e); }
    }

    private void stopFg(boolean remove) {
        if (!foreground) return;
        foreground = false;
        if (Build.VERSION.SDK_INT >= 24) stopForeground(remove ? STOP_FOREGROUND_REMOVE : STOP_FOREGROUND_DETACH);
        else stopForeground(remove);
        if (!remove) postNotification();
    }

    static void createChannel(Context c) {
        if (Build.VERSION.SDK_INT < 26) return;
        NotificationManager nm = (NotificationManager) c.getSystemService(NOTIFICATION_SERVICE);
        if (nm == null || nm.getNotificationChannel(CH) != null) return;
        try { nm.deleteNotificationChannel("player"); nm.deleteNotificationChannel("player_v2"); } catch (Exception ignored) { }   // v2 ended up blocked (importance 0) on some phones, and a blocked channel cannot be re-enabled by the app
        // DEFAULT (not LOW) so launchers that hide "silent" notifications still show the player on the lock screen
        NotificationChannel ch = new NotificationChannel(CH, L.t("المشغّل"), NotificationManager.IMPORTANCE_DEFAULT);
        ch.setShowBadge(false);
        ch.setSound(null, null);
        ch.enableVibration(false);
        ch.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
        nm.createNotificationChannel(ch);
    }

    /* ---------- persistence ---------- */
    private void save() {
        StringBuilder q = new StringBuilder();
        for (int k = 0; k < queue.length; k++) { if (k > 0) q.append(','); q.append(queue[k]); }
        long pos = 0;
        try { pos = prepared ? mp.getCurrentPosition() : pendingSeek; } catch (Exception ignored) { }
        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                .putString("queue", q.toString()).putInt("track", order.isEmpty() ? 0 : order.get(Math.min(idx, order.size() - 1)))
                .putLong("pos", pos).putBoolean("shuffle", shuffle).putInt("repeat", repeat).putFloat("speed", speed)
                .putInt("eq", eqPreset).putString("title", title).putString("artist", artist).putBoolean("playing", isPlaying()).apply();
    }

    private void restore() {
        SharedPreferences p = getSharedPreferences(PREFS, MODE_PRIVATE);
        shuffle = p.getBoolean("shuffle", false);
        repeat = p.getInt("repeat", 0);
        speed = p.getFloat("speed", 1f);
        eqPreset = p.getInt("eq", -1);
        String q = p.getString("queue", "");
        if (q.isEmpty()) return;
        String[] parts = q.split(",");
        queue = new long[parts.length];
        try { for (int k = 0; k < parts.length; k++) queue[k] = Long.parseLong(parts[k]); } catch (Exception e) { queue = new long[0]; return; }
        buildOrder(Math.min(p.getInt("track", 0), queue.length - 1));
        pendingSeek = p.getLong("pos", 0);
        load(false);
    }
}
