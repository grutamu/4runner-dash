package dev.fourrunner.dash;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.os.Parcel;
import android.os.SystemClock;

/**
 * Asks AutoKit, the CarPlay app, whether a phone is connected to it. AutoKit has a service other apps may use; binding to
 * it also starts AutoKit in the background, without its window.
 *
 * The service and its numbers were read from AutoKit 2025.03.19. The truck has 2024.04.29, which has not been checked. If
 * anything about the answer is unexpected it counts as "no phone", so CarPlay stays closed.
 *
 * AutoKit may open its own window when it finds the dongle, and that would cover the backup camera. So the engine only wants
 * this while the radio has been out of reverse for a while with the dash in front, and lets go the moment that ends.
 */
class CarPlayLink {
    private static final String SERVICE = "cn.manstep.phonemirrorBox.service.BackgroundService", TOKEN = "cn.manstep.phonemirrorBox.sdk.IRemoteService";
    private static final int GET_STATE = 7, IDLE = 0, DONGLE = 2, PHONE = 4, UNKNOWN = -1;
    private static final long STALE = 5_000, RETRY = 30_000;

    private final Context ctx;
    private final Recorder log;
    private final Handler io; // AutoKit could hang, and must not take the dash with it
    private Link link;
    private long retryAt;
    private boolean refused;
    private volatile int last = UNKNOWN;
    private volatile long heardAt;

    CarPlayLink(Context c, Recorder l) {
        ctx = c; log = l;
        HandlerThread t = new HandlerThread("carplay"); t.start();
        io = new Handler(t.getLooper());
    }

    private class Link implements ServiceConnection {
        volatile IBinder service;
        volatile boolean asking;
        @Override public void onServiceConnected(ComponentName n, IBinder b) {
            synchronized (CarPlayLink.this) { if (this != link) return; service = b; }
            ask(this);
        }
        @Override public void onServiceDisconnected(ComponentName n) {
            synchronized (CarPlayLink.this) { service = null; if (this == link) last = UNKNOWN; }
        }
        @Override public void onBindingDied(ComponentName n) {
            synchronized (CarPlayLink.this) { if (this == link) { retryAt = SystemClock.elapsedRealtime() + 5_000; drop(); } }
        }
        @Override public void onNullBinding(ComponentName n) { fail(this, "no service"); }
    }

    /** Called once a second, and with false as soon as reverse is selected. */
    synchronized void want(boolean on) {
        if (!on) { drop(); return; }
        if (link != null) { ask(link); return; }
        long now = SystemClock.elapsedRealtime();
        if (now < retryAt) return;
        link = new Link();
        try {
            if (!ctx.bindService(new Intent().setClassName(MainActivity.CARPLAY, SERVICE), link, Context.BIND_AUTO_CREATE)) fail(link, "not found");
        } catch (RuntimeException e) { fail(link, e.getClass().getSimpleName()); }
    }
    private synchronized void drop() {
        if (link == null) return;
        try { ctx.unbindService(link); } catch (RuntimeException ignored) { /* it never connected */ }
        link = null; last = UNKNOWN;
    }
    private synchronized void fail(Link l, String why) {
        if (l != link) return;
        if (!refused) log.write("carplay", "refused", why);
        refused = true; retryAt = SystemClock.elapsedRealtime() + RETRY;
        drop();
    }

    private void ask(Link l) {
        if (l.service == null || l.asking) return;
        l.asking = true;
        io.post(() -> {
            IBinder b = l.service;
            try { if (b != null) heard(l, read(b)); }
            catch (Exception e) { fail(l, e.getClass().getSimpleName()); }
            finally { l.asking = false; }
        });
    }
    private static int read(IBinder b) throws Exception {
        if (!TOKEN.equals(b.getInterfaceDescriptor())) throw new IllegalStateException();
        Parcel d = Parcel.obtain(), r = Parcel.obtain();
        try {
            d.writeInterfaceToken(TOKEN);
            if (!b.transact(GET_STATE, d, r, 0)) throw new IllegalStateException();
            r.readException();
            if (r.dataAvail() < 4) throw new IllegalStateException();
            return r.readInt();
        } finally { d.recycle(); r.recycle(); }
    }
    private synchronized void heard(Link l, int v) {
        if (l != link) return; // let go while the question was on its way
        if (v != last) log.write("carplay", "state", String.valueOf(v));
        last = v; heardAt = SystemClock.elapsedRealtime(); refused = false;
    }

    private int current() { return SystemClock.elapsedRealtime() - heardAt < STALE ? last : UNKNOWN; }
    /** Only a fresh answer counts. */
    boolean phone() { return current() == PHONE; }
    /** For Settings: phone, dongle, idle, refused, or off when nothing is known. */
    synchronized String state() {
        int v = current();
        return v == PHONE ? "phone" : v == DONGLE ? "dongle" : v == IDLE ? "idle" : refused ? "refused" : "off";
    }
}
