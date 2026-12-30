import dev.fourrunner.dash.core.Rules;
import dev.fourrunner.dash.core.Trip;

public class LogicTest {
    static int failed;
    static void ok(String n, boolean v) { System.out.println((v ? "ok   " : "FAIL ") + n); if (!v) failed++; }
    /** Runs it once a second from one second to another; true if it opened at any point. */
    static boolean opens(Rules.AutoOpen o, int from, int to, int reverse, boolean front) { boolean hit = false; for (int s = from; s <= to; s++) hit |= o.update(s * 1000L, reverse, front); return hit; }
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
        ok("CarPlay does not open unless armed", !opens(o, 0, 60, 0, true));
        o.arm(0); ok("CarPlay waits 8 s", !opens(o, 0, 7, 0, true) && o.left(7000) == 1 && o.update(8000, 0, true));
        ok("CarPlay opens once", !opens(o, 9, 60, 0, true));
        o.arm(0); ok("never while reverse is unknown", !opens(o, 0, 60, -1, true) && o.left(60_000) == -1);
        o.arm(0); ok("never in reverse", !opens(o, 0, 60, 1, true)); ok("a full wait after reverse", !opens(o, 61, 68, 0, true) && o.update(69_000, 0, true));
        o.arm(0); opens(o, 0, 7, 0, true); o.update(7500, 1, true); ok("a moment of reverse restarts the wait", !opens(o, 8, 15, 0, true) && o.update(16_000, 0, true));
        o.arm(0); ok("never while the camera or another screen is in front", !opens(o, 0, 60, 0, false));
        o.arm(0); opens(o, 0, 5, 0, true); o.cancel(); ok("a touch cancels it", !opens(o, 6, 60, 0, true));
        o.arm(0); ok("gives up after 3 minutes", !opens(o, 0, 180, 1, true) && !opens(o, 181, 260, 0, true));
        ok("brightness limits", Rules.brightness(0) == 13 && Rules.brightness(100) == 255 && Rules.brightness(50) == 128);
        ok("dialable numbers", Rules.dialable("+15550100") && Rules.dialable("*67") && !Rules.dialable("") && !Rules.dialable("555;1") && !Rules.dialable(null));

        Rules.Grade g = new Rules.Grade();
        ok("no grade at first", Double.isNaN(g.value()));
        double v = 0; for (int i = 0; i < 60; i++) v = g.add(10, 100 + i * 0.6);
        ok("6% hill", near(v, 6, 0.3));
        for (int i = 0; i < 80; i++) v = g.add(10, 135.4);
        ok("flat again", near(v, 0, 0.2));

        // Equator at 0 longitude: sunrise near 06:00 UTC, sunset near 18:00 UTC.
        long day = 1798502400000L; // 2026-12-29 00:00 UTC
        ok("midday is day, midnight is night", Rules.daylight(day + 12 * 3600000L, 0, 0) && !Rules.daylight(day, 0, 0));
        ok("sunset within minutes", Rules.daylight(day + 64800000L - 600000, 0, 0) && !Rules.daylight(day + 64800000L + 1200000, 0, 0));
        ok("longitude shifts the day", Rules.daylight(day + 18 * 3600000L, 0, -90) && !Rules.daylight(day + 6 * 3600000L, 0, -90));
        ok("polar night", !Rules.daylight(day + 12 * 3600000L, 80, 0));

        for (String s : new String[]{"http://192.168.1.5:8428", "http://10.0.0.2", "http://172.20.1.1", "http://nas:8428", "http://metrics.lan", "https://example.com/x"})
            ok("upload allowed: " + s, Rules.uploadProblem(s) == null);
        for (String s : new String[]{"", "example.com", "http://example.com", "http://172.32.0.1", "http://8.8.8.8", "ftp://nas", "http://192.168.1.5.example.com"})
            ok("upload refused: " + s, Rules.uploadProblem(s) != null);
        ok("mpg at 60 mph on 25 g/s of air is 26.6", Math.abs(Rules.mpg(60, 25) - 26.6) < 0.05); ok("standing still is 0 mpg", Rules.mpg(0, 4) == 0);
        ok("coasting mpg stops at 99", Rules.mpg(60, 2) == 99); ok("no mpg without both readings", Double.isNaN(Rules.mpg(60, Double.NaN)) && Double.isNaN(Rules.mpg(Double.NaN, 25)) && Double.isNaN(Rules.mpg(60, 0)));
        ok("metric line", Rules.metric("volts", 13.5, 5).equals("truck_volts{truck=\"4runner\"} 13.5 5\n") && Rules.metric("volts", Double.NaN, 5).isEmpty());
        System.out.println(failed == 0 ? "ALL PASSED" : failed + " FAILED");
        if (failed > 0) System.exit(1);
    }
}
