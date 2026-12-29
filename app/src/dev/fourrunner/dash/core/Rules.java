package dev.fourrunner.dash.core;

/** The decisions behind alerts, sunset, road grade and uploads. No Android classes, so it can be tested on a computer. */
public class Rules {
    /** Fires once when a condition has held for a while, and again only after it has clearly cleared. */
    public static class Latch {
        private final long holdMs;
        private long since = -1;
        private boolean fired;
        public Latch(long holdMs) { this.holdMs = holdMs; }
        public boolean update(long now, boolean bad, boolean clear) {
            if (clear) { since = -1; fired = false; return false; }
            if (!bad) { since = -1; return false; }
            if (since < 0) since = now;
            if (fired || now - since < holdMs) return false;
            return fired = true;
        }
    }

    /** Percent grade over the last stretch of road, from smoothed GPS altitude. NaN until there is enough road. */
    public static class Grade {
        private static final int N = 64;
        private static final double SPAN = 150;
        private final double[] at = new double[N], alt = new double[N];
        private int n;
        private double road, smooth = Double.NaN;
        public double add(double metres, double altitude) {
            if (Double.isNaN(altitude)) return value();
            road += metres;
            smooth = Double.isNaN(smooth) ? altitude : smooth + (altitude - smooth) * 0.3;
            if (n == 0 || road - at[(n - 1) % N] >= 8) { at[n % N] = road; alt[n % N] = smooth; n++; }
            return value();
        }
        public double value() {
            if (n < 2) return Double.NaN;
            int newest = n - 1;
            for (int i = newest; i >= Math.max(0, n - N); i--) {
                double run = at[newest % N] - at[i % N];
                if (run >= SPAN) return (alt[newest % N] - alt[i % N]) / run * 100;
            }
            return Double.NaN;
        }
    }

    /** Whether the sun is up, from the standard sunrise equation. Good to a few minutes. */
    public static boolean daylight(long utcMs, double lat, double lon) {
        double r = Math.PI / 180, days = utcMs / 86400000.0 + 2440587.5 - 2451545.0;
        double g = (357.529 + 0.98560028 * days) * r, q = 280.459 + 0.98564736 * days;
        double l = (q + 1.915 * Math.sin(g) + 0.020 * Math.sin(2 * g)) * r, e = (23.439 - 0.00000036 * days) * r;
        double ra = Math.atan2(Math.cos(e) * Math.sin(l), Math.cos(l)), dec = Math.asin(Math.sin(e) * Math.sin(l));
        double gmst = (18.697374558 + 24.06570982441908 * days) % 24;
        double hour = (gmst * 15 + lon) * r - ra;
        double up = Math.asin(Math.sin(lat * r) * Math.sin(dec) + Math.cos(lat * r) * Math.cos(dec) * Math.cos(hour)) / r;
        return up > -0.833;
    }

    /**
     * Where drive data may be sent. Plain http is only allowed to the home network, because it is not encrypted.
     * Returns null when fine, otherwise the reason.
     */
    public static String uploadProblem(String url) {
        java.net.URI u;
        try { u = new java.net.URI(url == null ? "" : url.trim()); } catch (java.net.URISyntaxException e) { return "That is not a valid address"; }
        String s = u.getScheme(), h = u.getHost();
        if (s == null || h == null) return "Start with http:// or https://";
        if (s.equalsIgnoreCase("https")) return null;
        if (!s.equalsIgnoreCase("http")) return "Start with http:// or https://";
        boolean home = h.matches("10(\\.\\d{1,3}){3}|192\\.168(\\.\\d{1,3}){2}|172\\.(1[6-9]|2\\d|3[01])(\\.\\d{1,3}){2}")
            || h.matches("(?i)[a-z0-9-]+|([a-z0-9-]+\\.)+(lan|local|home|internal|home\\.arpa)");
        return home ? null : "Use https:// for an address outside your home network";
    }

    /** One line in the format VictoriaMetrics imports, or "" when there is no value. */
    public static String metric(String name, double v, long t) {
        return Double.isNaN(v) || Double.isInfinite(v) ? "" : "truck_" + name + "{truck=\"4runner\"} " + v + " " + t + "\n";
    }
}
