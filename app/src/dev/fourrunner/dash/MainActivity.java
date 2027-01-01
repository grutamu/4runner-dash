package dev.fourrunner.dash;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.Base64;
import android.util.Log;
import android.view.MotionEvent;
import android.view.View;
import android.webkit.JavascriptInterface;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.WebResourceRequest;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import java.io.ByteArrayOutputStream;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;

/** The home screen: a full-screen WebView showing the bundled page, plus the bridge it uses. */
public class MainActivity extends Activity {
    private static final String PAGE = "file:///android_asset/index.html";
    static final String CARPLAY = "cn.manstep.phonemirrorBox";
    private final Handler ui = new Handler(Looper.getMainLooper());
    private App app;
    private WebView web;
    private TwLink.Listener frames;
    private Volume.Listener volListener;

    @SuppressLint({"SetJavaScriptEnabled", "AddJavascriptInterface"})
    @Override protected void onCreate(Bundle b) {
        super.onCreate(null);
        app = (App) getApplication();
        web = new WebView(this);
        web.setBackgroundColor(Color.parseColor("#0e1013"));
        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setDomStorageEnabled(true);
        web.getSettings().setTextZoom(100);
        web.getSettings().setBlockNetworkLoads(true); // only Uploader and Updater may use the network
        web.setOverScrollMode(View.OVER_SCROLL_NEVER);
        web.setWebViewClient(new WebViewClient() {
            // Only the bundled page may load, because the bridge below can open apps.
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) { return !r.getUrl().toString().startsWith(PAGE); }
            @Override public boolean onRenderProcessGone(WebView v, RenderProcessGoneDetail d) { recreate(); return true; }
        });
        web.addJavascriptInterface(new Bridge(), "Dash");
        web.loadUrl(PAGE);
        setContentView(web);
        volListener = v -> js("onVolume", v);
        app.volume.listener = volListener;
        frames = f -> { try { js("onFrame", TwLink.json(f)); } catch (org.json.JSONException e) { Log.e("Dash", "frame", e); } };
        app.tw.listeners.add(frames);
        IntentFilter f = new IntentFilter(Intent.ACTION_PACKAGE_ADDED);
        f.addAction(Intent.ACTION_PACKAGE_REMOVED); f.addDataScheme("package");
        registerReceiver(packages, f);
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION}, 1);
    }
    private final BroadcastReceiver packages = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) { js("onAppsChanged", ""); }
    };
    private void js(String fn, Object arg) {
        String a = arg instanceof String ? JSONObject.quote((String) arg) : String.valueOf(arg);
        ui.post(() -> { if (web != null) web.evaluateJavascript("window." + fn + "&&" + fn + "(" + a + ")", null); });
    }
    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); if (i.hasCategory(Intent.CATEGORY_HOME)) js("onHome", ""); }
    private boolean waking;
    /** A touch while the screen is off only wakes it, so it cannot press a button nobody can see. */
    @Override public boolean dispatchTouchEvent(MotionEvent e) {
        if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
            app.engine.stay();
            waking = app.screen.isOff();
            if (waking) { app.screen.on(); if (!app.screen.isOff()) app.engine.set("touchWakes", "1"); }
        }
        return waking || super.dispatchTouchEvent(e);
    }
    @Override public void onBackPressed() { js("onHome", ""); }
    @Override public void onWindowFocusChanged(boolean has) {
        super.onWindowFocusChanged(has);
        if (has) getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_FULLSCREEN
            | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
    }
    @Override protected void onResume() { super.onResume(); web.onResume(); app.engine.overlays.carplay = false; app.engine.overlays.hideReadout(); app.engine.resumed(this::carplay); app.screen.on(); startForegroundService(new Intent(this, DriveService.class)); }
    @Override protected void onPause() { super.onPause(); app.engine.paused(); web.onPause(); }
    @Override protected void onDestroy() {
        app.tw.listeners.remove(frames);
        if (app.volume.listener == volListener) app.volume.listener = null;
        unregisterReceiver(packages);
        WebView w = web; web = null;
        if (w.getParent() instanceof android.view.ViewGroup) ((android.view.ViewGroup) w.getParent()).removeView(w);
        w.destroy();
        super.onDestroy();
    }
    @Override public void onRequestPermissionsResult(int c, String[] p, int[] r) { startForegroundService(new Intent(this, DriveService.class)); }

    private boolean carplay() {
        boolean ok = start(getPackageManager().getLaunchIntentForPackage(CARPLAY));
        app.engine.overlays.carplay = ok;
        if (ok) app.engine.carplayOpened();
        return ok;
    }
    /** Opens an app where it was left, as a launcher does. */
    private boolean start(Intent i) { return i != null && launch(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)); }
    /** Opens one page of Android's settings. With start(), settings left open on another page would only come back to that page. */
    private boolean page(Intent i) { return launch(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); }
    private boolean launch(Intent i) {
        try { startActivity(i); return true; } catch (RuntimeException e) { return false; }
    }

    /** Called from the page, on a background thread. */
    private class Bridge {
        @JavascriptInterface public String state() {
            try {
                return new JSONObject().put("tw", app.tw.status).put("frames", app.tw.all()).put("car", app.car.status)
                    .put("values", new JSONObject(app.car.snapshot())).put("volume", app.volume.level).put("muted", app.volume.muted).put("bright", app.screen.level()).put("canDim", app.screen.allowed())
                    .put("call", app.volume.callJson()).put("playing", app.playing.json(app.engine.prefs.on("nowPlaying"))).put("overlay", Overlays.allowed(MainActivity.this)).put("drive", app.engine.json()).put("obd", app.obd.json()).put("carplay", app.carplay.state()).put("dongle", app.dongle.state()).put("dongleLink", app.link.state()).put("tailscale", app.tailscale.state()).put("update", app.engine.updater.json())
                    .put("log", app.log.file.getName()).put("lines", app.log.lines).toString();
            } catch (org.json.JSONException e) { return "{}"; }
        }
        @JavascriptInterface public String apps() {
            PackageManager pm = getPackageManager();
            JSONArray out = new JSONArray();
            List<ResolveInfo> all = pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0);
            all.sort(new ResolveInfo.DisplayNameComparator(pm));
            for (ResolveInfo r : all) {
                if (r.activityInfo.packageName.equals(getPackageName())) continue;
                try {
                    out.put(new JSONObject().put("name", r.loadLabel(pm).toString())
                        .put("id", r.activityInfo.packageName + "/" + r.activityInfo.name).put("icon", icon(r.loadIcon(pm))));
                } catch (Exception e) { Log.w("Dash", "app " + r.activityInfo.packageName, e); }
            }
            return out.toString();
        }
        private String icon(Drawable d) {
            Bitmap b = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888);
            d.setBounds(0, 0, 96, 96); d.draw(new Canvas(b));
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            b.compress(Bitmap.CompressFormat.PNG, 100, o); b.recycle();
            return "data:image/png;base64," + Base64.encodeToString(o.toByteArray(), Base64.NO_WRAP);
        }
        @JavascriptInterface public boolean open(String id) {
            ComponentName c = id == null ? null : ComponentName.unflattenFromString(id);
            if (c == null) return false;
            boolean isCarplay = CARPLAY.equals(c.getPackageName());
            boolean ok = start(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setComponent(c));
            app.engine.overlays.carplay = ok && isCarplay;
            if (ok && isCarplay) app.engine.carplayOpened();
            return ok;
        }
        @JavascriptInterface public boolean openPackage(String p) { return start(getPackageManager().getLaunchIntentForPackage(p)); }
        @JavascriptInterface public boolean carplay() { return MainActivity.this.carplay(); }
        /** Android's question about the CarPlay dongle. Returns "" once it has been asked, otherwise what to do first. */
        @JavascriptInterface public String keepDongle() {
            if (!app.engine.parked() || !app.engine.notInReverse()) return "Park first. Android's question would cover the backup camera.";
            return app.dongle.ask() ? "" : "The CarPlay dongle is not connected.";
        }
        @JavascriptInterface public void volume(int dir) { app.volume.step(dir > 0); }

        @JavascriptInterface public void mute() { app.volume.mute(); }
        @JavascriptInterface public boolean brightness(int percent, boolean keep) { return app.engine.brightness(percent, keep); }
        /** Android's own page for allowing the dash to change the brightness. */
        @JavascriptInterface public boolean allowBrightness() { return page(new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:" + getPackageName()))); }
        @JavascriptInterface public boolean screenOff() { return app.screen.off(); }
        /** The radio's own brighter and dimmer commands, only to find out in the truck which method works. */
        @JavascriptInterface public boolean radioLight(int dir) { return app.volume.call(dir > 0 ? Volume.LIGHT_UP : Volume.LIGHT_DOWN); }
        @JavascriptInterface public boolean wifi() { return page(new Intent(Settings.ACTION_WIFI_SETTINGS)); }
        @JavascriptInterface public boolean androidSettings() { return page(new Intent(Settings.ACTION_SETTINGS)); }
        /** Devices paired in Android's settings, and Android's own page for pairing one. */
        @JavascriptInterface public String paired() { return app.obd.paired().toString(); }
        @JavascriptInterface public boolean bluetooth() { return page(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS)); }
        @JavascriptInterface public boolean dial(String number) { return app.volume.dial(number); }
        @JavascriptInterface public boolean answer() { return app.volume.call(Volume.ANSWER); }
        @JavascriptInterface public boolean hangUp() { return app.volume.call(Volume.HANG_UP); }
        @JavascriptInterface public boolean media(String cmd) { return app.playing.control(cmd); }
        /** Android's own page for letting the dash see what other apps are playing. */
        @JavascriptInterface public boolean allowPlaying() { return page(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)); }

        /** Tuner commands, as the stock radio app sends them. */
        @JavascriptInterface public boolean radio(String cmd, int arg, int arg2) {
            switch (cmd) {
                case "seek": return app.tw.send(TwLink.TUNER, 1, arg > 0 ? 0 : 1);
                case "step": return app.tw.send(TwLink.TUNER, 2, arg > 0 ? 0 : 1);
                case "band": return arg >= 0 && arg <= 2 && app.tw.send(TwLink.TUNER, 5, arg);
                case "preset": return arg >= 0 && arg < 18 && app.tw.send(TwLink.PRESET, arg, arg2);
                case "on": return app.tw.fm(true);
                case "off": return app.tw.fm(false);
                default: return false;
            }
        }
        @JavascriptInterface public void mark() { app.log.write("mark", "user", ""); }
        @JavascriptInterface public String history() { return app.engine.history(); }
        /** One drive's graphs, by its start time. */
        @JavascriptInterface public String graph(String start) { return start != null && start.matches("\\d{1,15}") ? app.engine.graph(Long.parseLong(start)) : "null"; }
        @JavascriptInterface public boolean set(String key, String value) { return app.engine.set(key, value); }
        @JavascriptInterface public String uploadProblem(String url) { String p = dev.fourrunner.dash.core.Rules.uploadProblem(url); return p == null ? "" : p; }
        @JavascriptInterface public void uploadNow() { app.engine.uploader.send(); }
        @JavascriptInterface public void checkUpdate() { app.engine.updater.check(); }
        /** Returns "" once Android has been asked to install, otherwise what to do first. */
        @JavascriptInterface public String installUpdate() {
            if (!app.engine.parked()) return "Park first. The dash closes for a moment while it updates.";
            if (!getPackageManager().canRequestPackageInstalls())
                return page(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + getPackageName())))
                    ? "Allow 4Runner Dash here, go back, and tap Install again." : "This radio has no page for that permission.";
            return app.engine.updater.install();
        }
        @JavascriptInterface public void clearPath() { app.engine.clearPath(); }
        /** Android's own page for allowing the dash to draw over other apps. */
        @JavascriptInterface public boolean allowOverlays() {
            return page(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName())));
        }
        @JavascriptInterface public boolean alertOverCarplay() {
            if (!Overlays.allowed(MainActivity.this)) { allowOverlays(); return false; }
            if (!carplay()) return false;
            ui.postDelayed(() -> app.engine.alert("Test alert from your dash", "If you can read this over CarPlay, alerts will work."), 10000);
            return true;
        }
        @JavascriptInterface public boolean homeSettings() { return page(new Intent(Settings.ACTION_HOME_SETTINGS)); }
    }
}
