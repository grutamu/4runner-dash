package dev.fourrunner.dash;

import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentSender;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.SystemClock;
import android.util.Log;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Gets new versions from this project's GitHub releases, which .github/workflows/build.yml makes from every push to main.
 * It downloads by itself, but Android asks before installing, and refuses anything not signed with the same key.
 * Nothing about the truck is sent.
 */
class Updater {
    private static final String RELEASES = "https://github.com/grutamu/4runner-dash/releases";
    private static final long EVERY = 6 * 3600_000L, RETRY = 5 * 60_000L;
    private static final int MAX = 30 << 20;

    private final Context ctx;
    private final Recorder log;
    private final Handler bg;
    private final File apk, info;
    private long mine;
    private String myName = "";
    private volatile long next = SystemClock.elapsedRealtime() + 30_000; // let the radio finish starting
    private volatile String text = "Not checked yet";
    private volatile JSONObject ready;

    Updater(Context c, Recorder log) {
        ctx = c; this.log = log;
        File dir = new File(c.getFilesDir(), "update"); dir.mkdirs();
        apk = new File(dir, "dash.apk"); info = new File(dir, "update.json");
        try {
            PackageInfo p = c.getPackageManager().getPackageInfo(c.getPackageName(), 0);
            mine = p.getLongVersionCode(); myName = p.versionName;
        } catch (PackageManager.NameNotFoundException e) { throw new IllegalStateException(e); }
        HandlerThread t = new HandlerThread("update"); t.start();
        bg = new Handler(t.getLooper());
        bg.post(() -> { // one fetched on an earlier start can be installed without a connection
            try { if (info.exists()) accept(new JSONObject(new String(Files.readAllBytes(info.toPath()), StandardCharsets.UTF_8))); }
            catch (IOException | JSONException e) { Log.w("Dash", "saved update", e); }
        });
    }

    JSONObject json() throws JSONException {
        JSONObject r = ready;
        return new JSONObject().put("text", text).put("ready", r != null).put("version", r == null ? "" : r.getString("name")).put("notes", r == null ? "" : r.optString("notes"));
    }

    /** Called once a second. */
    void tick() { if (SystemClock.elapsedRealtime() >= next) check(); }
    void check() { next = SystemClock.elapsedRealtime() + RETRY; bg.post(this::checkNow); }

    private void checkNow() {
        try {
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            fetch(RELEASES + "/latest/download/update.json", o, 1 << 16);
            JSONObject u = new JSONObject(o.toString("UTF-8"));
            if (!accept(u)) {
                String name = u.getString("name");
                if (!name.matches("[0-9.]{1,20}")) throw new JSONException("version name");
                text = "Getting version " + name + "…";
                ready = null; info.delete();
                try (FileOutputStream f = new FileOutputStream(apk)) { fetch(RELEASES + "/download/v" + name + "/4runner-dash.apk", f, MAX); f.getFD().sync(); }
                Files.write(info.toPath(), u.toString().getBytes(StandardCharsets.UTF_8));
                if (!accept(u)) throw new IOException("The download does not match its checksum");
            }
            next = SystemClock.elapsedRealtime() + EVERY;
        } catch (IOException | JSONException e) {
            Log.w("Dash", "update", e);
            log.write("update", "problem", String.valueOf(e));
            if (ready == null) text = "Version " + myName + ". Could not reach GitHub; will try again";
        }
    }
    /** True when there is nothing left to download: this version is no newer, or it is already here and intact. */
    private boolean accept(JSONObject u) throws IOException, JSONException {
        if (u.getLong("code") <= mine) {
            ready = null; apk.delete(); info.delete();
            text = "Up to date: version " + myName;
            return true;
        }
        if (!apk.exists() || !u.getString("sha256").equalsIgnoreCase(sha256(apk))) return false;
        if (ready == null) log.write("update", "ready", u.getString("name"));
        ready = u;
        text = "Version " + u.getString("name") + " is ready to install";
        return true;
    }
    private static void fetch(String url, OutputStream out, int max) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection(); // follows GitHub's redirect, but never from https to http
        c.setConnectTimeout(10_000); c.setReadTimeout(20_000); c.setUseCaches(false);
        c.setRequestProperty("User-Agent", "4runner-dash");
        try {
            if (c.getResponseCode() != 200) throw new IOException("GitHub answered " + c.getResponseCode());
            try (InputStream in = c.getInputStream()) {
                byte[] b = new byte[16384];
                int n, total = 0;
                while ((n = in.read(b)) > 0) { if ((total += n) > max) throw new IOException("Too large"); out.write(b, 0, n); }
            }
        } finally { c.disconnect(); }
    }
    private static String sha256(File f) throws IOException {
        try {
            StringBuilder s = new StringBuilder();
            for (byte b : MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(f.toPath()))) s.append(String.format("%02x", b));
            return s.toString();
        } catch (java.security.NoSuchAlgorithmException e) { throw new IOException(e); }
    }

    /** Hands the download to Android, which shows its own question. Returns "" or what is wrong. */
    String install() {
        if (ready == null) return "No update is ready.";
        bg.post(() -> {
            PackageInstaller pi = ctx.getPackageManager().getPackageInstaller();
            for (PackageInstaller.SessionInfo s : pi.getMySessions()) try { pi.abandonSession(s.getSessionId()); } catch (RuntimeException ignored) { }
            PackageInstaller.SessionParams p = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
            p.setAppPackageName(ctx.getPackageName());
            try (PackageInstaller.Session s = pi.openSession(pi.createSession(p))) {
                try (OutputStream o = s.openWrite("dash", 0, apk.length())) { Files.copy(apk.toPath(), o); s.fsync(o); }
                IntentSender done = PendingIntent.getBroadcast(ctx, 0, new Intent(ctx, Result.class), PendingIntent.FLAG_UPDATE_CURRENT).getIntentSender();
                s.commit(done);
            } catch (IOException | RuntimeException e) { Log.e("Dash", "install", e); text = "Could not start the install: " + e.getMessage(); }
        });
        return "";
    }

    public static class Result extends BroadcastReceiver {
        @Override public void onReceive(Context c, Intent i) {
            App app = (App) c.getApplicationContext();
            int status = i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
            if (status == PackageInstaller.STATUS_SUCCESS) return;
            if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
                // Shifted into reverse since the tap: the question must not open over the camera.
                if (app.engine.parked()) c.startActivity(((Intent) i.getParcelableExtra(Intent.EXTRA_INTENT)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                return;
            }
            String why = i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE);
            app.log.write("update", "install failed", status + " " + why);
            app.engine.updater.text = status == PackageInstaller.STATUS_FAILURE_ABORTED ? "Not installed yet. Tap Install when you are ready"
                : status == PackageInstaller.STATUS_FAILURE_CONFLICT ? "Android refused it: this copy was signed with a different key" : "Android could not install it: " + why;
        }
    }
}
