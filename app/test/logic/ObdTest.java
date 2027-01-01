import dev.fourrunner.dash.core.Codes;
import dev.fourrunner.dash.core.Obd;
import dev.fourrunner.dash.core.Rules;
import java.io.IOException;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

/** The OBD adapter code against FakeAdapter. Shows that the conversation and arithmetic work, not that the truck agrees. */
public class ObdTest {
    static int failed;
    static void ok(String n, boolean v) { System.out.println((v ? "ok   " : "FAIL ") + n); if (!v) failed++; }
    static boolean near(double a, double b) { return Math.abs(a - b) < 0.06; }
    static boolean bytes(String reply, String ask, int... want) { return Arrays.equals(Obd.answer(reply, ask), want); }
    /** Runs the clock forward without waiting, sending whatever falls due. */
    static void run(Obd o, Obd.Readings r, long from, long to) throws IOException { for (long t = from; t <= to; ) t += o.step(t, r); }
    static String error(Obd o, Obd.Readings r, long from, long to) { try { run(o, r, from, to); return ""; } catch (IOException e) { return e.getMessage(); } }

    /** What the adapter prints for frames recorded from a truck: strips the address, the extra byte if any, and the length. */
    static String printed(boolean extra, String... frames) {
        int skip = extra ? 5 : 3;
        if (frames.length == 1) { int len = Integer.parseInt(frames[0].substring(skip, skip + 2), 16); return frames[0].substring(skip + 2, skip + 2 + len * 2); }
        StringBuilder s = new StringBuilder(frames[0].substring(skip + 1, skip + 4)).append("\r0:").append(frames[0].substring(skip + 4));
        for (int i = 1; i < frames.length; i++) s.append("\r").append(i).append(":").append(frames[i].substring(skip + 2));
        return s.toString();
    }
    static Obd.Readings read(String key, String reply) throws IOException {
        FakeAdapter a = new FakeAdapter(); a.truck.put("7E0 010C0D", "410C0C800D00"); a.truck.put(key, reply);
        Obd o = new Obd(a.toApp, a.fromApp, (k, v) -> { }); Obd.Readings r = new Obd.Readings(); o.open(); run(o, r, 0, 900); return r;
    }
    /** Frames recorded from real 4Runners, from the tests of https://github.com/OBDb/Toyota-4Runner, CC BY-SA 4.0. */
    static void captured() throws IOException {
        Obd.Readings r = read("7E0 2182", printed(false, "7E80661826C207300"));
        ok("real 2019: transmission 68.1 C and 75 C", near(r.get("transPan", 900), 68.125 * 1.8 + 32) && near(r.get("transConverter", 900), 167));
        r = read("7E0 2185", printed(false, "7E8056185058018")); ok("real 2019: fifth gear, locked", r.get("gear", 900) == 5 && r.get("lockup", 900) == 1);
        r = read("7E0 2185", printed(false, "7E8056185010010")); ok("real 2019: first gear, not locked", r.get("gear", 900) == 1 && r.get("lockup", 900) == 0);
        // The shifter. Same four bits in every recording from 2013 to 2023; none from a 2019.
        String[][] at = {{"2018 in reverse", "7E8100A61250C008040", "2"}, {"2018 in drive", "7E8100A612500008010", "4"}, {"2020 in park", "7E81009612500008080", "1"}, {"2023 in neutral", "7E81009612506008020", "3"}, {"2021 between positions", "7E81009612502008000", ""}};
        for (String[] s : at) { double p = read("7E0 2125", printed(false, s[1], "7E82100040000000000")).get("shifter", 900); ok("real " + s[0], s[2].isEmpty() ? Double.isNaN(p) : p == Integer.parseInt(s[2])); }
        ok("two positions at once is not believed", Double.isNaN(read("7E0 2125", "00A\r0:612500000090\r1:00000000000000").get("shifter", 900)));
        // Shifting out of Park into S-mode / between positions must clear the previous Park reading immediately, not leave it for 5 s.
        FakeAdapter sa = new FakeAdapter(); sa.truck.put("7E0 010C0D", "410C0C800D00");
        sa.truck.put("7E0 2125", printed(false, "7E81009612500008080", "7E82100040000000000"));
        int[] shifterNotes = {0};
        Obd so = new Obd(sa.toApp, sa.fromApp, (k, v) -> { if (k.equals("raw 2125")) shifterNotes[0]++; });
        Obd.Readings sr = new Obd.Readings(); so.open(); run(so, sr, 0, 900);
        ok("shifter starts in Park", sr.get("shifter", 900) == 1);
        sa.truck.put("7E0 2125", printed(false, "7E81009612502008000", "7E82100040000000000"));
        run(so, sr, 1000, 1900);
        ok("shifting between positions clears previous Park immediately", Double.isNaN(sr.get("shifter", 1900)));
        for (int i = 0; i < 50; i++) {
            sa.truck.put("7E0 2125", printed(false, String.format("7E810096125%02X008010", i), "7E82100040000000000"));
            run(so, sr, 2000 + i * 1000L, 2900 + i * 1000L);
        }
        ok("distinct shifter raw replies are capped (" + shifterNotes[0] + ")", shifterNotes[0] <= 32);
        r = read("7E0 2128", printed(false, "7E805612802D64A")); ok("real 2019: odometer 185,930 km", near(r.get("odometer", 900), 185_930 / 1.609344));
        r = read("7E0 0101", printed(false, "7E80641010007ED00")); ok("real 2019: check-engine light off", r.get("light", 900) == 0);
        r = read("7C0 2129", printed(false, "7C8036129A5")); ok("real 2019: full tank reads 21.8 gal", near(r.get("fuel", 900), 21.8));
        r = read("7C0 2129", printed(false, "7C803612900")); ok("real 2019: a fuel reading of 0 is dropped", Double.isNaN(r.get("fuel", 900)));
        r = read("750+2A 2130", printed(true, "7582A10076130B4B6B6", "7582A21B70000000000"));
        ok("real 2020: tires 37.8, 38.3, 38.3, 38.5 psi", near(r.get("tire0", 900), 37.76) && near(r.get("tire1", 900), 38.26) && near(r.get("tire2", 900), 38.26) && near(r.get("tire3", 900), 38.51));
        r = read("750+2A 2130", printed(true, "7582A10076130009A9F", "7582A21000000000000"));
        ok("real 2020: a sensor not heard yet has no reading", Double.isNaN(r.get("tire0", 900)) && near(r.get("tire1", 900), 31.26) && Double.isNaN(r.get("tire3", 900)));
    }
    static void tiresAndCodes() throws IOException {
        ok("code names", Codes.name(0x04, 0x20).equals("P0420") && Codes.name(0xC1, 0x00).equals("U0100") && Codes.name(0x41, 0x23).equals("C0123") && Codes.name(0x20, 0x02).equals("P2002") && Codes.name(0x0A, 0x0F).equals("P0A0F"));
        ok("code meanings", Codes.describe("P0420").contains("Catalytic") && Codes.describe("P1349").contains("Ignition") && Codes.describe("P0799").equals("Transmission") && !Codes.describe("P0A0F").isEmpty());
        FakeAdapter a = new FakeAdapter(); a.truck.put("7E0 010C0D", "410C0C800D00"); a.truck.put("7E0 0101", "41018307ED00");
        a.truck.put("7E0 03", "008\r0:430304200171\r1:0302AAAAAAAAAA"); a.truck.put("7E0 07", "47010455"); a.truck.put("7E0 0A", "4A00");
        Obd o = new Obd(a.toApp, a.fromApp, (k, v) -> { }); Obd.Readings r = new Obd.Readings(); o.open(); run(o, r, 0, 900);
        ok("reads three stored codes from a long reply", r.codes().get("stored").equals(Arrays.asList("P0420", "P0171", "P0302"))); ok("light on, one pending, none permanent", r.get("light", 900) == 1 && r.codes().get("pending").equals(Arrays.asList("P0455")) && r.codes().get("permanent").isEmpty());
        ok("no command that clears codes", !Obd.allowed().contains("04") && !a.heard.contains("04"));
        run(o, r, 61_000, 62_500); ok("long replies still work after asking the tires", r.codes().get("stored").size() == 3 && a.heard.contains("2130"));
        run(o, r, 62_501, 500_000); ok("stops pestering tires that do not answer (" + java.util.Collections.frequency(a.heard, "2130") + " tries)", java.util.Collections.frequency(a.heard, "2130") <= 4);
        FakeAdapter old = new FakeAdapter(); old.oldSoftware = true; old.truck.put("7E0 010C0D", "410C0C800D00"); old.truck.put("7E0 03", "4300");
        Obd p = new Obd(old.toApp, old.fromApp, (k, v) -> { }); Obd.Readings q = new Obd.Readings(); p.open(); run(p, q, 0, 200_000);
        ok("everything else works if the adapter cannot ask the tires", !p.canAskTires && !old.heard.contains("2130") && q.get("rpm", 200_000) == 800 && q.codes().get("stored").isEmpty());
    }

    public static void main(String[] x) throws Exception {
        for (String c : Obd.allowed()) ok("only reads or sets up the adapter: " + c, c.matches("01([0-9A-F]{2})+|21[0-9A-F]{2}|ATWS|ATE0|ATL0|ATS0|ATH0|ATM0|ATSP6|ATSH7[0-9A-F]{2}|ATCRA7[0-9A-F]{2}|STDI|STSLCS|0[37A]|STCAF (0|1, 2A)|STCFCPA (7E0, 7E8|7C0, 7C8|750 2A, 758 2A)"));

        ok("short reply", bytes("410C1A F80D37\r", "010C0D", 0x0C, 0x1A, 0xF8, 0x0D, 0x37));
        ok("long reply is joined and trimmed", bytes("00A\r0:618280008A00\r1:01020304050607", "2182", 0x80, 0, 0x8A, 0, 1, 2, 3, 4));
        ok("long reply with a piece missing is refused", Obd.answer("00F\r0:618280008A00\r1:01020304050607", "2182") == null);
        ok("long reply with out-of-order frame is refused", Obd.answer("00D\r0:612500008010\r2:00000000000000", "2125") == null);
        ok("long reply with odd hex in a frame is refused", Obd.answer("00A\r0:618280008A0\r1:001020304050607", "2182") == null);
        ok("a 'please wait' is skipped", bytes("7F2178\r618280008A00", "2182", 0x80, 0, 0x8A, 0));
        for (String bad : new String[]{"NO DATA", "7F2112", "CAN ERROR", "?", "", "STOPPED", "UNABLE TO CONNECT", "6185 03 80", "61828"}) ok("no reading from: " + bad, Obd.answer(bad, "2182") == null);

        FakeAdapter a = new FakeAdapter();
        a.truck.put("7E0 010C0D", "410C0C800D64"); a.truck.put("7E0 01110405", "41113304660582"); a.truck.put("7E0 010F46", "410F41461E"); a.truck.put("7E0 0110", "411009C4");
        a.truck.put("7E0 2182", "61828000 8A00".replace(" ", "")); a.truck.put("7E0 2185", "61850380"); a.truck.put("7E0 2128", "6128020F58"); a.truck.put("7C0 2129", "61295F");
        a.truck.put("7E0 0101", "41010007ED00"); a.truck.put("7E0 03", "4300"); a.truck.put("7E0 07", "4700"); a.truck.put("7E0 0A", "4A00");
        Map<String, String> notes = new HashMap<>();
        Obd o = new Obd(a.toApp, a.fromApp, notes::put);
        Obd.Readings r = new Obd.Readings();
        o.open();
        ok("keeps the whole sleep summary, which has a > in it", notes.get("sleep").equals(FakeAdapter.SUMMARY));
        ok("knows which adapter it is", o.device.equals("OBDLink MX+ r3.2.1")); ok("knows it sleeps after 10 minutes", o.sleep == 10);
        run(o, r, 0, 3000);
        ok("engine 800 rpm", r.get("rpm", 3000) == 800); ok("speed 100 km/h is 62.1 mph", near(r.get("speed", 3000), 62.137));
        ok("throttle 20%, load 40%", near(r.get("throttle", 3000), 20) && near(r.get("load", 3000), 40)); ok("coolant 90 C is 194 F", near(r.get("coolant", 3000), 194));
        ok("air 25 g/s", near(r.get("air", 3000), 25));
        ok("transmission 88 C and 98 C", near(r.get("transPan", 3000), 190.4) && near(r.get("transConverter", 3000), 208.4));
        ok("third gear, locked up", r.get("gear", 3000) == 3 && r.get("lockup", 3000) == 1); ok("outside -10 C is 14 F", near(r.get("outside", 3000), 14));
        ok("fuel from the gauge computer", near(r.get("fuel", 3000), 12.55)); ok("odometer in miles", near(r.get("odometer", 3000), 135_000 / 1.609344));
        ok("the first request gets its own answer", notes.get("raw 010C0D").equals("410C0C800D64"));
        ok("raw replies are kept", notes.get("raw 2182").equals("61828000" + "8A00"));
        ok("sent nothing outside the list", Obd.allowed().containsAll(a.heard));

        int before = a.heard.size(); run(o, r, 3001, 62_999); int sent = a.heard.size() - before;
        ok("under 6 messages a second (" + sent + " in a minute)", sent > 180 && sent < 350); // this truck answers most in about 0.1 s
        a.truck.remove("7E0 2182"); run(o, r, 63_000, 70_500);
        ok("a reading that stops is dropped", Double.isNaN(r.get("transPan", 70_500)) && !r.current(70_500).containsKey("transPan") && r.get("rpm", 70_500) == 800);
        a.truck.put("7E0 2182", "6182FFFFFFFF"); a.truck.put("7E0 2185", "6185FF00"); run(o, r, 77_000, 90_000); ok("nonsense values are not shown", Double.isNaN(r.get("transPan", 90_000)) && Double.isNaN(r.get("gear", 90_000)));
        a.truck.clear(); ok("gives up when the truck goes quiet", error(o, r, 90_001, 200_000).contains("truck is not answering"));
        a.mute = true; ok("gives up when the adapter goes quiet", error(o, r, 300_000, 300_001).contains("stopped answering"));

        captured();
        tiresAndCodes();

        FakeAdapter odd = new FakeAdapter(); odd.notAnAdapter = true;
        String e = ""; try { new Obd(odd.toApp, odd.fromApp, notes::put).open(); } catch (IOException ex) { e = ex.getMessage(); } ok("refuses something that is not an adapter", e.contains("not answer like"));
        FakeAdapter clone = new FakeAdapter(); clone.id = "?"; clone.power = "?";
        Obd c = new Obd(clone.toApp, clone.fromApp, notes::put); c.open(); ok("works with other brands", c.device.isEmpty() && c.sleep == -1);

        ok("notices an adapter that never sleeps", Obd.sleepMinutes("UART SLEEP: OFF, 1200 s\rVL SLEEP: OFF, <13.00V FOR 600 s\rPA SLEEP: OFF, 0x01 FOR 300 s") == 0);
        ok("sleep by voltage counts", Obd.sleepMinutes("UART SLEEP: OFF, 1200 s\rVL SLEEP: ON, <13.00V FOR 600 s") == 10);

        ok("odometer fills in a missing mileage", Rules.odometer(0, 84_000) == 84_000); ok("odometer fine-tunes", Rules.odometer(84_310, 84_402) == 84_402);
        ok("odometer never overrules a different mileage", Rules.odometer(84_310, 52_000) == 84_310 && Rules.odometer(84_310, Double.NaN) == 84_310);
        ok("swapped tires", Arrays.equals(Rules.tireMap("2,3,0,1"), new int[]{2, 3, 0, 1})); boolean plain = true;
        for (String m : new String[]{null, "", "0,0,1,2", "0,1,2", "0,1,2,4", "x"}) plain &= Arrays.equals(Rules.tireMap(m), new int[]{0, 1, 2, 3}); ok("a damaged tire order is ignored", plain);
        System.out.println(failed == 0 ? "ALL PASSED" : failed + " FAILED");
        if (failed > 0) System.exit(1);
    }
}
