package com.zakkerni.app;

import android.content.Context;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.json.JSONObject;

/** English for notifications, widgets and the full-screen pages. Uses the same dictionary as the web interface (assets/www/en.json). */
final class L {
    private static Context app;
    private static Map<String, String> dict;
    private static Pattern re;
    private static final Map<String, String> cache = new HashMap<>();
    private static final Pattern AR = Pattern.compile("[\\u0621-\\u064a]");

    static void init(Context c) { app = c.getApplicationContext() == null ? c : c.getApplicationContext(); }

    static boolean en() {
        try { return app != null && "en".equals(AdhanScheduler.prefs(app).getString("lang", "ar")); } catch (Exception e) { return false; }
    }

    /** The English of an Arabic label. Text that is not fully covered by the dictionary (song titles, dhikr) is returned unchanged. */
    static synchronized String t(CharSequence cs) {
        if (cs == null) return "";
        String s = cs.toString();
        if (!en() || !AR.matcher(s).find()) return s;
        String o = cache.get(s);
        if (o != null) return o;
        try {
            if (dict == null) load();
            String x = s.replaceAll("(\\d{4})\\s*م(?![\\u0621-\\u064a])", "$1").replaceAll("(\\d{4})\\s*هـ", "$1 AH");
            Matcher m = re.matcher(x);
            StringBuffer b = new StringBuffer();
            while (m.find()) m.appendReplacement(b, Matcher.quoteReplacement(dict.get(m.group())));
            m.appendTail(b);
            o = b.toString().replace('،', ',').replace('؟', '?').replace('٪', '%');
            if (AR.matcher(o).find()) o = s;
        } catch (Exception e) { o = s; }
        if (cache.size() > 500) cache.clear();
        cache.put(s, o);
        return o;
    }

    private static void load() throws Exception {
        java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
        try (java.io.InputStream in = app.getAssets().open("www/en.json")) { byte[] b = new byte[8192]; int n; while ((n = in.read(b)) > 0) bo.write(b, 0, n); }
        JSONObject d = new JSONObject(bo.toString("UTF-8")).getJSONObject("d");
        Map<String, String> m = new HashMap<>();
        List<String> keys = new ArrayList<>();
        for (Iterator<String> it = d.keys(); it.hasNext(); ) { String k = it.next(); m.put(k, d.getString(k)); keys.add(k); }
        java.util.Collections.sort(keys, (a, b) -> b.length() - a.length());
        StringBuilder p = new StringBuilder("(?<![\\u0621-\\u065f\\u0670-\\u06d3])(?:");
        for (int i = 0; i < keys.size(); i++) { if (i > 0) p.append('|'); p.append(Pattern.quote(keys.get(i))); }
        re = Pattern.compile(p.append(")(?![\\u0621-\\u065f\\u0670-\\u06d3])").toString());
        dict = m;
    }
}
