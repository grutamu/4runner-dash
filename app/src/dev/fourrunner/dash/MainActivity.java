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
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.Base64;
import android.util.Log;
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
public class MainActivity extends Activity implements LocationListener {
    private static final String PAGE = "file:///android_asset/index.html", CARPLAY = "cn.manstep.phonemirrorBox";
    private final Handler ui = new Handler(Looper.getMainLooper());
    private App app;
    private WebView web;
    private Volume volume;
    private AlertOverlay overlay;
    private LocationManager gps;

    @SuppressLint({"SetJavaScriptEnabled", "AddJavascriptInterface"})
    @Override protected void onCreate(Bundle b) {
        super.onCreate(null);
        app = (App) getApplication();
        overlay = new AlertOverlay(getApplicationContext());
        gps = getSystemService(LocationManager.class);
        web = new WebView(this);
        web.setBackgroundColor(Color.parseColor("#0e1013"));
        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setDomStorageEnabled(true);
        web.getSettings().setTextZoom(100);
        web.setOverScrollMode(View.OVER_SCROLL_NEVER);
        web.setWebViewClient(new WebViewClient() {
            // Only the bundled page may load, because the bridge below can open apps.
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) { return !r.getUrl().toString().startsWith(PAGE); }
            @Override public boolean onRenderProcessGone(WebView v, RenderProcessGoneDetail d) { recreate(); return true; }
        });
        web.addJavascriptInterface(new Bridge(), "Dash");
        web.loadUrl(PAGE);
        setContentView(web);
        volume = new Volume(this, v -> js("onVolume", v));
        app.tw.listener = f -> { try { js("onFrame", TwLink.json(f)); } catch (org.json.JSONException e) { Log.e("Dash", "frame", e); } };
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
    @Override public void onBackPressed() { js("onHome", ""); }
    @Override public void onWindowFocusChanged(boolean has) {
        super.onWindowFocusChanged(has);
        if (has) getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_FULLSCREEN
            | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
    }
    @Override protected void onResume() { super.onResume(); web.onResume(); startGps(); }
    @Override protected void onPause() { super.onPause(); web.onPause(); gps.removeUpdates(this); }
    @Override protected void onDestroy() {
        app.tw.listener = null;
        unregisterReceiver(packages);
        unbindService(volume);
        WebView w = web; web = null; w.destroy();
        super.onDestroy();
    }
    @Override public void onRequestPermissionsResult(int c, String[] p, int[] r) { startGps(); }

    private void startGps() {
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) return;
        try { gps.requestLocationUpdates(LocationManager.GPS_PROVIDER, 500, 0, this); } catch (RuntimeException e) { Log.e("Dash", "gps", e); }
    }
    @Override public void onLocationChanged(Location l) { // coordinates are deliberately not passed on
        try {
            js("onGps", new JSONObject().put("speed", l.hasSpeed() ? l.getSpeed() : JSONObject.NULL)
                .put("bearing", l.hasBearing() ? l.getBearing() : JSONObject.NULL).put("alt", l.hasAltitude() ? l.getAltitude() : JSONObject.NULL));
        } catch (org.json.JSONException e) { Log.e("Dash", "gps", e); }
    }
    @Override public void onStatusChanged(String p, int s, Bundle b) {}
    @Override public void onProviderEnabled(String p) {}
    @Override public void onProviderDisabled(String p) {}

    private boolean start(Intent i) {
        if (i == null) return false;
        try { startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)); return true; }
        catch (RuntimeException e) { return false; }
    }

    /** Called from the page, on a background thread. */
    private class Bridge {
        @JavascriptInterface public String state() {
            try {
                return new JSONObject().put("tw", app.tw.status).put("frames", app.tw.all()).put("car", app.car.status)
                    .put("values", new JSONObject(app.car.snapshot())).put("volume", volume.level).put("overlay", AlertOverlay.allowed(MainActivity.this))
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
            return start(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setComponent(ComponentName.unflattenFromString(id)));
        }
        @JavascriptInterface public boolean openPackage(String p) { return start(getPackageManager().getLaunchIntentForPackage(p)); }
        @JavascriptInterface public boolean carplay() { return openPackage(CARPLAY); }
        @JavascriptInterface public void volume(int dir) { volume.step(dir > 0); }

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
        @JavascriptInterface public boolean alertOverCarplay() {
            if (!AlertOverlay.allowed(MainActivity.this)) {
                start(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName())));
                return false;
            }
            carplay();
            ui.postDelayed(() -> overlay.show("Test alert from your dash", "If you can read this over CarPlay, alerts will work."), 10000);
            return true;
        }
        @JavascriptInterface public boolean homeSettings() { return start(new Intent(Settings.ACTION_HOME_SETTINGS)); }
    }
}
