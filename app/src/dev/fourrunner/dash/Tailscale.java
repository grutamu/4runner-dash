package dev.fourrunner.dash;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import dev.fourrunner.dash.core.Rules;

/**
 * Starts Tailscale again when the radio has internet but no VPN. The radio force-stops most apps when the key goes off, and
 * Android does not bring a stopped VPN back, even one set to always on.
 *
 * Tailscale offers this request to other apps as a broadcast and as an activity. Only the broadcast may be used here: an
 * activity, even an invisible one, pauses the backup camera's screen, which turns its picture off.
 */
class Tailscale {
    private static final String APP = "com.tailscale.ipn";
    private final Context ctx;
    private final Recorder log;
    private final Rules.Nudge nudge = new Rules.Nudge();
    private volatile String state = "off";

    Tailscale(Context c, Recorder l) { ctx = c; log = l; }

    /** The key was turned on. */
    void arm() { nudge.arm(); }

    /** Every few seconds. May not ask with the key off, or in reverse: if Tailscale is signed out it answers with a notification. */
    void check(long now, boolean on, boolean allowed) {
        if (!on) nudge.arm();
        String is = !on ? "off" : !installed() ? "missing" : network();
        boolean ask = nudge.update(now, is.equals("down"), is.equals("up"), allowed);
        if (is.equals("down") && nudge.gaveUp(now)) is = "failed";
        if (!is.equals(state)) log.write("tailscale", "state", is);
        state = is;
        if (!ask) return;
        log.write("tailscale", "asked", "");
        try {
            ctx.sendBroadcast(new Intent(APP + ".CONNECT_VPN").setClassName(APP, APP + ".IPNReceiver")
                .addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES | Intent.FLAG_RECEIVER_FOREGROUND));
        } catch (RuntimeException e) { log.write("tailscale", "problem", e.getClass().getSimpleName()); }
    }
    private boolean installed() {
        try { ctx.getPackageManager().getPackageInfo(APP, 0); return true; } catch (PackageManager.NameNotFoundException e) { return false; }
    }
    /** up, down, or offline when there is no internet to connect over. */
    private String network() {
        ConnectivityManager cm = ctx.getSystemService(ConnectivityManager.class);
        if (cm == null) return "offline";
        boolean internet = false;
        for (Network n : cm.getAllNetworks()) {
            NetworkCapabilities c = cm.getNetworkCapabilities(n);
            if (c == null) continue;
            if (c.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) return "up";
            internet |= c.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
        }
        return internet ? "down" : "offline";
    }
    /** For Settings: off, missing, offline, down, failed or up. */
    String state() { return state; }
}
