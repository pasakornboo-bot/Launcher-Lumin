package io.github.homelouis.carops;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.location.GnssStatus;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;

/** Watches the GPS itself while the check page is open: which satellites it hears, and whether a position and a speed come out. */
final class GpsCheck {
    /** For each satellite in sight: azimuth, elevation, strength in dB-Hz, and 1 when it is used for the position. */
    float[][] sky = new float[0][];
    int used;
    long since, fixAt, netAt; // elapsedRealtime, 0 for never.
    float accuracy;
    boolean speed, reports; // reports: this unit tells about satellites at all.

    private final LocationManager manager;
    private final Context context;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean on;

    private final GnssStatus.Callback satellites = new GnssStatus.Callback() {
        @Override public void onSatelliteStatusChanged(GnssStatus s) {
            reports = true;
            int n = 0, u = 0;
            float[][] list = new float[s.getSatelliteCount()][];
            for (int i = 0; i < list.length; i++) {
                if (s.getCn0DbHz(i) <= 0 && !s.usedInFix(i)) continue; // Known from the almanac, but not heard.
                list[n++] = new float[]{s.getAzimuthDegrees(i), s.getElevationDegrees(i), s.getCn0DbHz(i), s.usedInFix(i) ? 1 : 0};
                if (s.usedInFix(i)) u++;
            }
            sky = java.util.Arrays.copyOf(list, n);
            used = u;
        }
    };

    private final class Ear implements LocationListener {
        private final boolean gps;
        Ear(boolean gps) { this.gps = gps; }
        @Override public void onLocationChanged(Location l) {
            if (!gps) { netAt = SystemClock.elapsedRealtime(); return; }
            fixAt = SystemClock.elapsedRealtime();
            accuracy = l.getAccuracy();
            speed = l.hasSpeed();
        }
        @Override public void onProviderDisabled(String p) {}
        @Override public void onProviderEnabled(String p) {}
        @Override public void onStatusChanged(String p, int status, android.os.Bundle b) {} // See Drive.
    }

    private final Ear gps = new Ear(true), net = new Ear(false);

    GpsCheck(Context c) {
        context = c;
        manager = c.getSystemService(LocationManager.class);
    }

    boolean exists() { return manager.getAllProviders().contains(LocationManager.GPS_PROVIDER); }

    /** Safe to call often: starts once the driver has given permission. */
    void start() {
        if (on || context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) return;
        on = true;
        since = SystemClock.elapsedRealtime();
        try {
            manager.registerGnssStatusCallback(satellites, handler);
            if (exists()) manager.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000, 0, gps);
            if (manager.getAllProviders().contains(LocationManager.NETWORK_PROVIDER)) manager.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 5000, 0, net);
        } catch (RuntimeException e) { Log.w("CarOps", "gps check", e); }
    }

    void stop() {
        if (!on) return;
        on = false;
        manager.unregisterGnssStatusCallback(satellites);
        manager.removeUpdates(gps);
        manager.removeUpdates(net);
        sky = new float[0][];
        used = 0;
        fixAt = netAt = 0;
    }

    /** Forgets the old satellite data and fetches new: the usual cure for a GPS that hears satellites but finds no place. */
    boolean reset() {
        try {
            boolean done = manager.sendExtraCommand(LocationManager.GPS_PROVIDER, "delete_aiding_data", null);
            manager.sendExtraCommand(LocationManager.GPS_PROVIDER, "force_time_injection", null);
            manager.sendExtraCommand(LocationManager.GPS_PROVIDER, "force_xtra_injection", null); // Up to Android 11.
            manager.sendExtraCommand(LocationManager.GPS_PROVIDER, "force_psds_injection", null);
            stop();
            start();
            return done;
        } catch (RuntimeException e) { Log.w("CarOps", "gps reset", e); return false; }
    }

    boolean fix() { return fixAt != 0 && SystemClock.elapsedRealtime() - fixAt < 5000; }
    boolean net() { return netAt != 0 && SystemClock.elapsedRealtime() - netAt < 60000; }
    int waited() { return since == 0 ? 0 : (int) ((SystemClock.elapsedRealtime() - since) / 1000); }
}
