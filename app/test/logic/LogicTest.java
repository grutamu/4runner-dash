import dev.fourrunner.dash.core.Rules;
import dev.fourrunner.dash.core.Trip;

public class LogicTest {
    static int failed;
    static void ok(String n, boolean v) { System.out.println((v ? "ok   " : "FAIL ") + n); if (!v) failed++; }
    /** Runs it once a second from one second to another; true if it opened at any point. */
    static boolean opens(Rules.AutoOpen o, int from, int to, int reverse, boolean front, boolean phone) { boolean hit = false; for (int s = from; s <= to; s++) hit |= o.update(s * 1000L, reverse, front, phone); return hit; }
    static boolean near(double a, double b, double tol) { return Math.abs(a - b) <= tol; }

    public static void main(String[] x) {
        // A made-up place in the middle of the ocean; one degree of latitude is about 111.2 km.
        double la = 10, lo = -140, step = 20 / 111195.0;
        Trip t = new Trip(0);
        for (int i = 0; i <= 500; i++) t.fix(i * 1000L, la + i * step, lo, 20, 100 + i * 0.2, 5);
        ok("10 km drive measures 10 km", near(t.metres, 10000, 30));
        ok("moving time 500 s", near(t.movingMs, 500_000, 1500));
        ok("100 m climb", near(t.climbed, 100, 12));
        ok("top speed", near(t.maxSpeed, 20, 0.01));

        Trip p = new Trip(0);
        java.util.Random r = new java.util.Random(1);
        for (int i = 0; i < 3600; i++) p.fix(i * 1000L, la + r.nextGaussian() * 3 / 111195, lo + r.nextGaussian() * 3 / 111195, Math.abs(r.nextGaussian()) * 0.3, 100 + r.nextGaussian() * 4, 8);
        ok("an hour parked adds almost nothing", p.metres < 60 && !p.worthKeeping());
        ok("parked altitude noise is not a climb", p.climbed < 15);
        ok("parked fixes advance end for stops, not lastMoved", p.end > 3_500_000 && p.lastMoved < 60_000);

        Trip stop = new Trip(0);
        for (int i = 0; i <= 10; i++) stop.fix(i * 1000L, la + i * step, lo, 20, 100, 5);
        for (int i = 11; i <= 1000; i++) stop.fix(i * 1000L, la + 10 * step, lo, 0, 100, 5);
        ok("lastMoved stays at last movement while parked with GPS", stop.lastMoved == 10_000 && stop.end == 1_000_000);

        Trip j = new Trip(0);
        j.fix(0, la, lo, 20, 0, 5); j.fix(1000, la + 1, lo, 20, 0, 5); j.fix(2000, la + 2 * step, lo, 20, 0, 5);
        ok("a GPS jump is ignored", near(j.metres, 40, 2));
        Trip shift = new Trip(0);
        for (int i = 0; i <= 60; i++) shift.fix(i * 1000L, la + (i < 20 ? i * step : 600 / 111195.0 - (i - 20) * step), lo, 20, 0, 5);
        ok("a GPS shift that sticks is not counted (" + Math.round(shift.metres) + " m of about 1180)", shift.metres > 1000 && shift.metres < 1200);
        Trip u = new Trip(0);
        u.fix(0, la, lo, 25, 0, 5); u.fix(120_000, la + 3000 / 111195.0, lo, 25, 0, 5);
        ok("a tunnel is joined up", near(u.metres, 3000, 10));
        ok("bearing north and east", near(Trip.bearing(0, 0, 1, 0), 0, 0.1) && near(Trip.bearing(0, 0, 0, 1), 90, 0.1));

        Rules.Latch a = new Rules.Latch(30_000);
        ok("alert waits", !a.update(0, true, false) && !a.update(29_000, true, false));
        ok("alert fires once", a.update(30_000, true, false) && !a.update(60_000, true, false));
        ok("alert stays quiet until clear", !a.update(61_000, false, false) && !a.update(99_000, true, false) && !a.update(200_000, true, false));
        a.update(201_000, false, true); a.update(202_000, true, false);
        ok("alert can fire again after clearing", a.update(233_000, true, false));
        Rules.Latch b = new Rules.Latch(30_000);
        b.update(0, true, false); b.update(20_000, false, false);
        ok("a brief dip does not alert", !b.update(31_000, true, false));

        Rules.AutoOpen o = new Rules.AutoOpen();
        ok("CarPlay does not open unless armed", !opens(o, 0, 60, 0, true, true));
        o.arm(); ok("CarPlay never opens without a phone", !opens(o, 0, 7200, 0, true, false) && o.left(7_200_000) == -1);
        ok("a phone that connects later gets a 4 s notice", !opens(o, 7201, 7204, 0, true, true) && o.left(7_204_000) == 1 && o.update(7_205_000, 0, true, true));
        ok("CarPlay opens once", !opens(o, 7206, 7300, 0, true, true) && !opens(o, 7301, 7310, 0, true, false) && !opens(o, 7311, 7400, 0, true, true));
        o.arm(); ok("a phone already connected waits 8 s", !opens(o, 0, 7, 0, true, true) && o.left(7000) == 1 && o.update(8000, 0, true, true));
        o.arm(); ok("AutoKit is left alone until 8 s clear", !opens(o, 0, 7, 0, true, false) && !o.clear(7000) && !o.update(8000, 0, true, false) && o.clear(8000));
        o.update(9000, 1, true, false); ok("and again after reverse", !o.clear(9000) && !opens(o, 10, 17, 0, true, false) && !o.clear(17_000) && !o.update(18_000, 0, true, false) && o.clear(18_000));
        o.arm(); ok("never while reverse is unknown", !opens(o, 0, 60, -1, true, true) && o.left(60_000) == -1 && !o.clear(60_000));
        o.arm(); ok("never in reverse", !opens(o, 0, 600, 1, true, true)); ok("a full wait after reverse", !opens(o, 601, 608, 0, true, true) && o.update(609_000, 0, true, true));
        o.arm(); opens(o, 0, 7, 0, true, true); o.update(7500, 1, true, true); ok("a moment of reverse restarts the wait", !opens(o, 8, 15, 0, true, true) && o.update(16_000, 0, true, true));
        o.arm(); ok("never while the camera is in front", !opens(o, 0, 60, 1, false, true) && !opens(o, 61, 68, 0, true, true) && o.update(69_000, 0, true, true));
        o.arm(); ok("nor while it lingers after reverse", !opens(o, 0, 60, 1, false, true) && !opens(o, 61, 70, 0, false, true) && !opens(o, 71, 78, 0, true, true) && o.update(79_000, 0, true, true));
        o.arm(); ok("half a minute in another app cancels it", !opens(o, 0, 30, 0, false, true) && !opens(o, 31, 90, 0, true, true));
        o.arm(); opens(o, 0, 5, 0, true, true); o.touch(); ok("a touch during the countdown cancels it", !opens(o, 6, 60, 0, true, true));
        o.arm(); opens(o, 0, 20, 0, true, false); o.touch(); ok("a touch before a phone connects does not", !opens(o, 21, 24, 0, true, true) && o.update(25_000, 0, true, true));
        o.arm(); opens(o, 0, 20, 0, true, false); opens(o, 21, 23, 0, true, true); o.update(24_000, 0, true, false); ok("a phone that drops out starts over", o.left(24_000) == -1 && !opens(o, 25, 28, 0, true, true) && o.update(29_000, 0, true, true));
        o.arm(); opens(o, 0, 20, 0, true, false); o.cancel(); ok("opening CarPlay by hand cancels it", !opens(o, 21, 90, 0, true, true));
        Rules.Nudge n = new Rules.Nudge();
        int asks = 0; for (int s = 0; s < 19; s++) if (n.update(s * 1000L, true, false, true)) asks++;
        ok("Tailscale gets 20 seconds to connect by itself", asks == 0 && n.update(20_000, true, false, true) && !n.update(21_000, true, false, true));
        ok("then it is asked again after a minute", !n.update(79_000, true, false, true) && n.update(80_000, true, false, true));
        asks = 0; for (int s = 81; s < 7200; s++) if (n.update(s * 1000L, true, false, true)) asks++;
        ok("four requests at most", asks == 2 && n.gaveUp(7_200_000));
        n.arm(); ok("turning the key on starts over", !n.gaveUp(7_201_000) && !n.update(7_201_000, true, false, true) && n.update(7_221_000, true, false, true));
        n.update(7_222_000, false, true, true); ok("so does connecting", !n.update(7_223_000, true, false, true) && n.update(7_243_000, true, false, true));
        n.arm(); n.update(0, true, false, true); n.update(10_000, false, false, true); ok("no internet restarts the wait", !n.update(21_000, true, false, true) && n.update(41_000, true, false, true));
        n.arm(); n.update(0, true, false, false); ok("never in reverse, but straight after", !n.update(60_000, true, false, false) && n.update(61_000, true, false, true));
        ok("brightness limits", Rules.brightness(0) == 13 && Rules.brightness(100) == 255 && Rules.brightness(50) == 128);
        ok("dialable numbers", Rules.dialable("+15550100") && Rules.dialable("*67") && !Rules.dialable("") && !Rules.dialable("555;1") && !Rules.dialable(null));

        Rules.Grade g = new Rules.Grade();
        ok("no grade at first", Double.isNaN(g.value()));
        double v = 0; for (int i = 0; i < 60; i++) v = g.add(10, 100 + i * 0.6);
        ok("6% hill", near(v, 6, 0.3));
        for (int i = 0; i < 80; i++) v = g.add(10, 135.4);
        ok("flat again", near(v, 0, 0.2));
        for (int i = 0; i < 100; i++) g.add(10, Double.NaN);
        v = g.add(10, 195.4);
        ok("altitude gap advances road so grade does not spike", v > 0 && v < 8);

        // Equator at 0 longitude: sunrise near 06:00 UTC, sunset near 18:00 UTC.
        long day = 1798502400000L; // 2026-12-29 00:00 UTC
        ok("midday is day, midnight is night", Rules.daylight(day + 12 * 3600000L, 0, 0) && !Rules.daylight(day, 0, 0));
        ok("sunset within minutes", Rules.daylight(day + 64800000L - 600000, 0, 0) && !Rules.daylight(day + 64800000L + 1200000, 0, 0));
        ok("longitude shifts the day", Rules.daylight(day + 18 * 3600000L, 0, -90) && !Rules.daylight(day + 6 * 3600000L, 0, -90));
        ok("polar night", !Rules.daylight(day + 12 * 3600000L, 80, 0));
        ok("subsolar midday is day", Rules.daylight(day + 12 * 3600000L, -23.2, 0));

        Rules.KeyOff k = new Rules.KeyOff();
        ok("a drive goes on through a short stop", !k.off(0) && !k.off(60_000) && !k.on(119_000));
        ok("and ends two minutes after the key is off", !k.off(200_000) && !k.off(320_000) && k.off(320_001));
        k = new Rules.KeyOff(); k.off(0); ok("a three minute stop ends it, though the radio slept and heard nothing", k.on(180_000) && !k.on(181_000));
        k = new Rules.KeyOff(); k.off(0); k.on(100_000); ok("rolling starts the time over", !k.off(150_000) && !k.on(200_000));

        Rules.Turns turns = new Rules.Turns(); Rules.Alert hot = new Rules.Alert("hot", "", 2), door = new Rules.Alert("door", "", 1), fuel = new Rules.Alert("fuel", "", 0), oil = new Rules.Alert("oil", "", 0);
        ok("no alert, nothing to show", turns.next(false, false) == null); turns.add(fuel); ok("an alert shows at once", turns.next(false, false) == fuel && turns.next(false, true) == null);
        turns.add(oil); ok("the next one waits for it", turns.next(false, true) == null && turns.next(false, false) == oil);
        turns.add(hot); ok("heat does not wait", turns.next(false, true) == hot); turns.add(door); ok("and nothing takes its place", turns.next(false, true) == null);
        ok("then the rest, in order of rank", turns.next(false, false) == door && turns.next(false, false) == oil && turns.next(false, false) == null);
        turns = new Rules.Turns(); turns.add(hot); turns.add(fuel); ok("none in reverse", turns.next(true, false) == null); ok("none is lost in reverse", turns.next(false, false) == hot && turns.next(false, false) == fuel);
        turns = new Rules.Turns(); turns.add(hot); turns.next(false, false); turns.cover(true); turns.cover(false); ok("one cut short by reverse comes back once", turns.next(true, false) == null && turns.next(false, false) == hot && turns.next(false, false) == null);
        turns = new Rules.Turns(); turns.add(fuel); turns.next(false, false); turns.cover(false); ok("one already dismissed does not", turns.next(false, false) == null);

        for (String s : new String[]{"http://192.168.1.5:8428", "http://10.0.0.2", "http://172.20.1.1", "http://nas:8428", "http://metrics.lan", "https://example.com/x"})
            ok("upload allowed: " + s, Rules.uploadProblem(s) == null);
        for (String s : new String[]{"", "example.com", "http://example.com", "http://172.32.0.1", "http://8.8.8.8", "ftp://nas", "http://192.168.1.5.example.com", "http://192.168.1.5:99999", "https://example.com:0", "http://nas:70000"})
            ok("upload refused: " + s, Rules.uploadProblem(s) != null);
        ok("mpg at 60 mph on 25 g/s of air is 26.6", Math.abs(Rules.mpg(60, 25) - 26.6) < 0.05); ok("standing still is 0 mpg", Rules.mpg(0, 4) == 0);
        ok("coasting mpg stops at 99", Rules.mpg(60, 2) == 99); ok("no mpg without both readings or negative speed", Double.isNaN(Rules.mpg(60, Double.NaN)) && Double.isNaN(Rules.mpg(Double.NaN, 25)) && Double.isNaN(Rules.mpg(60, 0)) && Double.isNaN(Rules.mpg(-5, 25)));
        ok("metric line", Rules.metric("volts", 13.5, 5).equals("truck_volts{truck=\"4runner\"} 13.5 5\n") && Rules.metric("volts", Double.NaN, 5).isEmpty());
        System.out.println(failed == 0 ? "ALL PASSED" : failed + " FAILED");
        if (failed > 0) System.exit(1);
    }
}
