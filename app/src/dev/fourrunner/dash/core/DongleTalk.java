package dev.fourrunner.dash.core;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * The CarPlay dongle's USB language, and the rule for when the dash may use the dongle. No Android in here, so it is tested on a
 * computer.
 *
 * Every message is a 16 byte header (magic, length, type, type inverted; all little-endian) and then its content. Worked out by
 * others: node-CarPlay (MIT) and lvalen91's CPC200-CCPA notes. This is written from those descriptions.
 */
public final class DongleTalk {
    private DongleTalk() {}
    private static final int MAGIC = 0x55aa55aa, HEADER = 16, LONGEST = 8 << 20;
    /** How much of a message is kept. Picture and sound are much longer, and are only skipped over for now. */
    private static final int KEEP = 256;

    public static final int PLUGGED = 0x02, PHASE = 0x03, UNPLUGGED = 0x04, COMMAND = 0x08, HEARTBEAT = 0xaa;

    public static byte[] message(int type, byte[] content) {
        return ByteBuffer.allocate(HEADER + content.length).order(ByteOrder.LITTLE_ENDIAN)
            .putInt(MAGIC).putInt(content.length).putInt(type).putInt(~type).put(content).array();
    }
    /** The number at the start of a message's content, or -1 if it is too short to have one. */
    public static int number(byte[] content) { return content.length < 4 ? -1 : ByteBuffer.wrap(content).order(ByteOrder.LITTLE_ENDIAN).getInt(); }

    public interface Sink { /** content is cut short at 256 bytes; length is the real one. */ void message(int type, int length, byte[] content); }

    /** Puts messages back together from USB reads, however they were cut up. Anything that is not a message is skipped. */
    public static class Reader {
        private final Sink sink;
        private final byte[] head = new byte[HEADER];
        private int have, type, length, left;
        private byte[] kept;
        public Reader(Sink s) { sink = s; }

        public void feed(byte[] b, int n) {
            int i = 0;
            while (i < n) {
                if (kept == null) {
                    head[have++] = b[i++];
                    if (have == HEADER) header();
                    continue;
                }
                int take = Math.min(left, n - i), at = length - left;
                if (at < kept.length) System.arraycopy(b, i, kept, at, Math.min(take, kept.length - at));
                i += take; left -= take;
                if (left == 0) done();
            }
        }
        private void header() {
            ByteBuffer h = ByteBuffer.wrap(head).order(ByteOrder.LITTLE_ENDIAN);
            int magic = h.getInt(), len = h.getInt(), t = h.getInt(), check = h.getInt();
            if (magic != MAGIC || check != ~t || len < 0 || len > LONGEST) { // look for the next header one byte further on
                System.arraycopy(head, 1, head, 0, HEADER - 1);
                have = HEADER - 1;
                return;
            }
            type = t; length = left = len; kept = new byte[Math.min(len, KEEP)];
            if (len == 0) done();
        }
        private void done() { byte[] c = kept; kept = null; have = 0; sink.message(type, length, c); }
    }

    /**
     * Who may use the dongle: the dash, or AutoKit for CarPlay. Times are in ms since the radio started.
     *
     * After CarPlay is opened the dash keeps the dongle awake for a little longer, because AutoKit may first ask for permission and
     * the dongle restarts itself when nobody talks to it. AutoKit takes it over as soon as it can. After that the dash leaves the
     * dongle alone until the dash has been back on screen for a moment.
     */
    public static class Turn {
        static final long HANDOVER = 10_000, BACK = 3_000, SETTLED = 6_000;
        private boolean given;
        private long openedAt, frontAt = -1;

        public synchronized void opened(long now) { given = true; openedAt = now; frontAt = -1; }
        /** Whether the dash is the screen in front. Call often. */
        public synchronized void front(long now, boolean f) { if (!f) frontAt = -1; else if (frontAt < 0) frontAt = now; }
        private boolean back(long now) { return now - openedAt >= HANDOVER && frontAt >= 0 && now - frontAt >= BACK; }
        /** May the dash start using it? attached is how long the dongle has been there: AutoKit gets the first go at it. */
        public synchronized boolean take(long now, long attached) { return !given || back(now) && attached >= SETTLED; }
        public synchronized void took() { given = false; }
        /** Must the dash let go of it now? */
        public synchronized boolean drop(long now) {
            if (!given || now - openedAt < HANDOVER) return false;
            if (back(now)) { given = false; return false; } // CarPlay did not stay open
            return true;
        }
    }
}
