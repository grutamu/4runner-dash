package dev.fourrunner.dash;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.LinkedHashMap;
import java.util.Map;
import org.json.JSONObject;

/** Every switch and saved value. Only the keys listed here can be read or changed from the page. */
class Prefs {
    static final Map<String, String> DEFAULTS = new LinkedHashMap<>();
    static {
        String[][] d = {
            // Drawn over CarPlay. Starts off until it has been checked against the backup camera in the truck.
            {"readout", "0"}, {"readoutCorner", "br"},
            // Starts AutoKit and opens it by itself, so it also starts off until checked against the backup camera.
            {"autoCarplay", "0"},
            {"dongleLink", "1"},   // stops the CarPlay dongle from restarting every 12 s; see DongleLink
            {"nowPlaying", "1"},
            {"autoDim", "1"}, {"brightDay", ""}, {"brightNight", ""}, {"touchWakes", "0"},
            {"battery", "1"}, {"lowVolts", "12.8"},
            {"trips", "1"},
            {"range", "1"}, {"rangeMiles", "40"},
            {"trail", "1"},
            {"path", "0"},   // saves location on the radio
            {"autoNight", "1"},
            {"service", "1"}, {"odo", "0"}, {"oilEvery", "10000"}, {"oilAt", "0"}, {"tiresEvery", "5000"}, {"tiresAt", "0"},
            {"favorites", "1"}, {"favoriteApps", "[]"},
            {"upload", "0"}, {"uploadUrl", ""},   // sends drive data over Wi-Fi
            // These need the data adapter. Temperatures in F, see docs/features.md for why these.
            {"hotTrans", "1"}, {"transMax", "240"}, {"hotCoolant", "1"}, {"coolantMax", "230"},
            {"tireWatch", "1"}, {"tirePsi", "28"}, {"tireMap", "0,1,2,3"}, {"codes", "1"}, {"fillUps", "1"},
            {"obd", "0"}, {"obdDevice", ""},   // Bluetooth OBD-II adapter; empty means the first paired OBDLink
            {"updates", "1"}, {"updateSeen", ""},   // looks on GitHub; updateSeen is the version last offered on screen
            {"tailscale", "1"},   // starts Tailscale again after the radio stops it
            {"doors", "1"}, {"doorNames", "{}"},
            {"stations", "1"}, {"stationList", "[]"}};
        for (String[] x : d) DEFAULTS.put(x[0], x[1]);
    }
    private final SharedPreferences p;
    Prefs(Context c) { p = c.getSharedPreferences("dash", Context.MODE_PRIVATE); }

    String get(String k) { return p.getString(k, DEFAULTS.get(k)); }
    boolean on(String k) { return "1".equals(get(k)); }
    double num(String k) { try { return Double.parseDouble(get(k)); } catch (RuntimeException e) { return Double.parseDouble(DEFAULTS.get(k)); } }
    boolean set(String k, String v) {
        if (!DEFAULTS.containsKey(k) || v == null || v.length() > 4000) return false;
        p.edit().putString(k, v).apply();
        return true;
    }
    JSONObject json() throws org.json.JSONException {
        JSONObject o = new JSONObject();
        for (String k : DEFAULTS.keySet()) o.put(k, get(k));
        return o;
    }
}
