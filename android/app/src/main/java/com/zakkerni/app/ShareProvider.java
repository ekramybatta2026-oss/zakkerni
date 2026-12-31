package com.zakkerni.app;

import android.net.Uri;

/** Hands out the files being shared. Pictures in share/orig are announced as plain files: chat apps send a file untouched, but shrink anything that calls itself a picture. */
public class ShareProvider extends androidx.core.content.FileProvider {
    @Override public String getType(Uri uri) { return uri.getPathSegments().contains("orig") ? "application/octet-stream" : super.getType(uri); }
}
