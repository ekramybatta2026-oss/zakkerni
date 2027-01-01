package com.zakkerni.app;

import android.app.Notification;
import android.app.PendingIntent;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.view.View;
import android.widget.RemoteViews;

/**
 * The playing card in the notification shade / lock screen of phones that show media as an ordinary notification (vivo):
 * the system's own background, with the text and white round buttons in one row beside the app icon. It has no expanded
 * form, because that one gets a header line that pushes the icon off centre. Other phones build a player from MediaStyle.
 */
final class NotifCard {
    static boolean use() {
        String m = (Build.MANUFACTURER + " " + Build.BRAND).toLowerCase(java.util.Locale.ROOT);
        return m.contains("vivo") || m.contains("iqoo");
    }

    static void apply(Context c, Notification.Builder b, String title, String sub, boolean playing, PendingIntent prev, PendingIntent toggle, PendingIntent next) {
        if (Build.VERSION.SDK_INT < 31) b.setStyle(new Notification.DecoratedCustomViewStyle());   // from 31 on the system adds the icon by itself
        b.setCustomContentView(view(c, title, sub, playing, prev, toggle, next));
    }

    /** The player app's card: the same one, but tied to the media session, so that the lock screen still knows it for a player; open, all of it is centred. */
    static void media(Context c, Notification.Builder b, android.media.session.MediaSession.Token tok, String title, String sub, boolean playing, PendingIntent prev, PendingIntent toggle, PendingIntent next) {
        b.setStyle(new Notification.DecoratedMediaCustomViewStyle().setMediaSession(tok));
        b.setCustomContentView(view(c, title, sub, playing, prev, toggle, next));
        b.setCustomBigContentView(fill(c, new RemoteViews(c.getPackageName(), R.layout.notif_card_big), title, sub, playing, prev, toggle, next));
    }

    private static RemoteViews view(Context c, String title, String sub, boolean playing, PendingIntent prev, PendingIntent toggle, PendingIntent next) {
        return fill(c, new RemoteViews(c.getPackageName(), R.layout.notif_card), title, sub, playing, prev, toggle, next);
    }

    private static RemoteViews fill(Context c, RemoteViews v, String title, String sub, boolean playing, PendingIntent prev, PendingIntent toggle, PendingIntent next) {
        v.setTextViewText(R.id.nc_title, title);
        v.setTextViewText(R.id.nc_artist, sub);
        v.setViewVisibility(R.id.nc_artist, sub == null || sub.isEmpty() ? View.GONE : View.VISIBLE);
        button(c, v, R.id.nc_prev, R.drawable.ic_p_prev, "السابق", prev);
        button(c, v, R.id.nc_play, playing ? R.drawable.ic_p_pause : R.drawable.ic_p_play, playing ? "إيقاف مؤقت" : "تشغيل", toggle);
        button(c, v, R.id.nc_next, R.drawable.ic_p_next, "التالي", next);
        return v;
    }

    private static void button(Context c, RemoteViews v, int id, int icon, String label, PendingIntent pi) {
        if (pi == null) { v.setViewVisibility(id, View.GONE); return; }
        v.setImageViewBitmap(id, circle(c, icon));
        v.setContentDescription(id, L.t(label));
        v.setOnClickPendingIntent(id, pi);
    }

    private static final java.util.Map<Integer, Bitmap> cache = new java.util.HashMap<>();

    /** White circle with a soft shadow and a purple icon. */
    private static synchronized Bitmap circle(Context c, int icon) {
        Bitmap o = cache.get(icon);
        if (o != null) return o;
        int s = 192; float r = s * .41f, y = s * .46f;
        o = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(o);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(0xFFFFFFFF);
        p.setShadowLayer(s * .055f, 0, s * .03f, 0x73280F46);
        cv.drawCircle(s / 2f, y, r, p);
        Drawable d = c.getDrawable(icon);
        if (d != null) {
            d = d.mutate(); d.setTint(c.getColor(R.color.notif_ink));
            int k = Math.round(s * .23f);
            d.setBounds(s / 2 - k, Math.round(y) - k, s / 2 + k, Math.round(y) + k);
            d.draw(cv);
        }
        cache.put(icon, o);
        return o;
    }
}
