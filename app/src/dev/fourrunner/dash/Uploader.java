package dev.fourrunner.dash;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.os.Handler;
import android.os.HandlerThread;
import android.util.Log;
import dev.fourrunner.dash.core.Rules;
import java.io.File;
import java.io.FileWriter;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.file.Files;
import java.util.Arrays;

/**
 * Sends drive data to VictoriaMetrics, which Grafana can read. Off unless switched on and given an address.
 * Readings queue on the radio with their own times and go when Wi-Fi is available. Location is never included.
 */
class Uploader {
    private static final long MAX_QUEUE = 40L << 20, MAX_FILE = 1L << 20;
    private final Context ctx;
    private final Prefs prefs;
    private final File dir;
    private final Handler bg;
    private volatile String status = "Nothing sent yet";

    Uploader(Context c, Prefs p) {
        ctx = c; prefs = p;
        dir = new File(c.getFilesDir(), "upload"); dir.mkdirs();
        HandlerThread t = new HandlerThread("upload"); t.start();
        bg = new Handler(t.getLooper());
    }
    String status() { return status; }

    void add(String lines) {
        if (lines.isEmpty()) return;
        bg.post(() -> {
            File f = new File(dir, "current");
            if (f.length() > MAX_FILE) rotate();
            try (FileWriter w = new FileWriter(f, true)) { w.write(lines); } catch (java.io.IOException e) { Log.e("Dash", "queue", e); }
        });
    }
    private void rotate() {
        File f = new File(dir, "current");
        if (f.length() > 0) f.renameTo(new File(dir, System.currentTimeMillis() + ".prom"));
        File[] all = queued();
        long total = 0;
        for (int i = all.length - 1; i >= 0; i--) { total += all[i].length(); if (total > MAX_QUEUE) all[i].delete(); } // oldest go first
    }
    private File[] queued() {
        File[] a = dir.listFiles((d, n) -> n.endsWith(".prom"));
        if (a == null) return new File[0];
        Arrays.sort(a);
        return a;
    }
    private boolean onWifi() {
        ConnectivityManager m = ctx.getSystemService(ConnectivityManager.class);
        NetworkCapabilities c = m.getNetworkCapabilities(m.getActiveNetwork());
        return c != null && c.hasTransport(NetworkCapabilities.TRANSPORT_WIFI);
    }

    void send() { bg.post(this::sendNow); }
    private void sendNow() {
        String base = prefs.get("uploadUrl").trim(), problem = base.isEmpty() ? "Add the address first" : Rules.uploadProblem(base);
        if (problem != null) { status = problem; return; }
        if (!onWifi()) { status = "Waiting for Wi-Fi"; return; }
        rotate();
        for (File f : queued()) {
            HttpURLConnection c = null;
            try {
                c = (HttpURLConnection) new URL(base.replaceAll("/+$", "") + "/api/v1/import/prometheus").openConnection();
                c.setConnectTimeout(8000); c.setReadTimeout(15000);
                c.setInstanceFollowRedirects(false); // never carry data on to an address that was not entered
                c.setRequestMethod("POST"); c.setDoOutput(true);
                c.setFixedLengthStreamingMode(f.length());
                try (OutputStream o = c.getOutputStream()) { Files.copy(f.toPath(), o); }
                int code = c.getResponseCode();
                if (code < 200 || code >= 300) { status = "The server answered " + code + "; will try again"; return; }
                f.delete();
                status = "Last sent " + new java.text.SimpleDateFormat("MMM d, h:mm a", java.util.Locale.US).format(new java.util.Date());
            } catch (java.io.IOException e) { status = "Could not reach the server; will try again"; return; }
            finally { if (c != null) c.disconnect(); }
        }
    }
}
