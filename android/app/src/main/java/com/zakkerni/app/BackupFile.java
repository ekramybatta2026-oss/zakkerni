package com.zakkerni.app;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;

/**
 * The backup is one text file that the user puts wherever he likes (phone, Drive...). Android then lets the app keep
 * writing to that same file, so it is refreshed once a day. Answers go to window.onBackup(kind, text).
 */
final class BackupFile {
    static final int REQ_SAVE = 7720, REQ_OPEN = 7721;
    private static final int MAX = 3 << 20;
    private static String pending;

    private static SharedPreferences p(Context c) { return c.getSharedPreferences("zakkerni_backup", Context.MODE_PRIVATE); }

    static void save(Activity a, String json) {
        pending = json;
        try {
            a.startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/json").putExtra(Intent.EXTRA_TITLE, "zakkerni-backup.json"), REQ_SAVE);
        } catch (Exception e) { tell(a, "fail", ""); }
    }

    static void open(Activity a) {
        try { a.startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), REQ_OPEN); }
        catch (Exception e) { tell(a, "fail", ""); }
    }

    /** The daily refresh; does nothing until the user has saved a file once. */
    static void auto(Activity a, String json) {
        String u = p(a).getString("uri", "");
        if (u.isEmpty()) return;
        new Thread(() -> {
            boolean ok = write(a, Uri.parse(u), json);
            if (!ok) p(a).edit().remove("uri").apply();   // moved or deleted: the user has to save it again
            tell(a, ok ? "auto" : "lost", "");
        }).start();
    }

    static boolean result(Activity a, int req, boolean ok, Intent d) {
        if (req != REQ_SAVE && req != REQ_OPEN) return false;
        Uri u = ok && d != null ? d.getData() : null;
        if (u == null) { pending = null; return true; }
        final String json = pending; pending = null;
        new Thread(() -> {
            if (req == REQ_SAVE) {
                if (json == null || !write(a, u, json)) { tell(a, "fail", ""); return; }
                boolean keep = false;
                try {
                    a.getContentResolver().takePersistableUriPermission(u, Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
                    keep = true;
                } catch (Exception ignored) { }
                p(a).edit().putString("uri", keep ? u.toString() : "").apply();
                tell(a, "saved", keep ? "1" : "");
            } else {
                String s = read(a, u);
                tell(a, s == null ? "bad" : "file", s == null ? "" : s);
            }
        }).start();
        return true;
    }

    private static boolean write(Context c, Uri u, String s) {
        try (OutputStream o = c.getContentResolver().openOutputStream(u, "wt")) { o.write(s.getBytes("UTF-8")); o.flush(); return true; }
        catch (Exception e) { return false; }
    }

    private static String read(Context c, Uri u) {
        try (InputStream in = c.getContentResolver().openInputStream(u)) {
            ByteArrayOutputStream b = new ByteArrayOutputStream(); byte[] x = new byte[16384]; int n;
            while ((n = in.read(x)) > 0) { b.write(x, 0, n); if (b.size() > MAX) return null; }
            return b.toString("UTF-8");
        } catch (Exception e) { return null; }
    }

    private static void tell(Activity a, String k, String t) {
        a.runOnUiThread(() -> { if (a instanceof MainActivity) ((MainActivity) a).js("window.onBackup && window.onBackup(" + JSONObject.quote(k) + "," + JSONObject.quote(t) + ")"); });
    }
}
