package dev.fourrunner.dash;

import android.content.Context;
import android.hardware.usb.UsbConstants;
import android.hardware.usb.UsbDevice;
import android.hardware.usb.UsbDeviceConnection;
import android.hardware.usb.UsbEndpoint;
import android.hardware.usb.UsbInterface;
import android.hardware.usb.UsbManager;
import android.hardware.usb.UsbRequest;
import android.os.SystemClock;
import android.util.Log;
import dev.fourrunner.dash.core.DongleTalk;
import java.nio.ByteBuffer;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.TimeoutException;

/**
 * Talks to the CarPlay dongle while CarPlay is closed. The dongle restarts itself about 11 seconds after the last app stopped
 * talking to it, and each time it comes back Android opens DongleActivity, which can blink the backup camera. So the dash says
 * "still here" every 2 seconds.
 *
 * It does not start a CarPlay session: it never sends the "open" message, and only reads past whatever arrives, noting when a
 * phone connects. Picture and sound still need AutoKit, and the two share the dongle like this:
 * - AutoKit takes the dongle by force when it opens. That shows up here as a failed read or write, and the dash lets go.
 * - The dash never uses force, which would cut CarPlay off. If AutoKit has the dongle, asking for it simply fails.
 * - It never asks for USB permission. Android's question would cover the backup camera.
 */
class DongleLink {
    private static final long BEAT = 2_000, BUSY_RETRY = 5_000, LOST_RETRY = 1_000;
    private static final int WRITE_MS = 1_000, CHUNK = 16_384;

    private final Context ctx;
    private final Recorder log;
    private final Dongle dongle;
    private final DongleTalk.Turn turn = new DongleTalk.Turn();
    private Thread thread;
    private volatile boolean wanted, front, phone;
    private volatile String state = "off";

    // Only used on the thread.
    private UsbDeviceConnection conn;
    private UsbInterface face;
    private UsbEndpoint out;
    private UsbRequest read;
    private final ByteBuffer buffer = ByteBuffer.allocateDirect(CHUNK);
    private final byte[] bytes = new byte[CHUNK];
    private DongleTalk.Reader reader;
    private final Set<String> heard = new HashSet<>();
    private String name = "";
    private long seenAt, heldAt, beatAt, retryAt;
    private int failedBeats, emptyReads;

    DongleLink(Context c, Recorder l, Dongle d) { ctx = c; log = l; dongle = d; }

    /** Called once a second. */
    synchronized void want(boolean on, boolean dashInFront) {
        wanted = on; front = dashInFront;
        if (on && thread == null) { thread = new Thread(this::run, "dongle"); thread.setDaemon(true); thread.start(); }
    }
    /** The dash has just opened CarPlay. */
    void carplayOpened() { front = false; turn.opened(SystemClock.elapsedRealtime()); }
    /** The dongle says a phone is connected to it. Only known while the dash has the dongle. */
    boolean phone() { return phone; }
    /** For Settings: off, none (not plugged in), other (Android gives it to another app), carplay (in use by it), lost, held or phone. */
    String state() { return phone ? "phone" : state; }

    private void run() {
        for (;;) {
            try { step(SystemClock.elapsedRealtime()); }
            catch (Throwable e) { // this must never take the dash with it
                Log.w("Dash", "dongle", e);
                close(e.getClass().getSimpleName());
                SystemClock.sleep(1000);
            }
        }
    }
    private void step(long now) throws Exception {
        turn.front(now, front);
        if (!wanted) { if (conn != null) close("switched off"); state = "off"; SystemClock.sleep(1000); return; }
        if (conn == null) { if (now < retryAt || !open(now)) SystemClock.sleep(250); return; }
        if (turn.drop(now)) { close("left to CarPlay"); state = "carplay"; return; }
        if (now >= beatAt) {
            beatAt = now + BEAT;
            byte[] b = DongleTalk.message(DongleTalk.HEARTBEAT, new byte[0]);
            if (conn.bulkTransfer(out, b, b.length, WRITE_MS) == b.length) failedBeats = 0;
            else if (++failedBeats >= 2) { close("no answer"); return; }
        }
        UsbRequest r;
        try { r = conn.requestWait(250); } catch (TimeoutException e) { return; } // nothing to read, which is normal
        if (r == null) { close("read failed"); return; }
        buffer.flip();
        int n = buffer.remaining();
        buffer.get(bytes, 0, n); buffer.clear();
        if (n > 0) { emptyReads = 0; reader.feed(bytes, n); }
        else { // unplugged, or AutoKit is taking over. Touching the dongle right now could get in AutoKit's way
            if (++emptyReads >= 3) { close("nothing left to read"); return; }
            SystemClock.sleep(300);
        }
        if (!read.queue(buffer)) close("taken or unplugged");
    }

    private boolean open(long now) {
        UsbDevice d = dongle.find();
        if (d == null) { state = "none"; name = ""; return false; }
        if (!d.getDeviceName().equals(name)) { name = d.getDeviceName(); seenAt = now; } // a new name each time it is attached
        UsbManager m = ctx.getSystemService(UsbManager.class);
        if (!m.hasPermission(d)) { state = "other"; return false; }
        if (!turn.take(now, now - seenAt)) { state = "carplay"; return false; }

        UsbInterface f = null;
        UsbEndpoint in = null;
        for (int i = 0; i < d.getInterfaceCount() && f == null; i++) {
            in = out = null;
            for (int j = 0; j < d.getInterface(i).getEndpointCount(); j++) {
                UsbEndpoint e = d.getInterface(i).getEndpoint(j);
                if (e.getType() != UsbConstants.USB_ENDPOINT_XFER_BULK) continue;
                if (e.getDirection() == UsbConstants.USB_DIR_IN) in = e; else out = e;
            }
            if (in != null && out != null) f = d.getInterface(i);
        }
        if (f == null) { retry(now, BUSY_RETRY, "lost", "no endpoints"); return false; }
        conn = m.openDevice(d);
        if (conn == null) { retry(now, LOST_RETRY, "lost", "cannot open"); return false; }
        if (!conn.claimInterface(f, false)) { // false: never by force
            conn.close(); conn = null;
            retry(now, BUSY_RETRY, "carplay", "in use by another app");
            return false;
        }
        face = f;
        turn.took();
        heard.clear(); failedBeats = emptyReads = 0;
        reader = new DongleTalk.Reader(this::message);
        buffer.clear();
        read = new UsbRequest();
        if (!read.initialize(conn, in) || !read.queue(buffer)) { close("cannot read"); return false; }
        heldAt = now; beatAt = now + BEAT; // others found that the dongle does not like the first one at once
        set("held", "");
        return true;
    }
    private void retry(long now, long wait, String s, String why) { retryAt = now + wait; set(s, why); }
    private void set(String s, String why) {
        if (!s.equals(state)) log.write("dongle", s, why);
        state = s;
    }
    private void close(String why) {
        phone = false;
        if (conn == null) return;
        try {
            if (read != null) { // Android wants a waiting read finished before the connection goes away
                if (read.cancel()) try { conn.requestWait(200); } catch (TimeoutException | RuntimeException ignored) { }
                read.close();
            }
            conn.releaseInterface(face);
        } catch (RuntimeException e) { Log.w("Dash", "dongle close", e); }
        try { conn.close(); } catch (RuntimeException ignored) { }
        conn = null; read = null;
        long now = SystemClock.elapsedRealtime();
        state = "lost"; retryAt = now + LOST_RETRY;
        log.write("dongle", "let go", why + " after " + (now - heldAt) / 1000 + " s");
    }

    /**
     * Notes each kind of message once per connection, to learn in the truck what the dongle says without being asked. Only its kind
     * and length, because some hold the phone's name and address.
     */
    private void message(int type, int length, byte[] content) {
        int v = DongleTalk.number(content);
        boolean plain = type == DongleTalk.PLUGGED || type == DongleTalk.PHASE || type == DongleTalk.COMMAND;
        String what = Integer.toHexString(type) + (plain ? ":" + v : "");
        if (heard.size() < 60 && heard.add(what)) log.write("dongle", "heard", what + " (" + length + " bytes)");
        if (type == DongleTalk.PLUGGED) phone = true;
        if (type == DongleTalk.UNPLUGGED || type == DongleTalk.PHASE && v == 0) phone = false;
    }
}
