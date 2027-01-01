package dev.fourrunner.dash;

import android.content.Context;
import android.os.Handler;
import android.os.HandlerThread;
import android.util.Log;
import org.json.JSONObject;
import java.io.File;
import java.io.FileWriter;
import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Date;
import java.util.Locale;

/** Writes one JSON line whenever a value changes. Stays on the radio; location is never written. */
class Recorder {
    private static final int KEEP = 30;
    private static final long MAX = 8L << 20;
    private final Handler bg;
    final File file;
    private FileWriter out;
    private long size;
    volatile int lines;

    Recorder(Context c) {
        File base = c.getExternalFilesDir(null);
        File dir = new File(base != null ? base : c.getFilesDir(), "log");
        dir.mkdirs();
        File[] old = dir.listFiles();
        if (old != null && old.length >= KEEP) { // our own older logs only
            Arrays.sort(old);
            for (int i = 0; i <= old.length - KEEP; i++) old[i].delete();
        }
        file = new File(dir, new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(new Date()) + ".jsonl");
        HandlerThread t = new HandlerThread("recorder"); t.start();
        bg = new Handler(t.getLooper());
    }
    void write(final String src, final String key, final String value) {
        final long now = System.currentTimeMillis();
        bg.post(() -> {
            if (size > MAX) return;
            try {
                if (out == null) out = new FileWriter(file, true);
                String s = new JSONObject().put("t", now).put("src", src).put("key", key).put("v", value) + "\n";
                out.write(s); out.flush(); // the radio loses power without warning
                size += s.length(); lines++;
            } catch (Exception e) { Log.e("Dash", "log", e); }
        });
    }
}
