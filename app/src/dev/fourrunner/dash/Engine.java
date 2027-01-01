package dev.fourrunner.dash;

import android.location.Location;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.os.SystemClock;
import android.util.AtomicFile;
import android.util.Log;
import dev.fourrunner.dash.core.Rules;
import dev.fourrunner.dash.core.Trip;
import java.io.File;
import java.io.FileOutputStream;
import java.io.FileWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Everything that has to keep going while CarPlay is on screen: trips, alerts, the readout, mileage, the saved
 * path and uploads. Runs on the main thread once a second; files are written on their own thread.
 */
class Engine {
    static final double MILE = 1609.344, FOOT = 0.3048, MPH = 2.23694;
    private static final long NEW_TRIP_GAP = 15 * 60_000;
    private static final int MAX_TRIPS = 500, MAX_PATH = 6000, MAX_GRAPHS = 150;

    private final App ctx;
    final Prefs prefs;
    private final CarInfo car;
    final Overlays overlays;
    final Uploader uploader;
    final Updater updater;
    private final Handler ui = new Handler(Looper.getMainLooper()), io;
    private final File dir;

    // Latest readings. NaN means not known, and is never replaced by a guess.
    private double speed = Double.NaN, alt = Double.NaN, bearing = Double.NaN, volts = Double.NaN, range = Double.NaN;
    private double mpg = Double.NaN, boxMpg = Double.NaN, instant = Double.NaN, grade = Double.NaN, lat = Double.NaN, lon;
    private long fixAt = -1, canAt = -1;
    private int doors, ignition = -1;
    /** -1 until the radio has said. The readout is only drawn once this is known to be 0. */
    private int reverse = -1;

    private Trip trip;
    private final Rules.KeyOff keyOff = new Rules.KeyOff();
    private JSONArray trips, voltLog;
    private boolean voltsDue = true;
    private double pendingMetres;
    private final Rules.Grade grader = new Rules.Grade();
    private final Rules.Latch lowVolts = new Rules.Latch(30_000), lowRange = new Rules.Latch(10_000), doorOpen = new Rules.Latch(3_000);
    private final List<double[]> profile = new ArrayList<>(), path = new ArrayList<>();
    private double road, profileAt = -1e9;
    private boolean serviceChecked;
    private long began = SystemClock.elapsedRealtime();
    private long ticks;
    private final Rules.Turns alerts = new Rules.Turns();

    final Truck truck;
    private final Rules.AutoOpen autoOpen = new Rules.AutoOpen();
    /** Set by the dash while it is the screen in front, null otherwise. */
    Runnable openCarplay;
    private Boolean dayShown;

    Engine(App c, CarInfo car) {
        ctx = c; this.car = car;
        prefs = new Prefs(c);
        overlays = new Overlays(c);
        uploader = new Uploader(c, prefs);
        updater = new Updater(c, c.log);
        dir = c.getFilesDir();
        new File(dir, "drives").mkdirs();
        HandlerThread t = new HandlerThread("engine-io"); t.start();
        io = new Handler(t.getLooper());
        trips = readArray("trips.json");
        voltLog = readArray("volts.json");
        truck = new Truck(this, c.obd, prefs);
        loadPath();
        resumeTrip();
        autoOpen.arm();
        ui.postDelayed(tick, 1000);
    }
    /** The driver touched the dash, so leave them where they are. */
    synchronized void stay() { autoOpen.touch(); }
    /** CarPlay was opened, by hand or by itself, so it must not open again until the next start-up. */
    synchronized void carplayOpened() { autoOpen.cancel(); ctx.link.carplayOpened(); }
    synchronized void resumed(Runnable open) { openCarplay = open; }
    /** autoOpen hears of it on the next tick. DongleActivity pauses the dash for an instant every 12 s, and that must not start the wait over. */
    synchronized void paused() { openCarplay = null; }

    /* ---------- inputs ---------- */

    synchronized void frame(TwLink.Frame f) {
        if (f.what == TwLink.REVERSE) { setReverse(f.id); return; }
        if (f.what != TwLink.CAN) return;
        int[] b = bytes(f.data);
        canAt = SystemClock.elapsedRealtime();
        if (f.id == 0x21 && b.length >= 6) range = known(b[4] << 8 | b[5]);
        // This truck's CAN box sends a constant 0 here, even on a drive, so 0 means not supplied.
        if (f.id == 0x22 && b.length >= 3) boxMpg = (b[1] | b[2]) == 0 ? Double.NaN : known(b[1] << 8 | b[2]) / 10;
        if (f.id == 0x23 && b.length >= 3) mpg = known(b[1] << 8 | b[2]) / 10;
        if (f.id == 0x24 && b.length >= 2) {
            doors = b[0];
            int now = b[1] & 3; // seen on the truck: 3 running, 0 with the key off
            if (now != 0 && ignition == 0) {
                voltsDue = true; autoOpen.arm(); ctx.tailscale.arm(); began = canAt;
                if (keyOff.on(canAt) && trip != null) finishTrip();
            }
            ignition = now;
        }
    }
    private static double known(int v) { return v == 0xffff ? Double.NaN : v; }
    private static int[] bytes(String s) {
        String[] p = s.trim().split(" ");
        int[] b = new int[p.length];
        try { for (int i = 0; i < p.length; i++) b[i] = Integer.parseInt(p[i], 16); } catch (NumberFormatException e) { return new int[0]; }
        return b;
    }

    synchronized void setReverse(int v) {
        reverse = v == 0 ? 0 : 1;
        if (reverse == 1) {
            alerts.cover(overlays.showing());
            overlays.clearForCamera();
            ctx.screen.on();
            ctx.carplay.want(false);
            autoOpen.update(SystemClock.elapsedRealtime(), 1, openCarplay != null, false);
        } // at once, not on the next tick
        else showAlert();
    }

    synchronized boolean notInReverse() { return reverse == 0; }
    /** Not known to be moving or in reverse. */
    synchronized boolean parked() { return reverse != 1 && !(speed > 2.2); }

    synchronized void fix(Location l) {
        long now = System.currentTimeMillis(), up = SystemClock.elapsedRealtime();
        double v = l.hasSpeed() ? l.getSpeed() : Double.NaN, a = l.hasAltitude() ? l.getAltitude() : Double.NaN;
        fixAt = up; speed = v; alt = a;
        if (l.hasBearing() && v > 1.5) bearing = l.getBearing();
        lat = l.getLatitude(); lon = l.getLongitude();
        if (Double.isNaN(v)) return;
        if (v > 2.2) keyOff.on(up);
        if (trip != null && now - trip.lastMoved > NEW_TRIP_GAP) { trip.end = trip.lastMoved; finishTrip(); }
        if (trip == null && v > 2.2) { trip = new Trip(now); if (!Double.isNaN(volts)) trip.volts(volts); }
        if (trip == null) return;
        double m = trip.fix(now, lat, lon, v, a, l.hasAccuracy() ? l.getAccuracy() : 20);
        if (m <= 0) return;
        road += m; pendingMetres += m;
        grade = grader.add(m, a);
        if (!Double.isNaN(a) && road - profileAt >= 40) {
            profileAt = road; profile.add(new double[]{road, a});
            if (profile.size() > 400) profile.remove(0); // about ten miles
        }
        if (prefs.on("path")) {
            double[] last = path.isEmpty() ? null : path.get(path.size() - 1);
            if (last == null || Trip.distance(last[0], last[1], lat, lon) >= 25) addPath(lat, lon);
        }
    }

    /* ---------- once a second ---------- */

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            try { step(System.currentTimeMillis()); } catch (RuntimeException e) { Log.e("Dash", "tick", e); }
            ui.postDelayed(this, 1000);
        }
    };
    private synchronized void step(long now) {
        ticks++;
        long up = SystemClock.elapsedRealtime(); // the radio corrects its date after starting, which would upset timers and latches
        double v = Double.NaN;
        try { v = Double.parseDouble(String.valueOf(car.snapshot().get("voltage"))); } catch (NumberFormatException ignored) { }
        volts = v > 5 && v < 20 ? v : Double.NaN;
        if (fixAt >= 0 && up - fixAt > 8000) { speed = Double.NaN; grade = Double.NaN; }
        boolean moving = speed > 2.2, can = canAt >= 0 && up - canAt < 10_000;
        instant = Rules.mpg(ctx.obd.get("speed"), ctx.obd.get("air"));
        if (Double.isNaN(instant) && can) instant = boxMpg;
        // Only with the key on, as told by the CAN box. Not knowing counts as off, so a parked truck is never kept awake.
        ctx.obd.want(prefs.on("obd") && can && ignition > 0, prefs.get("obdDevice"));

        // The radio restarts the dash when the key goes off, which is not a start-up. Without a CAN box, take it anyway.
        if (voltsDue && !Double.isNaN(volts) && (ignition > 0 || ignition < 0 && up - began > 10_000)) {
            voltsDue = false;
            if (prefs.on("battery")) try {
                JSONObject last = voltLog.optJSONObject(voltLog.length() - 1);
                if (last == null || Math.abs(now - last.getLong("t")) > 10 * 60_000) {
                    voltLog = add(voltLog, new JSONObject().put("t", now).put("v", volts), 400);
                    write("volts.json", voltLog.toString());
                }
            } catch (JSONException e) { Log.e("Dash", "volts", e); }
        }
        if (trip != null && !Double.isNaN(volts)) trip.volts(volts);
        if (trip != null && !Double.isNaN(mpg) && can) trip.mpg = String.valueOf(mpg);
        if (trip != null && now - trip.lastMoved > NEW_TRIP_GAP) { trip.end = trip.lastMoved; finishTrip(); }
        if (ignition == 0 && can && keyOff.off(up) && trip != null) finishTrip();

        double low = prefs.num("lowVolts"), miles = prefs.num("rangeMiles");
        if (prefs.on("battery") && lowVolts.update(up, moving && volts < low, volts > low + 0.4))
            alert("Battery voltage is low", String.format(java.util.Locale.US, "%.1f V while driving. The alternator may not be charging.", volts));
        if (prefs.on("range") && lowRange.update(up, can && range > 0 && range <= miles, can && range > miles + 20))
            alert("About " + (int) range + " miles of fuel left", "Your low range alert is set to " + (int) miles + " miles.");
        List<String> open = can ? openDoors() : java.util.Collections.emptyList();
        if (prefs.on("doors") && doorOpen.update(up, can && moving && !open.isEmpty(), can && open.isEmpty())) alert(open.get(0) + " is open", "Pull over when it is safe and close it.", 1);
        if (trip != null && ignition != 0) truck.record(trip.start, now, speed * MPH, volts, alt / FOOT, instant);
        truck.step(now, up);
        if (!serviceChecked && up - began > 60_000) { serviceChecked = true; checkService(); }
        showAlert();

        if (autoOpen.update(up, reverse, openCarplay != null, ctx.carplay.phone() || ctx.link.phone()) && prefs.on("autoCarplay")) openCarplay.run();
        ctx.carplay.want(prefs.on("autoCarplay") && autoOpen.clear(up));
        ctx.link.want(prefs.on("dongleLink"), openCarplay != null); // in reverse too: it opens nothing, and stops the dongle from restarting
        ctx.screen.tick(up, prefs.on("touchWakes"));
        if (!Double.isNaN(lat)) {
            Boolean day = Rules.daylight(now, lat, lon);
            if (!day.equals(dayShown)) { dayShown = day; if (prefs.on("autoDim")) ctx.screen.restore(prefs.get(day ? "brightDay" : "brightNight")); }
        }

        overlays.readout(prefs.on("readout") && reverse == 0, prefs.get("readoutCorner"), new String[][]{
            {Double.isNaN(speed) ? "–" : String.valueOf(Math.round(speed < 0.7 ? 0 : speed * MPH)), "mph"},
            {Double.isNaN(volts) ? "–" : String.format(java.util.Locale.US, "%.1f", volts), "V"},
            {Double.isNaN(alt) ? "–" : String.format(java.util.Locale.US, "%,d", Math.round(alt / FOOT)), "ft"}});

        if (ticks % 10 == 0) {
            if (prefs.on("service")) {
                double odo = prefs.num("odo"), obdOdo = ctx.obd.get("odometer"), read = Rules.odometer(odo, obdOdo);
                if (read != odo) prefs.set("odo", String.valueOf(read));
                else if ((Double.isNaN(obdOdo) || Math.abs(obdOdo - odo) > 300) && pendingMetres > 0 && odo > 0)
                    prefs.set("odo", String.valueOf(odo + pendingMetres / MILE));
            }
            pendingMetres = 0;
            if (trip != null) saveOpenTrip();
            if (prefs.on("upload") && (moving || ignition > 0)) uploader.add(
                Rules.metric("speed_mph", speed * MPH, now) + Rules.metric("battery_volts", volts, now)
                + Rules.metric("elevation_feet", alt / FOOT, now) + (can ? Rules.metric("range_miles", range, now)
                + Rules.metric("mpg_average", mpg, now) : "") + Rules.metric("mpg_now", instant, now)
                + obdMetric("engine_rpm", "rpm", now) + obdMetric("throttle_percent", "throttle", now) + obdMetric("load_percent", "load", now)
                + obdMetric("coolant_f", "coolant", now) + obdMetric("trans_pan_f", "transPan", now) + obdMetric("trans_converter_f", "transConverter", now)
                + obdMetric("intake_f", "intake", now) + obdMetric("outside_f", "outside", now) + obdMetric("fuel_gallons", "fuel", now));
        }
        if (ticks % 5 == 0) ctx.tailscale.check(up, prefs.on("tailscale"), reverse == 0 && ignition != 0);
        if (prefs.on("updates")) updater.tick();
        if (ticks % 30 == 0 && trip != null) truck.save();
        if (ticks % 60 == 0 && prefs.on("upload")) uploader.send();
    }

    private String obdMetric(String name, String reading, long now) { return Rules.metric(name, ctx.obd.get(reading), now); }

    void alert(String title, String text) { alert(title, text, 0); }
    synchronized void alert(String title, String text, int rank) { alerts.add(new Rules.Alert(title, text, rank)); showAlert(); }
    private void showAlert() {
        Rules.Alert a = alerts.next(reverse == 1, overlays.showing());
        if (a == null) return;
        ctx.screen.on();
        overlays.alert(a.title, a.text);
    }

    /* ---------- trips ---------- */

    private void finishTrip() {
        Trip t = trip; trip = null;
        io.post(() -> new File(dir, "open-trip.json").delete());
        boolean keep = t.worthKeeping() && prefs.on("trips");
        truck.finish(keep, t.start);
        io.post(() -> tidyDrives(keep ? -1 : t.start));
        if (!keep) return;
        try {
            trips = add(trips, summary(t), MAX_TRIPS);
            write("trips.json", trips.toString());
            if (prefs.on("upload")) uploader.add(Rules.metric("trip_miles", t.metres / MILE, t.end) + Rules.metric("trip_climb_feet", t.climbed / FOOT, t.end));
        } catch (JSONException e) { Log.e("Dash", "trip", e); }
    }
    /** Removes one drive's graph, and the oldest ones beyond MAX_GRAPHS. */
    private void tidyDrives(long drop) {
        if (drop >= 0) new File(dir, Truck.file(drop)).delete();
        File[] all = new File(dir, "drives").listFiles((d, n) -> n.matches("\\d+\\.json"));
        if (all == null || all.length <= MAX_GRAPHS) return;
        java.util.Arrays.sort(all, java.util.Comparator.comparingLong(f -> Long.parseLong(f.getName().replace(".json", ""))));
        for (int i = 0; i < all.length - MAX_GRAPHS; i++) all[i].delete();
    }
    private static JSONObject summary(Trip t) throws JSONException {
        return new JSONObject().put("start", t.start).put("end", t.end).put("miles", t.metres / MILE).put("moving", t.movingMs / 60000.0)
            .put("climb", t.climbed / FOOT).put("top", t.maxSpeed * MPH).put("mpg", t.mpg).put("startV", num(t.startVolts)).put("lowV", num(t.lowVolts));
    }
    private void saveOpenTrip() {
        try {
            write("open-trip.json", new JSONObject().put("start", trip.start).put("end", trip.end).put("moved", trip.lastMoved).put("m", trip.metres).put("climb", trip.climbed)
                .put("top", trip.maxSpeed).put("moving", trip.movingMs).put("mpg", trip.mpg).put("sv", num(trip.startVolts)).put("lv", num(trip.lowVolts)).toString());
        } catch (JSONException e) { Log.e("Dash", "trip", e); }
    }
    /** The radio can lose power at any moment, so a drive in progress is picked up again or filed on the next start. */
    private void resumeTrip() {
        String s = read("open-trip.json");
        if (s == null) return;
        try {
            JSONObject o = new JSONObject(s);
            Trip t = new Trip(o.getLong("start"));
            t.end = o.getLong("end"); t.lastMoved = o.optLong("moved", t.end); t.metres = o.getDouble("m"); t.climbed = o.getDouble("climb"); t.maxSpeed = o.getDouble("top");
            t.movingMs = o.getLong("moving"); t.mpg = o.optString("mpg"); t.startVolts = o.optDouble("sv"); t.lowVolts = o.optDouble("lv");
            trip = t;
            if (System.currentTimeMillis() - t.lastMoved > NEW_TRIP_GAP) { t.end = t.lastMoved; finishTrip(); }
        } catch (JSONException e) { Log.w("Dash", "open trip", e); }
    }

    /* ---------- doors and service ---------- */

    private List<String> openDoors() {
        List<String> out = new ArrayList<>();
        try {
            JSONObject names = new JSONObject(prefs.get("doorNames"));
            for (int bit = 0; bit < 8; bit++) if ((doors >> bit & 1) == 1) {
                String n = names.optString(String.valueOf(bit));
                if (!n.isEmpty() && !n.equals("Ignore")) out.add(n);
            }
        } catch (JSONException ignored) { }
        return out;
    }
    private void checkService() {
        if (!prefs.on("service") || prefs.num("odo") <= 0) return;
        for (String[] s : new String[][]{{"oil", "Oil change"}, {"tires", "Tire rotation"}}) {
            double at = prefs.num(s[0] + "At"), left = at + prefs.num(s[0] + "Every") - prefs.num("odo");
            if (at > 0 && left <= 0) { alert(s[1] + " is due", "Estimated from GPS mileage. Mark it done under Truck, Service."); return; }
        }
    }

    /* ---------- saved path: stays in the app's private storage and is never sent to the page as coordinates ---------- */

    private void addPath(double la, double lo) {
        path.add(new double[]{la, lo});
        if (path.size() > MAX_PATH) { // thin out the older half, keeping the start, and rewrite disk so path.csv stays bounded
            thinPath();
            savePath();
            return;
        }
        String line = la + "," + lo + "\n";
        io.post(() -> { try (FileWriter w = new FileWriter(new File(dir, "path.csv"), true)) { w.write(line); } catch (Exception e) { Log.e("Dash", "path", e); } });
    }
    private void thinPath() {
        while (path.size() > MAX_PATH) {
            List<double[]> keep = new ArrayList<>();
            for (int i = 0; i < path.size(); i++) if (i == 0 || i > MAX_PATH / 2 || i % 2 == 0) keep.add(path.get(i));
            path.clear(); path.addAll(keep);
        }
    }
    private void savePath() {
        StringBuilder b = new StringBuilder(path.size() * 24);
        for (double[] p : path) b.append(p[0]).append(',').append(p[1]).append('\n');
        write("path.csv", b.toString());
    }
    private void loadPath() {
        String s = read("path.csv");
        if (s == null) return;
        for (String l : s.split("\n")) try {
            String[] p = l.split(",");
            path.add(new double[]{Double.parseDouble(p[0]), Double.parseDouble(p[1])});
        } catch (RuntimeException ignored) { /* a half-written last line */ }
        if (path.size() > MAX_PATH) { thinPath(); savePath(); }
    }
    synchronized void clearPath() { path.clear(); io.post(() -> new File(dir, "path.csv").delete()); }

    private JSONObject pathJson() throws JSONException {
        JSONArray pts = new JSONArray();
        JSONObject o = new JSONObject().put("points", pts).put("count", path.size());
        if (path.isEmpty() || Double.isNaN(lat)) return o;
        double k = Math.cos(lat * Math.PI / 180) * 111195;
        int step = Math.max(1, path.size() / 300);
        for (int i = 0; i < path.size(); i += step) pts.put(new JSONArray().put(Math.round((path.get(i)[1] - lon) * k)).put(Math.round((path.get(i)[0] - lat) * 111195)));
        double[] s = path.get(0);
        return o.put("home", Trip.distance(lat, lon, s[0], s[1]) / MILE).put("homeBearing", Trip.bearing(lat, lon, s[0], s[1]));
    }

    /** Set the brightness now. When the slider is let go it becomes the level for this time of day. */
    synchronized boolean brightness(int percent, boolean keep) {
        if (!ctx.screen.set(percent)) return false;
        if (keep && dayShown != null) prefs.set(dayShown ? "brightDay" : "brightNight", String.valueOf(percent));
        return true;
    }

    /* ---------- for the page ---------- */

    synchronized JSONObject json() throws JSONException {
        JSONArray prof = new JSONArray();
        for (double[] p : profile) prof.put(new JSONArray().put(Math.round((road - p[0]) / MILE * 100) / 100.0).put(Math.round(p[1] / FOOT)));
        Object open = canAt >= 0 && SystemClock.elapsedRealtime() - canAt < 10_000 ? new JSONArray(openDoors()) : JSONObject.NULL; // a quiet truck's doors are not known
        JSONObject out = new JSONObject().put("speed", num(speed * MPH)).put("alt", num(alt / FOOT)).put("bearing", num(bearing)).put("grade", num(grade))
            .put("volts", num(volts)).put("mpgNow", num(instant)).put("ignition", ignition).put("reverse", reverse).put("doorBits", doors).put("doors", open)
            .put("day", Double.isNaN(lat) ? JSONObject.NULL : (Object) Rules.daylight(System.currentTimeMillis(), lat, lon))
            .put("trip", trip == null ? JSONObject.NULL : summary(trip)).put("profile", prof).put("path", prefs.on("path") ? pathJson() : JSONObject.NULL)
            .put("autoIn", prefs.on("autoCarplay") && autoOpen.left(SystemClock.elapsedRealtime()) >= 0 ? (Object) autoOpen.left(SystemClock.elapsedRealtime()) : JSONObject.NULL)
            .put("upload", uploader.status()).put("prefs", prefs.json());
        truck.json(out);
        return out;
    }
    synchronized String history() {
        try { return new JSONObject().put("trips", trips).put("volts", voltLog).put("fills", truck.fills()).toString(); } catch (JSONException e) { return "{}"; }
    }
    synchronized String graph(long start) { return truck.graph(start); }
    synchronized boolean set(String k, String v) {
        if (k.equals("uploadUrl") && v != null && !v.isEmpty() && Rules.uploadProblem(v) != null) return false;
        if (k.equals("odo")) pendingMetres = 0;
        return prefs.set(k, v);
    }

    /* ---------- small helpers ---------- */

    static Object num(double d) { return Double.isNaN(d) || Double.isInfinite(d) ? JSONObject.NULL : (Object) d; }
    static JSONArray add(JSONArray a, JSONObject o, int max) throws JSONException {
        JSONArray out = new JSONArray();
        for (int i = Math.max(0, a.length() - max + 1); i < a.length(); i++) out.put(a.get(i));
        return out.put(o);
    }
    String read(String name) {
        try { return new String(new AtomicFile(new File(dir, name)).readFully(), StandardCharsets.UTF_8); } catch (java.io.IOException e) { return null; }
    }
    JSONArray readArray(String name) {
        try { String s = read(name); return s == null ? new JSONArray() : new JSONArray(s); }
        catch (JSONException e) { // keep the damaged file for a look instead of overwriting it
            File f = new File(dir, name);
            try { Files.move(f.toPath(), new File(dir, name + "." + System.currentTimeMillis() + ".bad").toPath()); } catch (java.io.IOException ignored) { }
            return new JSONArray();
        }
    }
    void write(String name, String text) {
        io.post(() -> {
            AtomicFile f = new AtomicFile(new File(dir, name));
            FileOutputStream o = null;
            try { o = f.startWrite(); o.write(text.getBytes(StandardCharsets.UTF_8)); f.finishWrite(o); }
            catch (java.io.IOException e) { if (o != null) f.failWrite(o); Log.e("Dash", name, e); }
        });
    }
}
