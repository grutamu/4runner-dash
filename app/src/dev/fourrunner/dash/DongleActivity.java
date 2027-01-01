package dev.fourrunner.dash;

import android.app.Activity;
import android.hardware.usb.UsbDevice;
import android.hardware.usb.UsbManager;
import android.os.Bundle;

/**
 * Answers for the CarPlay dongle when it powers up, and does nothing.
 *
 * Android opens whichever app is chosen for a USB device. When that was AutoKit it opened full screen a few
 * seconds after start-up, on top of the backup camera, and it has no setting to stop that. This has no window
 * and finishes at once. It must stay that way: the camera screen turns its picture off while anything is in
 * front of it. DongleLink then keeps the dongle awake, so that this is not opened again every 12 seconds.
 */
public class DongleActivity extends Activity {
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        finish(); // first, and required before onResume by Theme.NoDisplay
        overridePendingTransition(0, 0);
        UsbDevice d = getIntent().getParcelableExtra(UsbManager.EXTRA_DEVICE);
        ((App) getApplication()).log.write("dongle", "attached", d == null ? "" : d.getVendorId() + ":" + d.getProductId());
    }
}
