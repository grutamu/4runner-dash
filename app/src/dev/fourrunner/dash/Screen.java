package dev.fourrunner.dash;

import android.os.SystemClock;
import android.provider.Settings;
import dev.fourrunner.dash.core.Rules;

/** Brightness through Android's own setting, and screen off through the radio's service. */
class Screen {
    /** Until a touch has been seen to wake this radio, a dark screen comes back by itself. */
    private static final long TRIAL_MS = 15_000;
    private final App app;
    private volatile long offAt = -1;
    private volatile boolean wake; // asked to come back on; kept until the radio accepts it

    Screen(App a) { app = a; }

    boolean allowed() { return Settings.System.canWrite(app); }
    /** Percent, or -1 when Android does not say. */
    int level() {
        int v = Settings.System.getInt(app.getContentResolver(), Settings.System.SCREEN_BRIGHTNESS, -1);
        return v < 0 ? -1 : Math.min(100, Math.round(v / 2.55f));
    }
    boolean set(int percent) {
        if (!allowed()) return false;
        try {
            Settings.System.putInt(app.getContentResolver(), Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL);
            return Settings.System.putInt(app.getContentResolver(), Settings.System.SCREEN_BRIGHTNESS, Rules.brightness(percent));
        } catch (RuntimeException e) { return false; }
    }
    /** Go back to a saved level; does nothing when none has been saved. */
    void restore(String percent) { try { set(Integer.parseInt(percent)); } catch (NumberFormatException ignored) { } }

    boolean isOff() { return offAt >= 0; }
    /** Refused unless the radio has said it is not in reverse, so it can never hide the camera. */
    boolean off() {
        if (!app.engine.notInReverse() || !app.volume.call(Volume.SCREEN_OFF)) return false;
        wake = false; offAt = SystemClock.elapsedRealtime();
        if (!app.engine.notInReverse()) { on(); return false; } // selected while the radio was being asked
        return true;
    }
    void on() { if (offAt < 0) return; wake = true; if (app.volume.call(Volume.SCREEN_ON)) offAt = -1; }
    void tick(long up, boolean touchWakes) { if (offAt >= 0 && (wake || !touchWakes && up - offAt > TRIAL_MS)) on(); }
}
