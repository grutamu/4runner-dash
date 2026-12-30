import dev.fourrunner.dash.core.DriveLog;
import dev.fourrunner.dash.core.FillUps;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

/** Fill-ups and drive graphs against a simulated truck, whose real mpg is worked out from what it burned. */
public class DriveTest {
    static int failed;
    static void ok(String n, boolean v) { System.out.println((v ? "ok   " : "FAIL ") + n); if (!v) failed++; }

    /** A 23 gallon truck with a gauge that sloshes, stops at 21.8, moves in half litres, may lag, and now and then says 0. */
    static class Truck {
        final Random r; final double mpg; final double lag;
        double tank = 15, needle = 15, odo = 84_000, burned; long now = 1_000_000_000L;
        final FillUps f = new FillUps(); final List<FillUps.Fill> seen = new ArrayList<>();
        Truck(double mpg, double lag, int seed) { this.mpg = mpg; this.lag = lag; r = new Random(seed); }
        void second(double mph, double tilt) {
            now += 1000; double use = mph / 3600 / mpg + 0.3 / 3600; odo += mph / 3600; tank -= use; burned += use;
            needle += (Math.min(21.8, tank) - needle) * lag;
            double g = needle + tilt + r.nextGaussian() * (mph > 0 ? 0.5 : 0.05);
            g = r.nextInt(400) == 0 ? 0 : Math.round(Math.max(0, Math.min(21.8, g)) / 0.1321) * 0.1321;
            FillUps.Fill x = f.add(now, g, Math.floor(odo * 1.609344) / 1.609344);
            if (x != null) seen.add(x);
        }
        void drive(double miles, double mph) { for (double d = 0; d < miles; d += mph / 3600) second(mph, 0); }
        /** What it really got, idling included. */
        double real() { return (odo - 84_000) / burned; }
        /** Engine off for a while. The needle has settled by the time it is read again, unless it lags. */
        void stop(long minutes, double add) { now += minutes * 60_000; tank = Math.min(23, tank + add); if (lag == 1) needle = Math.min(21.8, tank); }
    }
    static double average(List<FillUps.Fill> l) { double m = 0, u = 0; for (FillUps.Fill f : l) if (!Double.isNaN(f.mpg)) { m += f.measuredMiles; u += f.used; } return m / u; }

    public static void main(String[] x) {
        for (double lag : new double[]{1, 0.002}) {
            Truck t = new Truck(17, lag, 5); String w = lag == 1 ? "" : " with a slow needle";
            t.drive(150, 60);
            for (int i = 0; i < 6; i++) { t.stop(8, 30); t.drive(40, 45); t.stop(600, 0); t.drive(210, 62); }
            ok("finds every fill-up" + w + " (" + t.seen.size() + " of 6)", t.seen.size() == 6);
            double a = average(t.seen), real = t.real();
            ok(String.format("average mpg is within 3%%%s (%.2f, really %.2f)", w, a, real), Math.abs(a / real - 1) < 0.03);
            boolean miles = true, full = true; double worst = 0; for (FillUps.Fill f : t.seen.subList(1, 6)) { miles &= Math.abs(f.miles - 250) < 25; full &= f.full; worst = Math.max(worst, Math.abs(f.mpg / real - 1)); }
            ok(String.format("each tank is within 10%%%s (worst %.1f%%)", w, worst * 100), worst < 0.1); ok("knows the miles on each tank" + w, miles); if (lag == 1) ok("knows it was filled to the top", full);
        }
        int missed = 0, extra = 0; double[] worst = new double[2];
        for (int s = 0; s < 40; s++) {
            Truck t = new Truck(13 + s % 9, s % 2 == 0 ? 1 : 0.002, 100 + s); t.drive(120, 55);
            for (int i = 0; i < 5; i++) { t.stop(7, Math.max(5, 14 - t.tank) + t.r.nextInt(8)); t.drive(15 + t.r.nextInt(60), 30); t.stop(400, 0); t.drive(90 + t.r.nextInt(60), 65); }
            missed += Math.max(0, 5 - t.seen.size()); extra += Math.max(0, t.seen.size() - 5); worst[s % 2] = Math.max(worst[s % 2], Math.abs(average(t.seen) / t.real() - 1));
        }
        ok(String.format("40 different trucks, 200 fill-ups: %d missed, %d imagined, worst average off by %.1f%%, or %.1f%% with a slow needle", missed, extra, worst[0] * 100, worst[1] * 100), missed == 0 && extra == 0 && worst[0] < 0.05 && worst[1] < 0.1);
        Truck half = new Truck(17, 1, 9); half.drive(150, 60); half.stop(8, 8); half.drive(120, 60); half.stop(8, 8); half.drive(20, 60);
        ok(String.format("part fills count (%.1f and %.1f gal added)", half.seen.get(0).added, half.seen.get(1).added), half.seen.size() == 2 && Math.abs(half.seen.get(0).added - 8) < 1 && Math.abs(half.seen.get(1).added - 8) < 1 && !half.seen.get(0).full);
        ok(String.format("part tank mpg is within 10%% (%.1f, really %.1f)", half.seen.get(1).mpg, half.real()), Math.abs(half.seen.get(1).mpg / half.real() - 1) < 0.1);

        Truck hill = new Truck(17, 1, 3); hill.drive(60, 60); hill.stop(500, 0);
        for (int i = 0; i < 240; i++) hill.second(0, 3.5); hill.drive(20, 40);
        ok("starting up parked on a steep hill is not a fill-up", hill.seen.isEmpty());
        for (int i = 0; i < 30; i++) { hill.stop(300, 0); hill.drive(3, 30); } ok("a month of short errands is not a fill-up", hill.seen.isEmpty());
        Truck stop = new Truck(17, 1, 4); stop.drive(150, 60);
        FillUps saved = stop.f; double b = saved.before, bo = saved.beforeOdo, p = saved.peak, sl = saved.startLevel, so = saved.startOdo;
        Truck again = new Truck(17, 1, 6); again.tank = 23; again.odo = stop.odo; again.now = stop.now + 600_000; again.f.before = b; again.f.beforeOdo = bo; again.f.peak = p; again.f.startLevel = sl; again.f.startOdo = so;
        again.drive(20, 60); ok("a fill-up is found after the radio lost power at the pump", again.seen.size() == 1 && !Double.isNaN(again.seen.get(0).mpg));

        DriveLog d = new DriveLog(5_000_000); double nan = Double.NaN;
        for (int i = 0; i < 4 * 3600; i++) d.add(5_000_000 + i * 1000L, new double[]{60, i < 7200 ? 1500 : 2500, i == 9000 ? 251 : 190, nan, 189, 13.8, 900 + i * 0.1, nan});
        ok("a four hour drive stays under 600 points (" + d.size() + " of " + d.every + " s)", d.size() <= DriveLog.MAX && d.size() >= 300 && d.size() * d.every >= 4 * 3600);
        ok("highest and average are exact", d.max[2] == 251 && Math.abs(d.average(1) - 2000) < 0.01 && d.n[3] == 0);
        ok("the graph keeps its shape", Math.abs(d.at(10, 1) - 1500) < 0.01 && Math.abs(d.at(d.size() - 5, 1) - 2500) < 0.01 && Double.isNaN(d.at(10, 3)));
        DriveLog g = new DriveLog(0); double[] v = new double[8]; Arrays.fill(v, 5); g.add(0, v); g.add(300_000, v); g.add(-5000, v); g.add(900_000_000_000L, v);
        ok("a stop leaves a gap, and clock jumps are ignored", g.size() == 61 && Double.isNaN(g.at(30, 0)) && g.at(60, 0) == 5);
        System.out.println(failed == 0 ? "ALL PASSED" : failed + " FAILED");
        if (failed > 0) System.exit(1);
    }
}
