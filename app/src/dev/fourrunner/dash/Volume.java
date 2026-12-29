package dev.fourrunner.dash;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.Binder;
import android.os.IBinder;
import android.os.Parcel;
import android.os.RemoteException;

/** The radio's own volume, and whether it is in reverse, through Topway's com.tw.service.xt. */
class Volume implements ServiceConnection {
    static final int UP = 40, DOWN = 41;
    private static final int REGISTER = 1, GET = 46, GET_REVERSE = 52, ON_VOLUME = 1, ON_REVERSE = 6;
    private static final String TOKEN = "com.tw.service.xt.aidl.ITWCommandAidl", CALLBACK = "com.tw.service.xt.aidl.ITWCommandCallbackAidl";
    interface Listener { void on(int v); }

    private final Listener reverse;
    Listener listener;
    private final android.os.Handler ui = new android.os.Handler(android.os.Looper.getMainLooper());
    private IBinder service;
    volatile int level = -1;

    Volume(Context c, Listener onReverse) {
        reverse = onReverse;
        try { c.bindService(new Intent("com.tw.service.xt.CommandService.Bind").setPackage("com.tw.service.xt"), this, Context.BIND_AUTO_CREATE); }
        catch (RuntimeException ignored) { /* not a Topway radio */ }
    }
    private final Binder callback = new Binder() {
        @Override protected boolean onTransact(int code, Parcel d, Parcel r, int flags) throws RemoteException {
            if (code == INTERFACE_TRANSACTION) return super.onTransact(code, d, r, flags);
            d.enforceInterface(CALLBACK);
            if (code == ON_VOLUME) { level = d.readInt(); Listener l = listener; if (l != null) l.on(level); }
            if (code == ON_REVERSE) { int r1 = d.readInt(); ui.post(() -> reverse.on(r1)); }
            if (r != null) r.writeNoException();
            return true; // the other callbacks are not used
        }
    };
    @Override public void onServiceConnected(ComponentName n, IBinder b) { service = b; call(REGISTER, callback); call(GET, null); call(GET_REVERSE, null); }
    @Override public void onServiceDisconnected(ComponentName n) { service = null; }

    boolean call(int code, IBinder arg) {
        IBinder b = service;
        if (b == null) return false;
        Parcel d = Parcel.obtain(), r = Parcel.obtain();
        try {
            d.writeInterfaceToken(TOKEN);
            if (arg != null) d.writeStrongBinder(arg);
            b.transact(code, d, r, 0);
            r.readException();
            return true;
        } catch (Exception e) { return false; } finally { d.recycle(); r.recycle(); }
    }
    void step(boolean up) { call(up ? UP : DOWN, null); call(GET, null); }
}
