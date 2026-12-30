package dev.fourrunner.dash.core;

import java.util.Arrays;

/**
 * Notices fill-ups and works out mpg from the truck's own fuel gauge and odometer, so nothing has to be typed in.
 *
 * What the gauge gets wrong, and what is done about it:
 * - It sloshes, so every level used here is the middle of the last two minutes.
 * - It may climb slowly after a fill-up, so a rise has to settle for a few minutes before it counts.
 * - It cannot see the top of the tank (no 4Runner in OBDb's captures reads above 21.8 of 23 gallons, and some stop at 21.1). So a tank is measured
 *   from the point where the gauge has clearly started to fall, not from the pump.
 * - It sometimes reads 0 for a moment, which is ignored.
 * A top-up smaller than MIN_ADDED is not noticed, and makes that tank's mpg read high. No Android classes here.
 */
public class FillUps {
    public static final double MIN_ADDED = 2.5, MIN_USED = 4, GAUGE_TOP = 21;
    private static final long EVERY = 15_000;
    private static final int WINDOW = 8, SETTLE = 20, CREEP = 40;

    public static class Fill {
        public long t;
        /** Gallons the gauge went up, and whether it reached the top, where it cannot see how much more went in. */
        public double added; public boolean full;
        /** Miles since the last fill-up, or NaN. */
        public double miles = Double.NaN;
        /** The measured part of the tank: miles, gallons and mpg, or NaN if too little was used to tell. */
        public double measuredMiles = Double.NaN, used = Double.NaN, mpg = Double.NaN;
    }

    // Everything that has to survive the radio losing power.
    /** The level before any fill-up in progress: follows the gauge down, and hardly at all up. */
    public double before = Double.NaN, beforeOdo = Double.NaN;
    public double peak = Double.NaN, startLevel = Double.NaN, startOdo = Double.NaN, lastFillOdo = Double.NaN;

    private final double[] window = new double[WINDOW];
    private int n, rising, creep;
    private long last, roseAt;
    private double top;

    /** Call as often as you like with the current gauge (gallons) and odometer (miles). Returns a fill-up once it is certain. */
    public Fill add(long now, double fuel, double odo) {
        if (Double.isNaN(fuel) || fuel <= 0 || Double.isNaN(odo) || Math.abs(now - last) < EVERY) return null;
        if (Math.abs(now - last) > 4 * EVERY) n = 0; // the truck was off, so start the average again
        last = now;
        window[n++ % WINDOW] = fuel;
        if (n < WINDOW) return null;
        double[] s = window.clone(); Arrays.sort(s);
        double level = (s[WINDOW / 2 - 1] + s[WINDOW / 2]) / 2;

        if (Double.isNaN(before)) { before = peak = level; beforeOdo = odo; return null; }
        if (level - before < MIN_ADDED) {
            rising = 0;
            // For ten minutes after a fill-up the needle may still be creeping up, so follow it up as well as down.
            boolean fresh = creep > 0 && Double.isNaN(startLevel); if (fresh) creep--;
            before += (level - before) * (level < before || fresh ? 0.2 : 0.002);
            if (fresh) peak = Math.max(peak, before);
            if (level < before + 0.3) beforeOdo = odo;
            if (Double.isNaN(startLevel) && before <= peak - 1) { startLevel = before; startOdo = odo; }
            return null;
        }
        if (rising == 0) { roseAt = now; top = level; }
        rising++;
        if (level > top + 0.3) { top = level; rising = 1; } // still climbing
        if (rising < SETTLE) return null;

        Fill f = new Fill();
        f.t = roseAt; f.added = level - before; f.full = level >= GAUGE_TOP;
        if (!Double.isNaN(lastFillOdo) && beforeOdo > lastFillOdo) f.miles = beforeOdo - lastFillOdo;
        double used = startLevel - before, miles = beforeOdo - startOdo, mpg = miles / used;
        if (used >= MIN_USED && mpg > 4 && mpg < 40) { f.measuredMiles = miles; f.used = used; f.mpg = mpg; }
        lastFillOdo = beforeOdo;
        before = peak = level; beforeOdo = odo; startLevel = startOdo = Double.NaN; rising = 0; creep = CREEP;
        return f;
    }

    /** The current tank's mpg so far, or NaN until enough has been used to tell. */
    public double soFar() {
        double used = startLevel - before, mpg = (beforeOdo - startOdo) / used;
        return used >= MIN_USED && mpg > 4 && mpg < 40 ? mpg : Double.NaN;
    }
}
