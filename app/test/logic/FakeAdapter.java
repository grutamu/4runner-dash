import java.io.IOException;
import java.io.PipedInputStream;
import java.io.PipedOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Behaves like an OBD adapter plugged into a running truck: echoes until told not to, then answers with a > prompt. All values are made up. */
class FakeAdapter {
    final PipedInputStream toApp = new PipedInputStream(8192);
    final PipedOutputStream fromApp = new PipedOutputStream();
    final List<String> heard = Collections.synchronizedList(new ArrayList<>());
    /** Keyed by computer and request, such as "7E0 2182". The tire computer is "750+2A". Anything missing gets NO DATA. */
    final Map<String, String> truck = new HashMap<>();
    volatile String id = "OBDLink MX+ r3.2.1", power = SUMMARY;
    /** From the truck's own OBDLink MX+ up to the >, where the app used to stop reading. The rest is from OBDLink's manual. */
    static final String SUMMARY = "CTRL MODE:  NATIVE\rPWR_CTRL:   LOW PWR = LOW\rUART SLEEP: ON,  600 s\rUART WAKE:  ON,  0-0 us\rEXT INPUT:  LOW = SLEEP\r"
        + "EXT SLEEP:  OFF, LOW FOR 3000 ms\rEXT WAKE:   ON,  HIGH FOR 40 ms\rVL SLEEP:   ON,  <13.00V FOR 10800 s\rVL WAKE:    OFF, >13.20V FOR 1 s\rVCHG WAKE:  OFF, 0.20V IN 1000 ms";
    volatile boolean mute, notAnAdapter, oldSoftware;
    private boolean extra; private int pairs;
    private boolean echo = true;
    private String header = "", filter = "";

    FakeAdapter() throws IOException {
        PipedInputStream in = new PipedInputStream(fromApp);
        PipedOutputStream out = new PipedOutputStream(toApp);
        Thread t = new Thread(() -> {
            try {
                StringBuilder s = new StringBuilder();
                for (int c; (c = in.read()) >= 0; ) {
                    if (c != '\r') { s.append((char) c); continue; }
                    String cmd = s.toString(); s.setLength(0);
                    heard.add(cmd);
                    if (mute) continue;
                    String r = (echo ? cmd + "\r" : "") + reply(cmd) + "\r\r>";
                    int half = r.length() / 2; // Bluetooth delivers a reply in pieces
                    out.write(r.substring(0, half).getBytes(StandardCharsets.US_ASCII)); out.flush(); Thread.sleep(2);
                    out.write(r.substring(half).getBytes(StandardCharsets.US_ASCII)); out.flush();
                }
            } catch (IOException | InterruptedException ignored) { /* the app hung up */ }
        });
        t.setDaemon(true); t.start();
    }
    private String reply(String cmd) {
        if (notAnAdapter) return "HELLO";
        if (cmd.equals("ATWS")) { echo = true; extra = false; pairs = 0; header = filter = ""; return "\r\rELM327 v1.4b"; }
        if (cmd.equals("ATE0")) { echo = false; return "OK"; }
        if (cmd.equals("STDI")) return id;
        if (cmd.equals("STSLCS")) return power;
        if (cmd.startsWith("ATSH")) { header = cmd.substring(4); return "OK"; }
        if (cmd.startsWith("ATCRA")) { filter = cmd.substring(5); return "OK"; }
        if (cmd.startsWith("STC") && oldSoftware) return "?";
        if (cmd.equals("STCAF 1, 2A")) { extra = true; return "OK"; }
        if (cmd.equals("STCAF 0")) { extra = false; return "OK"; }
        if (cmd.startsWith("STCFCPA")) { pairs++; return "OK"; }
        if (cmd.startsWith("AT")) return "OK";
        boolean hears = !header.isEmpty() && Integer.parseInt(header, 16) + 8 == Integer.parseInt(filter, 16);
        String r = hears ? truck.getOrDefault(header + (extra ? "+2A " : " ") + cmd, "NO DATA") : "NO DATA";
        return r.contains("0:") && pairs != 0 && pairs != 3 ? "FC RX TIMEOUT" : r; // long replies need the "go on" list whole
    }
}
