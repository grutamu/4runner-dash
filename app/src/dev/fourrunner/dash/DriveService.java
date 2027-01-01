package dev.fourrunner.dash;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.os.IBinder;
import android.util.Log;

/** Keeps GPS and the engine alive while CarPlay is on screen. */
public class DriveService extends Service implements LocationListener {
    private LocationManager gps;
    private boolean listening;

    @Override public void onCreate() {
        super.onCreate();
        NotificationChannel c = new NotificationChannel("drive", "Drive data", NotificationManager.IMPORTANCE_MIN);
        getSystemService(NotificationManager.class).createNotificationChannel(c);
        startForeground(1, new Notification.Builder(this, "drive").setSmallIcon(R.drawable.icon).setContentTitle("4Runner Dash is reading the truck").build());
        gps = getSystemService(LocationManager.class);
    }
    @Override public int onStartCommand(Intent i, int f, int id) {
        if (!listening && checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED)
            try { gps.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000, 0, this); listening = true; } catch (RuntimeException e) { Log.e("Dash", "gps", e); }
        return START_STICKY;
    }
    @Override public void onDestroy() { listening = false; if (gps != null) gps.removeUpdates(this); super.onDestroy(); }
    @Override public IBinder onBind(Intent i) { return null; }
    @Override public void onLocationChanged(Location l) { ((App) getApplication()).engine.fix(l); }
    @Override public void onStatusChanged(String p, int s, Bundle b) {}
    @Override public void onProviderEnabled(String p) {}
    @Override public void onProviderDisabled(String p) {}
}
