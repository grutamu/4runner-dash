package dev.fourrunner.dash;

import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothSocket;
import android.content.Context;
import android.os.SystemClock;
import android.util.Log;
import dev.fourrunner.dash.core.Obd;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * The Bluetooth link to an OBD-II adapter that is already paired in Android's settings.
 *
 * It must never flatten the battery: an adapter only goes to sleep once nobody talks to it. So it connects only while the
 * engine wants it to (see Engine.step: the ignition is on), and hangs up the moment that stops.
 */
class ObdLink {
    private static final UUID SERIAL = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB");
    private static final long FIRST_WAIT = 5_000, LONGEST_WAIT = 60_000;

    private final Recorder log;
    private final Object lock = new Object();
    private final Obd.Readings readings = new Obd.Readings();
    private final Thread worker;
    private boolean want, switchedOn;
    private String address = "";
    private BluetoothSocket socket;
    // For the page. state is one of: waiting, connecting, connected, unpaired, problem.
    private volatile String state = "waiting", text = "", name = "";
    private volatile int sleep = -1;
    private volatile boolean askTires = true;

    ObdLink(Context c, Recorder log) {
        this.log = log;
        worker = new Thread(this::run, "obd"); worker.setDaemon(true); worker.start();
    }

    /** Called once a second. Anything but "on, same adapter" ends the current connection at once. */
    void want(boolean on, String addr) {
        addr = addr == null ? "" : addr;
        synchronized (lock) {
            if (on == want && addr.equals(address)) return;
            want = on; address = addr;
            hangUp();
            lock.notifyAll();
        }
    }
    private void hangUp() {
        synchronized (lock) {
            if (socket != null) try { socket.close(); } catch (IOException ignored) { }
            socket = null;
            if (Thread.currentThread() != worker) worker.interrupt();
        }
    }

    private void run() {
        long wait = FIRST_WAIT;
        while (true) {
            String addr;
            synchronized (lock) {
                while (!want) { state = "waiting"; switchedOn = false; wait = FIRST_WAIT; pause(0); }
                addr = address;
            }
            Thread.interrupted(); // clear any interrupt left over from an earlier hangUp()
            long began = SystemClock.elapsedRealtime();
            try { session(addr); }
            catch (IOException | RuntimeException e) {
                boolean active;
                synchronized (lock) { active = want && addr.equals(address); }
                if (active && !state.equals("unpaired")) { state = "problem"; text = e.getMessage() == null ? "The adapter did not connect" : e.getMessage(); }
                log.write("obd", "ended", String.valueOf(e.getMessage()));
                Log.i("Dash", "obd: " + e);
            }
            hangUp();
            readings.clear();
            sleep = -1;
            if (SystemClock.elapsedRealtime() - began > LONGEST_WAIT) wait = FIRST_WAIT; // it had been working
            boolean same;
            synchronized (lock) {
                same = want && addr.equals(address);
                if (same) pause(wait);
            }
            wait = same ? Math.min(LONGEST_WAIT, wait * 2) : FIRST_WAIT;
        }
    }
    private void pause(long ms) { try { lock.wait(ms); } catch (InterruptedException ignored) { } }

    private void session(String addr) throws IOException {
        state = "connecting"; text = ""; name = ""; sleep = -1;
        BluetoothAdapter radio = BluetoothAdapter.getDefaultAdapter();
        if (radio == null) throw new IOException("This radio has no Bluetooth that apps can use");
        if (!radio.isEnabled()) {
            if (radio.getState() == BluetoothAdapter.STATE_TURNING_ON) throw new IOException("Turning on Bluetooth");
            // Some Topway radios start with this one off. Turn it on once per drive, and leave it alone if it goes off again.
            if (!switchedOn) { switchedOn = true; radio.enable(); throw new IOException("Turning on Bluetooth"); }
            throw new IOException("Bluetooth is off in Android's settings");
        }
        BluetoothDevice d = pick(radio, addr);
        if (d == null) { state = "unpaired"; throw new IOException("No adapter is paired"); }
        name = label(d);
        BluetoothSocket s = d.createRfcommSocketToServiceRecord(SERIAL);
        synchronized (lock) { if (!want || !addr.equals(address)) { s.close(); return; } socket = s; }
        try { s.connect(); } catch (IOException e) { throw new IOException("Could not reach " + name); }
        Obd obd = new Obd(s.getInputStream(), s.getOutputStream(), (k, v) -> log.write("obd", k, v));
        obd.open();
        sleep = obd.sleep; askTires = true;
        state = "connected";
        long saved = 0;
        while (true) {
            synchronized (lock) { if (!want || socket != s) return; }
            long now = SystemClock.elapsedRealtime(), rest = obd.step(now, readings);
            askTires = obd.canAskTires;
            if (now - saved > 5000) { saved = now; log.write("obd", "all", values(now).toString()); }
            if (rest > 0) synchronized (lock) { if (want && socket == s) pause(Math.min(rest, 500)); }
        }
    }

    /** The chosen adapter, or the first paired OBDLink if none was chosen. */
    private static BluetoothDevice pick(BluetoothAdapter radio, String addr) {
        java.util.Set<BluetoothDevice> bonded = radio.getBondedDevices();
        if (bonded == null) return null;
        for (BluetoothDevice d : bonded)
            if (addr.isEmpty() ? label(d).startsWith("OBDLink") : d.getAddress().equals(addr)) return d;
        return null;
    }
    private static String label(BluetoothDevice d) { String n = d.getName(); return n == null || n.isEmpty() ? "Unnamed device" : n; }

    /** Everything paired in Android's settings, for choosing the adapter. */
    JSONArray paired() {
        JSONArray out = new JSONArray();
        try {
            BluetoothAdapter radio = BluetoothAdapter.getDefaultAdapter();
            if (radio == null) return out;
            java.util.Set<BluetoothDevice> bonded = radio.getBondedDevices();
            if (bonded == null) return out;
            List<BluetoothDevice> all = new ArrayList<>(bonded);
            all.sort((a, b) -> label(a).compareToIgnoreCase(label(b)));
            for (BluetoothDevice d : all) out.put(new JSONObject().put("name", label(d)).put("id", d.getAddress()));
        } catch (JSONException | RuntimeException e) { Log.w("Dash", "paired", e); }
        return out;
    }

    java.util.Map<String, List<String>> codes() { return readings.codes(); }
    /** A current reading, or NaN. */
    double get(String k) { return readings.get(k, SystemClock.elapsedRealtime()); }

    private JSONObject values(long now) {
        JSONObject o = new JSONObject();
        try { for (java.util.Map.Entry<String, Double> e : readings.current(now).entrySet()) o.put(e.getKey(), Math.round(e.getValue() * 10) / 10.0); }
        catch (JSONException e) { Log.w("Dash", "obd values", e); }
        return o;
    }
    JSONObject json() throws JSONException {
        JSONObject v = values(SystemClock.elapsedRealtime());
        return new JSONObject().put("state", state).put("text", text).put("name", name).put("sleep", sleep).put("askTires", askTires).put("live", state.equals("connected") && v.length() > 0).put("values", v);
    }
}
