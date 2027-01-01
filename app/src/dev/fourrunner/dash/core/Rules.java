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

    /**
     * Whether the key was off for long enough to end a drive. The radio sleeps soon after the key goes off and hears nothing
     * until it is back on, so the time has to count then too. Times must come from a clock that keeps going during sleep.
     */
    public static class KeyOff {
        public static final long HOLD_MS = 120_000;
        private long since = -1;
        /** The truck says the key is off. */
        public boolean off(long now) { if (since < 0) since = now; return now - since > HOLD_MS; }
        /** The key came on, or the truck is rolling, which starts the time over. */
        public boolean on(long now) { boolean ended = since >= 0 && now - since > HOLD_MS; since = -1; return ended; }
    }

    /** One alert. A higher rank goes first: 2 for heat, 1 for an open door, 0 for the rest. */
    public static class Alert {
        public final String title, text;
        final int rank;
        public Alert(String title, String text, int rank) { this.title = title; this.text = text; this.rank = rank; }
    }

    /**
     * Each alert is raised only once, so none may be lost: one is on screen at a time and none in reverse. A higher rank may
     * take the place of a lower one, which then comes back, as does one that was cut short by selecting reverse.
     */
    public static class Turns {
        private final java.util.List<Alert> waiting = new java.util.ArrayList<>();
        private Alert shown;
        public void add(Alert a) { insert(a, a.rank); }
        /** In front of everything ranked below this. */
        private void insert(Alert a, int rank) { int i = 0; while (i < waiting.size() && waiting.get(i).rank >= rank) i++; waiting.add(i, a); }
        /** What to put on screen now, or null to leave things as they are. */
        public Alert next(boolean reverse, boolean showing) {
            if (!showing) shown = null;
            if (reverse || waiting.isEmpty() || shown != null && waiting.get(0).rank <= shown.rank) return null;
            Alert was = shown;
            shown = waiting.remove(0);
            if (was != null) insert(was, was.rank + 1);
            return shown;
        }
        /** Reverse was selected, so the screen is being cleared. */
        public void cover(boolean showing) { if (showing && shown != null) insert(shown, shown.rank + 1); shown = null; }
    }

    /**
     * When to open CarPlay by itself: once per start-up, when AutoKit says a phone is connected to it. Without a phone it
     * never opens, so someone using the radio or Bluetooth is left alone.
     *
     * The radio must also have said "not in reverse" without a break for CLEAR_MS while the dash is in front. The camera is
     * an ordinary screen, so if it is up the dash is not in front: that guards the camera even if a reverse message is
     * missed. Not knowing counts as reverse. Times must come from a clock that cannot jump.
     */
    public static class AutoOpen {
        public static final long CLEAR_MS = 8_000, NOTICE_MS = 4_000, AWAY_MS = 30_000;
        private boolean armed, counting;
        private long clearSince = -1, phoneSince = -1, awaySince = -1;
        public void arm() { armed = true; counting = false; clearSince = phoneSince = awaySince = -1; }
        public void cancel() { armed = counting = false; }
        /** A touch only cancels a countdown that is on screen. Using the dash before a phone connects changes nothing. */
        public void touch() { if (counting) cancel(); }
        public boolean update(long now, int reverse, boolean dashInFront, boolean phone) {
            clearSince = reverse == 0 && dashInFront ? since(clearSince, now) : -1;
            phoneSince = phone ? since(phoneSince, now) : -1;
            // The driver went to another app and stayed there, so coming back later must not throw them into CarPlay.
            awaySince = reverse == 0 && !dashInFront ? since(awaySince, now) : -1;
            if (awaySince >= 0 && now - awaySince >= AWAY_MS) cancel();
            counting = armed && clearSince >= 0 && phoneSince >= 0;
            if (!counting || remaining(now) > 0) return false;
            cancel();
            return true;
        }
        private static long since(long was, long now) { return was < 0 ? now : was; }
        private long remaining(long now) { return Math.max(CLEAR_MS - (now - clearSince), NOTICE_MS - (now - phoneSince)); }
        /** Long enough out of reverse, with the dash in front, that AutoKit may be started and asked. */
        public boolean clear(long now) { return clearSince >= 0 && now - clearSince >= CLEAR_MS; }
        /** Whole seconds until it opens, or -1 when it is not counting down. */
        public int left(long now) { return counting ? (int) Math.max(0, (remaining(now) + 999) / 1000) : -1; }
    }

    /**
     * When to ask Tailscale to connect: once it has been down for a while with internet available, then a few more times with
     * longer waits. After that it stops until the next start-up or until it has been up again, because something needs the
     * driver, such as signing in. Times must come from a clock that cannot jump.
     */
    public static class Nudge {
        /** How long after the last request, or after going down, before each request. */
        private static final long[] WAIT = {20_000, 60_000, 180_000, 600_000};
        private int asked;
        private long since = -1;
        public void arm() { asked = 0; since = -1; }
        /** Neither down nor up means there is no internet, which says nothing about Tailscale. */
        public boolean update(long now, boolean down, boolean up, boolean allowed) {
            if (up) arm();
            if (!down) { since = -1; return false; }
            if (since < 0) since = now;
            if (!allowed || asked >= WAIT.length || now - since < WAIT[asked]) return false;
            asked++; since = now;
            return true;
        }
        /** Every request was made, and the last one has had a minute to work. */
        public boolean gaveUp(long now) { return asked >= WAIT.length && since >= 0 && now - since >= 60_000; }
    }

    /** Android's 0-255 brightness for a percentage. Never low enough to leave the screen unreadable. */
    public static int brightness(int percent) { return Math.max(13, Math.min(255, (int) Math.round(percent * 255 / 100.0))); }

    /** What may be dialled: digits, * and #, with an optional leading +. */
    public static boolean dialable(String n) { return n != null && n.matches("\\+?[0-9*#]{1,20}"); }

    /** Percent grade over the last stretch of road, from smoothed GPS altitude. NaN until there is enough road. */
    public static class Grade {
        private static final int N = 64;
        private static final double SPAN = 150;
        private final double[] at = new double[N], alt = new double[N];
        private int n;
        private double road, smooth = Double.NaN;
        public double add(double metres, double altitude) {
            if (metres > 0) road += metres;
            if (Double.isNaN(altitude)) return value();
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

    /**
     * Mpg at this moment, from road speed and the air going into the engine (grams a second). The engine burns about 1 gram
     * of fuel for every 14.1 of air, and a gallon of pump gas with 10% ethanol weighs about 2830 grams. An estimate: it runs
     * high while coasting, when hardly any fuel is used, so it stops at 99. NaN when either reading is missing.
     */
    public static double mpg(double mph, double air) {
        if (Double.isNaN(mph) || Double.isNaN(air) || mph < 0 || air <= 0) return Double.NaN;
        return Math.min(99, mph / (air / 14.1 / 2830 * 3600));
    }

    /**
     * Mileage for the service reminders, given what the truck's odometer request says. It has not been checked against the
     * dash yet, so it may only fill in a missing mileage or fine-tune one that already agrees.
     */
    public static double odometer(double saved, double read) {
        return !Double.isNaN(read) && read > 0 && (saved <= 0 || Math.abs(read - saved) <= 300) ? read : saved;
    }

    /**
     * Which reported tire is at each wheel, from a setting such as "0,1,2,3". The truck goes by sensor, so a tire rotation
     * can leave it wrong. Anything but each number once falls back to the reported order.
     */
    public static int[] tireMap(String s) {
        int[] out = {0, 1, 2, 3};
        if (s == null || !s.matches("[0-3](,[0-3]){3}") || s.chars().distinct().count() != 5) return out;
        for (int i = 0; i < 4; i++) out[i] = s.charAt(i * 2) - '0';
        return out;
    }

    /** Whether the sun is up, from the standard sunrise equation. Good to a few minutes. */
    public static boolean daylight(long utcMs, double lat, double lon) {
        double r = Math.PI / 180, days = utcMs / 86400000.0 + 2440587.5 - 2451545.0;
        double g = (357.529 + 0.98560028 * days) * r, q = 280.459 + 0.98564736 * days;
        double l = (q + 1.915 * Math.sin(g) + 0.020 * Math.sin(2 * g)) * r, e = (23.439 - 0.00000036 * days) * r;
        double ra = Math.atan2(Math.cos(e) * Math.sin(l), Math.cos(l)), dec = Math.asin(Math.sin(e) * Math.sin(l));
        double gmst = (18.697374558 + 24.06570982441908 * days) % 24;
        double hour = (gmst * 15 + lon) * r - ra;
        double sinUp = Math.sin(lat * r) * Math.sin(dec) + Math.cos(lat * r) * Math.cos(dec) * Math.cos(hour);
        double up = Math.asin(Math.max(-1, Math.min(1, sinUp))) / r;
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
        int port = u.getPort();
        if (port == 0 || port > 65535) return "That is not a valid address";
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
