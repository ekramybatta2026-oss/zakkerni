package com.zakkerni.app;

import android.net.Uri;

/** Hands out the files being shared. A link ending in ?raw=1 is announced as a plain file: Telegram sends a file untouched, but shrinks anything that calls itself a picture. */
public class ShareProvider extends androidx.core.content.FileProvider {
    @Override public String getType(Uri uri) { return uri.getQueryParameter("raw") != null ? "application/octet-stream" : super.getType(uri); }
}
