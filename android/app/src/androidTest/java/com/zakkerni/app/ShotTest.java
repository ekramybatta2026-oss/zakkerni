package com.zakkerni.app;
import android.app.*; import android.content.*; import android.graphics.*; import android.webkit.*;
import androidx.test.platform.app.InstrumentationRegistry; import org.junit.Test; import java.io.*; import java.util.concurrent.*;
public class ShotTest {
    final Instrumentation in = InstrumentationRegistry.getInstrumentation(); final Context c = in.getTargetContext(); PrintWriter log;
    void shot(String n) throws Exception { try (OutputStream o = new FileOutputStream(new File(c.getExternalFilesDir(null), n + ".png"))) { in.getUiAutomation().takeScreenshot().compress(Bitmap.CompressFormat.PNG, 100, o); } }
    String js(MainActivity a, String s) throws Exception { CompletableFuture<String> f = new CompletableFuture<>(); in.runOnMainSync(() -> a.web.evaluateJavascript(s, f::complete)); return f.get(20, TimeUnit.SECONDS); }
    @Test public void shots() throws Exception {
        log = new PrintWriter(new File(c.getExternalFilesDir(null), "loc.txt"));
        MainActivity a = (MainActivity) in.startActivitySync(new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        Thread.sleep(9000);
        js(a, "(()=>{for(const k in localStorage){}})()"); js(a, "zGo('mosques')");
        for (int i = 0; i < 5; i++) { Thread.sleep(4000); log.println(i * 4 + "s " + js(a, "[document.querySelector('#mWhere').textContent, decodeURIComponent(document.querySelector('#mMap').href), document.querySelectorAll('.mrow').length, [...document.querySelectorAll('.mrow')].slice(0,3).map(r=>r.innerText.replace(/\\n/g,' ')+' '+r.querySelector('a').href)].join(' | ')")); log.flush(); }
        shot("mosques");
        js(a, "document.querySelector('#mMap').click()"); Thread.sleep(6000); shot("maps_app"); log.close();
    }
}
