package dev.fourrunner.dash;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.Binder;
import android.os.IBinder;
import android.os.Parcel;
import android.os.RemoteException;
import dev.fourrunner.dash.core.Rules;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Topway's com.tw.service.xt: the radio's volume, screen, Bluetooth calls, and whether it is in reverse.
 * Volume and reverse are confirmed on the truck. The other numbers follow the same published list and are untested.
 */
class Volume implements ServiceConnection {
    static final int DIAL = 19, ANSWER = 20, HANG_UP = 21, BT_PLAY = 23, BT_PREV = 24, BT_NEXT = 25,
        UP = 40, DOWN = 41, LIGHT_UP = 59, LIGHT_DOWN = 60, SCREEN_OFF = 65, SCREEN_ON = 66;
    private static final int REGISTER = 1, GET_CONNECTED = 28, TOGGLE_MUTE = 42, GET = 46, GET_MUTE = 47, GET_REVERSE = 52;
    private static final int ON_VOLUME = 1, ON_MUTE = 2, ON_CALL = 4, ON_CONNECTED = 5, ON_REVERSE = 6;
    private static final String TOKEN = "com.tw.service.xt.aidl.ITWCommandAidl", CALLBACK = "com.tw.service.xt.aidl.ITWCommandCallbackAidl";
    interface Listener { void on(int v); }

    private final Context ctx;
    private final Listener reverse;
    private final Recorder log;
    volatile Listener listener;
    private final android.os.Handler ui = new android.os.Handler(android.os.Looper.getMainLooper());
    private volatile IBinder service;
    volatile int level = -1, muted = -1, btConnected = -1;
    // What the radio last said about a call. The codes are not known yet, so nothing is decided from them.
    private int callStatus = -1;
    private String callNumber = "", callName = "";

    Volume(Context c, Recorder l, Listener onReverse) {
        ctx = c; reverse = onReverse; log = l;
        bind();
    }
    private void bind() {
        try { ctx.bindService(new Intent("com.tw.service.xt.CommandService.Bind").setPackage("com.tw.service.xt"), this, Context.BIND_AUTO_CREATE); }
        catch (RuntimeException ignored) { /* not a Topway radio */ }
    }
    private final Binder callback = new Binder() {
        @Override protected boolean onTransact(int code, Parcel d, Parcel r, int flags) throws RemoteException {
            if (code == INTERFACE_TRANSACTION) return super.onTransact(code, d, r, flags);
            d.enforceInterface(CALLBACK);
            if (code == ON_VOLUME) { level = d.readInt(); Listener l = listener; if (l != null) l.on(level); }
            if (code == ON_MUTE) { muted = d.readInt(); log.write("xt", "mute", String.valueOf(muted)); }
            if (code == ON_CALL) callChanged(d.readInt(), d.readString(), d.readString());
            if (code == ON_CONNECTED) { btConnected = d.readInt(); log.write("xt", "bluetooth", String.valueOf(btConnected)); }
            if (code == ON_REVERSE) {
                int r1 = d.readInt();
                Runnable run = () -> reverse.on(r1);
                if (r1 != 0) ui.postAtFrontOfQueue(run); else ui.post(run);
            }
            if (r != null) r.writeNoException();
            return true; // the other callbacks are not used
        }
    };
    private synchronized void callChanged(int status, String number, String name) {
        callStatus = status; callNumber = number == null ? "" : number.trim(); callName = name == null ? "" : name.trim();
        // Who called is private and never written down, only whether the radio supplied it.
        log.write("xt", "call", status + (callNumber.isEmpty() ? "" : " with number") + (callName.isEmpty() ? "" : " with name"));
    }
    synchronized JSONObject callJson() throws JSONException {
        return new JSONObject().put("bt", btConnected).put("status", callStatus).put("number", callNumber).put("name", callName);
    }
    @Override public void onServiceConnected(ComponentName n, IBinder b) {
        service = b;
        call(REGISTER, callback); call(GET); call(GET_REVERSE); call(GET_MUTE); call(GET_CONNECTED);
    }
    @Override public void onServiceDisconnected(ComponentName n) { service = null; }
    @Override public void onBindingDied(ComponentName n) {
        service = null;
        try { ctx.unbindService(this); } catch (RuntimeException ignored) { }
        ui.postDelayed(this::bind, 2000);
    }

    boolean call(int code) { return call(code, null); }
    private boolean call(int code, Object arg) {
        IBinder b = service;
        if (b == null) return false;
        Parcel d = Parcel.obtain(), r = Parcel.obtain();
        try {
            d.writeInterfaceToken(TOKEN);
            if (arg instanceof IBinder) d.writeStrongBinder((IBinder) arg);
            if (arg instanceof String) d.writeString((String) arg);
            boolean known = b.transact(code, d, r, 0);
            r.readException();
            return known;
        } catch (Exception e) { return false; } finally { d.recycle(); r.recycle(); }
    }
    void step(boolean up) { call(up ? UP : DOWN); call(GET); }
    void mute() { call(TOGGLE_MUTE); call(GET_MUTE); call(GET); }
    boolean dial(String number) { return Rules.dialable(number) && call(DIAL, number); }
}
