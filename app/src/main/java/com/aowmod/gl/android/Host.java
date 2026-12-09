package com.aowmod.gl.android;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;

import java.io.File;
import java.io.InputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.Properties;

/** Process-wide access point used by the MIDP shim (storage, JAD properties, error reporting). */
public final class Host {
    private static volatile Activity activity;
    private static volatile Context app;
    private static final Properties PROPS = new Properties();
    /** First fatal error (shown on screen so it can be reported with a screenshot). */
    public static volatile String error;

    private Host() { }

    public static void init(Activity a) {
        activity = a;
        app = a.getApplicationContext();
        try {
            InputStream in = a.getAssets().open("jad.properties");
            try { PROPS.load(in); } finally { in.close(); }
        } catch (Exception ignored) { }
        File[] old = cacheDir().listFiles();
        if (old != null) for (File f : old) f.delete();
    }

    public static File dir(String name) {
        File d = new File(app.getFilesDir(), name);
        d.mkdirs();
        return d;
    }

    public static File cacheDir() {
        File d = new File(app.getCacheDir(), "snd");
        d.mkdirs();
        return d;
    }

    public static String property(String key) { return PROPS.getProperty(key); }

    public static void finishApp() {
        final Activity a = activity;
        if (a != null) a.runOnUiThread(new Runnable() { public void run() { a.finish(); } });
    }

    public static void openUrl(String url) {
        try {
            Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            app.startActivity(i);
        } catch (Exception ignored) { }
    }

    public static void reportError(String where, Throwable t) {
        if (error != null) return;
        StringWriter sw = new StringWriter();
        t.printStackTrace(new PrintWriter(sw));
        error = "ERROR (" + where + ")\n" + sw;
    }
}
