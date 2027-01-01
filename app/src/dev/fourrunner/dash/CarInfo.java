package dev.fourrunner.dash;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.os.Parcel;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;

/** Reads Topway's com.tw.carinfoservice once a second. Read-only: it calls getters and nothing else. */
class CarInfo implements ServiceConnection {
    private static final String TOKEN = "com.tw.carinfoservice.CarServiceAidl";
    // name, call number, type: i int, f float, I int[], F float[]
    private static final Object[][] GETTERS = {
        {"voltage", 4, 'f'}, {"headlight", 5, 'i'}, {"drivingTime", 6, 'i'}, {"odometer", 7, 'I'}, {"range", 8, 'I'},
        {"avgFuel", 9, 'f'}, {"instantFuel", 10, 'f'}, {"gear", 11, 'i'}, {"driverBelt", 12, 'i'}, {"passengerBelt", 13, 'i'},
        {"handbrake", 14, 'i'}, {"leftSignal", 15, 'i'}, {"rightSignal", 16, 'i'}, {"hazards", 17, 'i'}, {"speed", 18, 'I'},
        {"rpm", 19, 'i'}, {"coolant", 20, 'F'}, {"outsideTemp", 21, 'F'}, {"oilTemp", 22, 'F'}, {"fuelLevel", 23, 'f'},
        {"voltageWarning", 26, 'i'}, {"reverse", 27, 'i'}, {"door", 28, 'i'}, {"carVoltage", 29, 'f'}, {"transTemp", 30, 'f'},
        {"intakeTemp", 31, 'f'}, {"intakePressure", 32, 'f'}, {"turbo", 33, 'i'}, {"drivingMode", 34, 'i'}, {"tirePressure", 37, 'F'},
        {"throttle", 38, 'i'}, {"steering", 39, 'i'}, {"engineLoad", 40, 'i'}, {"pitch", 41, 'i'}, {"roll", 42, 'i'},
        {"serviceDistance", 43, 'I'}, {"serviceTime", 44, 'i'}, {"oilWarning", 45, 'i'}, {"tripDistance", 48, 'I'},
        {"tireTempLF", 53, 'F'}, {"tireTempRF", 54, 'F'}, {"tireTempLR", 55, 'F'}, {"tireTempRR", 56, 'F'},
        {"washerWarning", 57, 'i'}, {"radar", 58, 'I'}, {"avgFuelTrip", 61, 'f'}};

    private final Context ctx;
    private final Recorder log;
    private final Handler bg;
    private volatile IBinder service;
    volatile String status = "not bound";
    private final Map<String, String> values = new LinkedHashMap<>();

    CarInfo(Context c, Recorder l) {
        ctx = c; log = l;
        HandlerThread t = new HandlerThread("carinfo"); t.start();
        bg = new Handler(t.getLooper());
    }
    void bind() {
        Intent i = new Intent("com.tw.carinfoservice.CarService.Bind").setPackage("com.tw.carinfoservice");
        try { status = ctx.bindService(i, this, Context.BIND_AUTO_CREATE) ? "connecting" : "refused"; }
        catch (RuntimeException e) { status = "refused: " + e.getMessage(); }
    }
    @Override public void onServiceConnected(ComponentName n, IBinder b) { service = b; status = "connected"; bg.removeCallbacks(poll); bg.post(poll); }
    @Override public void onServiceDisconnected(ComponentName n) {
        service = null; status = "disconnected";
        bg.removeCallbacks(poll);
        synchronized (values) { values.clear(); }
    }
    @Override public void onBindingDied(ComponentName n) {
        onServiceDisconnected(n);
        try { ctx.unbindService(this); } catch (RuntimeException ignored) { }
        bg.postDelayed(this::bind, 2000);
    }

    private final Runnable poll = new Runnable() {
        @Override public void run() {
            IBinder b = service;
            if (b == null) return;
            for (Object[] g : GETTERS) {
                String v;
                try { v = call(b, (Integer) g[1], (Character) g[2]); }
                catch (android.os.DeadObjectException e) { return; }
                catch (Exception e) { v = "error"; }
                String old;
                synchronized (values) { old = values.put((String) g[0], v); }
                if (!v.equals(old)) log.write("car", (String) g[0], v);
            }
            bg.postDelayed(this, 1000);
        }
    };
    private static String call(IBinder b, int code, char type) throws android.os.RemoteException {
        Parcel d = Parcel.obtain(), r = Parcel.obtain();
        try {
            d.writeInterfaceToken(TOKEN);
            b.transact(code, d, r, 0);
            r.readException();
            switch (type) {
                case 'i': return String.valueOf(r.readInt());
                case 'f': return String.valueOf(r.readFloat());
                case 'I': return Arrays.toString(r.createIntArray());
                default: return Arrays.toString(r.createFloatArray());
            }
        } finally { d.recycle(); r.recycle(); }
    }
    Map<String, String> snapshot() { synchronized (values) { return new LinkedHashMap<>(values); } }
}
