package com.zakkerni.app;

import android.app.Activity;
import android.app.PendingIntent;
import android.app.RecoverableSecurityException;
import android.content.ClipData;
import android.content.ContentUris;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.IntentSender;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.provider.MediaStore;

import org.json.JSONObject;

import java.util.Collections;

/** What the long-press menu of an audio file does: rename, delete (to the phone's trash), restore, share, details. */
final class TrackOps {
    static final int REQ = 7710;
    private static String kind = "", arg = "";
    private static long id = -1;

    static Uri uri(long id) { return ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id); }

    /* The list shows the title written inside the file, which renaming the file does not touch, so the new name is remembered here too. */
    static String name(Context c, long id, String def) { return c.getSharedPreferences("zakkerni_names", Context.MODE_PRIVATE).getString(String.valueOf(id), def); }
    private static void keepName(Context c, long id, String n) { c.getSharedPreferences("zakkerni_names", Context.MODE_PRIVATE).edit().putString(String.valueOf(id), n).apply(); }

    /** The names given in the app, for the backup: {"id":"name"} */
    static String names(Context c) { return new JSONObject(c.getSharedPreferences("zakkerni_names", Context.MODE_PRIVATE).getAll()).toString(); }
    static void setName(Context c, long id, String n) { keepName(c, id, n); }

    /** On the main thread. Android itself asks the user before another app's file is changed or deleted. */
    static void start(Activity a, String k, long i, String x) {
        kind = k; id = i; arg = x == null ? "" : x.trim();
        try {
            if (Build.VERSION.SDK_INT >= 30) {
                java.util.List<Uri> u = Collections.singletonList(uri(i));
                PendingIntent p = "rename".equals(k) ? MediaStore.createWriteRequest(a.getContentResolver(), u)
                        : MediaStore.createTrashRequest(a.getContentResolver(), u, "delete".equals(k));
                ask(a, p.getIntentSender());
            } else if (Build.VERSION.SDK_INT == 29) run(a, true);
            else if ("rename".equals(k)) { keepName(a, i, arg); tell(a, "app"); }
            else tell(a, "old");
        } catch (Exception e) { AdhanLog.add(a, "المشغّل: " + k + " — " + e); tell(a, "fail"); }
    }

    static void result(Activity a, boolean ok) {
        if (!ok) { tell(a, "cancel"); return; }
        if (Build.VERSION.SDK_INT >= 30 && !"rename".equals(kind)) tell(a, "ok");   // the system has already done it
        else run(a, false);
    }

    private static void ask(Activity a, IntentSender s) throws IntentSender.SendIntentException { a.startIntentSenderForResult(s, REQ, null, 0, 0, 0); }

    private static void run(Activity a, boolean mayAsk) {
        final String k = kind, x = arg; final long i = id;
        new Thread(() -> {
            String st = "fail";
            try {
                if ("rename".equals(k)) {
                    String old = col(a, i, MediaStore.MediaColumns.DISPLAY_NAME), ext = "";
                    int d = old.lastIndexOf('.');
                    if (d > 0) ext = old.substring(d);
                    ContentValues v = new ContentValues();
                    v.put(MediaStore.MediaColumns.DISPLAY_NAME, x.replaceAll("[\\\\/:*?\"<>|\\x00-\\x1f]", "-") + ext);
                    if (a.getContentResolver().update(uri(i), v, null, null) > 0) { keepName(a, i, x); st = "ok"; }
                } else if ("delete".equals(k) && a.getContentResolver().delete(uri(i), null, null) > 0) st = "ok";
            } catch (SecurityException e) {
                if (mayAsk && Build.VERSION.SDK_INT >= 29 && e instanceof RecoverableSecurityException) {
                    final IntentSender s = ((RecoverableSecurityException) e).getUserAction().getActionIntent().getIntentSender();
                    a.runOnUiThread(() -> { try { ask(a, s); } catch (Exception z) { tell(a, "fail"); } });
                    return;
                }
                AdhanLog.add(a, "المشغّل: " + k + " — " + e);
            } catch (Exception e) { AdhanLog.add(a, "المشغّل: " + k + " — " + e); }
            final String r = st;
            a.runOnUiThread(() -> tell(a, r));
        }).start();
    }

    private static void tell(Activity a, String st) {
        PlayerService p = PlayerService.inst;
        if (p != null && ("ok".equals(st) || "app".equals(st))) { if ("delete".equals(kind)) p.drop(id); else if ("rename".equals(kind)) p.renamed(id); }
        if (a instanceof MainActivity) ((MainActivity) a).js("window.onTrackOp && window.onTrackOp(" + JSONObject.quote(kind) + "," + id + "," + JSONObject.quote(st) + ")");
    }

    static void share(Activity a, long i) {
        try {
            Intent s = new Intent(Intent.ACTION_SEND).setType(a.getContentResolver().getType(uri(i)) == null ? "audio/*" : a.getContentResolver().getType(uri(i)))
                    .putExtra(Intent.EXTRA_STREAM, uri(i)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            s.setClipData(ClipData.newRawUri("", uri(i)));
            a.startActivity(Intent.createChooser(s, null).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
        } catch (Exception e) { AdhanLog.add(a, "المشغّل: share — " + e); }
    }

    private static String col(Context c, long i, String col) {
        try (Cursor q = c.getContentResolver().query(uri(i), new String[]{col}, null, null, null)) {
            return q != null && q.moveToFirst() && q.getString(0) != null ? q.getString(0) : "";
        } catch (Exception e) { return ""; }
    }

    static String info(Context c, long i) {
        JSONObject o = new JSONObject();
        try {
            o.put("name", col(c, i, "_display_name")); o.put("size", col(c, i, "_size")); o.put("mime", col(c, i, "mime_type"));
            o.put("date", col(c, i, "date_modified")); o.put("path", Build.VERSION.SDK_INT >= 29 ? col(c, i, "relative_path") : col(c, i, "_data"));
        } catch (Exception ignored) { }
        return o.toString();
    }
}
