package dev.fourrunner.dash;

import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.hardware.usb.UsbDevice;
import android.hardware.usb.UsbManager;

/**
 * Whether Android gives the CarPlay dongle to the dash. If it gives it to AutoKit instead, AutoKit opens over whatever is on
 * screen each time the dongle powers up, the backup camera included. See DongleActivity.
 *
 * An ordinary app cannot read that setting. But Android lets the chosen app use the device without asking, each time it is
 * attached, so having no permission means some other app is chosen.
 */
class Dongle {
    private static final int VENDOR = 4884, PRODUCT = 5409, OLDER = 5408; // as in res/xml/carplay_dongle.xml
    private final Context ctx;
    Dongle(Context c) { ctx = c; }

    private UsbDevice find() {
        UsbManager m = ctx.getSystemService(UsbManager.class);
        if (m == null) return null;
        for (UsbDevice d : m.getDeviceList().values())
            if (d.getVendorId() == VENDOR && (d.getProductId() == PRODUCT || d.getProductId() == OLDER)) return d;
        return null;
    }
    /** none, ours, or other. */
    String state() {
        try {
            UsbDevice d = find();
            return d == null ? "none" : ctx.getSystemService(UsbManager.class).hasPermission(d) ? "ours" : "other";
        } catch (RuntimeException e) { return "none"; }
    }
    /** Shows Android's question. Its "always" box is what makes the dash the chosen app. False if there is nothing to ask. */
    boolean ask() {
        try {
            UsbDevice d = find();
            if (d == null) return false;
            // Android wants somewhere to send the answer. The page simply looks at state() again.
            PendingIntent done = PendingIntent.getBroadcast(ctx, 0, new Intent("dev.fourrunner.dash.DONGLE").setPackage(ctx.getPackageName()), 0);
            ctx.getSystemService(UsbManager.class).requestPermission(d, done);
            return true;
        } catch (RuntimeException e) { return false; }
    }
}
