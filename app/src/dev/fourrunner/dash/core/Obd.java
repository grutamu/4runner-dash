package dev.fourrunner.dash.core;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Talks to an OBD-II adapter (OBDLink, or anything that understands ELM327 commands) and asks the truck for readings.
 * It only reads: every command it can send is in ALLOWED, and send() refuses anything else. No Android classes here, so
 * app/test/logic.sh can test it on a computer. Times are from any clock that never jumps.
 *
 * The Toyota requests (service 21) come from https://github.com/OBDb/Toyota-4Runner, CC BY-SA 4.0. They are the ones
 * listed there for 2019 and not marked for debugging that year, except the tires: 2130 is listed for 2018 and 2020 and
 * nobody has recorded a proper try on a 2019; and the shifter, 2125, recorded from 2013 to 2023 but not on a 2019.
 * None has been compared with this truck's gauges yet, except that 2185 says first gear in Park.
 */
public class Obd {
    /** Somewhere to keep raw replies, so a wrong reading can be worked out later. */
    public interface Note { void write(String key, String value); }

    /** Computer to ask, request, and how often in milliseconds. 7E0 is engine and transmission, 7C0 the gauges, 750 the tires. */
    private static final String TIRES = "2130", SHIFTER = "2125";
    private static final Object[][] ASKS = {
        {"7E0", "010C0D", 1000},    // engine speed, road speed
        {"7E0", "01110405", 1000},  // throttle, load, coolant
        {"7E0", "0110", 2000},      // air going into the engine, for mpg
        {"7E0", "2185", 1000},      // gear, converter lock-up
        {"7E0", "2182", 2000},      // transmission temperatures
        {"7E0", SHIFTER, 1000},     // where the shifter is: 2185 says first gear in Park too
        {"7E0", "010F46", 10_000},  // intake and outside air
        {"7C0", "2129", 15_000},    // fuel
        {"7E0", "0101", 30_000},    // check-engine light, number of codes
        {"7E0", "03", 60_000},      // stored codes
        {"7E0", "07", 60_000},      // codes seen once, waiting to be confirmed
        {"7E0", "0A", 300_000},     // codes that stay until the truck itself is satisfied
        {"7E0", "2128", 60_000},    // odometer
        {"750", TIRES, 60_000}};    // tire pressures
    /** Restart, no echo, no line feeds, no spaces, no headers, do not save settings, CAN 11-bit 500k. */
    private static final String[] SETUP = {"ATWS", "ATE0", "ATL0", "ATS0", "ATH0", "ATM0", "ATSP6"};
    /**
     * The tire computer shares its address with others, so each message starts with an extra byte, 2A. OBDLink only. PAIRS
     * tells the adapter how to say "go on" during long replies; giving it one turns off its own list, so all are given.
     */
    private static final String[] PAIRS = {"STCFCPA 7E0, 7E8", "STCFCPA 7C0, 7C8", "STCFCPA 750 2A, 758 2A"};
    private static final String EXTRA_ON = "STCAF 1, 2A", EXTRA_OFF = "STCAF 0";
    static final Set<String> ALLOWED = new HashSet<>();
    static {
        for (String s : SETUP) ALLOWED.add(s);
        for (String s : PAIRS) ALLOWED.add(s);
        ALLOWED.add(EXTRA_ON); ALLOWED.add(EXTRA_OFF);
        ALLOWED.add("STDI");   // OBDLink only: which adapter this is
        ALLOWED.add("STSLCS"); // OBDLink only: prints the sleep settings
        for (Object[] a : ASKS) { ALLOWED.add((String) a[1]); ALLOWED.add("ATSH" + a[0]); ALLOWED.add("ATCRA" + replyId((String) a[0])); }
    }
    public static Set<String> allowed() { return new HashSet<>(ALLOWED); }
    private static String replyId(String ecu) { return Integer.toHexString(Integer.parseInt(ecu, 16) + 8).toUpperCase(); }

    private static final long REPLY_MS = 4000, SILENT_MS = 30_000;

    private final InputStream in;
    private final OutputStream out;
    private final Note note;
    private final long[] due = new long[ASKS.length], every = new long[ASKS.length];
    private boolean paired, extra;
    private int tireMisses, shifterNotes;
    private final Set<String> noted = new HashSet<>();
    private String ecu = "";
    private long answeredAt = -1;
    /** What the adapter calls itself, or "" if it does not say. */
    public String device = "";
    /** Minutes of quiet before the adapter sleeps, 0 if it never does, -1 if it does not say. */
    public int sleep = -1;
    /** False once the adapter has refused what the tire request needs. */
    public boolean canAskTires = true;

    public Obd(InputStream in, OutputStream out, Note note) {
        this.in = in; this.out = out; this.note = note;
        for (int i = 0; i < ASKS.length; i++) every[i] = (Integer) ASKS[i][2];
    }

    public void open() throws IOException {
        for (String s : SETUP) if (!send(s).contains("OK") && !s.equals("ATWS")) throw new IOException("That device does not answer like an OBD adapter");
        String id = send("STDI").trim();
        device = id.contains("?") ? "" : id.split("[\\r\\n]")[0].trim();
        String power = send("STSLCS");
        sleep = sleepMinutes(power);
        note.write("adapter", device);
        note.write("sleep", power.trim());
    }

    /** Send the most overdue request, if any, and store what comes back. Returns how long to wait before calling again. */
    public long step(long now, Readings to) throws IOException {
        if (answeredAt < 0) answeredAt = now;
        int next = 0;
        for (int i = 1; i < ASKS.length; i++) if (due[i] < due[next]) next = i;
        if (due[next] > now) return due[next] - now;
        String to_ = (String) ASKS[next][0], ask = (String) ASKS[next][1];
        due[next] = now + every[next];
        if (!to_.equals(ecu)) {
            ecu = "";
            boolean tires = to_.equals("750");
            if (tires && !(canAskTires = canAskTires && prepareTires())) { due[next] = Long.MAX_VALUE; return 0; }
            if (tires != extra) { send(tires ? EXTRA_ON : EXTRA_OFF); extra = tires; }
            send("ATSH" + to_); send("ATCRA" + replyId(to_)); ecu = to_;
        }
        String reply = send(ask);
        if (ask.equals(SHIFTER) ? shifterNotes < 32 && noted.add("S:" + reply.trim()) : noted.add(ask)) {
            if (ask.equals(SHIFTER)) shifterNotes++;
            note.write("raw " + ask, reply.trim());
        }
        int[] b = answer(reply, ask);
        if (ask.equals(TIRES)) { tireMisses = b == null ? tireMisses + 1 : 0; every[next] = tireMisses < 3 ? 60_000 : 600_000; due[next] = now + every[next]; }
        if (b != null) { answeredAt = now; decode(ask, b, to, now, Math.max(5000, every[next] * 3)); }
        else if (now - answeredAt > SILENT_MS) throw new IOException("The truck is not answering the adapter");
        return 0;
    }

    private boolean prepareTires() throws IOException {
        if (paired) return true;
        if (device.isEmpty()) return false;
        if (!send(EXTRA_ON).contains("OK")) return false; // older OBDLink software; nothing has changed
        extra = true;
        for (String p : PAIRS) if (!send(p).contains("OK")) return false;
        return paired = true;
    }

    private String send(String cmd) throws IOException {
        if (!ALLOWED.contains(cmd)) throw new IllegalArgumentException("not a read request: " + cmd);
        while (in.available() > 0) in.read(); // anything left over would be taken for this answer, and every later one would be off by one
        out.write((cmd + "\r").getBytes(StandardCharsets.US_ASCII)); out.flush();
        StringBuilder s = new StringBuilder();
        long end = System.nanoTime() + REPLY_MS * 1_000_000;
        while (true) {
            while (in.available() > 0) {
                int c = in.read();
                if (c < 0) throw new IOException("The adapter disconnected");
                // The prompt. OBDLink's sleep summary also has one inside a line, "VL WAKE: OFF, >13.20V FOR 1 s".
                if (c == '>' && (s.length() == 0 || s.charAt(s.length() - 1) != ' ')) return s.toString();
                if (c != 0 && s.length() < 4000) s.append((char) c);
            }
            if (System.nanoTime() - end > 0) throw new IOException("The adapter stopped answering");
            try { Thread.sleep(5); } catch (InterruptedException e) { throw new IOException("stopped"); }
        }
    }

    /** The data bytes that answer this request, or null. Copes with long replies, errors, and "please wait" replies. */
    public static int[] answer(String reply, String request) {
        String want = String.format("%02X", Integer.parseInt(request.substring(0, 2), 16) + 0x40) + (request.startsWith("01") ? "" : request.substring(2));
        StringBuilder parts = null;
        int length = 0, frame = 0;
        for (String line : reply.split("[\\r\\n]+")) {
            String s = line.replace(" ", "").toUpperCase();
            if (s.matches("[0-9A-F]{3}")) { parts = new StringBuilder(); length = Integer.parseInt(s, 16) * 2; frame = 0; }
            else if (s.matches("[0-9A-F]:.*")) {
                if (parts != null) {
                    if (!s.matches("[0-9A-F]:([0-9A-F]{2})+") || Character.digit(s.charAt(0), 16) != (frame & 0xF)) parts = null;
                    else { parts.append(s.substring(2)); frame++; }
                }
            }
            else if (s.startsWith(want) && s.matches("([0-9A-F]{2})+")) return bytes(s.substring(want.length()));
        }
        if (parts == null || parts.length() < length || !parts.toString().startsWith(want) || length < want.length()) return null;
        return bytes(parts.substring(want.length(), length));
    }
    private static int[] bytes(String hex) {
        int[] b = new int[hex.length() / 2];
        for (int i = 0; i < b.length; i++) b[i] = Integer.parseInt(hex.substring(i * 2, i * 2 + 2), 16);
        return b;
    }

    private static void decode(String ask, int[] b, Readings to, long now, long life) {
        long until = now + life;
        switch (ask) {
            case "2182":
                if (b.length >= 4) { to.put("transPan", f((b[0] << 8 | b[1]) / 256.0 - 40), -39, 415, until); to.put("transConverter", f((b[2] << 8 | b[3]) / 256.0 - 40), -39, 415, until); }
                return;
            case "2185":
                if (b.length >= 2) { to.put("gear", b[0], 0, 20, until); to.put("lockup", b[1] >> 7, 0, 1, until); }
                return;
            case SHIFTER: // one bit each for P, R, N and D. None or several is between positions, or not what we think it is
                if (b.length >= 4) {
                    int pos = Arrays.asList(0x80, 0x40, 0x20, 0x10).indexOf(b[3] & 0xF0) + 1;
                    if (pos > 0) to.put("shifter", pos, 1, 4, until); else to.remove("shifter");
                }
                return;
            case "2128":
                if (b.length >= 3) to.put("odometer", (b[0] << 16 | b[1] << 8 | b[2]) / 1.609344, 1, 1_000_000, until);
                return;
            case "2129":
                if (b.length >= 1) to.put("fuel", b[0] * 500 / 3785.0, 0.1, 24, until); // the tank holds 23, and 0 comes up when it is not ready
                return;
            case TIRES:
                for (int i = 0; i < Math.min(5, b.length); i++) to.put("tire" + i, (b[i] / 58.0 - 0.5) * 14.5038, 1, 56, until); // 0 until that sensor has been heard
                return;
            case "03": to.setCodes("stored", codes(b)); return;
            case "07": to.setCodes("pending", codes(b)); return;
            case "0A": to.setCodes("permanent", codes(b)); return;
            default: // standard readings: number, then its value, one after another
                for (int i = 0; i < b.length; ) {
                    int pid = b[i++], size = pid == 0x0C || pid == 0x10 ? 2 : pid == 0x01 ? 4 : 1;
                    if (i + size > b.length) return;
                    int v = b[i];
                    switch (pid) {
                        case 0x01: to.put("light", v >> 7, 0, 1, until); break;
                        case 0x0C: to.put("rpm", (v << 8 | b[i + 1]) / 4.0, 0, 8000, until); break;
                        case 0x0D: to.put("speed", v / 1.609344, 0, 150, until); break;
                        case 0x10: to.put("air", (v << 8 | b[i + 1]) / 100.0, 0.01, 655, until); break; // grams a second
                        case 0x11: to.put("throttle", v / 2.55, 0, 100, until); break;
                        case 0x04: to.put("load", v / 2.55, 0, 100, until); break;
                        case 0x05: to.put("coolant", f(v - 40), -39, 415, until); break;
                        case 0x0F: to.put("intake", f(v - 40), -39, 415, until); break;
                        case 0x46: to.put("outside", f(v - 40), -39, 160, until); break;
                        default: return;
                    }
                    i += size;
                }
        }
    }
    /** A count, then two bytes for each code. */
    private static List<String> codes(int[] b) {
        List<String> out = new ArrayList<>();
        for (int i = b.length % 2; i + 1 < b.length; i += 2) {
            String c = Codes.name(b[i], b[i + 1]);
            if ((b[i] | b[i + 1]) != 0 && !out.contains(c)) out.add(c);
        }
        return out;
    }
    private static double f(double celsius) { return celsius * 1.8 + 32; }

    /** From the STSLCS summary. A sleep trigger is a line such as "UART SLEEP: ON, 600 s" or "VL SLEEP: ON, <13.00V FOR 600 s". */
    public static int sleepMinutes(String summary) {
        int best = -1;
        for (String line : summary.toUpperCase().split("[\\r\\n]+")) {
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("^\\s*(UART|VL|PA) SLEEP:\\s*(ON|OFF)\\b.*?(\\d+) S\\s*$").matcher(line);
            if (!m.find()) continue;
            if (m.group(2).equals("OFF")) { best = Math.max(best, 0); continue; }
            int min = Math.max(1, (int) Math.ceil(Integer.parseInt(m.group(3)) / 60.0));
            best = best <= 0 ? min : Math.min(best, min);
        }
        return best;
    }

    /** Latest value of each reading, in US units. An old value is dropped rather than shown as if it were current. */
    public static class Readings {
        private final Map<String, double[]> all = new LinkedHashMap<>();
        private final Map<String, List<String>> codes = new LinkedHashMap<>();
        synchronized void setCodes(String kind, List<String> c) { codes.put(kind, c); }
        /** Fault codes by kind: stored, pending, permanent. A kind is missing until the truck has answered. */
        public synchronized Map<String, List<String>> codes() { return new LinkedHashMap<>(codes); }
        synchronized void put(String k, double v, double lo, double hi, long until) { if (v >= lo && v <= hi) all.put(k, new double[]{v, until}); }
        synchronized void remove(String k) { all.remove(k); }
        public synchronized double get(String k, long now) { double[] v = all.get(k); return v == null || now > v[1] ? Double.NaN : v[0]; }
        public synchronized Map<String, Double> current(long now) {
            Map<String, Double> m = new LinkedHashMap<>();
            for (String k : all.keySet()) { double v = get(k, now); if (!Double.isNaN(v)) m.put(k, v); }
            return m;
        }
        public synchronized void clear() { all.clear(); codes.clear(); }
    }
}
