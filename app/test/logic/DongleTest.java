import dev.fourrunner.dash.core.DongleTalk;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.List;

/** The CarPlay dongle's messages, and whose turn it is to use it. */
public class DongleTest {
    static int failed;
    static void ok(String n, boolean v) { System.out.println((v ? "ok   " : "FAIL ") + n); if (!v) failed++; }
    static byte[] int32(int v) { return new byte[]{(byte) v, (byte) (v >> 8), (byte) (v >> 16), (byte) (v >> 24)}; }
    /** What comes out when the stream is read in pieces of this size. */
    static List<String> read(byte[] all, int piece) {
        List<String> out = new ArrayList<>();
        DongleTalk.Reader r = new DongleTalk.Reader((t, n, c) -> out.add(Integer.toHexString(t) + "/" + n + "/" + c.length + "/" + DongleTalk.number(c)));
        for (int i = 0; i < all.length; i += piece) { byte[] b = java.util.Arrays.copyOfRange(all, i, Math.min(all.length, i + piece)); r.feed(b, b.length); }
        return out;
    }
    /** Runs a turn once a second. */
    static void front(DongleTalk.Turn t, int from, int to, boolean front) { for (int s = from; s <= to; s++) t.front(s * 1000L, front); }

    public static void main(String[] x) throws Exception {
        StringBuilder hex = new StringBuilder();
        for (byte b : DongleTalk.message(DongleTalk.HEARTBEAT, new byte[0])) hex.append(String.format("%02X ", b));
        ok("heartbeat is the published one", hex.toString().trim().equals("AA 55 AA 55 00 00 00 00 AA 00 00 00 55 FF FF FF"));

        ByteArrayOutputStream s = new ByteArrayOutputStream();
        s.write(DongleTalk.message(DongleTalk.PLUGGED, new byte[]{3, 0, 0, 0, 1, 0, 0, 0}));
        s.write(DongleTalk.message(DongleTalk.UNPLUGGED, new byte[0]));
        s.write(DongleTalk.message(6, new byte[70_000])); // a picture
        s.write(DongleTalk.message(DongleTalk.COMMAND, int32(1004)));
        List<String> want = List.of("2/8/8/3", "4/0/0/-1", "6/70000/256/0", "8/4/4/1004");
        boolean same = true;
        for (int piece : new int[]{1, 7, 16, 512, 16384, 1 << 20}) same &= read(s.toByteArray(), piece).equals(want);
        ok("messages survive any way of cutting them up", same);

        ByteArrayOutputStream junk = new ByteArrayOutputStream();
        junk.write(new byte[]{1, 2, 3, (byte) 0xaa, 0x55, 9}); junk.write(DongleTalk.message(DongleTalk.COMMAND, int32(7)));
        byte[] wrong = DongleTalk.message(DongleTalk.COMMAND, int32(8)); wrong[12] = 0; junk.write(wrong);
        byte[] huge = DongleTalk.message(DongleTalk.COMMAND, new byte[0]); huge[7] = 0x7f; junk.write(huge);
        junk.write(DongleTalk.message(DongleTalk.COMMAND, int32(9)));
        ok("finds its place again after rubbish", read(junk.toByteArray(), 5).equals(List.of("8/4/4/7", "8/4/4/9")));

        DongleTalk.Turn t = new DongleTalk.Turn();
        front(t, 0, 5, false);
        ok("the dash takes the dongle at once after start-up, in front or not", t.take(5_000, 0) && !t.drop(5_000));
        front(t, 6, 10, true); t.opened(10_000); front(t, 11, 19, false);
        ok("the dongle is kept awake while AutoKit starts", !t.drop(11_000) && !t.drop(19_900));
        ok("but not taken back once AutoKit has it", !t.take(12_000, 60_000));
        ok("let go after 10 s if AutoKit has not taken it", t.drop(20_000));
        front(t, 20, 4000, false);
        ok("left alone for as long as CarPlay is in front", !t.take(4_000_000, 60_000));
        front(t, 4001, 4003, true); ok("and for a moment after", !t.take(4_003_000, 60_000));
        front(t, 4004, 4004, true); ok("AutoKit gets the first go at a dongle that just came back", !t.take(4_004_000, 5_000) && t.take(4_004_000, 6_000));
        t.took(); front(t, 4005, 4100, false);
        ok("once taken back it is kept behind other apps and the camera", !t.drop(4_100_000) && t.take(4_100_000, 0));
        t.opened(5_000_000); front(t, 5001, 5010, true);
        ok("CarPlay that did not stay open does not cost the dongle", !t.drop(5_010_000) && !t.drop(5_011_000));
        System.out.println(failed == 0 ? "ALL PASSED" : failed + " FAILED");
        if (failed > 0) System.exit(1);
    }
}
