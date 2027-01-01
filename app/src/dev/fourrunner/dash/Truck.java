package dev.fourrunner.dash;

import android.util.Log;
import dev.fourrunner.dash.core.Codes;
import dev.fourrunner.dash.core.DriveLog;
import dev.fourrunner.dash.core.FillUps;
import dev.fourrunner.dash.core.Rules;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * What the dash does with the data adapter's readings: heat and tire alerts, fault codes, fill-ups, and the graphs of each
 * drive (which also work without an adapter). Called by Engine, which holds its lock and does the file work.
 */
class Truck {
    static final String[] WHEELS = {"Front left", "Front right", "Rear left", "Rear right"};
    private static final int MAX_FILLS = 300;

    private final Engine engine;
    private final ObdLink obd;
    private final Prefs prefs;
    private final Rules.Latch hotTrans = new Rules.Latch(15_000), hotCoolant = new Rules.Latch(10_000);
    private final Rules.Latch[] lowTire = {new Rules.Latch(90_000), new Rules.Latch(90_000), new Rules.Latch(90_000), new Rules.Latch(90_000)};
    private final FillUps fuel = new FillUps();
    private JSONArray fills;
    /** The last fault codes read: t, light, stored, pending, permanent, and when each stored code was first seen. */
    private JSONObject codes;
    private long codesSaved = -1, fuelSaved = -1;
    private DriveLog log;

    Truck(Engine engine, ObdLink obd, Prefs prefs) {
        this.engine = engine; this.obd = obd; this.prefs = prefs;
        fills = engine.readArray("fills.json");
        codes = object("codes.json");
        JSONObject f = object("fuel.json");
        fuel.before = f.optDouble("before"); fuel.beforeOdo = f.optDouble("beforeOdo"); fuel.peak = f.optDouble("peak");
        fuel.startLevel = f.optDouble("startLevel"); fuel.startOdo = f.optDouble("startOdo"); fuel.lastFillOdo = f.optDouble("lastFillOdo");
    }
    private JSONObject object(String name) {
        String s = engine.read(name);
        try { return s == null ? new JSONObject() : new JSONObject(s); } catch (JSONException e) { return new JSONObject(); }
    }

    /** Once a second. The heat alerts come last, so nothing else can replace them on screen. */
    void step(long now, long up) {
        try { fillUps(now, up); faults(now, up); } catch (JSONException e) { Log.e("Dash", "truck", e); }
        if (prefs.on("tireWatch")) {
            double[] psi = tires(); double low = prefs.num("tirePsi");
            for (int i = 0; i < 4; i++) if (lowTire[i].update(up, psi[i] < low, psi[i] > low + 2))
                engine.alert(WHEELS[i] + " tire is low", String.format(Locale.US, "%.0f psi. Your limit is set to %.0f.", psi[i], low));
        }
        double c = obd.get("coolant"), t = obd.get("transPan"), maxC = prefs.num("coolantMax"), maxT = prefs.num("transMax");
        if (prefs.on("hotTrans") && hotTrans.update(up, t >= maxT, t < maxT - 10))
            engine.alert(String.format(Locale.US, "Transmission is hot: %.0f°F", t), "Ease off. If it keeps climbing, stop somewhere safe and let it idle in Park.");
        if (prefs.on("hotCoolant") && hotCoolant.update(up, c >= maxC, c < maxC - 10))
            engine.alert(String.format(Locale.US, "Engine is hot: %.0f°F", c), "Stop somewhere safe and turn it off. Do not open the radiator cap.");
    }

    /* ---------- tires ---------- */

    /** Pressures as front left, front right, rear left, rear right. NaN when that sensor has not been heard. */
    private double[] tires() {
        int[] map = Rules.tireMap(prefs.get("tireMap"));
        double[] out = new double[4];
        for (int i = 0; i < 4; i++) out[i] = obd.get("tire" + map[i]);
        return out;
    }

    /* ---------- fault codes ---------- */

    private void faults(long now, long up) throws JSONException {
        Map<String, List<String>> read = obd.codes();
        List<String> stored = read.get("stored");
        if (stored == null) return;
        JSONObject next = new JSONObject(), first = new JSONObject(), had = codes.optJSONObject("first");
        List<String> fresh = new ArrayList<>();
        for (String c : stored) {
            if (had == null || !had.has(c)) fresh.add(c);
            first.put(c, had == null ? now : had.optLong(c, now));
        }
        double light = obd.get("light");
        next.put("t", now).put("light", Double.isNaN(light) ? codes.opt("light") : (Object) (light == 1)).put("stored", new JSONArray(stored)).put("first", first)
            .put("pending", latest(read, "pending")).put("permanent", latest(read, "permanent"));
        boolean same = codes.has("t");
        for (String k : new String[]{"stored", "pending", "permanent", "light"}) same &= String.valueOf(codes.opt(k)).equals(String.valueOf(next.opt(k)));
        codes = next;
        if (!same || codesSaved < 0 || up - codesSaved > 600_000) { codesSaved = up; engine.write("codes.json", codes.toString()); }
        if (!fresh.isEmpty() && prefs.on("codes"))
            engine.alert(fresh.size() == 1 ? "New engine code: " + fresh.get(0) : fresh.size() + " new engine codes", fresh.size() == 1 ? Codes.describe(fresh.get(0)) : "See Truck, Service for what they mean.");
    }
    /** What was just read, or the last known until the truck has answered this one. */
    private JSONArray latest(Map<String, List<String>> read, String kind) {
        List<String> now = read.get(kind);
        JSONArray old = codes.optJSONArray(kind);
        return now != null ? new JSONArray(now) : old != null ? old : new JSONArray();
    }
    private JSONArray explain(String kind) throws JSONException {
        JSONArray out = new JSONArray(), in = codes.optJSONArray(kind);
        JSONObject first = codes.optJSONObject("first");
        for (int i = 0; in != null && i < in.length(); i++) {
            String c = in.getString(i);
            out.put(new JSONObject().put("code", c).put("text", Codes.describe(c)).put("first", first != null && first.has(c) ? first.get(c) : JSONObject.NULL));
        }
        return out;
    }

    /* ---------- fill-ups ---------- */

    private void fillUps(long now, long up) throws JSONException {
        if (!prefs.on("fillUps")) return;
        FillUps.Fill f = fuel.add(now, obd.get("fuel"), obd.get("odometer"));
        if (f != null) {
            fills = Engine.add(fills, new JSONObject().put("t", f.t).put("added", f.added).put("full", f.full).put("miles", Engine.num(f.miles))
                .put("mpg", Engine.num(f.mpg)).put("measured", Engine.num(f.measuredMiles)).put("used", Engine.num(f.used)), MAX_FILLS);
            engine.write("fills.json", fills.toString());
        }
        if (f == null && fuelSaved >= 0 && up - fuelSaved < 60_000 || Double.isNaN(fuel.before)) return;
        fuelSaved = up;
        engine.write("fuel.json", new JSONObject().put("before", Engine.num(fuel.before)).put("beforeOdo", Engine.num(fuel.beforeOdo)).put("peak", Engine.num(fuel.peak))
            .put("startLevel", Engine.num(fuel.startLevel)).put("startOdo", Engine.num(fuel.startOdo)).put("lastFillOdo", Engine.num(fuel.lastFillOdo)).toString());
    }
    JSONArray fills() { return fills; }

    /* ---------- graphs of each drive ---------- */

    /** Once a second during a drive, with the readings Engine already has. */
    void record(long start, long now, double mph, double volts, double feet, double mpg) {
        if (log == null || log.start != start) log = restore(start);
        log.add(now, new double[]{mph, obd.get("rpm"), obd.get("transPan"), obd.get("transConverter"), obd.get("coolant"), volts, feet, mpg});
    }
    void save() { if (log != null) engine.write(file(log.start), json(log)); }
    void finish(boolean keep, long start) {
        if (log == null || log.start != start) return;
        if (keep) save();
        log = null;
    }
    String graph(long start) {
        if (log != null && log.start == start) return json(log);
        String s = engine.read(file(start));
        return s == null ? "null" : s;
    }
    static String file(long start) { return "drives/" + start + ".json"; }

    private static String json(DriveLog d) {
        try {
            JSONObject keys = new JSONObject();
            for (int k = 0; k < DriveLog.KEYS.length; k++) {
                if (d.n[k] == 0) continue;
                JSONArray a = new JSONArray();
                for (int i = 0; i < d.size(); i++) a.put(tenth(d.at(i, k)));
                keys.put(DriveLog.KEYS[k], new JSONObject().put("min", tenth(d.min[k])).put("max", tenth(d.max[k])).put("avg", tenth(d.average(k))).put("n", d.n[k]).put("d", a));
            }
            return new JSONObject().put("start", d.start).put("every", d.every).put("keys", keys).toString();
        } catch (JSONException e) { return "null"; }
    }
    private static Object tenth(double v) { return Double.isNaN(v) ? JSONObject.NULL : (Object) (Math.round(v * 10) / 10.0); }
    /** Carries on with a drive that was cut short by the radio losing power. */
    private DriveLog restore(long start) {
        DriveLog d = new DriveLog(start);
        String s = engine.read(file(start));
        if (s == null) return d;
        try {
            JSONObject o = new JSONObject(s), keys = o.getJSONObject("keys");
            d.every = Math.max(5, o.getInt("every"));
            for (int k = 0; k < DriveLog.KEYS.length; k++) {
                JSONObject x = keys.optJSONObject(DriveLog.KEYS[k]);
                if (x == null) continue;
                d.min[k] = x.getDouble("min"); d.max[k] = x.getDouble("max"); d.n[k] = x.getLong("n"); d.sum[k] = x.getDouble("avg") * d.n[k];
                JSONArray a = x.getJSONArray("d");
                for (int i = 0; i < Math.min(DriveLog.MAX, a.length()); i++) d.restore(i, k, a.optDouble(i));
            }
            return d;
        } catch (JSONException e) { return new DriveLog(start); }
    }

    /* ---------- for the page ---------- */

    void json(JSONObject o) throws JSONException {
        JSONArray t = new JSONArray();
        for (double p : tires()) t.put(Engine.num(p));
        double c = obd.get("coolant"), pan = obd.get("transPan");
        o.put("tires", t).put("spare", Engine.num(obd.get("tire4")))
            .put("hot", new JSONObject().put("trans", prefs.on("hotTrans") && pan >= prefs.num("transMax")).put("coolant", prefs.on("hotCoolant") && c >= prefs.num("coolantMax")))
            .put("tankMpg", Engine.num(fuel.soFar()))
            .put("codes", codes.has("t") ? new JSONObject().put("t", codes.get("t")).put("light", codes.opt("light")).put("stored", explain("stored")).put("pending", explain("pending")).put("permanent", explain("permanent")) : JSONObject.NULL);
    }
}
