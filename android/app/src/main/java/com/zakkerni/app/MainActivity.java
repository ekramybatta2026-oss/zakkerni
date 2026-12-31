package com.zakkerni.app;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Color;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.view.Surface;
import android.graphics.Insets;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.webkit.GeolocationPermissions;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;

import androidx.webkit.WebViewAssetLoader;

public class MainActivity extends Activity implements SensorEventListener {
    private static final int REQ_GEO = 11;
    private static final int REQ_NOTIF = 12;
    private static final int REQ_AUDIO = 13;
    static final String START_URL = "https://appassets.androidplatform.net/assets/www/index.html";

    static MainActivity current;
    private SensorManager sensors;
    private boolean compassWanted = false;
    private long lastHeadingPush = 0;
    private final float[] rot = new float[9], ori = new float[3], remapped = new float[9];
    private FrameLayout root;
    private WebView web;
    WebView webView() { return web; }

    static final int REQ_ADHAN_BG = 7701;
    static final int REQ_TONE = 7704, REQ_COVER = 7711;
    private long coverFor = -1;

    void pickCover(long id) {
        coverFor = id;
        try { startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*"), REQ_COVER); }
        catch (Exception e) { try { startActivityForResult(new Intent(Intent.ACTION_GET_CONTENT).setType("image/*"), REQ_COVER); } catch (Exception ignored) { } }
    }

    void coverChanged(long id) {
        if (PlayerService.inst != null) PlayerService.inst.renamed(id);   // reads the file's name and picture again: app, widget and notification
        js("window.onCover && window.onCover(" + id + ")");
    }
    private String toneKey = "";

    void pickTone(String key) {
        toneKey = key == null ? "" : key.replaceAll("[^a-zA-Z]", "");
        try {
            startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("audio/*"), REQ_TONE);
        } catch (Exception e) {
            try { startActivityForResult(new Intent(Intent.ACTION_GET_CONTENT).setType("audio/*"), REQ_TONE); } catch (Exception ignored) { }
        }
    }

    void pickAdhanBg() {
        try {
            startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*"), REQ_ADHAN_BG);
        } catch (Exception e) {
            try { startActivityForResult(new Intent(Intent.ACTION_GET_CONTENT).setType("image/*"), REQ_ADHAN_BG); } catch (Exception ignored) { }
        }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (BackupFile.result(this, req, res == RESULT_OK, data)) return;
        if (req == TrackOps.REQ) { TrackOps.result(this, res == RESULT_OK); return; }
        if (req == REQ_PHOTO) {
            java.util.List<android.net.Uri> u = res == RESULT_OK ? PhotoPickActivity.uris(data) : new java.util.ArrayList<>();
            if (!u.isEmpty() && photoFor != 0) {
                final int id = photoFor;
                new Thread(() -> {
                    int n = PhotoPickActivity.save(this, id, u);
                    runOnUiThread(() -> { android.widget.Toast.makeText(this, L.t("تمت إضافة " + n + (n == 1 ? " صورة" : " صور") + " للويدجت"), android.widget.Toast.LENGTH_LONG).show(); moveTaskToBack(true); });
                }).start();
            }
            photoFor = 0;
            return;
        }
        if (req == REQ_COVER) {
            final long id = coverFor; final android.net.Uri u = res == RESULT_OK && data != null ? data.getData() : null;
            if (u != null) new Thread(() -> { boolean ok = TrackOps.saveCover(this, id, u); runOnUiThread(() -> { if (ok) coverChanged(id); else js("toast('تعذّر فتح الصورة')"); }); }).start();
            return;
        }
        if (req == REQ_TONE) {
            if (res != RESULT_OK) return;
            String path = "", name = "";
            if (res == RESULT_OK && data != null && data.getData() != null) {
                android.net.Uri u = data.getData();
                try (android.database.Cursor cu = getContentResolver().query(u, null, null, null, null)) {
                    if (cu != null && cu.moveToFirst()) { int i = cu.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME); if (i >= 0) name = cu.getString(i); }
                } catch (Exception ignored) { }
                java.io.File out = new java.io.File(getFilesDir(), "tone_" + toneKey + ".snd");
                try (java.io.InputStream in = getContentResolver().openInputStream(u); java.io.FileOutputStream os = new java.io.FileOutputStream(out)) {
                    byte[] buf = new byte[16384]; int n;
                    while ((n = in.read(buf)) > 0) os.write(buf, 0, n);
                    path = "file://" + out.getAbsolutePath();
                } catch (Exception e) { path = ""; }
            }
            if (web != null) web.evaluateJavascript("window.onToneFile && window.onToneFile(" + org.json.JSONObject.quote(toneKey) + "," + org.json.JSONObject.quote(path) + "," + org.json.JSONObject.quote(name == null ? "" : name) + ")", null);
            return;
        }
        if (req != REQ_ADHAN_BG) return;
        boolean ok = false;
        if (res == RESULT_OK && data != null && data.getData() != null) {
            try (java.io.InputStream in = getContentResolver().openInputStream(data.getData())) {
                android.graphics.Bitmap bm = android.graphics.BitmapFactory.decodeStream(in);
                if (bm != null) {
                    float s = Math.min(1f, 1600f / Math.max(bm.getWidth(), bm.getHeight()));
                    if (s < 1f) bm = android.graphics.Bitmap.createScaledBitmap(bm, Math.round(bm.getWidth() * s), Math.round(bm.getHeight() * s), true);
                    try (java.io.FileOutputStream os = new java.io.FileOutputStream(new java.io.File(getFilesDir(), "adhan_bg.jpg"))) {
                        bm.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, os);
                    }
                    AdhanScheduler.prefs(this).edit().putString("adhan_bg", "custom").putFloat("adhan_bg_z", 1f).putFloat("adhan_bg_x", .5f).putFloat("adhan_bg_y", .5f).apply();
                    ok = true;
                }
            } catch (Exception ignored) { }
        }
        if (web != null) web.evaluateJavascript("window.onAdhanBg && window.onAdhanBg(" + ok + ")", null);
    }
    private GeolocationPermissions.Callback geoCallback;
    private String geoOrigin;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, this::handleBack);
        }
        AdhanScheduler.createChannel(this);

        current = this;
        readNight(getResources().getConfiguration());
        root = new FrameLayout(this);
        root.setBackgroundColor(getColor(R.color.splash));
        fastScreen(true);
        web = new WebView(this);
        if (Build.VERSION.SDK_INT >= 29) { root.setForceDarkAllowed(false); web.setForceDarkAllowed(false); }   // the phone must not darken the pages on its own
        web.setBackgroundColor(getColor(R.color.splash));   // before the page draws: the splash's own colour, no white flash
        root.postDelayed(this::splashDone, 7000);   // in case the page never says so
        root.addView(web, new FrameLayout.LayoutParams(-1, -1));
        setContentView(root);

        // Keep content clear of status / navigation bars (edge-to-edge on Android 15+).
        if (Build.VERSION.SDK_INT >= 30) {
            root.setOnApplyWindowInsetsListener((v, insets) -> {
                Insets b = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                int foot = Math.max(b.bottom, insets.getInsets(WindowInsets.Type.ime()).bottom);   // the page ends above the keyboard, so what is being searched for stays in view
                // mushaf reading: draw right up to the top edge (under the hidden status bar and the camera cut-out)
                if (immersive) {   // full-bleed: only keep clear of the navigation bar, not the camera cut-out
                    Insets nb = insets.getInsets(WindowInsets.Type.navigationBars());
                    v.setPadding(nb.left, 0, nb.right, foot);
                } else v.setPadding(b.left, b.top, b.right, foot);
                return WindowInsets.CONSUMED;
            });
        }
        applyBars((getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES);

        final WebViewAssetLoader loader = new WebViewAssetLoader.Builder()
                .addPathHandler("/assets/", new WebViewAssetLoader.AssetsPathHandler(this))
                .build();

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setGeolocationEnabled(true);
        s.setAllowFileAccess(false);
        s.setTextZoom(100);

        web.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                return loader.shouldInterceptRequest(request.getUrl());
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri u = request.getUrl();
                if ("appassets.androidplatform.net".equals(u.getHost())) return false;
                if (!request.isForMainFrame() && u.getHost() != null && u.getHost().endsWith("google.com")) return false;   // the map inside the mosques page
                if (u.getHost() != null && u.getHost().endsWith("google.com") && u.getPath() != null && u.getPath().startsWith("/maps")) {
                    try { startActivity(new Intent(Intent.ACTION_VIEW, u).setPackage("com.google.android.apps.maps")); return true; } catch (Exception ignored) { }
                }
                try { startActivity(new Intent(Intent.ACTION_VIEW, u)); } catch (Exception ignored) { }
                return true;
            }
        });

        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onGeolocationPermissionsShowPrompt(String origin, GeolocationPermissions.Callback callback) {
                if (hasLocation()) {
                    callback.invoke(origin, true, false);
                } else {
                    geoCallback = callback;
                    geoOrigin = origin;
                    requestPermissions(new String[]{
                            Manifest.permission.ACCESS_COARSE_LOCATION,
                            Manifest.permission.ACCESS_FINE_LOCATION}, REQ_GEO);
                }
            }
        });

        web.addJavascriptInterface(new Bridge(this), "AndroidBridge");

        if (savedInstanceState != null) web.restoreState(savedInstanceState);
        else {
            String go = getIntent().getStringExtra("go");
            web.loadUrl(START_URL + (goOk(go) ? "#" + go : ""));
        }
        maybePickPhotos(getIntent());

        if (Build.VERSION.SDK_INT >= 33 && !AdhanScheduler.quranOnly(this)
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIF);
        }
    }

    /** Ask for the screen's fastest rate at its present size: some phones keep an app at 60 Hz unless it asks. Left to the phone again while a page is being read. */
    void fastScreen(boolean on) {
        try {
            android.view.Display d = getWindowManager().getDefaultDisplay();
            android.view.Display.Mode now = d.getMode(), best = now;
            for (android.view.Display.Mode m : d.getSupportedModes())
                if (m.getPhysicalWidth() == now.getPhysicalWidth() && m.getPhysicalHeight() == now.getPhysicalHeight() && m.getRefreshRate() > best.getRefreshRate()) best = m;
            android.view.WindowManager.LayoutParams p = getWindow().getAttributes();
            int id = on ? best.getModeId() : 0;
            if (p.preferredDisplayModeId == id) return;
            p.preferredDisplayModeId = id; getWindow().setAttributes(p);
        } catch (Exception ignored) { }
    }

    static final int REQ_LOC_NATIVE = 7703;

    /** Native location (more reliable than WebView geolocation on vivo): fresh fix + Arabic city name → JS. */
    void nativeLocate() {
        if (!hasLocation()) {
            requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION}, REQ_LOC_NATIVE);
            return;
        }
        android.location.LocationManager lm = (android.location.LocationManager) getSystemService(LOCATION_SERVICE);
        if (lm == null) { locFail("nolm"); return; }
        boolean net = false, gps = false;
        try { net = lm.isProviderEnabled(android.location.LocationManager.NETWORK_PROVIDER); } catch (Exception ignored) { }
        try { gps = lm.isProviderEnabled(android.location.LocationManager.GPS_PROVIDER); } catch (Exception ignored) { }
        if (!net && !gps) { locFail("off"); return; }
        final boolean[] done = {false};
        final android.os.Handler h = new android.os.Handler(android.os.Looper.getMainLooper());
        java.util.function.Consumer<android.location.Location> got = (l) -> {
            if (done[0]) return;
            if (l == null) return;
            done[0] = true; deliverLoc(l);
        };
        try {
            if (Build.VERSION.SDK_INT >= 30) {
                if (net) lm.getCurrentLocation(android.location.LocationManager.NETWORK_PROVIDER, null, getMainExecutor(), got::accept);
                if (gps) lm.getCurrentLocation(android.location.LocationManager.GPS_PROVIDER, null, getMainExecutor(), got::accept);
            } else {
                android.location.LocationListener ll = new android.location.LocationListener() {
                    @Override public void onLocationChanged(android.location.Location l) { got.accept(l); try { lm.removeUpdates(this); } catch (Exception ignored) { } }
                    @Override public void onStatusChanged(String p, int s, Bundle b) { }
                    @Override public void onProviderEnabled(String p) { }
                    @Override public void onProviderDisabled(String p) { }
                };
                if (net) lm.requestSingleUpdate(android.location.LocationManager.NETWORK_PROVIDER, ll, null);
                if (gps) lm.requestSingleUpdate(android.location.LocationManager.GPS_PROVIDER, ll, null);
            }
        } catch (SecurityException e) { locFail("perm"); return; }
        // no fresh fix in 12 s: use the newest last-known position
        h.postDelayed(() -> {
            if (done[0]) return;
            android.location.Location best = null;
            for (String p : new String[]{"network", "gps", "passive", "fused"}) {
                try { android.location.Location l = lm.getLastKnownLocation(p); if (l != null && (best == null || l.getTime() > best.getTime())) best = l; } catch (Exception ignored) { }
            }
            done[0] = true;
            if (best != null) deliverLoc(best); else locFail("timeout");
        }, 12000);
    }

    static final int REQ_LOC_HERE = 7704;
    private boolean askedPrecise = false;
    private Runnable hereStop = null;

    private boolean fine() { return checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED; }

    private void hereJs(String js) { if (web != null) web.evaluateJavascript(js, null); }

    /** Where the phone is right now (mosques, qibla): every provider together, each better fix is sent at once, until it is good or 25 s passed. */
    void preciseLocate() {
        if (!hasLocation() || (!fine() && !askedPrecise)) {
            askedPrecise = true;
            requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION}, REQ_LOC_HERE);
            return;
        }
        if (hereStop != null) hereStop.run();
        final android.location.LocationManager lm = (android.location.LocationManager) getSystemService(LOCATION_SERVICE);
        java.util.List<String> on = new java.util.ArrayList<>();
        if (lm != null) for (String p : new String[]{"fused", "gps", "network"}) {
            try { if (lm.getAllProviders().contains(p) && lm.isProviderEnabled(p) && (fine() || !"gps".equals(p))) on.add(p); } catch (Exception ignored) { }
        }
        boolean real = false;
        try { real = lm != null && (lm.isProviderEnabled("gps") || lm.isProviderEnabled("network")); } catch (Exception ignored) { }
        if (!real || on.isEmpty()) { hereJs("window.onHereFail && window.onHereFail('off')"); return; }
        final android.os.Handler h = new android.os.Handler(android.os.Looper.getMainLooper());
        final android.location.Location[] best = {null};
        final boolean[] over = {false};
        final Runnable[] end = {null};
        final java.util.function.Consumer<android.location.Location> got = l -> {
            if (l == null || over[0]) return;
            long age = (android.os.SystemClock.elapsedRealtimeNanos() - l.getElapsedRealtimeNanos()) / 1_000_000L;
            float acc = l.hasAccuracy() ? l.getAccuracy() : 1000f;
            if (age > 60_000 || (best[0] != null && acc >= best[0].getAccuracy() * .8f)) return;
            best[0] = l;
            if (acc <= 25f) { end[0].run(); return; }
            hereJs("window.onHere && window.onHere(" + l.getLatitude() + "," + l.getLongitude() + "," + acc + ",false)");
        };
        final android.location.LocationListener ll = new android.location.LocationListener() {
            @Override public void onLocationChanged(android.location.Location l) { got.accept(l); }
            @Override public void onStatusChanged(String p, int s, Bundle b) { }
            @Override public void onProviderEnabled(String p) { }
            @Override public void onProviderDisabled(String p) { }
        };
        final Runnable stop = () -> { over[0] = true; try { lm.removeUpdates(ll); } catch (Exception ignored) { } h.removeCallbacksAndMessages(null); hereStop = null; };
        end[0] = () -> {
            if (over[0]) return;
            android.location.Location l = best[0];
            if (l == null) {   // nothing fresh: a position from the last 10 minutes is still this place
                for (String p : new String[]{"fused", "gps", "network", "passive"}) {
                    try {
                        android.location.Location x = lm.getLastKnownLocation(p);
                        if (x != null && android.os.SystemClock.elapsedRealtimeNanos() - x.getElapsedRealtimeNanos() < 600_000_000_000L && (l == null || x.getAccuracy() < l.getAccuracy())) l = x;
                    } catch (Exception ignored) { }
                }
            }
            stop.run();
            hereJs(l == null ? "window.onHereFail && window.onHereFail('timeout')"
                    : "window.onHere && window.onHere(" + l.getLatitude() + "," + l.getLongitude() + "," + (l.hasAccuracy() ? l.getAccuracy() : 1000f) + ",true)");
        };
        hereStop = stop;
        try {
            for (String p : on) { try { lm.requestLocationUpdates(p, 500L, 0f, ll, android.os.Looper.getMainLooper()); } catch (IllegalArgumentException ignored) { } }
        } catch (SecurityException e) { stop.run(); hereJs("window.onHereFail && window.onHereFail('perm')"); return; }
        h.postDelayed(end[0], 25_000);
    }

    private void deliverLoc(android.location.Location l) {
        final double lat = l.getLatitude(), lng = l.getLongitude();
        final float acc = l.hasAccuracy() ? l.getAccuracy() : -1;
        new Thread(() -> {
            String name = "";
            try {
                if (android.location.Geocoder.isPresent()) {
                    java.util.List<android.location.Address> a = new android.location.Geocoder(this, new java.util.Locale("ar")).getFromLocation(lat, lng, 1);
                    if (a != null && !a.isEmpty()) {
                        android.location.Address x = a.get(0);
                        name = x.getLocality() != null ? x.getLocality() : x.getSubAdminArea() != null ? x.getSubAdminArea() : x.getAdminArea() != null ? x.getAdminArea() : "";
                    }
                }
            } catch (Exception ignored) { }
            final String n = name.replace("'", "").replace("\\", "");
            runOnUiThread(() -> { if (web != null) web.evaluateJavascript("window.onNativeLoc && window.onNativeLoc(" + lat + "," + lng + "," + acc + ",'" + n + "')", null); });
        }).start();
    }

    private void locFail(String why) {
        if (web != null) web.evaluateJavascript("window.onNativeLocFail && window.onNativeLocFail('" + why + "')", null);
    }

    private boolean hasLocation() {
        return checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
                || checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_AUDIO && web != null) {
            boolean ok = grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED;
            web.evaluateJavascript("window.onAudioPermission && window.onAudioPermission(" + ok + ")", null);
        }
        if (requestCode == REQ_LOC_HERE) { if (hasLocation()) preciseLocate(); else hereJs("window.onHereFail && window.onHereFail('perm')"); }
        if (requestCode == REQ_LOC_NATIVE) { if (hasLocation()) nativeLocate(); else locFail("perm"); }
        if (requestCode == REQ_GEO && geoCallback != null) {
            geoCallback.invoke(geoOrigin, hasLocation(), false);
            geoCallback = null;
        }
    }

    /** Status/navigation bar colours that match the app theme (light or dark). */
    /** Mushaf reading: hide the status bar (swipe down shows it briefly) and paint the cut-out area like the page. */
    boolean immersive = false;

    void setImmersive(boolean on, String color) {
        immersive = on;
        if (Build.VERSION.SDK_INT >= 28) {
            android.view.WindowManager.LayoutParams lp = getWindow().getAttributes();
            lp.layoutInDisplayCutoutMode = on ? (Build.VERSION.SDK_INT >= 30 ? android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS : android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES)
                    : android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_DEFAULT;
            getWindow().setAttributes(lp);
        }
        if (root != null) root.requestApplyInsets();
        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController c = getWindow().getInsetsController();
            if (c != null) {
                if (on) { c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE); c.hide(WindowInsets.Type.statusBars()); }
                else c.show(WindowInsets.Type.statusBars());
            }
        } else {
            if (on) getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_FULLSCREEN);
            else getWindow().clearFlags(android.view.WindowManager.LayoutParams.FLAG_FULLSCREEN);
        }
        if (on && color != null && root != null) { try { root.setBackgroundColor(Color.parseColor(color)); } catch (Exception ignored) { } }
        if (!on) applyBars(darkUi);
    }

    boolean darkUi = false;

    private boolean splash = true;   // the bars keep the splash's colour until it leaves

    private void paintBars(int bg) {
        if (root != null) root.setBackgroundColor(bg);
        getWindow().setStatusBarColor(bg);
        getWindow().setNavigationBarColor(bg);
    }

    void splashDone() {
        if (!splash) return;
        splash = false;
        int from = getColor(R.color.splash), to = Color.parseColor(darkUi ? "#1D1726" : "#FAF6FD");
        android.animation.ValueAnimator a = android.animation.ValueAnimator.ofArgb(from, to);
        a.setDuration(200);
        a.addUpdateListener(x -> paintBars((int) x.getAnimatedValue()));
        a.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(android.animation.Animator x) { if (web != null) web.setBackgroundColor(to); applyBars(darkUi); }
        });
        a.start();
    }

    /* ---------- Entering / leaving the mushaf ----------
       A picture of the screen covers the window while the page behind it changes: the bars hide, the window takes its new size and the new
       screen is drawn in full. Going in, the finished mushaf then grows out of its card over that picture (zoom in); going out, the picture is
       the mushaf itself and it shrinks back into the card (zoom out). Android moves them, so nothing the page is doing can stop the movement. */
    private android.widget.ImageView zShot;
    private int zTok = 0;
    private boolean zIn, zGone;

    void zoomStart(boolean in, float fx, float fy) {
        zoomClear();
        final int tok = ++zTok;
        zIn = in; zGone = false; zFx = fx; zFy = fy;
        final View d = getWindow().getDecorView();
        if (Build.VERSION.SDK_INT < 26 || web == null || d.getWidth() < 1 || d.getHeight() < 1) { js("zSnap(0)"); return; }
        try {
            final android.graphics.Bitmap b = android.graphics.Bitmap.createBitmap(d.getWidth(), d.getHeight(), android.graphics.Bitmap.Config.ARGB_8888);
            android.view.PixelCopy.request(getWindow(), b, ok -> {
                if (tok != zTok) return;
                if (ok != android.view.PixelCopy.SUCCESS || isFinishing()) { js("zSnap(0)"); return; }
                final android.widget.ImageView iv = new android.widget.ImageView(this);
                iv.setImageBitmap(b); iv.setScaleType(android.widget.ImageView.ScaleType.FIT_XY); iv.setClickable(true);
                zShot = iv;
                ((ViewGroup) d).addView(iv, new ViewGroup.LayoutParams(-1, -1));
                iv.postOnAnimation(() -> iv.postOnAnimation(() -> { if (tok == zTok) js("zSnap(1)"); }));
                iv.postDelayed(() -> { if (tok == zTok) zoomRun(); }, 1500);   // never stays, whatever happens to the page
            }, new android.os.Handler(android.os.Looper.getMainLooper()));
        } catch (Exception | OutOfMemoryError e) { zoomClear(); js("zSnap(0)"); }
    }

    /** The page says the new screen is in place: wait until it is really drawn, then move. */
    void zoomGo() {
        if (zShot == null || web == null) return;
        final int tok = zTok;
        web.postVisualStateCallback(tok, new WebView.VisualStateCallback() {
            @Override public void onComplete(long id) { if (web != null) web.postOnAnimation(() -> { if (tok == zTok) zoomRun(); }); }
        });
    }

    private void zoomRun() {
        final android.widget.ImageView iv = zShot;
        if (iv == null || zGone || web == null) return;
        zGone = true; iv.setClickable(false);
        final ViewGroup d = (ViewGroup) getWindow().getDecorView();
        final float px = zFx * d.getWidth(), py = zFy * d.getHeight();
        final View back = zIn ? iv : root, page = zIn ? root : iv;   // the home screen, and the mushaf that grows out of its card or shrinks back into it
        if (zIn) { d.removeView(iv); d.addView(iv, 0, new ViewGroup.LayoutParams(-1, -1)); }   // the old screen, now behind the page
        final float r = 30 * getResources().getDisplayMetrics().density;
        page.setOutlineProvider(new android.view.ViewOutlineProvider() { @Override public void getOutline(View v, android.graphics.Outline o) { o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), r); } });
        page.setClipToOutline(true);
        final View shade = new View(this); shade.setBackgroundColor(0xFF140A1E); shade.setAlpha(0f); zShade = shade;
        d.addView(shade, zIn ? 1 : d.indexOfChild(iv), new ViewGroup.LayoutParams(-1, -1));   // between the two
        root.setLayerType(View.LAYER_TYPE_HARDWARE, null);   // the finished page is one ready picture while it moves; it is not drawn again for every step
        for (View v : new View[]{back, page}) { v.setPivotX(px); v.setPivotY(py); }
        final android.view.animation.PathInterpolator ease = new android.view.animation.PathInterpolator(.4f, .02f, .16f, 1f);
        final android.animation.ValueAnimator a = android.animation.ValueAnimator.ofFloat(0f, 1f);
        a.setDuration(640); a.setInterpolator(null);
        final boolean in = zIn;
        final android.animation.ValueAnimator.AnimatorUpdateListener step = x -> {
            float x1 = (float) x.getAnimatedValue(), t = in ? x1 : 1 - x1, g = ease.getInterpolation(t);   // g: how far the mushaf is open; going out is the very same movement played backwards
            page.setScaleX(.5f + .5f * g); page.setScaleY(.5f + .5f * g);
            float o = Math.min(1f, t / .4f); page.setAlpha(o * o * (3 - 2 * o));
            back.setScaleX(1f + .08f * g); back.setScaleY(1f + .08f * g);
            shade.setAlpha(.38f * g);
        };
        a.addUpdateListener(step);
        a.addListener(new android.animation.AnimatorListenerAdapter() { @Override public void onAnimationEnd(android.animation.Animator x) { if (zMove == a) { zMove = null; dropShot(iv); } } });
        zMove = a; a.start(); step.onAnimationUpdate(a);
    }
    private float zFx = .5f, zFy = .5f;
    private android.animation.ValueAnimator zMove;
    private View zShade;

    private void dropShot(android.widget.ImageView iv) {
        ((ViewGroup) getWindow().getDecorView()).removeView(iv); iv.setImageDrawable(null);
        zoomFlat();
        if (zShot == iv) zShot = null;
    }

    void zoomClear() {
        zTok++;
        android.animation.ValueAnimator a = zMove; zMove = null; if (a != null) a.cancel();
        if (zShot != null) dropShot(zShot);
        zoomFlat();
    }

    private void zoomFlat() {   // the page in its own place again, whatever was moving
        if (zShade != null) { ((ViewGroup) getWindow().getDecorView()).removeView(zShade); zShade = null; }
        if (root == null) return;
        root.setScaleX(1f); root.setScaleY(1f); root.setAlpha(1f); root.setTranslationY(0f); root.setLayerType(View.LAYER_TYPE_NONE, null);
        root.setClipToOutline(false); root.setOutlineProvider(android.view.ViewOutlineProvider.BACKGROUND);
    }

    void applyBars(boolean dark) {
        darkUi = dark;
        paintBars(splash ? getColor(R.color.splash) : Color.parseColor(dark ? "#1D1726" : "#FAF6FD"));
        if (splash) dark = true;   // white signs on the splash
        int light = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController c = getWindow().getInsetsController();
            if (c != null) c.setSystemBarsAppearance(dark ? 0 : light, light);
        } else if (Build.VERSION.SDK_INT >= 26) {
            int f = getWindow().getDecorView().getSystemUiVisibility();
            f = dark ? (f & ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR & ~View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR)
                     : (f | View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
            getWindow().getDecorView().setSystemUiVisibility(f);
        }
    }

    void requestAudio() {
        requestPermissions(new String[]{Build.VERSION.SDK_INT >= 33 ? Manifest.permission.READ_MEDIA_AUDIO : Manifest.permission.READ_EXTERNAL_STORAGE}, REQ_AUDIO);
    }

    void js(String code) { if (web != null) web.evaluateJavascript(code, null); }

    void pushPlayer(String json) {
        if (web != null) web.evaluateJavascript("window.onPlayer && window.onPlayer(" + json + ")", null);
    }

    /* ---------- Qibla compass: the raw sensors go to Compass, which works out north and how far it can be trusted ---------- */
    private Compass compass;
    private boolean plainVector = false;   // no magnetic sensor of its own: the phone's ready-made direction is all there is
    private double lastDeg = -999; private int lastQ = -1;

    void startCompass() {
        compassWanted = true;
        if (sensors == null) sensors = (SensorManager) getSystemService(SENSOR_SERVICE);
        if (sensors == null) { js("window.onNoCompass && window.onNoCompass()"); return; }
        sensors.unregisterListener(this);
        if (compass == null) compass = new Compass();
        lastDeg = -999;
        android.content.SharedPreferences w = Weather.prefs(this);
        if (w.contains("lat")) expectField(w.getFloat("lat", 0), w.getFloat("lng", 0));
        Sensor mag = sensors.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD), grav = sensors.getDefaultSensor(Sensor.TYPE_GRAVITY), game = sensors.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR);
        if (grav == null) grav = sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
        plainVector = mag == null || grav == null;
        if (plainVector) {
            Sensor s = sensors.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR);
            if (mag == null || s == null) { js("window.onNoCompass && window.onNoCompass()"); return; }   // without a magnetic sensor no direction can be known
            sensors.registerListener(this, s, SensorManager.SENSOR_DELAY_GAME); return;
        }
        sensors.registerListener(this, mag, SensorManager.SENSOR_DELAY_GAME);
        sensors.registerListener(this, grav, SensorManager.SENSOR_DELAY_GAME);
        if (game != null) sensors.registerListener(this, game, SensorManager.SENSOR_DELAY_GAME);
    }

    /** The Earth's field at this place, to notice a magnet or metal nearby. */
    void expectField(double lat, double lng) {
        if (compass == null) compass = new Compass();
        android.hardware.GeomagneticField f = new android.hardware.GeomagneticField((float) lat, (float) lng, 0, System.currentTimeMillis());
        compass.expect(f.getFieldStrength() / 1000.0, f.getInclination());
    }
    void compassLock(double deg) { if (compass != null) { if (deg < 0) compass.unlock(); else compass.lock(deg); lastDeg = -999; } }

    void stopCompass() {
        compassWanted = false;
        if (sensors != null) sensors.unregisterListener(this);
        if (compass != null) compass = null;   // the next visit starts fresh
    }

    @Override
    public void onSensorChanged(SensorEvent e) {
        Compass c = compass; if (c == null) return;
        int t = e.sensor.getType(); long now = System.currentTimeMillis();
        double deg; int q;
        if (t == Sensor.TYPE_ROTATION_VECTOR) {
            float[] v = e.values.length > 4 ? java.util.Arrays.copyOf(e.values, 4) : e.values;   // some phones send more numbers than Android accepts
            SensorManager.getRotationMatrixFromVector(rot, v);
            double[] r = new double[9]; for (int i = 0; i < 9; i++) r[i] = rot[i];
            deg = Compass.facing(r); q = Compass.FAIR;
        } else {
            if (t == Sensor.TYPE_MAGNETIC_FIELD) c.magnetic(e.values, now);
            else if (t == Sensor.TYPE_GAME_ROTATION_VECTOR) c.game(e.values);
            else c.gravity(e.values, now);
            if (!c.ready()) return;
            deg = c.heading(); q = c.quality();
        }
        int turn = getWindowManager().getDefaultDisplay().getRotation();
        if (turn != Surface.ROTATION_0) deg += turn == Surface.ROTATION_90 ? 90 : turn == Surface.ROTATION_180 ? 180 : 270;
        deg = Compass.norm(deg);
        if (now - lastHeadingPush < 40 || (q == lastQ && Math.abs(((deg - lastDeg + 540) % 360) - 180) < .25 && now - lastHeadingPush < 1000)) return;
        lastHeadingPush = now; lastDeg = deg; lastQ = q;
        js("window.onHeading && window.onHeading(" + String.format(java.util.Locale.US, "%.1f,%d,%.0f,%d,%.0f,%.0f", deg, q, c.lean(), c.locked() ? 1 : 0, c.strength(), c.learned() * 100) + ")");
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {
        if (sensor.getType() == Sensor.TYPE_MAGNETIC_FIELD && compass != null) compass.status(accuracy);
    }

    @Override
    protected void onPause() {
        super.onPause();
        zoomClear();
        if (sensors != null) sensors.unregisterListener(this);
    }

    /* ---------- the phone's light / dark ----------
       Read from this screen's own configuration. A change that does not say which one it is changes nothing, and one that lasts less than half
       a second (some phones pass through the other look while they switch wallpaper or wake up) is not followed. */
    volatile boolean sysNight = false;
    private Runnable themeRun;

    private boolean readNight(Configuration cfg) {
        int n = cfg.uiMode & Configuration.UI_MODE_NIGHT_MASK;
        if (n == Configuration.UI_MODE_NIGHT_UNDEFINED) return false;
        boolean d = n == Configuration.UI_MODE_NIGHT_YES;
        if (d == sysNight) return false;
        sysNight = d;
        return true;
    }

    private void themeSoon(Configuration cfg) {
        if (themeRun != null) root.removeCallbacks(themeRun);
        themeRun = () -> { themeRun = null; if (readNight(getResources().getConfiguration())) { AdhanLog.add(this, "المظهر: الجوال تحوّل إلى " + (sysNight ? "الليلي" : "النهاري")); js("window.onSystemTheme && window.onSystemTheme()"); } };
        root.postDelayed(themeRun, 500);
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        themeSoon(newConfig);
    }

    @Override
    protected void onDestroy() {
        if (hereStop != null) hereStop.run();
        if (current == this) current = null;
        super.onDestroy();
    }

    static final int REQ_PHOTO = 7702;
    private int photoFor = 0;

    private void maybePickPhotos(Intent i) {
        int id = i == null ? 0 : i.getIntExtra("photo_pick", 0);
        if (id == 0) return;
        i.removeExtra("photo_pick");
        photoFor = id;
        try { startActivityForResult(PhotoPickActivity.picker(), REQ_PHOTO); }
        catch (Exception e) { try { startActivityForResult(new Intent(Intent.ACTION_GET_CONTENT).setType("image/*").putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true), REQ_PHOTO); } catch (Exception ignored) { } }
        android.widget.Toast.makeText(this, L.t("اختر صورة أو أكثر للويدجت"), android.widget.Toast.LENGTH_SHORT).show();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        maybePickPhotos(intent);
        String go = intent.getStringExtra("go");
        if (web != null && goOk(go))
            web.evaluateJavascript("window.zGo && window.zGo('" + go + "')", null);
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        web.saveState(outState);
    }

    @Override
    protected void onResume() {
        super.onResume();
        KeepAliveService.sync(this);
        try { AdhanScheduler.scheduleNext(this); } catch (Exception ignored) { }
        if (compassWanted) startCompass();
        themeSoon(getResources().getConfiguration());
        AdhanScheduler.updatePinned(this);
        if (web != null) web.evaluateJavascript("window.onNativeResume && window.onNativeResume()", null);
    }

    @Override
    public void onBackPressed() {
        if (android.os.Build.VERSION.SDK_INT >= 33) { handleBack(); return; }
        handleBack();
    }

    // Back = one step back inside the app (close sheet/panel/bar, then web history); leave the app only when nothing is left.
    void handleBack() {
        if (web == null) { finish(); return; }
        web.evaluateJavascript("(window.zBack&&window.zBack())?'1':'0'", v -> {
            if (v != null && v.contains("1")) return;
            if (web.canGoBack()) web.goBack(); else finish();
        });
    }

    static boolean goOk(String g) {
        return g != null && java.util.Arrays.asList("azkar", "tasbih", "zakat", "qada", "morning", "evening", "sleep", "after", "adhan", "player", "clock", "weather", "alarm", "timer", "stopwatch", "calendar", "ramadan", "kahf").contains(g);
    }
}
