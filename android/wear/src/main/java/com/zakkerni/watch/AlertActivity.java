package com.zakkerni.watch;

import android.app.Activity;
import android.app.NotificationManager;
import android.content.res.AssetFileDescriptor;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.os.Bundle;
import android.os.Handler;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

public class AlertActivity extends Activity {
    private final Handler h = new Handler(android.os.Looper.getMainLooper());
    private Vibrator vib; private MediaPlayer mp;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if (android.os.Build.VERSION.SDK_INT >= 27) { setShowWhenLocked(true); setTurnScreenOn(true); }
        int k = Math.max(0, Math.min(5, getIntent().getIntExtra("k", 2)));
        LinearLayout v = new LinearLayout(this); v.setOrientation(LinearLayout.VERTICAL); v.setGravity(Gravity.CENTER); v.setBackgroundColor(0xFF000000);
        v.addView(Ui.text(this, Core.t(this, "حان الآن أذان", "Time for"), 15, Ui.LAV));
        v.addView(Ui.text(this, Core.name(this, k), 36, Ui.OR_T));
        v.addView(Ui.text(this, Core.clock(getIntent().getLongExtra("at", System.currentTimeMillis())), 24, 0xFFFFFFFF));
        TextView s = Ui.text(this, Core.t(this, "إيقاف", "Stop"), 19, 0xFFFFFFFF); Ui.bg(s, Ui.ORANGE, 22); s.setOnClickListener(x -> finish());
        v.addView(s, Ui.lp(this, 120, 44, 12));
        setContentView(v);
        vib = getSystemService(Vibrator.class);
        if (vib != null) vib.vibrate(VibrationEffect.createWaveform(new long[]{0, 700, 500}, 0), new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build());
        h.postDelayed(() -> { if (vib != null) vib.cancel(); }, k == 0 ? 30_000 : 10_000);
        long limit = 60_000;
        if (Core.p(this).getBoolean("sound", false)) {
            try (AssetFileDescriptor f = getAssets().openFd(k == 0 ? "fajr.mp3" : "adhan.mp3")) {
                mp = new MediaPlayer(); mp.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build());
                mp.setDataSource(f.getFileDescriptor(), f.getStartOffset(), f.getLength()); mp.setOnCompletionListener(m -> finish()); mp.prepare(); mp.start(); limit = 210_000;
            } catch (Exception e) { mp = null; }
        }
        h.postDelayed(this::finish, limit);
    }
    @Override public boolean onKeyDown(int c, KeyEvent e) { if (c != KeyEvent.KEYCODE_BACK) { finish(); return true; } return super.onKeyDown(c, e); }
    @Override protected void onDestroy() {
        h.removeCallbacksAndMessages(null); if (vib != null) vib.cancel();
        if (mp != null) { try { mp.stop(); } catch (Exception ignored) { } mp.release(); mp = null; }
        NotificationManager nm = getSystemService(NotificationManager.class); if (nm != null) nm.cancel(7);
        super.onDestroy();
    }
}
