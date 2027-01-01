package dev.fourrunner.dash.core;

/** One drive, built up from GPS fixes. No Android classes here, so app/test/logic.sh can test it on a computer. */
public class Trip {
    /** GPS altitude wanders by several metres, so a climb only counts once it is bigger than this. */
    static final double CLIMB_STEP = 8;
    /** Longer than this between fixes means the signal was lost; join the ends with a straight line. */
    static final long MAX_GAP = 30_000;

    public long start, end, lastMoved;
    public double metres, climbed, maxSpeed; // m/s
    public long movingMs;
    public String mpg = "";
    public double startVolts = Double.NaN, lowVolts = Double.NaN;

    private double lat = Double.NaN, lon, smooth = Double.NaN, anchor = Double.NaN, movedLat = Double.NaN, movedLon;
    private long last;
    private double lastSpeed;
    private int jumps;

    public Trip(long now) { start = end = lastMoved = now; }

    /** speed in m/s, altitude in metres or NaN. Returns the metres added. */
    public double fix(long t, double la, double lo, double speed, double alt, double accuracy) {
        if (accuracy > 40) return 0; // too vague to add up
        double added = 0;
        if (!Double.isNaN(lat)) {
            double d = distance(lat, lon, la, lo);
            long dt = t - last;
            boolean moving = speed > 0.9;
            if (dt <= 0) return 0;
            // The distance has to fit the speed being driven, or it is a GPS jump. After a long gap allow any sane speed.
            double top = dt > MAX_GAP ? 70 * dt / 1000.0 : Math.max(speed, lastSpeed) * 1.5 * dt / 1000.0 + 40;
            boolean possible = d <= top;
            if (possible && (moving || dt > MAX_GAP && d > 100)) {
                added = d;
                if (dt <= MAX_GAP) movingMs += dt;
            }
            if (!possible && dt <= MAX_GAP) {
                // One bad fix is ignored. If the new place persists, carry on from there without counting the jump.
                if (++jumps < 3) return 0;
                jumps = 0; lat = la; lon = lo; last = t; end = t; lastSpeed = speed;
                return 0;
            }
            jumps = 0;
            if (!moving && d < 25) { last = t; end = t; return 0; } // parked: keep the old point so drift does not add up
        } else {
            movedLat = la; movedLon = lo;
            if (speed > 2.2) lastMoved = t;
        }
        lat = la; lon = lo; last = t; end = t; lastSpeed = speed;
        metres += added;
        if (added > 0 && (speed > 2.2 || distance(movedLat, movedLon, la, lo) >= 25)) { lastMoved = t; movedLat = la; movedLon = lo; }
        if (speed < 70) maxSpeed = Math.max(maxSpeed, speed);
        if (!Double.isNaN(alt)) {
            smooth = Double.isNaN(smooth) ? alt : smooth + (alt - smooth) * 0.2;
            if (Double.isNaN(anchor)) anchor = smooth;
            if (smooth - anchor > CLIMB_STEP) { climbed += smooth - anchor; anchor = smooth; }
            else if (smooth < anchor) anchor = smooth;
        }
        return added;
    }
    public void volts(double v) {
        if (Double.isNaN(startVolts)) startVolts = v;
        lowVolts = Double.isNaN(lowVolts) ? v : Math.min(lowVolts, v);
    }
    public boolean worthKeeping() { return metres > 160; } // a tenth of a mile

    public static double distance(double la1, double lo1, double la2, double lo2) {
        double r = Math.PI / 180, a = Math.sin((la2 - la1) * r / 2), b = Math.sin((lo2 - lo1) * r / 2);
        double h = a * a + Math.cos(la1 * r) * Math.cos(la2 * r) * b * b;
        return 2 * 6371000 * Math.asin(Math.min(1, Math.sqrt(h)));
    }
    /** Compass bearing in degrees from the first point to the second. */
    public static double bearing(double la1, double lo1, double la2, double lo2) {
        double r = Math.PI / 180, dl = (lo2 - lo1) * r;
        double y = Math.sin(dl) * Math.cos(la2 * r);
        double x = Math.cos(la1 * r) * Math.sin(la2 * r) - Math.sin(la1 * r) * Math.cos(la2 * r) * Math.cos(dl);
        return (Math.atan2(y, x) / r + 360) % 360;
    }
}
