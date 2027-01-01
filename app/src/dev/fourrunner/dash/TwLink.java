package dev.fourrunner.dash;

import android.os.Handler;
import android.os.Looper;
import android.os.Message;
import android.tw.john.TWUtil;
import android.util.Log;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.TreeMap;

/**
 * Topway message channel (/dev/tw). 0x501 carries what the CAN box decodes from the truck; 0x401, 0x402
 * and 0x404 are the tuner. Everything received is kept as "latest value per message", raw, so an
 * undecoded message is still visible.
 */
class TwLink {
    static final int CAN = 0x501, TUNER = 0x401, PRESET = 0x402, TUNER_FLAGS = 0x404, SOURCE = 0x301, REVERSE = 0x9f1c;
    private static final short[] IDS = {0x10a, 0x201, 0x202, 0x203, 0x301, 0x401, 0x402, 0x404, 0x405, 0x406, 0x501, (short) REVERSE};

    static class Frame {
        int what, id, arg2, count; String data; long at, changed;
        Frame copy() { Frame c = new Frame(); c.what = what; c.id = id; c.arg2 = arg2; c.count = count; c.data = data; c.at = at; c.changed = changed; return c; }
    }
    interface Listener { void onFrame(Frame f); }

    private final TreeMap<Long, Frame> frames = new TreeMap<>();
    private final Recorder log;
    private TWUtil tw;
    volatile String status = "not opened";
    final java.util.List<Listener> listeners = new java.util.ArrayList<>();

    TwLink(Recorder log) { this.log = log; }

    void open() {
        try {
            tw = new TWUtil();
            int r = tw.open(IDS);
            if (r != 0) { status = "open failed (" + r + ")"; tw = null; return; }
            tw.start();
            tw.addHandler("4runner-dash", new Handler(Looper.getMainLooper()) {
                @Override public void handleMessage(Message m) { receive(m); }
            });
            status = "connected";
            // Ask for the current tuner state. 255 is Topway's "report" argument.
            send(TUNER, 255);
            send(TUNER_FLAGS, 255);
            send(PRESET, 255, 0);
            send(SOURCE, 255);
        } catch (Throwable t) { // the class only exists on Topway firmware
            tw = null;
            status = "unavailable: " + t;
            Log.e("Dash", "TWUtil", t);
        }
    }

    private void receive(Message m) {
        String data = "";
        if (m.obj instanceof byte[]) {
            StringBuilder b = new StringBuilder();
            for (byte x : (byte[]) m.obj) b.append(b.length() > 0 ? " " : "").append(String.format("%02X", x & 0xff));
            data = b.toString();
        } else if (m.obj != null) data = m.obj.toString();
        // For most messages arg1 says which value this is. For reverse it is the value, so that one is kept once and every change is logged.
        long key = ((long) m.what << 16) | (m.what == REVERSE ? 0 : m.arg1 & 0xffff);

        long now = System.currentTimeMillis();
        Frame copy;
        synchronized (frames) {
            Frame f = frames.get(key);
            boolean fresh = f == null;
            if (fresh) { f = new Frame(); f.what = m.what; f.id = m.arg1; if (frames.size() < 400) frames.put(key, f); }
            if (fresh || f.id != m.arg1 || !data.equals(f.data) || (m.what != CAN && m.arg2 != f.arg2)) {
                f.changed = now;
                log.write("tw", String.format("%X/%X", m.what, m.arg1), m.arg2 + "|" + data);
            }
            f.id = m.arg1; f.data = data; f.arg2 = m.arg2; f.at = now; f.count++;
            copy = f.copy();
        }
        for (Listener l : new java.util.ArrayList<>(listeners)) l.onFrame(copy);
    }

    boolean send(int what, int arg1) {
        try { return tw != null && tw.write(what, arg1) >= 0; } catch (Throwable t) { return false; }
    }
    boolean send(int what, int arg1, int arg2) {
        try { return tw != null && tw.write(what, arg1, arg2) >= 0; } catch (Throwable t) { return false; }
    }

    /**
     * Route the FM tuner to the speakers, or stop it. Tuning alone makes no sound. Topway's own service takes
     * audio focus for the source, and sets it back to 0 when CarPlay or another app starts playing.
     */
    boolean fm(boolean on) {
        if (!on) return send(SOURCE, 192, 0);
        return send(SOURCE, 192, 1) & send(0x9e00, 1) & send(0x9e11, 192, 1);
    }

    static JSONObject json(Frame f) throws org.json.JSONException {
        return new JSONObject().put("what", f.what).put("id", f.id).put("arg2", f.arg2).put("data", f.data)
            .put("n", f.count).put("at", f.at).put("changed", f.changed);
    }
    JSONArray all() {
        JSONArray a = new JSONArray();
        synchronized (frames) {
            try { for (Frame f : frames.values()) a.put(json(f)); } catch (org.json.JSONException e) { Log.e("Dash", "json", e); }
        }
        return a;
    }
}
